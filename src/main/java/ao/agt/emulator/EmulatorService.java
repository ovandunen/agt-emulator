package ao.agt.emulator;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import jakarta.enterprise.context.ApplicationScoped;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.eclipse.microprofile.config.inject.ConfigProperty;

@ApplicationScoped
public class EmulatorService {
    private static final Set<String> DOC_TYPES = Set.of(
            "FA", "FT", "FR", "FG", "GF", "AC", "AR", "TV", "RC", "RG", "RE", "ND", "NC", "AF", "RP", "RA", "CS", "LD");
    private static final Set<String> RECEIPT_TYPES = Set.of("AR", "RC", "RG");
    private static final Set<String> NO_LINES = Set.of("AR", "RC", "RG");
    private static final Set<String> DECREE_STATUS = Set.of("N", "S", "A", "R", "C");
    private static final Set<String> PORTAL_STATUS = Set.of("N", "C");
    private static final Set<String> OPERATION = Set.of("SE", "SS", "STP", "SR", "SIF", "SHS", "ST", "SG", "TB", "AS", "QT", "RD");
    private static final Set<String> EXEMPT = Set.of("M00", "M02", "M04", "M10", "M11", "M12", "M13", "M14", "M15", "M16", "M17", "M18", "M19", "M20", "M21", "M22", "M23", "M24");

    private final Store store = new Store();
    private final AtomicInteger ids = new AtomicInteger();
    private final EmulatorClock clock;
    private final KeyDirectory keys;
    private final AuditLog audit;

    @ConfigProperty(name = "agt.emulator.verify-signatures")
    boolean verifySignatures;
    @ConfigProperty(name = "agt.emulator.strict")
    boolean strict;
    @ConfigProperty(name = "agt.emulator.validation-delay")
    Duration validationDelay;
    @ConfigProperty(name = "agt.emulator.poll-interval")
    Duration pollInterval;
    @ConfigProperty(name = "agt.emulator.rate-limit-per-minute")
    int rateLimit;
    @ConfigProperty(name = "agt.emulator.e96-while-processing")
    boolean e96WhileProcessing;
    @ConfigProperty(name = "agt.emulator.unit-price-order")
    String unitPriceOrder;
    @ConfigProperty(name = "agt.emulator.e16.mode")
    String e16Mode;
    @ConfigProperty(name = "agt.emulator.e16.zero-is-absent")
    boolean zeroAbsent;
    @ConfigProperty(name = "agt.emulator.late-hours")
    int lateHours;
    @ConfigProperty(name = "agt.emulator.buyer-action-months")
    int buyerMonths;

    public EmulatorService(EmulatorClock clock, KeyDirectory keys, AuditLog audit) {
        this.clock = clock;
        this.keys = keys;
        this.audit = audit;
    }

    public Store store() {
        return store;
    }

    public synchronized void reset() {
        store.clear();
        clock.reset();
        ids.set(0);
    }

    public ObjectNode register(JsonNode body) {
        force();
        String nif = required(body, "taxRegistrationNumber", true);
        String schema = Json.text(body, "schemaVersion");
        if (!schema.isBlank() && !"1.0".equals(schema) && !"2.0".equals(schema)) {
            throw list(400, "E18", "schemaVersion não suportada");
        }
        String submission = first(body, "submissionUUID", "submissionGUID", "submissionId");
        if (submission.isBlank()) {
            throw list(400, "E96", "submissionUUID em falta");
        }
        if (!body.has("numberOfEntries")
                || !(body.get("numberOfEntries").canConvertToInt()
                || body.get("numberOfEntries").asText("").matches("[0-9]+"))) {
            throw list(400, "E96", "numberOfEntries em falta");
        }
        List<JsonNode> documents = Json.array(body, "documents");
        if (documents.isEmpty() || documents.size() > 30) {
            throw list(400, "E96", "documents deve conter entre 1 e 30 documentos");
        }
        if (body.get("numberOfEntries").asInt() != documents.size()) {
            throw list(400, "E96", "numberOfEntries não coincide com documents");
        }
        String key = nif + "|" + submission;
        if (store.submissionByKey.containsKey(key)) {
            throw list(400, "E09", "submissionUUID já utilizado por este contribuinte");
        }
        if (verifySignatures) {
            checkSoftware(body);
            for (JsonNode document : documents) {
                checkDocument(nif, document);
            }
        }
        Store.Submission submissionRecord = new Store.Submission();
        submissionRecord.requestId = nextId();
        submissionRecord.nif = nif;
        submissionRecord.submissionId = submission;
        submissionRecord.acceptedAt = clock.now();
        submissionRecord.readyAt = submissionRecord.acceptedAt.plus(validationDelay);
        for (JsonNode document : documents) {
            Store.DocumentRecord record = new Store.DocumentRecord();
            record.nif = nif;
            record.documentNo = Json.text(document, "documentNo");
            record.documentType = Json.text(document, "documentType");
            record.documentDate = Json.text(document, "documentDate");
            record.customerTaxId = Json.text(document, "customerTaxID");
            record.body = document;
            record.validation = "PND";
            record.buyerState = "N";
            if (store.documents.containsKey(docKey(nif, record.documentNo))) {
                throw list(400, "E19", "documentNo já registado");
            }
            store.documents.put(docKey(nif, record.documentNo), record);
            submissionRecord.documents.add(record);
        }
        store.submissions.put(submissionRecord.requestId, submissionRecord);
        store.submissionByKey.put(key, submissionRecord.requestId);
        audit.write("registarFactura", nif + " " + submissionRecord.requestId);
        ObjectNode response = Json.object();
        response.put("requestID", submissionRecord.requestId);
        response.set("errorList", Json.list());
        return response;
    }

    public ObjectNode state(JsonNode body) {
        force();
        String nif = required(body, "taxRegistrationNumber", false);
        String requestId = required(body, "requestID", false);
        rate(nif, "obterEstado");
        Store.Submission submission = store.submissions.get(requestId);
        if (submission == null) {
            throw entry(422, "E04", "requestID inexistente");
        }
        if (!nif.equals(submission.nif)) {
            throw entry(422, "E95", "NIF emissor diferente");
        }
        String submissionId = first(body, "submissionId", "submissionUUID", "submissionGUID");
        if (submissionId.isBlank()) {
            throw entry(400, "E96", "submissionId em falta");
        }
        Instant now = clock.now();
        Instant previous = store.lastPoll.get(nif + "|" + requestId);
        if (previous != null && Duration.between(previous, now).compareTo(pollInterval) < 0) {
            throw entry(422, "E97", "consulta antes do intervalo mínimo");
        }
        store.lastPoll.put(nif + "|" + requestId, now);
        if (verifySignatures) {
            ObjectNode expected = Json.object();
            expected.put("taxRegistrationNumber", nif);
            expected.put("requestID", requestId);
            if (!JwsCheck.verify(Json.text(body, "jwsSignature"), keys.taxpayer(nif), expected)) {
                throw entry(422, "E39", "jwsSignature inválida");
            }
        }
        if (now.isBefore(submission.readyAt) || "processing".equals(submission.state)) {
            if (now.isBefore(submission.readyAt)) {
                if (e96WhileProcessing) {
                    throw entry(422, "E96", "submissão ainda em processamento");
                }
                ObjectNode pending = Json.object();
                pending.put("requestID", requestId);
                pending.put("resultCode", 8);
                return pending;
            }
            validate(submission);
        }
        if ("cancelled".equals(submission.state)) {
            ObjectNode cancelled = Json.object();
            cancelled.put("requestID", requestId);
            cancelled.put("resultCode", 9);
            return cancelled;
        }
        int valid = 0;
        int invalid = 0;
        ArrayNode list = Json.list();
        for (Store.DocumentRecord document : submission.documents) {
            ObjectNode item = Json.object();
            item.put("documentNo", document.documentNo);
            if (document.late) {
                item.put("documentStatus", "P");
            } else if (document.errors.isEmpty()) {
                item.put("documentStatus", "V");
                valid++;
            } else {
                item.put("documentStatus", "I");
                invalid++;
            }
            if (!document.errors.isEmpty()) {
                ArrayNode errors = Json.list();
                for (Store.DocError error : document.errors) {
                    ObjectNode row = Json.object();
                    row.put("errorCode", error.code);
                    row.put("errorDescription", error.description);
                    errors.add(row);
                }
                item.set("errorList", errors);
            }
            list.add(item);
        }
        int result = invalid == 0 ? 0 : (valid == 0 ? 2 : 1);
        ObjectNode response = Json.object();
        response.put("requestID", requestId);
        response.put("resultCode", result);
        response.set("documentStatusList", list);
        audit.write("obterEstado", nif + " " + requestId + " " + result);
        return response;
    }

    public ObjectNode listInvoices(JsonNode body) {
        force();
        String nif = required(body, "taxRegistrationNumber", false);
        rate(nif, "listarFacturas");
        checkPair(body, "queryStartDate", "queryEndDate");
        if (verifySignatures) {
            ObjectNode expected = Json.object();
            expected.put("taxRegistrationNumber", nif);
            expected.put("queryStartDate", Json.text(body, "queryStartDate"));
            expected.put("queryEndDate", Json.text(body, "queryEndDate"));
            if (!JwsCheck.verify(Json.text(body, "jwsSignature"), keys.taxpayer(nif), expected)) {
                throw entry(422, "E39", "jwsSignature inválida");
            }
        }
        ArrayNode documents = Json.list();
        for (Store.DocumentRecord document : store.documents.values()) {
            boolean received = nif.equals(document.customerTaxId);
            boolean issued = nif.equals(document.nif);
            if ((received || issued) && inRange(document.documentDate, Json.text(body, "queryStartDate"), Json.text(body, "queryEndDate"))) {
                ObjectNode row = Json.object();
                row.put("documentNo", document.documentNo);
                row.put("documentDate", document.documentDate);
                documents.add(row);
            }
        }
        ObjectNode response = Json.object();
        response.put("documentResultCount", documents.size());
        response.set("documentResultList", documents);
        return response;
    }

    public ObjectNode consult(JsonNode body) {
        force();
        String nif = required(body, "taxRegistrationNumber", false);
        String documentNo = required(body, "documentNo", false);
        rate(nif, "consultarFactura");
        if (verifySignatures) {
            ObjectNode expected = Json.object();
            expected.put("taxRegistrationNumber", nif);
            expected.put("documentNo", documentNo);
            if (!JwsCheck.verify(Json.text(body, "jwsSignature"), keys.taxpayer(nif), expected)) {
                throw entry(422, "E39", "jwsSignature inválida");
            }
        }
        Store.DocumentRecord document = store.documents.get(docKey(nif, documentNo));
        if (document == null) {
            document = findByCustomer(nif, documentNo);
        }
        if (document == null) {
            boolean other = store.documents.values().stream().anyMatch(item -> documentNo.equals(item.documentNo));
            throw entry(422, other ? "E94" : "E96", other ? "NIF diferente" : "documento não encontrado");
        }
        ObjectNode response = Json.object();
        response.put("documentNo", document.documentNo);
        String status = validationCode(document);
        if ("V".equals(status) || "P".equals(status)) {
            response.put("validationStatus", status);
        }
        ArrayNode documents = Json.list();
        documents.add(document.body);
        response.set("documents", documents);
        return response;
    }

    public ObjectNode requestSeries(JsonNode body) {
        force();
        String nif = required(body, "taxRegistrationNumber", true);
        String yearText = required(body, "seriesYear", true);
        String type = required(body, "documentType", true);
        String seriesCode = required(body, "seriesCode", true);
        String firstNumber = required(body, "firstDocumentNumber", true);
        if (!seriesCode.contains(yearText) && !seriesCode.contains(yearText.substring(Math.max(0, yearText.length() - 2)))) {
            throw list(400, "E03", "seriesCode deve conter o ano de emissão");
        }
        int year;
        try {
            year = Integer.parseInt(yearText);
        } catch (NumberFormatException exception) {
            throw list(400, "E12", "seriesYear inválido");
        }
        LocalDate today = LocalDate.ofInstant(clock.now(), ZoneOffset.UTC);
        int allowed = today.getYear();
        if (year == today.getYear() + 1 && today.getMonthValue() == 12 && today.getDayOfMonth() >= 15) {
            allowed = year;
        }
        if (year != today.getYear() && year != allowed) {
            throw list(400, "E12", "seriesYear só pode ser o ano seguinte a partir de 15 de dezembro");
        }
        if (!DOC_TYPES.contains(type) || ("GF".equals(type) && strict)) {
            throw list(400, "E11", "documentType inválido");
        }
        if (verifySignatures) {
            ObjectNode expected = Json.object();
            expected.put("taxRegistrationNumber", nif);
            expected.put("seriesCode", seriesCode);
            expected.put("seriesYear", yearText);
            expected.put("documentType", type);
            expected.put("firstDocumentNumber", firstNumber);
            String contingency = Json.text(body, "seriesContingencyIndicator");
            String signature = Json.text(body, "jwsSignature");
            boolean ok = JwsCheck.verify(signature, keys.taxpayer(nif), expected);
            if (!ok && !contingency.isBlank()) {
                expected.put("seriesContingencyIndicator", contingency);
                ok = JwsCheck.verify(signature, keys.taxpayer(nif), expected);
            }
            if (!ok) {
                throw list(400, "E39", "jwsSignature inválida");
            }
        }
        String code = seriesCode;
        if (store.series.containsKey(nif + "|" + code)) {
            throw list(400, "E05", "seriesCode já existe");
        }
        Store.SeriesRecord series = new Store.SeriesRecord();
        series.nif = nif;
        series.seriesCode = code;
        series.seriesYear = year;
        series.documentType = type;
        series.created = clock.now().toString();
        series.firstDocument = type + " " + code + "/" + firstNumber;
        series.lastDocument = "";
        try {
            int first = Integer.parseInt(firstNumber);
            series.lastDocument = type + " " + code + "/" + (first + series.authorized - 1);
        } catch (NumberFormatException ignored) {
            series.lastDocument = "";
        }
        store.series.put(nif + "|" + code, series);
        audit.write("solicitarSerie", nif + " " + code);
        ObjectNode result = Json.object();
        result.put("seriesCode", code);
        result.put("authorizedQuantity", series.authorized);
        result.put("firstDocumentNo", series.firstDocument);
        result.put("lastDocumentNo", series.lastDocument);
        ObjectNode response = Json.object();
        response.put("resultCode", 1);
        response.set("seriesFEResult", result);
        response.set("errorList", Json.list());
        return response;
    }

    public ObjectNode listSeries(JsonNode body) {
        force();
        String nif = required(body, "taxRegistrationNumber", false);
        rate(nif, "listarSeries");
        if (verifySignatures) {
            ObjectNode expected = Json.object();
            expected.put("taxRegistrationNumber", nif);
            if (!JwsCheck.verify(Json.text(body, "jwsSignature"), keys.taxpayer(nif), expected)) {
                throw entry(422, "E39", "jwsSignature inválida");
            }
        }
        ArrayNode list = Json.list();
        for (Store.SeriesRecord series : store.series.values()) {
            if (!nif.equals(series.nif)) {
                continue;
            }
            if (!matches(body, "seriesCode", series.seriesCode)
                    || !matches(body, "seriesYear", String.valueOf(series.seriesYear))
                    || !matches(body, "documentType", series.documentType)
                    || !matches(body, "seriesStatus", series.status)) {
                continue;
            }
            ObjectNode row = Json.object();
            row.put("seriesCode", series.seriesCode);
            row.put("seriesYear", series.seriesYear);
            row.put("seriesStatus", series.status);
            row.put("documentType", series.documentType);
            row.put("seriesCreationDate", series.created.length() >= 10 ? series.created.substring(0, 10) : series.created);
            row.put("invoicingMethod", "FEPC");
            row.put("firstDocumentCreated", series.firstDocument);
            row.put("lastDocumentCreated", series.lastDocument);
            list.add(row);
        }
        ObjectNode response = Json.object();
        response.put("seriesResultCount", list.size());
        response.set("seriesInfo", list);
        return response;
    }

    public ObjectNode validateBuyer(JsonNode body) {
        force();
        String nif = required(body, "taxRegistrationNumber", false);
        String documentNo = required(body, "documentNo", false);
        String action = required(body, "action", false);
        rate(nif, "validarDocumento");
        if (!"C".equals(action) && !"R".equals(action)) {
            throw entry(400, "E11", "action deve ser C ou R");
        }
        if ("R".equals(action) && Json.missing(body, "rejectReason")) {
            throw entry(400, "E96", "rejectReason obrigatório para R");
        }
        Store.DocumentRecord document = findByCustomer(nif, documentNo);
        if (document == null) {
            throw entry(422, "E04", "documento não encontrado para este adquirente");
        }
        if (!"N".equals(document.buyerState)) {
            throw entry(422, "E06", "documento já foi confirmado ou rejeitado");
        }
        LocalDate issued = parseDate(document.documentDate);
        if (issued != null && issued.plusMonths(buyerMonths).isBefore(LocalDate.ofInstant(clock.now(), ZoneOffset.UTC))) {
            throw entry(422, "E21", "prazo de dois meses ultrapassado");
        }
        if (verifySignatures) {
            ObjectNode expected = Json.object();
            expected.put("taxRegistrationNumber", nif);
            expected.put("documentNo", documentNo);
            if (!JwsCheck.verify(Json.text(body, "jwsSignature"), keys.taxpayer(nif), expected)) {
                throw entry(422, "E39", "jwsSignature inválida");
            }
        }
        document.buyerState = "C".equals(action) ? "C" : "R";
        audit.write("validarDocumento", nif + " " + documentNo + " " + document.buyerState);
        ObjectNode result = Json.object();
        result.put("actionResultCode", "C".equals(action) ? "C_OK" : "R_OK");
        result.put("documentStatusCode", "C".equals(action) ? "S_C" : "S_RJ");
        ObjectNode response = Json.object();
        response.set("confirmRejectResult", result);
        return response;
    }

    public void clockSet(Instant instant) {
        clock.set(instant);
    }

    public void seedSeries(String nif, String seriesCode, int year, String documentType) {
        Store.SeriesRecord series = new Store.SeriesRecord();
        series.nif = nif;
        series.seriesCode = seriesCode;
        series.seriesYear = year;
        series.documentType = documentType;
        series.created = clock.now().toString();
        series.firstDocument = documentType + " " + seriesCode + "/1";
        series.lastDocument = documentType + " " + seriesCode + "/999999";
        store.series.put(nif + "|" + seriesCode, series);
    }

    private void validate(Store.Submission submission) {
        for (Store.DocumentRecord document : submission.documents) {
            document.errors.clear();
            document.late = false;
            checkDocumentRules(document);
            if (store.forced != null && store.forced.documentStatus != null) {
                if ("I".equals(store.forced.documentStatus) && document.errors.isEmpty()) {
                    document.errors.add(new Store.DocError("E29", "estado forçado pelo emulador"));
                }
                if ("V".equals(store.forced.documentStatus)) {
                    document.errors.clear();
                }
            }
            document.validation = document.errors.isEmpty() ? (document.late ? "P" : "V") : "I";
        }
        submission.state = "done";
    }

    private void checkDocumentRules(Store.DocumentRecord document) {
        JsonNode body = document.body;
        String type = document.documentType;
        if (!DOC_TYPES.contains(type) || ("GF".equals(type) && strict)) {
            document.errors.add(new Store.DocError("E11", "documentType inválido"));
        }
        String status = Json.text(body, "documentStatus");
        Set<String> allowed = strict ? PORTAL_STATUS : Set.of("N", "C", "S", "A", "R");
        if (!status.isBlank() && !allowed.contains(status)) {
            document.errors.add(new Store.DocError("E11", "documentStatus inválido"));
        }
        if (!strict && "A".equals(status) && Json.missing(body, "documentCancelReason")) {
            document.errors.add(new Store.DocError("E10", "documentCancelReason obrigatório para A"));
        }
        if (!strict && "C".equals(status) && Json.missing(body, "rejectedDocumentNo")) {
            document.errors.add(new Store.DocError("E08", "rejectedDocumentNo obrigatório para C"));
        }
        if (strict && "C".equals(status) && Json.missing(body, "rejectedDocumentNo")) {
            document.errors.add(new Store.DocError("E08", "rejectedDocumentNo obrigatório para C"));
        }
        if ("NC".equals(type) && !body.has("referenceInfo")) {
            document.errors.add(new Store.DocError("E13", "referenceInfo obrigatório para NC"));
        }
        List<JsonNode> lines = Json.array(body, "lines");
        if (NO_LINES.contains(type)) {
            if (!lines.isEmpty()) {
                document.errors.add(new Store.DocError("E20", "recibos não levam lines"));
            }
            if (Json.array(body, "paymentReceipt").isEmpty() && !body.has("paymentReceipt")) {
                document.errors.add(new Store.DocError("E20", "paymentReceipt obrigatório"));
            }
        } else if (lines.isEmpty() && !RECEIPT_TYPES.contains(type)) {
            document.errors.add(new Store.DocError("E20", "lines obrigatório"));
        }
        BigDecimal debits = BigDecimal.ZERO;
        BigDecimal credits = BigDecimal.ZERO;
        for (JsonNode line : lines) {
            BigDecimal debit = amount(line, "debitAmount");
            BigDecimal credit = amount(line, "creditAmount");
            boolean hasDebit = debit != null;
            boolean hasCredit = credit != null;
            if (hasDebit == hasCredit) {
                document.errors.add(new Store.DocError("E22", "cada linha leva debitAmount ou creditAmount"));
            }
            if (hasDebit) {
                debits = debits.add(debit);
            }
            if (hasCredit) {
                credits = credits.add(credit);
            }
            if (strict && !OPERATION.contains(Json.text(line, "operationType"))) {
                document.errors.add(new Store.DocError("E11", "operationType obrigatório em modo estrito"));
            }
            checkTaxes(document, line);
            checkUnitPrice(document, line);
        }
        if (!"off".equals(e16Mode) && !lines.isEmpty()) {
            boolean ncCreditsBelowDebits = "credits-below-debits".equals(e16Mode);
            if ("NC".equals(type)) {
                boolean bad = ncCreditsBelowDebits ? credits.compareTo(debits) >= 0 : credits.compareTo(debits) <= 0;
                if (bad) {
                    document.errors.add(new Store.DocError("E16", "nota de crédito: relação entre créditos e débitos inválida"));
                }
            } else {
                boolean bad = ncCreditsBelowDebits ? credits.compareTo(debits) <= 0 : credits.compareTo(debits) >= 0;
                if (bad) {
                    document.errors.add(new Store.DocError("E17", "os créditos devem respeitar a relação configurada face aos débitos"));
                }
            }
        }
        JsonNode totals = body.get("documentTotals");
        if (totals == null || totals.isNull()) {
            document.errors.add(new Store.DocError("E23", "documentTotals em falta"));
        } else {
            BigDecimal net = Json.number(totals, "netTotal");
            BigDecimal tax = Json.number(totals, "taxPayable");
            BigDecimal gross = Json.number(totals, "grossTotal");
            if (net != null && tax != null && gross != null && gross.compareTo(net.add(tax)) != 0) {
                document.errors.add(new Store.DocError("E24", "grossTotal deve ser netTotal + taxPayable"));
            }
            JsonNode currency = totals.get("currency");
            if (currency != null && !currency.isNull()) {
                String code = Json.text(currency, "currencyCode");
                if ("AOA".equals(code)) {
                    document.errors.add(new Store.DocError("E25", "currency não deve ser enviado quando a moeda é AOA"));
                } else if (!code.isBlank()) {
                    BigDecimal amount = Json.number(currency, "currencyAmount");
                    BigDecimal rate = Json.number(currency, "exchangeRate");
                    if (amount == null || amount.signum() <= 0 || rate == null || rate.signum() <= 0) {
                        document.errors.add(new Store.DocError("E25", "currencyAmount e exchangeRate devem ser maiores que zero"));
                    }
                }
            }
        }
        String seriesCode = seriesOf(document.documentNo);
        if (seriesCode.isBlank() || !store.series.containsKey(document.nif + "|" + seriesCode)) {
            document.errors.add(new Store.DocError("E02", "série inexistente para este contribuinte"));
        } else {
            Store.SeriesRecord series = store.series.get(document.nif + "|" + seriesCode);
            if (!series.documentType.equals(type) && !seriesCode.contains(String.valueOf(series.seriesYear))) {
                document.errors.add(new Store.DocError("E03", "série não corresponde ao tipo de documento"));
            } else if (!series.documentType.equals(type)) {
                document.errors.add(new Store.DocError("E03", "série não corresponde ao tipo de documento"));
            }
        }
        Instant issued = parseInstant(document.documentDate);
        if (issued != null && Duration.between(issued, clock.now()).toHours() > lateHours) {
            document.late = document.errors.isEmpty();
        }
    }

    private void checkTaxes(Store.DocumentRecord document, JsonNode line) {
        for (JsonNode tax : Json.array(line, "taxes")) {
            String code = Json.text(tax, "taxCode");
            BigDecimal contribution = Json.number(tax, "taxContribution");
            BigDecimal base = Json.number(tax, "taxBase");
            BigDecimal percentage = Json.number(tax, "taxPercentage");
            if (contribution != null && base != null && percentage != null) {
                BigDecimal expected = base.multiply(percentage).divide(new BigDecimal("100"), 8, RoundingMode.HALF_UP)
                        .setScale(2, RoundingMode.UP);
                if (contribution.compareTo(expected) != 0) {
                    document.errors.add(new Store.DocError("E26", "taxContribution deve ser arredondado para cima a 2 decimais"));
                }
            }
            if (("ISE".equals(code) || "NS".equals(code)) && Json.missing(tax, "taxExemptionCode")) {
                document.errors.add(new Store.DocError("E27", "taxExemptionCode obrigatório para ISE e NS"));
            }
            String exemption = Json.text(tax, "taxExemptionCode");
            if (!exemption.isBlank() && !EXEMPT.contains(exemption) && strict) {
                document.errors.add(new Store.DocError("E27", "taxExemptionCode desconhecido"));
            }
        }
    }

    private void checkUnitPrice(Store.DocumentRecord document, JsonNode line) {
        BigDecimal base = Json.number(line, "unitPriceBase");
        BigDecimal price = Json.number(line, "unitPrice");
        if (base == null || price == null) {
            return;
        }
        boolean decree = "decree".equals(unitPriceOrder);
        if (!decree && price.compareTo(base) > 0) {
            document.errors.add(new Store.DocError("E28", "unitPrice não pode exceder unitPriceBase"));
        }
        if (decree && base.compareTo(price) > 0) {
            document.errors.add(new Store.DocError("E28", "unitPriceBase não pode exceder unitPrice"));
        }
    }

    private BigDecimal amount(JsonNode line, String field) {
        BigDecimal value = Json.number(line, field);
        if (value == null) {
            return null;
        }
        if (zeroAbsent && value.signum() == 0) {
            return null;
        }
        return value;
    }

    private void checkSoftware(JsonNode body) {
        JsonNode info = body.get("softwareInfo");
        if (info == null) {
            throw list(400, "E41", "softwareInfo em falta");
        }
        JsonNode detail = info.get("softwareInfoDetail");
        String productId = Json.text(detail, "productId");
        String version = Json.text(detail, "softwareValidationNumber");
        if (!JwsCheck.verify(Json.text(info, "jwsSoftwareSignature"), keys.software(productId, version), detail)) {
            throw list(400, "E40", "jwsSoftwareSignature inválida");
        }
    }

    private void checkDocument(String nif, JsonNode document) {
        ObjectNode expected = Json.object();
        for (String field : List.of("documentNo", "documentType", "documentDate", "customerTaxID", "customerCountry", "companyName")) {
            if (document.has(field)) {
                expected.set(field, document.get(field));
            }
        }
        expected.put("taxRegistrationNumber", nif);
        if (document.has("documentTotals")) {
            expected.set("documentTotals", document.get("documentTotals"));
        }
        if (!JwsCheck.verify(Json.text(document, "jwsDocumentSignature"), keys.taxpayer(nif), expected)) {
            throw list(400, "E39", "jwsDocumentSignature inválida");
        }
    }

    private void force() {
        Store.Forced forced = store.forced;
        if (forced == null || forced.httpStatus == null) {
            return;
        }
        store.forced = null;
        String code = forced.errorCode == null ? "E99" : forced.errorCode;
        throw new CallError(forced.httpStatus, code, "erro forçado pelo emulador", forced.httpStatus == 400);
    }

    private void rate(String nif, String service) {
        Instant now = clock.now();
        String key = nif + "|" + service;
        List<Instant> window = store.calls.computeIfAbsent(key, ignored -> new ArrayList<>());
        window.removeIf(instant -> Duration.between(instant, now).toMinutes() >= 1);
        if (window.size() >= rateLimit) {
            throw entry(429, "E98", "limite de pedidos excedido");
        }
        window.add(now);
    }

    private String required(JsonNode body, String field, boolean listShape) {
        if (body == null || Json.missing(body, field)) {
            if (listShape) {
                throw list(400, "E96", field + " em falta");
            }
            throw entry(400, "E96", field + " em falta");
        }
        return Json.text(body, field);
    }

    private void checkPair(JsonNode body, String start, String end) {
        if (Json.missing(body, start) || Json.missing(body, end)) {
            throw entry(400, "E96", "intervalo de datas em falta");
        }
    }

    private String first(JsonNode body, String... fields) {
        for (String field : fields) {
            String value = Json.text(body, field);
            if (!value.isBlank()) {
                return value;
            }
        }
        return "";
    }

    private String nextId() {
        return String.format("%015d", ids.incrementAndGet());
    }

    private static String docKey(String nif, String documentNo) {
        return nif + "|" + documentNo;
    }

    private Store.DocumentRecord findByCustomer(String customer, String documentNo) {
        for (Store.DocumentRecord document : store.documents.values()) {
            if (documentNo.equals(document.documentNo) && customer.equals(document.customerTaxId)) {
                return document;
            }
        }
        return store.documents.get(docKey(customer, documentNo));
    }

    private ObjectNode summary(Store.DocumentRecord document) {
        ObjectNode row = Json.object();
        row.put("documentNo", document.documentNo);
        row.put("documentDate", document.documentDate);
        row.put("documentType", document.documentType);
        row.put("documentStatus", validationCode(document));
        row.put("buyerDocumentStatus", document.buyerState);
        return row;
    }

    private static String validationCode(Store.DocumentRecord document) {
        if ("V".equals(document.validation)) {
            return "V";
        }
        if ("I".equals(document.validation)) {
            return "I";
        }
        if ("P".equals(document.validation)) {
            return "P";
        }
        return "PND";
    }

    private boolean matches(JsonNode body, String field, String value) {
        String wanted = Json.text(body, field);
        return wanted.isBlank() || wanted.equals(value);
    }

    private boolean inRange(String date, String start, String end) {
        LocalDate value = parseDate(date);
        LocalDate from = parseDate(start);
        LocalDate to = parseDate(end);
        if (value == null || from == null || to == null) {
            return true;
        }
        return !value.isBefore(from) && !value.isAfter(to);
    }

    private static LocalDate parseDate(String text) {
        if (text == null || text.isBlank()) {
            return null;
        }
        try {
            return LocalDate.parse(text.substring(0, Math.min(10, text.length())));
        } catch (DateTimeParseException exception) {
            return null;
        }
    }

    private Instant parseInstant(String text) {
        LocalDate date = parseDate(text);
        if (date == null) {
            return null;
        }
        try {
            if (text.length() > 10) {
                return LocalDateTime.parse(text).toInstant(ZoneOffset.UTC);
            }
        } catch (DateTimeParseException ignored) {
            // date only
        }
        return date.atStartOfDay().toInstant(ZoneOffset.UTC);
    }

    static String seriesOf(String documentNo) {
        if (documentNo == null) {
            return "";
        }
        int space = documentNo.indexOf(' ');
        int slash = documentNo.lastIndexOf('/');
        if (space < 0 || slash < space) {
            return "";
        }
        return documentNo.substring(space + 1, slash);
    }

    private static CallError list(int status, String code, String description) {
        return new CallError(status, code, description, true);
    }

    private static CallError entry(int status, String code, String description) {
        return new CallError(status, code, description, false);
    }
}

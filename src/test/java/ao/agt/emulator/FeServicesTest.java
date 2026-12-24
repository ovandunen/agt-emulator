package ao.agt.emulator;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.notNullValue;

import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

@QuarkusTest
class FeServicesTest {
    private static final String NIF = "5000000000";
    private static final String BUYER = "5000000001";
    private static final String SERIES = "FT2026A";

    @BeforeEach
    void reset() {
        given().contentType(ContentType.JSON).body("{}").post("/_emulator/reset").then().statusCode(200);
        given().contentType(ContentType.JSON)
                .body("{\"taxRegistrationNumber\":\"" + NIF + "\",\"seriesCode\":\"" + SERIES + "\",\"seriesYear\":2026,\"documentType\":\"FT\"}")
                .post("/_emulator/series").then().statusCode(200);
        given().contentType(ContentType.JSON)
                .body("{\"taxRegistrationNumber\":\"" + NIF + "\",\"seriesCode\":\"NC2026A\",\"seriesYear\":2026,\"documentType\":\"NC\"}")
                .post("/_emulator/series").then().statusCode(200);
    }

    @Test
    void registerThenStateReturnsValidDocument() {
        String requestId = register(invoice("FT " + SERIES + "/1", "FT", "100.00", null));
        given().contentType(ContentType.JSON).body(stateBody(NIF, requestId))
                .post("/sigt/fe/v1/obterEstado")
                .then().statusCode(200)
                .body("resultCode", equalTo(0))
                .body("documentStatusList[0].documentStatus", equalTo("V"))
                .header("X-Emulator", "true");
    }

    @Test
    void registerRejectsStructureWithIdError() {
        given().contentType(ContentType.JSON).body("{\"taxRegistrationNumber\":\"" + NIF + "\"}")
                .post("/sigt/fe/v1/registarFactura")
                .then().statusCode(400)
                .body("errorList[0].idError", equalTo("E96"))
                .body("errorList[0].descriptionError", notNullValue());
    }

    @Test
    void registerRejectsDuplicateSubmission() {
        String submission = UUID.randomUUID().toString();
        String body = registerBody(submission, invoice("FT " + SERIES + "/2", "FT", "10.00", null));
        given().contentType(ContentType.JSON).body(body).post("/sigt/fe/v1/registarFactura").then().statusCode(200);
        given().contentType(ContentType.JSON).body(body).post("/sigt/fe/v1/registarFactura")
                .then().statusCode(400).body("errorList[0].idError", equalTo("E09"));
    }

    @Test
    void stateUsesErrorCodeForCallAndDocumentErrors() {
        given().contentType(ContentType.JSON).body("{\"taxRegistrationNumber\":\"" + NIF + "\"}")
                .post("/sigt/fe/v1/obterEstado")
                .then().statusCode(400).body("errorCode", equalTo("E96"));

        String requestId = register(invoice("FT " + SERIES + "/3", "FT", "10.00", null));
        given().contentType(ContentType.JSON).body(stateBody("5999999999", requestId))
                .post("/sigt/fe/v1/obterEstado")
                .then().statusCode(422).body("errorCode", equalTo("E95"));
    }

    @Test
    void invalidTotalsBecomeDocumentErrorCode() {
        String doc = invoice("FT " + SERIES + "/4", "FT", "10.00", null).replace("\"grossTotal\":11.40", "\"grossTotal\":99.00");
        String requestId = register(doc);
        given().contentType(ContentType.JSON).body(stateBody(NIF, requestId))
                .post("/sigt/fe/v1/obterEstado")
                .then().statusCode(200)
                .body("resultCode", equalTo(2))
                .body("documentStatusList[0].documentStatus", equalTo("I"))
                .body("documentStatusList[0].errorList.errorCode", hasItem("E24"));
    }

    @Test
    void creditNoteWithDebitAboveCreditIsAccepted() {
        String nc = invoice("NC NC2026A/1", "NC", null, "40.00");
        String requestId = register(nc);
        given().contentType(ContentType.JSON).body(stateBody(NIF, requestId))
                .post("/sigt/fe/v1/obterEstado")
                .then().statusCode(200)
                .body("documentStatusList[0].documentStatus", equalTo("V"));
    }

    @Test
    void creditNoteWithCreditAboveDebitIsE16() {
        String nc = invoice("NC NC2026A/2", "NC", "40.00", null);
        String requestId = register(nc);
        given().contentType(ContentType.JSON).body(stateBody(NIF, requestId))
                .post("/sigt/fe/v1/obterEstado")
                .then().statusCode(200)
                .body("documentStatusList[0].errorList.errorCode", hasItem("E16"));
    }

    @Test
    void listConsultSeriesAndBuyerAction() {
        register(invoice("FT " + SERIES + "/5", "FT", "20.00", null));
        given().contentType(ContentType.JSON)
                .body("{\"taxRegistrationNumber\":\"" + NIF + "\",\"submissionId\":\"abcde-12345678-1234\",\"queryStartDate\":\"2026-01-01\",\"queryEndDate\":\"2026-12-31\"}")
                .post("/sigt/fe/v1/listarFacturas")
                .then().statusCode(200).body("documentResultCount", equalTo(1));

        given().contentType(ContentType.JSON).body("{\"taxRegistrationNumber\":\"" + NIF + "\"}")
                .post("/sigt/fe/v1/listarFacturas")
                .then().statusCode(400).body("errorCode", equalTo("E96"));

        given().contentType(ContentType.JSON)
                .body("{\"taxRegistrationNumber\":\"" + NIF + "\",\"submissionId\":\"abcde-12345678-1234\",\"documentNo\":\"FT " + SERIES + "/5\"}")
                .post("/sigt/fe/v1/consultarFactura")
                .then().statusCode(200).body("documents.size()", equalTo(1));

        given().contentType(ContentType.JSON)
                .body("{\"taxRegistrationNumber\":\"5999999999\",\"documentNo\":\"FT " + SERIES + "/5\"}")
                .post("/sigt/fe/v1/consultarFactura")
                .then().statusCode(422).body("errorCode", equalTo("E94"));

        given().contentType(ContentType.JSON)
                .body("{\"taxRegistrationNumber\":\"" + NIF + "\",\"seriesYear\":2026,\"documentType\":\"FT\",\"seriesCode\":\"FT2026B\",\"firstDocumentNumber\":1}")
                .post("/sigt/fe/v1/solicitarSerie")
                .then().statusCode(200).body("resultCode", equalTo(1)).body("seriesFEResult.seriesCode", equalTo("FT2026B"))
                .body("seriesFEResult.firstDocumentNo", equalTo("FT FT2026B/1"))
                .body("seriesFEResult.lastDocumentNo", equalTo("FT FT2026B/999999"));

        given().contentType(ContentType.JSON)
                .body("{\"taxRegistrationNumber\":\"" + NIF + "\",\"documentType\":\"FT\"}")
                .post("/sigt/fe/ws/v1/solicitarSerie")
                .then().statusCode(400).body("errorList[0].idError", equalTo("E96"));

        given().contentType(ContentType.JSON)
                .body("{\"taxRegistrationNumber\":\"" + NIF + "\"}")
                .post("/sigt/fe/v1/listarSeries")
                .then().statusCode(200).body("seriesResultCount", equalTo(3));

        given().contentType(ContentType.JSON).body("{}")
                .post("/sigt/fe/v1/listarSeries")
                .then().statusCode(400).body("errorCode", equalTo("E96"));

        given().contentType(ContentType.JSON)
                .body("{\"taxRegistrationNumber\":\"" + BUYER + "\",\"documentNo\":\"FT " + SERIES + "/5\",\"action\":\"C\"}")
                .post("/sigt/fe/v1/validarDocumento")
                .then().statusCode(200)
                .body("confirmRejectResult.actionResultCode", equalTo("C_OK"))
                .body("confirmRejectResult.documentStatusCode", equalTo("S_C"));

        given().contentType(ContentType.JSON)
                .body("{\"taxRegistrationNumber\":\"" + BUYER + "\",\"documentNo\":\"FT " + SERIES + "/5\"}")
                .post("/sigt/fe/v1/validarDocumento")
                .then().statusCode(400).body("errorCode", equalTo("E96"));
    }

    @Test
    void forcedHttpErrorsCoverRateAndPrematureCodes() {
        given().contentType(ContentType.JSON).body("{\"httpStatus\":429,\"errorCode\":\"E98\"}")
                .post("/_emulator/force").then().statusCode(200);
        given().contentType(ContentType.JSON).body(stateBody(NIF, "000000000000001"))
                .post("/sigt/fe/v1/obterEstado")
                .then().statusCode(429).body("errorCode", equalTo("E98"));

        given().contentType(ContentType.JSON).body("{\"httpStatus\":422,\"errorCode\":\"E97\"}")
                .post("/_emulator/force").then().statusCode(200);
        given().contentType(ContentType.JSON).body(stateBody(NIF, "000000000000001"))
                .post("/sigt/fe/v1/obterEstado")
                .then().statusCode(422).body("errorCode", equalTo("E97"));

        given().contentType(ContentType.JSON).body("{\"httpStatus\":429,\"errorCode\":\"E98\"}")
                .post("/_emulator/force").then().statusCode(200);
        given().contentType(ContentType.JSON)
                .body("{\"taxRegistrationNumber\":\"" + NIF + "\",\"queryStartDate\":\"2026-01-01\",\"queryEndDate\":\"2026-12-31\"}")
                .post("/sigt/fe/v1/listarFacturas")
                .then().statusCode(429).body("errorCode", equalTo("E98"));
    }

    private static String register(String document) {
        return given().contentType(ContentType.JSON)
                .body(registerBody(UUID.randomUUID().toString(), document))
                .post("/sigt/fe/v1/registarFactura")
                .then().statusCode(200).extract().path("requestID");
    }

    private static String registerBody(String submission, String document) {
        return "{\"schemaVersion\":\"2.0\",\"submissionUUID\":\"" + submission + "\",\"taxRegistrationNumber\":\"" + NIF
                + "\",\"numberOfEntries\":1,\"documents\":[" + document + "]}";
    }

    private static String stateBody(String nif, String requestId) {
        return "{\"taxRegistrationNumber\":\"" + nif + "\",\"submissionId\":\"abcde-12345678-1234\",\"requestID\":\"" + requestId + "\"}";
    }

    private static String invoice(String documentNo, String type, String credit, String debit) {
        String amount = credit != null
                ? "\"creditAmount\":" + credit
                : "\"debitAmount\":" + debit;
        String net = credit != null ? credit : debit;
        String reference = "NC".equals(type) ? ",\"referenceInfo\":{\"reference\":\"FT " + SERIES + "/1\",\"reason\":\"correcção\"}" : "";
        return "{\"documentNo\":\"" + documentNo + "\",\"documentStatus\":\"N\",\"documentDate\":\"" + java.time.LocalDate.now() + "\",\"documentType\":\"" + type
                + "\",\"customerTaxID\":\"" + BUYER + "\",\"customerCountry\":\"AO\",\"companyName\":\"Cliente\""
                + reference
                + ",\"lines\":[{\"lineNumber\":1,\"productCode\":\"P1\",\"productDescription\":\"Serviço\",\"quantity\":1,\"unitOfMeasure\":\"UN\","
                + "\"unitPrice\":" + net + ",\"unitPriceBase\":" + net + ",\"settlementAmount\":0," + amount
                + ",\"taxes\":[{\"taxType\":\"IVA\",\"taxCountryRegion\":\"AO\",\"taxCode\":\"NOR\",\"taxPercentage\":14,\"taxBase\":" + net
                + ",\"taxContribution\":" + tax(net) + "}]}],"
                + "\"documentTotals\":{\"netTotal\":" + net + ",\"taxPayable\":" + tax(net) + ",\"grossTotal\":" + gross(net) + "}}";
    }

    private static String tax(String net) {
        java.math.BigDecimal base = new java.math.BigDecimal(net);
        return base.multiply(new java.math.BigDecimal("0.14")).setScale(2, java.math.RoundingMode.UP).toPlainString();
    }

    private static String gross(String net) {
        return new java.math.BigDecimal(net).add(new java.math.BigDecimal(tax(net))).toPlainString();
    }
}

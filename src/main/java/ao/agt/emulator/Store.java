package ao.agt.emulator;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

final class Store {
    final Map<String, Submission> submissions = new ConcurrentHashMap<>();
    final Map<String, String> submissionByKey = new ConcurrentHashMap<>();
    final Map<String, DocumentRecord> documents = new ConcurrentHashMap<>();
    final Map<String, SeriesRecord> series = new ConcurrentHashMap<>();
    final Map<String, Instant> lastPoll = new ConcurrentHashMap<>();
    final Map<String, List<Instant>> calls = new ConcurrentHashMap<>();
    volatile Forced forced;

    void clear() {
        submissions.clear();
        submissionByKey.clear();
        documents.clear();
        series.clear();
        lastPoll.clear();
        calls.clear();
        forced = null;
    }

    static final class Submission {
        String requestId;
        String nif;
        String submissionId;
        Instant acceptedAt;
        Instant readyAt;
        String state = "processing";
        final List<DocumentRecord> documents = new ArrayList<>();
    }

    static final class DocumentRecord {
        String nif;
        String documentNo;
        String documentType;
        String documentDate;
        String customerTaxId;
        String validation = "PND";
        String buyerState = "N";
        boolean late;
        JsonNode body;
        final List<DocError> errors = new ArrayList<>();
    }

    static final class DocError {
        final String code;
        final String description;

        DocError(String code, String description) {
            this.code = code;
            this.description = description;
        }
    }

    static final class SeriesRecord {
        String nif;
        String seriesCode;
        int seriesYear;
        String documentType;
        String status = "A";
        String created;
        String firstDocument;
        String lastDocument;
        int authorized = 999999;
    }

    static final class Forced {
        Integer httpStatus;
        String errorCode;
        String documentStatus;
    }
}

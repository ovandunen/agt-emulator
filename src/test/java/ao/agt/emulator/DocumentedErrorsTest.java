package ao.agt.emulator;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;

import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

@QuarkusTest
class DocumentedErrorsTest {
    @BeforeEach
    void reset() {
        given().contentType(ContentType.JSON).body("{}").post("/_emulator/reset").then().statusCode(200);
    }

    @Test
    void eachServiceReturnsItsDocumentedCallErrors() {
        call("/sigt/fe/v1/listarFacturas", "{\"queryStartDate\":\"2026-01-01\",\"queryEndDate\":\"2026-12-31\"}", 400, "E96");
        call("/sigt/fe/v1/consultarFactura", "{\"taxRegistrationNumber\":\"5000000000\"}", 400, "E96");
        call("/sigt/fe/v1/consultarFactura",
                "{\"taxRegistrationNumber\":\"5000000000\",\"documentNo\":\"FT MISSING/1\"}", 422, "E96");
        call("/sigt/fe/v1/listarSeries", "{}", 400, "E96");
        call("/sigt/fe/v1/validarDocumento",
                "{\"taxRegistrationNumber\":\"5000000001\",\"documentNo\":\"FT X/1\",\"action\":\"C\"}", 422, "E04");

        force(422, "E94");
        call("/sigt/fe/v1/listarFacturas",
                "{\"taxRegistrationNumber\":\"5000000000\",\"queryStartDate\":\"2026-01-01\",\"queryEndDate\":\"2026-12-31\"}",
                422, "E94");
        force(429, "E98");
        call("/sigt/fe/v1/consultarFactura",
                "{\"taxRegistrationNumber\":\"5000000000\",\"documentNo\":\"FT X/1\"}", 429, "E98");
        force(422, "E94");
        call("/sigt/fe/v1/listarSeries", "{\"taxRegistrationNumber\":\"5000000000\"}", 422, "E94");
        force(429, "E98");
        call("/sigt/fe/v1/listarSeries", "{\"taxRegistrationNumber\":\"5000000000\"}", 429, "E98");
        force(429, "E98");
        call("/sigt/fe/v1/validarDocumento",
                "{\"taxRegistrationNumber\":\"5000000001\",\"documentNo\":\"FT X/1\",\"action\":\"C\"}", 429, "E98");
    }

    private static void force(int status, String code) {
        given().contentType(ContentType.JSON)
                .body("{\"httpStatus\":" + status + ",\"errorCode\":\"" + code + "\"}")
                .post("/_emulator/force").then().statusCode(200);
    }

    private static void call(String path, String body, int status, String code) {
        given().contentType(ContentType.JSON).body(body).post(path)
                .then().statusCode(status).body("errorCode", equalTo(code));
    }
}

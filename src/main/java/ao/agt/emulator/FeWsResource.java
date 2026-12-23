package ao.agt.emulator;

import com.fasterxml.jackson.databind.JsonNode;
import jakarta.inject.Inject;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

@Path("/sigt/fe/ws/v1")
@Consumes(MediaType.APPLICATION_JSON)
@Produces(MediaType.APPLICATION_JSON)
public class FeWsResource {
    @Inject
    EmulatorService service;

    @POST
    @Path("/solicitarSerie")
    public JsonNode series(JsonNode body) {
        return service.requestSeries(body);
    }

    @POST
    @Path("/listarSeries")
    public JsonNode listSeries(JsonNode body) {
        return service.listSeries(body);
    }

    @POST
    @Path("/registarFactura")
    public JsonNode register(JsonNode body) {
        return service.register(body);
    }

    @POST
    @Path("/obterEstado")
    public JsonNode state(JsonNode body) {
        return service.state(body);
    }

    @POST
    @Path("/listarFacturas")
    public JsonNode list(JsonNode body) {
        return service.listInvoices(body);
    }

    @POST
    @Path("/consultarFactura")
    public JsonNode consult(JsonNode body) {
        return service.consult(body);
    }

    @POST
    @Path("/validarDocumento")
    public JsonNode validate(JsonNode body) {
        return service.validateBuyer(body);
    }
}

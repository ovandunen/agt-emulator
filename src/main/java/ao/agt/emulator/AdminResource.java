package ao.agt.emulator;

import com.fasterxml.jackson.databind.JsonNode;
import jakarta.inject.Inject;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import java.time.Instant;
import org.eclipse.microprofile.config.inject.ConfigProperty;

@Path("/_emulator")
@Consumes(MediaType.APPLICATION_JSON)
@Produces(MediaType.APPLICATION_JSON)
public class AdminResource {
    @Inject
    EmulatorService service;

    @ConfigProperty(name = "agt.emulator.admin")
    boolean admin;

    @POST
    @Path("/reset")
    public Response reset() {
        if (!admin) {
            return Response.status(404).build();
        }
        service.reset();
        return Response.ok("{\"ok\":true}").build();
    }

    @POST
    @Path("/clock")
    public Response clock(JsonNode body) {
        if (!admin) {
            return Response.status(404).build();
        }
        service.clockSet(Instant.parse(Json.text(body, "instant")));
        return Response.ok("{\"ok\":true}").build();
    }

    @POST
    @Path("/force")
    public Response force(JsonNode body) {
        if (!admin) {
            return Response.status(404).build();
        }
        Store.Forced forced = new Store.Forced();
        if (body.has("httpStatus")) {
            forced.httpStatus = body.get("httpStatus").asInt();
        }
        forced.errorCode = Json.text(body, "errorCode");
        forced.documentStatus = Json.text(body, "documentStatus");
        service.store().forced = forced;
        return Response.ok("{\"ok\":true}").build();
    }

    @POST
    @Path("/series")
    public Response series(JsonNode body) {
        if (!admin) {
            return Response.status(404).build();
        }
        service.seedSeries(
                Json.text(body, "taxRegistrationNumber"),
                Json.text(body, "seriesCode"),
                body.path("seriesYear").asInt(2026),
                Json.text(body, "documentType"));
        return Response.ok("{\"ok\":true}").build();
    }
}

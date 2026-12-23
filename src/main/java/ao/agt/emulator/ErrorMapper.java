package ao.agt.emulator;

import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.ext.ExceptionMapper;
import jakarta.ws.rs.ext.Provider;

@Provider
public class ErrorMapper implements ExceptionMapper<CallError> {
    @Override
    public Response toResponse(CallError error) {
        ObjectNode body = Json.object();
        if (error.listShape) {
            ArrayNode list = Json.list();
            ObjectNode item = Json.object();
            item.put("idError", error.code);
            item.put("descriptionError", error.getMessage());
            list.add(item);
            body.set("errorList", list);
        } else {
            body.put("errorCode", error.code);
            body.put("errorDescription", error.getMessage());
        }
        return Response.status(error.status).type(MediaType.APPLICATION_JSON).entity(body).build();
    }
}

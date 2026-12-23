package ao.agt.emulator;

import jakarta.ws.rs.container.ContainerRequestContext;
import jakarta.ws.rs.container.ContainerRequestFilter;
import jakarta.ws.rs.container.ContainerResponseContext;
import jakarta.ws.rs.container.ContainerResponseFilter;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.ext.Provider;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import org.eclipse.microprofile.config.inject.ConfigProperty;

@Provider
public class ApiFilter implements ContainerRequestFilter, ContainerResponseFilter {
    @ConfigProperty(name = "agt.emulator.auth.enabled")
    boolean authEnabled;
    @ConfigProperty(name = "agt.emulator.auth.username")
    String username;
    @ConfigProperty(name = "agt.emulator.auth.password")
    String password;

    @Override
    public void filter(ContainerRequestContext request) {
        String path = request.getUriInfo().getPath();
        if (!path.contains("sigt/fe") || !authEnabled) {
            return;
        }
        if (authorized(request)) {
            return;
        }
        request.abortWith(Response.status(401).entity("{\"errorCode\":\"E99\",\"errorDescription\":\"autenticação em falta\"}").build());
    }

    @Override
    public void filter(ContainerRequestContext request, ContainerResponseContext response) {
        response.getHeaders().putSingle("X-Emulator", "true");
    }

    private boolean authorized(ContainerRequestContext request) {
        String header = request.getHeaderString("Authorization");
        if (header != null && header.regionMatches(true, 0, "Basic ", 0, 6)) {
            String decoded = new String(Base64.getDecoder().decode(header.substring(6).trim()), StandardCharsets.UTF_8);
            return (username + ":" + password).equals(decoded);
        }
        String user = request.getHeaderString("Username");
        String pass = request.getHeaderString("Password");
        return username.equals(user) && password.equals(pass);
    }
}

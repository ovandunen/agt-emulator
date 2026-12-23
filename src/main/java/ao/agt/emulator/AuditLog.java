package ao.agt.emulator;

import jakarta.enterprise.context.ApplicationScoped;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import org.eclipse.microprofile.config.inject.ConfigProperty;

@ApplicationScoped
public class AuditLog {
    private final Path path;

    public AuditLog(@ConfigProperty(name = "agt.emulator.audit-log") String path) {
        this.path = Path.of(path);
    }

    public synchronized void write(String kind, String detail) {
        try {
            Path parent = path.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            String line = java.time.Instant.now() + " " + kind + " " + detail.replace('\n', ' ') + System.lineSeparator();
            Files.writeString(path, line, StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException exception) {
            throw new IllegalStateException("audit log was not written", exception);
        }
    }
}

package ao.agt.emulator;

import jakarta.enterprise.context.ApplicationScoped;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyFactory;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;
import org.eclipse.microprofile.config.inject.ConfigProperty;

@ApplicationScoped
public class KeyDirectory {
    private final Path software;
    private final Path taxpayer;

    public KeyDirectory(
            @ConfigProperty(name = "agt.emulator.keys.software-dir") String software,
            @ConfigProperty(name = "agt.emulator.keys.taxpayer-dir") String taxpayer) {
        this.software = Path.of(software);
        this.taxpayer = Path.of(taxpayer);
    }

    RSAPublicKey software(String productId, String signatureVersion) {
        String file = signatureVersion == null || signatureVersion.isBlank() ? productId : productId + "-" + signatureVersion;
        RSAPublicKey key = read(software, file);
        return key != null ? key : read(software, productId);
    }

    RSAPublicKey taxpayer(String nif) {
        return read(taxpayer, nif);
    }

    private static RSAPublicKey read(Path dir, String name) {
        if (name == null || name.isBlank()) {
            return null;
        }
        Path pem = dir.resolve(name + ".pem");
        if (!Files.isRegularFile(pem)) {
            return null;
        }
        try {
            String text = Files.readString(pem)
                    .replace("-----BEGIN PUBLIC KEY-----", "")
                    .replace("-----END PUBLIC KEY-----", "")
                    .replaceAll("\\s", "");
            byte[] der = Base64.getDecoder().decode(text);
            return (RSAPublicKey) KeyFactory.getInstance("RSA").generatePublic(new X509EncodedKeySpec(der));
        } catch (Exception exception) {
            return null;
        }
    }
}

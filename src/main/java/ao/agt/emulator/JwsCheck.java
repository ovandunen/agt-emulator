package ao.agt.emulator;

import com.nimbusds.jose.JWSObject;
import com.nimbusds.jose.crypto.RSASSAVerifier;
import com.fasterxml.jackson.databind.JsonNode;
import java.security.interfaces.RSAPublicKey;
import java.util.Iterator;
import java.util.Map;

final class JwsCheck {
    private JwsCheck() {
    }

    static boolean verify(String compact, RSAPublicKey key, JsonNode expected) {
        if (compact == null || compact.isBlank() || key == null || key.getModulus().bitLength() < 2048) {
            return false;
        }
        try {
            JWSObject jws = JWSObject.parse(compact);
            String alg = jws.getHeader().getAlgorithm() == null ? "" : jws.getHeader().getAlgorithm().getName();
            if (!"RS256".equals(alg)) {
                return false;
            }
            String typ = jws.getHeader().getType() == null ? null : jws.getHeader().getType().toString();
            if (typ != null && !typ.isBlank() && !"JOSE".equals(typ) && !"JWT".equals(typ)) {
                return false;
            }
            if (!jws.verify(new RSASSAVerifier(key))) {
                return false;
            }
            JsonNode payload = Json.MAPPER.readTree(jws.getPayload().toBytes());
            return same(payload, expected);
        } catch (Exception exception) {
            return false;
        }
    }

    private static boolean same(JsonNode payload, JsonNode expected) {
        if (expected == null || !expected.isObject()) {
            return false;
        }
        Iterator<Map.Entry<String, JsonNode>> fields = expected.fields();
        while (fields.hasNext()) {
            Map.Entry<String, JsonNode> field = fields.next();
            if (!payload.has(field.getKey()) || !payload.get(field.getKey()).equals(field.getValue())) {
                return false;
            }
        }
        return true;
    }
}

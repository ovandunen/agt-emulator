package ao.agt.emulator;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.node.ObjectNode;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.JWSObject;
import com.nimbusds.jose.Payload;
import com.nimbusds.jose.crypto.RSASSASigner;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPublicKey;
import org.junit.jupiter.api.Test;

class SignatureAndClockTest {
    @Test
    void acceptsRs256WhenSignedFieldsMatch() throws Exception {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        KeyPair pair = generator.generateKeyPair();
        ObjectNode payload = Json.object();
        payload.put("taxRegistrationNumber", "5000000000");
        payload.put("requestID", "000000000000001");
        JWSObject jws = new JWSObject(new JWSHeader.Builder(JWSAlgorithm.RS256).build(), new Payload(payload.toString()));
        jws.sign(new RSASSASigner(pair.getPrivate()));
        assertTrue(JwsCheck.verify(jws.serialize(), (RSAPublicKey) pair.getPublic(), payload));
        payload.put("requestID", "other");
        assertFalse(JwsCheck.verify(jws.serialize(), (RSAPublicKey) pair.getPublic(), payload));
    }
}

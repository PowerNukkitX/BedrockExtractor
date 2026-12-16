package org.powernukkitx.bedrockextractor.extractor.source.network;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.PublicKey;
import java.security.Signature;
import java.security.interfaces.ECPublicKey;
import java.security.spec.X509EncodedKeySpec;
import java.time.Instant;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Verifies offline login chain signatures, headers, and identity claims.
 *
 * @author xRookieFight
 * @since 16/12/26
 */
class LoginChainTest {

    @Test
    void signsEveryTokenWithFreshP384Key() throws Exception {
        LoginChain chain = LoginChain.offline("ExtractorClient");

        assertNotNull(chain.keyPair());
        ECPublicKey publicKey = assertInstanceOf(ECPublicKey.class, chain.keyPair().getPublic());
        assertEquals(384, publicKey.getParams().getCurve().getField().getFieldSize());

        String expectedX5u = Base64.getEncoder().encodeToString(publicKey.getEncoded());
        List<String> certificates = chain.certificateChain();
        assertFalse(certificates.isEmpty());

        for (String token : certificates) {
            verifyJws(token, expectedX5u, publicKey);
        }

        JsonObject clientDataPayload = verifyJws(chain.clientData(), expectedX5u, publicKey);
        assertNotNull(clientDataPayload);
    }

    @Test
    void populatesIdentityClaimsAndValidityWindow() throws Exception {
        LoginChain chain = LoginChain.offline("OfflineMiner");
        long now = Instant.now().getEpochSecond();

        PublicKey publicKey = chain.keyPair().getPublic();
        String expectedKey = Base64.getEncoder().encodeToString(publicKey.getEncoded());
        JsonObject payload = verifyJws(chain.certificateChain().getLast(), expectedKey, publicKey);

        assertEquals(expectedKey, payload.get("identityPublicKey").getAsString());

        JsonObject extraData = payload.getAsJsonObject("extraData");
        assertNotNull(extraData);
        assertEquals("OfflineMiner", extraData.get("displayName").getAsString());
        UUID identity = UUID.fromString(extraData.get("identity").getAsString());
        assertNotNull(identity);

        long exp = payload.get("exp").getAsLong();
        long nbf = payload.get("nbf").getAsLong();
        assertTrue(exp > now, "Expected exp in the future, got " + exp + " vs " + now);
        assertTrue(nbf < now, "Expected nbf in the past, got " + nbf + " vs " + now);
    }

    @Test
    void derivesStableUuidPerNameAndFreshKeyPerCall() throws Exception {
        LoginChain first = LoginChain.offline("Alice");
        LoginChain second = LoginChain.offline("Alice");
        LoginChain other = LoginChain.offline("Bob");

        assertNotEquals(first.keyPair().getPublic(), second.keyPair().getPublic());
        assertEquals(extractIdentity(first), extractIdentity(second));
        assertNotEquals(extractIdentity(first), extractIdentity(other));
    }

    private static UUID extractIdentity(LoginChain chain) throws Exception {
        PublicKey publicKey = chain.keyPair().getPublic();
        String expectedX5u = Base64.getEncoder().encodeToString(publicKey.getEncoded());
        JsonObject payload = verifyJws(chain.certificateChain().getLast(), expectedX5u, publicKey);
        return UUID.fromString(payload.getAsJsonObject("extraData").get("identity").getAsString());
    }

    private static JsonObject verifyJws(String token, String expectedX5u, PublicKey expectedKey) throws Exception {
        assertNotNull(token);
        String[] parts = token.split("\\.", -1);
        assertEquals(3, parts.length);

        JsonObject header = decodeJson(parts[0]);
        assertEquals("ES384", header.get("alg").getAsString());
        String x5u = header.get("x5u").getAsString();
        assertEquals(expectedX5u, x5u);

        PublicKey headerKey = KeyFactory.getInstance("EC")
                .generatePublic(new X509EncodedKeySpec(Base64.getDecoder().decode(x5u)));
        assertEquals(expectedKey, headerKey);

        byte[] rawSignature = Base64.getUrlDecoder().decode(parts[2]);
        assertEquals(96, rawSignature.length);

        Signature verifier = Signature.getInstance("SHA384withECDSA");
        verifier.initVerify(headerKey);
        verifier.update((parts[0] + "." + parts[1]).getBytes(StandardCharsets.US_ASCII));
        assertTrue(verifier.verify(rawToDer(rawSignature)));

        return decodeJson(parts[1]);
    }

    private static JsonObject decodeJson(String base64Url) {
        String json = new String(Base64.getUrlDecoder().decode(base64Url), StandardCharsets.UTF_8);
        return JsonParser.parseString(json).getAsJsonObject();
    }

    private static byte[] rawToDer(byte[] raw) {
        byte[] r = encodeDerInteger(Arrays.copyOfRange(raw, 0, 48));
        byte[] s = encodeDerInteger(Arrays.copyOfRange(raw, 48, 96));
        ByteArrayOutputStream der = new ByteArrayOutputStream(2 + r.length + s.length);
        der.write(0x30);
        der.write(r.length + s.length);
        der.writeBytes(r);
        der.writeBytes(s);
        return der.toByteArray();
    }

    private static byte[] encodeDerInteger(byte[] magnitude) {
        int offset = 0;
        while (offset < magnitude.length - 1 && magnitude[offset] == 0) {
            offset++;
        }
        int len = magnitude.length - offset;
        boolean needsSignByte = (magnitude[offset] & 0x80) != 0;
        byte[] out = new byte[2 + (needsSignByte ? 1 : 0) + len];
        out[0] = 0x02;
        out[1] = (byte) (len + (needsSignByte ? 1 : 0));
        int dest = 2;
        if (needsSignByte) {
            out[dest++] = 0x00;
        }
        System.arraycopy(magnitude, offset, out, dest, len);
        return out;
    }
}

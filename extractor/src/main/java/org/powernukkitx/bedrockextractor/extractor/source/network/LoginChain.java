package org.powernukkitx.bedrockextractor.extractor.source.network;

import org.cloudburstmc.protocol.bedrock.data.BuildPlatform;
import org.jose4j.json.JsonUtil;
import org.jose4j.jws.JsonWebSignature;
import org.jose4j.lang.JoseException;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.spec.ECGenParameterSpec;
import java.time.Instant;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * An offline player identity and its signed client data.
 *
 * @author xRookieFight
 * @since 16/12/26
 */
public final class LoginChain {
    private final KeyPair keyPair;
    private final List<String> certificateChain;
    private final String clientData;
    private final String multiplayerToken;

    private LoginChain(KeyPair keyPair, String displayName, String version, String address) throws JoseException {
        this.keyPair = keyPair;
        String publicKey = Base64.getEncoder().encodeToString(keyPair.getPublic().getEncoded());
        String identity = UUID.nameUUIDFromBytes(("pocket-auth-1-xuid:" + displayName).getBytes(StandardCharsets.UTF_8)).toString();
        long now = Instant.now().getEpochSecond();
        certificateChain = List.of(sign(Map.of(
                "nbf", now - 60, "exp", now + 3600,
                "identityPublicKey", publicKey,
                "extraData", Map.of("displayName", displayName, "identity", identity, "XUID", "")), publicKey));
        String playFabId = identity.replace("-", "").substring(0, 16);
        multiplayerToken = sign(Map.of(
                "nbf", now - 60, "exp", now + 3600, "iat", now,
                "cpk", publicKey, "xname", displayName, "xid", "", "leguuid", identity,
                "mid", playFabId, "ap", 0, "aud", "api://auth-minecraft-services/multiplayer"), publicKey);

        Map<String, Object> data = new HashMap<>();
        data.put("PlayFabId", playFabId);
        data.put("ClientRandomId", ThreadLocalRandom.current().nextLong(Long.MAX_VALUE));
        data.put("DeviceId", UUID.randomUUID().toString().replace("-", ""));
        data.put("DeviceOS", BuildPlatform.LINUX.getId());
        data.put("DeviceModel", "Desktop");
        data.put("GameVersion", version);
        data.put("LanguageCode", "en_US");
        data.put("ServerAddress", address);
        data.put("ThirdPartyName", displayName);
        data.put("SelfSignedId", identity);
        // the server only sends biome chunk generation data to clients that say they can use it
        data.put("CompatibleWithClientSideChunkGen", true);
        data.put("CurrentInputMode", 1);
        data.put("DefaultInputMode", 1);
        data.put("SkinId", UUID.randomUUID().toString());
        data.put("SkinImageWidth", 64);
        data.put("SkinImageHeight", 64);
        data.put("SkinData", Base64.getEncoder().encodeToString(new byte[64 * 64 * 4]));
        data.put("SkinGeometryData", "");
        data.put("SkinAnimationData", "");
        data.put("CapeData", "");
        data.put("CapeImageWidth", 0);
        data.put("CapeImageHeight", 0);
        data.put("SkinResourcePatch", Base64.getEncoder().encodeToString(
                "{\"geometry\":{\"default\":\"geometry.humanoid.custom\"}}".getBytes(StandardCharsets.UTF_8)));
        data.put("AnimatedImageData", List.of());
        data.put("PersonaPieces", List.of());
        data.put("PieceTintColors", List.of());
        clientData = sign(data, publicKey);
    }

    public static LoginChain offline(String displayName) {
        return offline(displayName, ProtocolCodecs.SUPPORTED.getFirst().getMinecraftVersion(), "localhost:19132");
    }

    static LoginChain offline(String displayName, String version, String address) {
        try {
            KeyPairGenerator generator = KeyPairGenerator.getInstance("EC");
            generator.initialize(new ECGenParameterSpec("secp384r1"));
            return new LoginChain(generator.generateKeyPair(), displayName, version, address);
        } catch (GeneralSecurityException | JoseException e) {
            throw new IllegalStateException("Could not sign offline login", e);
        }
    }

    private String sign(Map<String, Object> claims, String publicKey) throws JoseException {
        JsonWebSignature signature = new JsonWebSignature();
        signature.setAlgorithmHeaderValue("ES384");
        signature.setHeader("x5u", publicKey);
        signature.setKey(keyPair.getPrivate());
        signature.setPayload(JsonUtil.toJson(claims));
        return signature.getCompactSerialization();
    }

    public KeyPair keyPair() {
        return keyPair;
    }

    public List<String> certificateChain() {
        return certificateChain;
    }

    public String clientData() {
        return clientData;
    }

    String multiplayerToken() {
        return multiplayerToken;
    }
}

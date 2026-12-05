package me.jing.smssend.qqmail.kkj;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/** 生成 KKJ 接口所需的签名请求头。 */
public final class KkjSigner {
    private static final String SALT = "cms_device_salt_v1_2024cms_app_sign_key_v1_2024_secure";
    private static final String APP_VERSION = "web";
    private static final char[] HEX = "0123456789abcdef".toCharArray();

    private KkjSigner() {
    }

    public static String newDeviceId() {
        return "web-" + UUID.randomUUID();
    }

    static String deriveKey(String deviceId) throws GeneralSecurityException {
        return hex(hmacSha256(SALT.getBytes(StandardCharsets.UTF_8), deviceId));
    }

    static String buildSortedQuery(Map<String, String> params) {
        if (params == null || params.isEmpty()) {
            return "";
        }

        TreeMap<String, String> sorted = new TreeMap<>();
        for (Map.Entry<String, String> entry : params.entrySet()) {
            if (entry.getValue() != null) {
                sorted.put(entry.getKey(), entry.getValue());
            }
        }

        StringBuilder query = new StringBuilder();
        for (Map.Entry<String, String> entry : sorted.entrySet()) {
            if (query.length() > 0) {
                query.append('&');
            }
            query.append(entry.getKey()).append('=').append(entry.getValue());
        }
        return query.toString();
    }

    static Map<String, String> sign(String method, String path, Map<String, String> params,
                                    String body, String deviceId) throws GeneralSecurityException {
        return sign(method, path, params, body, deviceId,
                String.valueOf(System.currentTimeMillis() / 1000L),
                UUID.randomUUID().toString());
    }

    static Map<String, String> sign(String method, String path, Map<String, String> params,
                                    String body, String deviceId, String timestamp, String nonce)
            throws GeneralSecurityException {
        String normalizedMethod = method.toUpperCase(Locale.ROOT);
        String query = buildSortedQuery(params);

        String bodyHash = "";
        if (!"GET".equals(normalizedMethod) && body != null) {
            bodyHash = hex(MessageDigest.getInstance("SHA-256")
                    .digest(body.getBytes(StandardCharsets.UTF_8)));
        }

        List<String> parts = new ArrayList<>();
        Collections.addAll(parts, normalizedMethod, path, query, timestamp, nonce, APP_VERSION);
        if (!bodyHash.isEmpty()) {
            parts.add(bodyHash);
        }

        StringBuilder payload = new StringBuilder();
        for (String part : parts) {
            if (payload.length() > 0) {
                payload.append('\n');
            }
            payload.append(part);
        }

        String signature = hex(hmacSha256(
                deriveKey(deviceId).getBytes(StandardCharsets.UTF_8), payload.toString()));

        Map<String, String> headers = new LinkedHashMap<>();
        headers.put("X-Device-ID", deviceId);
        headers.put("X-Platform", "web");
        headers.put("X-App-Version", APP_VERSION);
        headers.put("X-Timestamp", timestamp);
        headers.put("X-Nonce", nonce);
        headers.put("X-Signature", signature);
        if (!bodyHash.isEmpty()) {
            headers.put("X-Body-Hash", bodyHash);
        }
        return headers;
    }

    private static byte[] hmacSha256(byte[] key, String data) throws GeneralSecurityException {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(key, "HmacSHA256"));
        return mac.doFinal(data.getBytes(StandardCharsets.UTF_8));
    }

    private static String hex(byte[] bytes) {
        char[] output = new char[bytes.length * 2];
        for (int i = 0; i < bytes.length; i++) {
            int value = bytes[i] & 0xFF;
            output[i * 2] = HEX[value >>> 4];
            output[i * 2 + 1] = HEX[value & 0x0F];
        }
        return new String(output);
    }
}

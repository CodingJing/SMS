package me.jing.smssend.qqmail.kkj;

import java.io.IOException;
import java.security.GeneralSecurityException;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import okhttp3.Call;
import okhttp3.HttpUrl;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;

/**
 * KKJ 邮箱验证码接口客户端。
 *
 * <p>每个 Call 只能执行一次。Android 主线程使用 enqueue()，execute() 只能在工作线程调用。
 * 调用方负责关闭同步请求返回的 Response。</p>
 */
public final class KkjEmailCodeClient {
    private static final String SEND_CODE_PATH = "/api/app/send-code";
    private static final String USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 "
                    + "(KHTML, like Gecko) Chrome/137.0.0.0 Safari/537.36";
    private static final MediaType JSON = MediaType.parse("application/json;charset=UTF-8");
    private static final OkHttpClient HTTP_CLIENT = new OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .writeTimeout(60, TimeUnit.SECONDS)
            .callTimeout(60, TimeUnit.SECONDS)
            .retryOnConnectionFailure(false)
            .followRedirects(false)
            .followSslRedirects(false)
            .build();

    private final HttpUrl baseUrl;
    private final String deviceId;

    public KkjEmailCodeClient(String baseUrl, String deviceId) {
        HttpUrl parsedUrl = baseUrl == null ? null : HttpUrl.parse(baseUrl);
        if (parsedUrl == null) {
            throw new IllegalArgumentException("baseUrl 必须是有效的 HTTP(S) 地址");
        }
        if (deviceId == null || deviceId.trim().isEmpty()) {
            throw new IllegalArgumentException("deviceId 不能为空");
        }
        this.baseUrl = parsedUrl;
        this.deviceId = deviceId.trim();
    }

    public static String newDeviceId() {
        return KkjSigner.newDeviceId();
    }

    public String getDeviceId() {
        return deviceId;
    }

    /**
     * 构造一次发送邮箱验证码的请求。
     *
     * @param email 收件邮箱
     * @param type 1=注册验证码，2=找回密码验证码
     * @param token 可选登录 Token，非空时以 Bearer 方式发送
     */
    public Call newSendCodeCall(String email, int type, String token) throws IOException {
        String normalizedEmail = validateEmail(email);
        if (type != 1 && type != 2) {
            throw new IllegalArgumentException("type 只能为 1 或 2");
        }

        String body = "{\"email\":\"" + jsonEscape(normalizedEmail)
                + "\",\"type\":" + type + "}";

        Map<String, String> signHeaders;
        try {
            signHeaders = KkjSigner.sign("POST", SEND_CODE_PATH, null, body, deviceId);
        } catch (GeneralSecurityException e) {
            throw new IOException("生成签名失败", e);
        }

        Request.Builder request = new Request.Builder()
                .url(baseUrl.resolve(SEND_CODE_PATH))
                .post(RequestBody.create(JSON, body))
                .header("Accept", "application/json")
                .header("User-Agent", USER_AGENT);

        for (Map.Entry<String, String> header : signHeaders.entrySet()) {
            request.header(header.getKey(), header.getValue());
        }

        if (token != null && !token.trim().isEmpty()) {
            request.header("Authorization", "Bearer " + token.trim());
        }

        return HTTP_CLIENT.newCall(request.build());
    }

    private static String validateEmail(String email) {
        if (email == null) {
            throw new IllegalArgumentException("email 不能为空");
        }
        for (int i = 0; i < email.length(); i++) {
            if (Character.isISOControl(email.charAt(i))) {
                throw new IllegalArgumentException("email 不能包含控制字符");
            }
        }

        String normalized = email.trim();
        if (normalized.isEmpty()) {
            throw new IllegalArgumentException("email 不能为空");
        }
        for (int i = 0; i < normalized.length(); i++) {
            if (Character.isWhitespace(normalized.charAt(i))) {
                throw new IllegalArgumentException("email 不能包含空白字符");
            }
        }

        int at = normalized.indexOf('@');
        if (at <= 0 || at != normalized.lastIndexOf('@') || at == normalized.length() - 1) {
            throw new IllegalArgumentException("email 格式不正确");
        }
        return normalized;
    }

    private static String jsonEscape(String value) {
        return value.replace("\\", "\\\\").replace("\"", "\\\"");
    }
}

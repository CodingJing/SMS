package me.jing.smssend.qqmail.apifox;

import java.io.IOException;
import java.security.SecureRandom;
import java.util.concurrent.TimeUnit;

import okhttp3.Call;
import okhttp3.HttpUrl;
import okhttp3.OkHttpClient;
import okhttp3.Request;

/**
 * Apifox 邮箱验证码接口客户端。
 *
 * <p>接口为 GET 请求：
 * /api/v1/captchas/email?from=loginOrRegister&account={email}&locale=zh-CN</p>
 *
 * <p>Apifox 网关要求一组 X-* 请求头（X-Device-Id / X-Client-Mode / X-Project-Id /
 * X-Branch-Id / X-Client-Version）以及 locale 查询参数，否则返回 422 Invalid Parameter。
 * 其中 X-Device-Id 由 {@link #newDeviceId()} 生成，格式与 Web 端 projectCid 一致：
 * 32 位字母数字，按 8-4-4-4-12 分段以连字符连接。</p>
 *
 * <p>每个 Call 只能执行一次。Android 主线程使用 enqueue()，execute() 只能在工作线程调用。
 * 调用方负责关闭同步请求返回的 Response。</p>
 */
public final class ApifoxEmailCaptchaClient {
    static final String SEND_CODE_PATH = "api/v1/captchas/email";
    static final String DEFAULT_FROM = "loginOrRegister";
    static final String DEFAULT_LOCALE = "zh-CN";

    private static final String ORIGIN = "https://app.apifox.com";
    private static final String REFERER = "https://app.apifox.com/";
    private static final String USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 "
                    + "(KHTML, like Gecko) Chrome/137.0.0.0 Safari/537.36";

    private static final String CLIENT_MODE = "web";
    private static final String PROJECT_ID = "";
    private static final String BRANCH_ID = "0";
    private static final String CLIENT_VERSION = "2.8.57-alpha.1";

    private static final String DEVICE_ID_ALPHABET =
            "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz";
    private static final int[] DEVICE_ID_SEGMENTS = {8, 4, 4, 4, 12};

    private static final OkHttpClient HTTP_CLIENT = new OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .callTimeout(30, TimeUnit.SECONDS)
            .retryOnConnectionFailure(false)
            .followRedirects(false)
            .followSslRedirects(false)
            .build();

    private final HttpUrl baseUrl;
    private final String deviceId;

    public ApifoxEmailCaptchaClient(String baseUrl, String deviceId) {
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

    /**
     * 生成一个与 Apifox Web 端 projectCid 格式一致的设备标识：
     * 32 位字母数字，按 8-4-4-4-12 分段以连字符连接。
     */
    public static String newDeviceId() {
        SecureRandom random = new SecureRandom();
        char[] chars = new char[32];
        for (int i = 0; i < chars.length; i++) {
            chars[i] = DEVICE_ID_ALPHABET.charAt(random.nextInt(DEVICE_ID_ALPHABET.length()));
        }
        StringBuilder sb = new StringBuilder(36);
        int offset = 0;
        for (int i = 0; i < DEVICE_ID_SEGMENTS.length; i++) {
            if (i > 0) {
                sb.append('-');
            }
            sb.append(chars, offset, DEVICE_ID_SEGMENTS[i]);
            offset += DEVICE_ID_SEGMENTS[i];
        }
        return sb.toString();
    }

    public String getDeviceId() {
        return deviceId;
    }

    /**
     * 构造一次发送邮箱验证码的请求，from 默认为 loginOrRegister。
     *
     * @param email 收件邮箱
     */
    public Call newSendCodeCall(String email) throws IOException {
        return newSendCodeCall(email, DEFAULT_FROM);
    }

    /**
     * 构造一次发送邮箱验证码的请求。
     *
     * @param email 收件邮箱
     * @param from  业务来源，例如 loginOrRegister
     */
    public Call newSendCodeCall(String email, String from) throws IOException {
        String normalizedEmail = validateEmail(email);
        if (from == null || from.trim().isEmpty()) {
            throw new IllegalArgumentException("from 不能为空");
        }

        HttpUrl url = baseUrl.newBuilder()
                .addPathSegments(SEND_CODE_PATH)
                .addQueryParameter("from", from)
                .addQueryParameter("account", normalizedEmail)
                .addQueryParameter("locale", DEFAULT_LOCALE)
                .build();

        Request request = new Request.Builder()
                .url(url)
                .get()
                .header("Accept", "application/json, text/plain, */*")
                .header("Accept-Language", DEFAULT_LOCALE)
                .header("Origin", ORIGIN)
                .header("Referer", REFERER)
                .header("User-Agent", USER_AGENT)
                .header("X-Device-Id", deviceId)
                .header("X-Client-Mode", CLIENT_MODE)
                .header("X-Project-Id", PROJECT_ID)
                .header("X-Branch-Id", BRANCH_ID)
                .header("X-Client-Version", CLIENT_VERSION)
                .build();

        return HTTP_CLIENT.newCall(request);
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
}

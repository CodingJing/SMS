package me.jing.smssend.qqmail.apifox;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;

import okhttp3.Call;
import okhttp3.HttpUrl;
import okhttp3.Response;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;

public class ApifoxEmailCaptchaClientTest {
    private static final String EMAIL = "user@example.invalid";
    private static final String DEVICE_ID = "00000000-0000-0000-0000-000000000000";
    private static final Pattern DEVICE_ID_PATTERN = Pattern.compile(
            "^[A-Za-z0-9]{8}-[A-Za-z0-9]{4}-[A-Za-z0-9]{4}-[A-Za-z0-9]{4}-[A-Za-z0-9]{12}$");

    private MockWebServer server;
    private ApifoxEmailCaptchaClient client;

    @Before
    public void setUp() throws Exception {
        server = new MockWebServer();
        server.start();
        client = new ApifoxEmailCaptchaClient(server.url("/").toString(), DEVICE_ID);
    }

    @After
    public void tearDown() throws Exception {
        server.shutdown();
    }

    @Test
    public void sendCodeBuildsGetRequestWithQueryAndHeaders() throws Exception {
        server.enqueue(new MockResponse().setResponseCode(200).setBody("{}"));

        Call call = client.newSendCodeCall("  " + EMAIL + "  ");
        try (Response response = call.execute()) {
            assertEquals(200, response.code());
        }

        RecordedRequest request = server.takeRequest(5, TimeUnit.SECONDS);
        assertNotNull(request);
        assertEquals("GET", request.getMethod());

        HttpUrl url = request.getRequestUrl();
        assertNotNull(url);
        assertEquals("/api/v1/captchas/email", url.encodedPath());
        assertEquals("loginOrRegister", url.queryParameter("from"));
        assertEquals(EMAIL, url.queryParameter("account"));
        assertEquals("zh-CN", url.queryParameter("locale"));

        assertEquals("https://app.apifox.com", request.getHeader("Origin"));
        assertEquals("https://app.apifox.com/", request.getHeader("Referer"));
        assertTrue(request.getHeader("User-Agent").startsWith("Mozilla/5.0"));
        assertTrue(request.getHeader("Accept").contains("application/json"));
        assertEquals("zh-CN", request.getHeader("Accept-Language"));
        assertEquals(DEVICE_ID, request.getHeader("X-Device-Id"));
        assertEquals("web", request.getHeader("X-Client-Mode"));
        assertEquals("", request.getHeader("X-Project-Id"));
        assertEquals("0", request.getHeader("X-Branch-Id"));
        assertEquals("2.8.57-alpha.1", request.getHeader("X-Client-Version"));
        assertEquals(1, server.getRequestCount());
    }

    @Test
    public void sendCodeAcceptsCustomFrom() throws Exception {
        server.enqueue(new MockResponse().setResponseCode(200).setBody("{}"));

        try (Response response = client.newSendCodeCall(EMAIL, "resetPassword").execute()) {
            assertEquals(200, response.code());
        }

        RecordedRequest request = server.takeRequest(5, TimeUnit.SECONDS);
        assertNotNull(request);
        assertEquals("resetPassword", request.getRequestUrl().queryParameter("from"));
        assertEquals(EMAIL, request.getRequestUrl().queryParameter("account"));
        assertEquals("zh-CN", request.getRequestUrl().queryParameter("locale"));
        assertEquals(DEVICE_ID, request.getHeader("X-Device-Id"));
    }

    @Test
    public void newDeviceIdMatchesWebProjectCidFormat() {
        String id = ApifoxEmailCaptchaClient.newDeviceId();
        assertEquals(36, id.length());
        assertTrue("deviceId 格式应为 8-4-4-4-12 的字母数字串: " + id,
                DEVICE_ID_PATTERN.matcher(id).matches());
        assertFalse(ApifoxEmailCaptchaClient.newDeviceId().equals(id));
    }

    @Test
    public void constructorRejectsBlankDeviceId() {
        String baseUrl = server.url("/").toString();
        assertThrows(IllegalArgumentException.class,
                () -> new ApifoxEmailCaptchaClient(baseUrl, null));
        assertThrows(IllegalArgumentException.class,
                () -> new ApifoxEmailCaptchaClient(baseUrl, "   "));
    }

    @Test
    public void invalidArgumentsFailBeforeNetwork() {
        assertThrows(IllegalArgumentException.class, () -> client.newSendCodeCall(null));
        assertThrows(IllegalArgumentException.class, () -> client.newSendCodeCall(""));
        assertThrows(IllegalArgumentException.class, () -> client.newSendCodeCall("userexample.invalid"));
        assertThrows(IllegalArgumentException.class, () -> client.newSendCodeCall("user@@example.invalid"));
        assertThrows(IllegalArgumentException.class, () -> client.newSendCodeCall("user\n@example.invalid"));
        assertThrows(IllegalArgumentException.class, () -> client.newSendCodeCall(EMAIL, ""));
        assertThrows(IllegalArgumentException.class, () -> client.newSendCodeCall(EMAIL, null));
        assertEquals(0, server.getRequestCount());
    }

    @Test
    public void errorResponsesAreNotRetried() throws Exception {
        int[] statuses = {400, 422, 429, 500};
        for (int status : statuses) {
            server.enqueue(new MockResponse().setResponseCode(status));
            try (Response response = client.newSendCodeCall(EMAIL).execute()) {
                assertEquals(status, response.code());
            }
            assertNotNull(server.takeRequest(5, TimeUnit.SECONDS));
        }
        assertEquals(statuses.length, server.getRequestCount());
    }
}

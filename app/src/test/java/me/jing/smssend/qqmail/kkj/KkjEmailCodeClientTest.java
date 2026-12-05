package me.jing.smssend.qqmail.kkj;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThrows;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.util.Map;
import java.util.concurrent.TimeUnit;

import okhttp3.Call;
import okhttp3.Response;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;

public class KkjEmailCodeClientTest {
    private static final String DEVICE_ID = "web-test-device";
    private static final String EMAIL = "user@example.invalid";

    private MockWebServer server;
    private KkjEmailCodeClient client;

    @Before
    public void setUp() throws Exception {
        server = new MockWebServer();
        server.start();
        client = new KkjEmailCodeClient(server.url("/").toString(), DEVICE_ID);
    }

    @After
    public void tearDown() throws Exception {
        server.shutdown();
    }

    @Test
    public void sendCodeBuildsExactSignedRequest() throws Exception {
        server.enqueue(new MockResponse().setResponseCode(200).setBody("{}"));

        Call call = client.newSendCodeCall("  " + EMAIL + "  ", 1, "test-token");
        try (Response response = call.execute()) {
            assertEquals(200, response.code());
        }

        RecordedRequest request = server.takeRequest(5, TimeUnit.SECONDS);
        assertNotNull(request);
        assertEquals("POST", request.getMethod());
        assertEquals("/api/app/send-code", request.getPath());
        assertEquals("application/json;charset=UTF-8", request.getHeader("Content-Type"));
        assertEquals("Bearer test-token", request.getHeader("Authorization"));

        String body = request.getBody().readUtf8();
        assertEquals("{\"email\":\"" + EMAIL + "\",\"type\":1}", body);

        Map<String, String> expectedHeaders = KkjSigner.sign(
                "POST", "/api/app/send-code", null, body, DEVICE_ID,
                request.getHeader("X-Timestamp"), request.getHeader("X-Nonce"));
        for (Map.Entry<String, String> header : expectedHeaders.entrySet()) {
            assertEquals(header.getValue(), request.getHeader(header.getKey()));
        }
        assertEquals(1, server.getRequestCount());
    }

    @Test
    public void sendCodeOmitsEmptyToken() throws Exception {
        server.enqueue(new MockResponse().setResponseCode(200));

        try (Response response = client.newSendCodeCall(EMAIL, 2, "  ").execute()) {
            assertEquals(200, response.code());
        }

        RecordedRequest request = server.takeRequest(5, TimeUnit.SECONDS);
        assertNotNull(request);
        assertNull(request.getHeader("Authorization"));
        assertEquals("{\"email\":\"" + EMAIL + "\",\"type\":2}",
                request.getBody().readUtf8());
    }

    @Test
    public void invalidArgumentsFailBeforeNetwork() {
        assertThrows(IllegalArgumentException.class,
                () -> client.newSendCodeCall(null, 1, null));
        assertThrows(IllegalArgumentException.class,
                () -> client.newSendCodeCall("", 1, null));
        assertThrows(IllegalArgumentException.class,
                () -> client.newSendCodeCall("userexample.invalid", 1, null));
        assertThrows(IllegalArgumentException.class,
                () -> client.newSendCodeCall("user@@example.invalid", 1, null));
        assertThrows(IllegalArgumentException.class,
                () -> client.newSendCodeCall("user\n@example.invalid", 1, null));
        assertThrows(IllegalArgumentException.class,
                () -> client.newSendCodeCall(EMAIL, 3, null));
        assertEquals(0, server.getRequestCount());
    }

    @Test
    public void errorResponsesAreNotRetried() throws Exception {
        int[] statuses = {401, 429, 500};
        for (int status : statuses) {
            server.enqueue(new MockResponse().setResponseCode(status));
            try (Response response = client.newSendCodeCall(EMAIL, 1, "test-token").execute()) {
                assertEquals(status, response.code());
            }
            assertNotNull(server.takeRequest(5, TimeUnit.SECONDS));
        }
        assertEquals(statuses.length, server.getRequestCount());
    }
}

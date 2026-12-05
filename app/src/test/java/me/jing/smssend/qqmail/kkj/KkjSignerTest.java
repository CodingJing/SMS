package me.jing.smssend.qqmail.kkj;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.HashMap;
import java.util.Map;

public class KkjSignerTest {
    @Test
    public void signMatchesOriginalGetVector() throws Exception {
        Map<String, String> headers = KkjSigner.sign(
                "GET", "/api/app/videos/254009", null, null,
                "web-ee44ee72-17e8-484f-959f-c88e0471eed2",
                "1796393709", "ec3f1a2d-a8fb-443c-b922-7363a9a094e7");

        assertEquals("b65d0a9d2f032948da6742d3421c48b86163c270a684dcadd1025e57c239d08c",
                headers.get("X-Signature"));
        assertFalse(headers.containsKey("X-Body-Hash"));
    }

    @Test
    public void signPostBodyMatchesGoldenVector() throws Exception {
        String body = "{\"email\":\"user@example.invalid\",\"type\":1}";
        Map<String, String> headers = KkjSigner.sign(
                "post", "/api/app/send-code", null, body, "web-test-device",
                "1700000000", "test-nonce");

        assertEquals("ad36466c60b110988ca41374b509b5563cceb27d59fdccfdae44339908fa2824",
                headers.get("X-Body-Hash"));
        assertEquals("ac277cbe117a5d6e9598fa8297b69b5ef1c46d5017bc2d707d9b60b668fa7a04",
                headers.get("X-Signature"));
        assertEquals("web-test-device", headers.get("X-Device-ID"));
        assertEquals("web", headers.get("X-Platform"));
        assertEquals("web", headers.get("X-App-Version"));
        assertEquals("1700000000", headers.get("X-Timestamp"));
        assertEquals("test-nonce", headers.get("X-Nonce"));
    }

    @Test
    public void buildSortedQuerySortsKeysAndSkipsNullValues() {
        Map<String, String> params = new HashMap<>();
        params.put("z", "/v1");
        params.put("b", "2");
        params.put("a", "hello world");
        params.put("ignored", null);

        assertEquals("a=hello world&b=2&z=/v1", KkjSigner.buildSortedQuery(params));
        assertEquals("", KkjSigner.buildSortedQuery(null));
    }

    @Test
    public void newDeviceIdUsesWebPrefix() {
        assertTrue(KkjSigner.newDeviceId().startsWith("web-"));
    }
}

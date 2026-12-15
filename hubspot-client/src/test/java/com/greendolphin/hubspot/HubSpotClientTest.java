package com.greendolphin.hubspot;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/** Local mock server only; invented token. Nothing here talks to HubSpot. */
class HubSpotClientTest {
    static final String TOKEN = "TEST-TOKEN-NOT-REAL";
    HttpServer server;
    String base;
    final List<String> seen = new ArrayList<>();
    final AtomicInteger throttled = new AtomicInteger();
    volatile int failStatus = 0;
    volatile int throttleFirst = 0;
    volatile String retryAfter = "0";

    @BeforeEach
    void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", this::handle);
        server.start();
        base = "http://127.0.0.1:" + server.getAddress().getPort();
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    void handle(HttpExchange ex) throws IOException {
        String body = new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
        seen.add(ex.getRequestMethod() + " " + ex.getRequestURI() + " " + ex.getRequestHeaders().getFirst("Authorization") + " " + body);
        if (throttleFirst > 0 && throttled.getAndIncrement() < throttleFirst) {
            ex.getResponseHeaders().add("Retry-After", retryAfter);
            reply(ex, 429, "{\"message\":\"must-not-leak\"}");
            return;
        }
        if (failStatus != 0) { reply(ex, failStatus, "{\"message\":\"must-not-leak\"}"); return; }
        String m = ex.getRequestMethod();
        String p = ex.getRequestURI().getPath();
        if (m.equals("DELETE")) { ex.sendResponseHeaders(204, -1); ex.close(); return; }
        if (p.endsWith("/search")) reply(ex, 200, "{\"total\":1,\"results\":[{\"id\":\"1\"}]}");
        else if (m.equals("POST")) reply(ex, 201, "{\"id\":\"99\",\"properties\":{\"email\":\"a@example.com\"}}");
        else if (m.equals("PATCH")) reply(ex, 200, "{\"id\":\"99\",\"properties\":{\"firstname\":\"New\"}}");
        else if (p.matches(".*/contacts/\\d+")) reply(ex, 200, "{\"id\":\"1\"}");
        else reply(ex, 200, "{\"results\":[{\"id\":\"1\"}],\"paging\":{\"next\":{\"after\":\"2\"}}}");
    }

    static void reply(HttpExchange ex, int code, String body) throws IOException {
        byte[] b = body.getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().add("Content-Type", "application/json");
        ex.sendResponseHeaders(code, b.length);
        ex.getResponseBody().write(b);
        ex.close();
    }

    HubSpotClient client() {
        return new HubSpotClient(base, TOKEN, 3000);
    }

    @Test
    void listSendsBearerAndQuery() {
        String json = client().list("contacts", 5, "abc", "email,firstname", null);
        assertTrue(json.contains("\"after\":\"2\""));
        assertTrue(seen.get(0).startsWith("GET /crm/v3/objects/contacts?limit=5&after=abc&properties=email%2Cfirstname Bearer " + TOKEN), seen.get(0));
    }

    @Test
    void getSearchCreateUpdateDeleteUseTheRightVerbsAndBodies() {
        HubSpotClient c = client();
        assertTrue(c.get("contacts", "1", null).contains("\"id\":\"1\""));
        assertTrue(c.search("contacts", "{\"limit\":1}").contains("total"));
        assertTrue(c.create("contacts", "{\"email\":\"a@example.com\"}").contains("99"));
        assertTrue(c.update("contacts", "99", "{\"firstname\":\"New\"}").contains("New"));
        assertEquals("{}", c.delete("contacts", "99"));
        assertTrue(seen.get(1).startsWith("POST /crm/v3/objects/contacts/search ") && seen.get(1).endsWith("{\"limit\":1}"));
        assertTrue(seen.get(2).endsWith("{\"properties\":{\"email\":\"a@example.com\"}}"), seen.get(2));
        assertTrue(seen.get(3).startsWith("PATCH /crm/v3/objects/contacts/99 "));
        assertTrue(seen.get(4).startsWith("DELETE /crm/v3/objects/contacts/99 "));
    }

    @Test
    void inputsAreValidatedBeforeAnyRequest() {
        HubSpotClient c = client();
        assertThrows(HubSpotException.class, () -> c.list("contacts/../../x", null, null, null, null));
        assertThrows(HubSpotException.class, () -> c.get("contacts", "1/../2", null));
        assertThrows(HubSpotException.class, () -> c.create("contacts", "[1]"));
        assertTrue(seen.isEmpty());
    }

    @Test
    void dotOnlyValuesAndSneakyPathsAreRejected() {
        HubSpotClient c = client();
        assertThrows(HubSpotException.class, () -> c.get("..", "1", null));
        assertThrows(HubSpotException.class, () -> c.get(".", "1", null));
        assertThrows(HubSpotException.class, () -> c.get("contacts", "..", null));
        assertThrows(HubSpotException.class, () -> c.delete("contacts", "."));
        assertThrows(HubSpotException.class, () -> c.raw("GET", "/crm/%2e%2e/x", null));
        assertThrows(HubSpotException.class, () -> c.raw("GET", "/crm/./x", null));
        assertTrue(seen.isEmpty());
    }

    @Test
    void baseUrlMustBeHttpsExceptLocalhost() {
        assertThrows(HubSpotException.class, () -> new HubSpotClient("http://api.hubapi.com", TOKEN));
        assertThrows(HubSpotException.class, () -> new HubSpotClient("ftp://example.com", TOKEN));
        assertThrows(HubSpotException.class, () -> new HubSpotClient("https://user:pw@api.hubapi.com", TOKEN));
        assertThrows(HubSpotException.class, () -> new HubSpotClient("http://localhost.evil.com", TOKEN));
        new HubSpotClient("https://api.hubapi.com", TOKEN);
        new HubSpotClient("http://localhost:8080", TOKEN);
        new HubSpotClient(null, TOKEN);
    }

    @Test
    void propertiesAreParsedAsRealJson() {
        HubSpotClient c = client();
        assertThrows(HubSpotException.class, () -> c.create("contacts", "{\"a\":1} trailing {\"b\":2}"));
        assertThrows(HubSpotException.class, () -> c.create("contacts", "{\"a\":1},{\"b\":2}"));
        assertThrows(HubSpotException.class, () -> c.create("contacts", "{not json}"));
        assertThrows(HubSpotException.class, () -> c.update("contacts", "1", "{\"a\":"));
        assertThrows(HubSpotException.class, () -> c.search("contacts", "[1]"));
        assertTrue(seen.isEmpty());
        assertTrue(c.create("contacts", " { \"email\" : \"a@example.com\" } ").contains("99"));
        assertTrue(seen.get(0).endsWith("{\"properties\":{\"email\":\"a@example.com\"}}"), seen.get(0));
    }

    @Test
    void throttledOnceIsRetriedOnce() {
        throttleFirst = 1;
        retryAfter = "1";
        assertTrue(client().list("contacts", null, null, null, null).contains("results"));
        assertEquals(2, seen.size());
    }

    @Test
    void throttledTwiceOrLongWaitRaisesRateLimit() {
        throttleFirst = 5;
        retryAfter = "0";
        HubSpotException e = assertThrows(HubSpotException.class, () -> client().list("contacts", null, null, null, null));
        assertEquals(HubSpotException.Kind.RATE_LIMIT, e.kind());
        assertEquals(2, seen.size());
        seen.clear();
        throttled.set(0);
        retryAfter = "3600";
        assertThrows(HubSpotException.class, () -> client().list("contacts", null, null, null, null));
        assertEquals(1, seen.size());
    }

    @Test
    void errorStatusesMapAndNothingLeaks() {
        HubSpotClient c = client();
        Object[][] cases = {{401, HubSpotException.Kind.AUTH}, {403, HubSpotException.Kind.AUTH}, {404, HubSpotException.Kind.NOT_FOUND},
                {400, HubSpotException.Kind.CLIENT}, {502, HubSpotException.Kind.SERVER}};
        for (Object[] cs : cases) {
            failStatus = (Integer) cs[0];
            HubSpotException e = assertThrows(HubSpotException.class, () -> c.get("contacts", "1", null));
            assertEquals(cs[1], e.kind());
            assertEquals(cs[0], e.status());
            assertFalse(e.getMessage().contains("must-not-leak"));
            assertFalse(e.getMessage().contains(TOKEN));
        }
    }
}

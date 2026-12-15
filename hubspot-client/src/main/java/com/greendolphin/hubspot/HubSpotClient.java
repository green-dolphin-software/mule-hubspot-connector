package com.greendolphin.hubspot;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Small HubSpot CRM v3 client (objects: list, get, search, create, update). Every method returns HubSpot's JSON text.
 * By Green Dolphin Software.
 */
public class HubSpotClient {
    public static final String DEFAULT_BASE_URL = "https://api.hubapi.com";
    private static final Pattern OBJECT_TYPE = Pattern.compile("[A-Za-z0-9_.-]{1,64}");
    private static final Pattern OBJECT_ID = Pattern.compile("[A-Za-z0-9_.@-]{1,128}");

    private final String baseUrl;
    private final String token;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
    private final long maxRetryWaitMillis;

    public HubSpotClient(String baseUrl, String accessToken) {
        this(baseUrl, accessToken, 10_000);
    }

    HubSpotClient(String baseUrl, String accessToken, long maxRetryWaitMillis) {
        String b = baseUrl == null || baseUrl.isBlank() ? DEFAULT_BASE_URL : baseUrl.strip();
        checkBaseUrl(b);
        this.baseUrl = b.endsWith("/") ? b.substring(0, b.length() - 1) : b;
        this.token = accessToken;
        this.maxRetryWaitMillis = maxRetryWaitMillis;
    }

    /** GET /crm/v3/objects/{type}: one page. {@code properties} is comma separated. */
    public String list(String objectType, Integer limit, String after, String properties, Boolean archived) {
        Map<String, String> q = new LinkedHashMap<>();
        if (limit != null) q.put("limit", String.valueOf(limit));
        q.put("after", after);
        q.put("properties", properties);
        if (archived != null && archived) q.put("archived", "true");
        return send("GET", "/crm/v3/objects/" + type(objectType), q, null);
    }

    /** GET /crm/v3/objects/{type}/{id}. */
    public String get(String objectType, String id, String properties) {
        Map<String, String> q = new LinkedHashMap<>();
        q.put("properties", properties);
        return send("GET", "/crm/v3/objects/" + type(objectType) + "/" + id(id), q, null);
    }

    /** POST /crm/v3/objects/{type}/search with a JSON body (filterGroups, query, properties, limit, after, sorts). */
    public String search(String objectType, String searchBodyJson) {
        return send("POST", "/crm/v3/objects/" + type(objectType) + "/search", null, jsonObject(searchBodyJson, "Search body must be a JSON object"));
    }

    /** POST /crm/v3/objects/{type}; {@code propertiesJson} is the JSON object of property values. */
    public String create(String objectType, String propertiesJson) {
        return send("POST", "/crm/v3/objects/" + type(objectType), null, "{\"properties\":" + object(propertiesJson) + "}");
    }

    /** PATCH /crm/v3/objects/{type}/{id}. */
    public String update(String objectType, String id, String propertiesJson) {
        return send("PATCH", "/crm/v3/objects/" + type(objectType) + "/" + id(id), null, "{\"properties\":" + object(propertiesJson) + "}");
    }

    /** DELETE /crm/v3/objects/{type}/{id}: HubSpot archives the record (it can be restored within 90 days). */
    public String delete(String objectType, String id) {
        return send("DELETE", "/crm/v3/objects/" + type(objectType) + "/" + id(id), null, null);
    }

    /** Any other HubSpot endpoint: {@code path} starts with "/" (for example /crm/v3/schemas); {@code bodyJson} may be null. */
    public String raw(String method, String path, String bodyJson) {
        if (path == null || !path.startsWith("/") || path.contains("..") || path.contains("%") || path.contains("\\") || path.contains("//") || path.matches(".*/\\.+(/.*|\\?.*)?") || path.contains("?") && path.indexOf('?') != path.lastIndexOf('?')) {
            throw new HubSpotException(HubSpotException.Kind.CLIENT, 0, "Invalid path");
        }
        String m = method == null ? "" : method.toUpperCase(java.util.Locale.ROOT);
        if (!java.util.Set.of("GET", "POST", "PATCH", "PUT", "DELETE").contains(m)) {
            throw new HubSpotException(HubSpotException.Kind.CLIENT, 0, "Invalid method");
        }
        return send(m, path, null, bodyJson);
    }

    /** Only https is accepted (the token is sent on every call); plain http only for localhost testing. */
    static void checkBaseUrl(String b) {
        URI u;
        try { u = URI.create(b); } catch (IllegalArgumentException e) {
            throw new HubSpotException(HubSpotException.Kind.CLIENT, 0, "Invalid base URL");
        }
        String scheme = u.getScheme() == null ? "" : u.getScheme().toLowerCase(java.util.Locale.ROOT);
        String host = u.getHost() == null ? "" : u.getHost().toLowerCase(java.util.Locale.ROOT);
        boolean local = host.equals("localhost") || host.equals("127.0.0.1") || host.equals("[::1]") || host.equals("::1");
        if (u.getUserInfo() != null || host.isEmpty() || !(scheme.equals("https") || (scheme.equals("http") && local))) {
            throw new HubSpotException(HubSpotException.Kind.CLIENT, 0, "Base URL must be https (http only for localhost)");
        }
    }

    private static boolean onlyDots(String v) {
        return v.chars().allMatch(c -> c == '.');
    }

    private static String type(String t) {
        if (t == null || !OBJECT_TYPE.matcher(t).matches() || onlyDots(t)) {
            throw new HubSpotException(HubSpotException.Kind.CLIENT, 0, "Invalid object type");
        }
        return t;
    }

    private static String id(String i) {
        if (i == null || !OBJECT_ID.matcher(i).matches() || onlyDots(i)) {
            throw new HubSpotException(HubSpotException.Kind.CLIENT, 0, "Invalid object id");
        }
        return URLEncoder.encode(i, StandardCharsets.UTF_8);
    }

    private static String object(String json) {
        return jsonObject(json, "Properties must be a JSON object");
    }

    private static final com.fasterxml.jackson.databind.ObjectMapper MAPPER = new com.fasterxml.jackson.databind.ObjectMapper()
            .enable(com.fasterxml.jackson.databind.DeserializationFeature.FAIL_ON_TRAILING_TOKENS);

    /** Parses the text as one real JSON object and returns it re-serialized (so nothing else can ride along). */
    private static String jsonObject(String json, String message) {
        try {
            com.fasterxml.jackson.databind.JsonNode n = MAPPER.readTree(json == null ? "" : json);
            if (n == null || !n.isObject()) throw new HubSpotException(HubSpotException.Kind.CLIENT, 0, message);
            return MAPPER.writeValueAsString(n);
        } catch (com.fasterxml.jackson.core.JsonProcessingException e) {
            throw new HubSpotException(HubSpotException.Kind.CLIENT, 0, message);
        }
    }

    private String send(String method, String path, Map<String, String> query, String body) {
        StringBuilder url = new StringBuilder(baseUrl).append(path);
        if (query != null) {
            String q = query.entrySet().stream().filter(e -> e.getValue() != null && !e.getValue().isEmpty())
                    .map(e -> URLEncoder.encode(e.getKey(), StandardCharsets.UTF_8) + "=" + URLEncoder.encode(e.getValue(), StandardCharsets.UTF_8))
                    .collect(Collectors.joining("&"));
            if (!q.isEmpty()) url.append('?').append(q);
        }
        for (int attempt = 0; ; attempt++) {
            HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(url.toString()))
                    .timeout(Duration.ofSeconds(60))
                    .header("Authorization", "Bearer " + token)
                    .header("Accept", "application/json");
            if (body != null) b.header("Content-Type", "application/json");
            b.method(method, body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body));
            HttpResponse<String> resp;
            try {
                resp = http.send(b.build(), HttpResponse.BodyHandlers.ofString());
            } catch (IOException e) {
                throw new HubSpotException(HubSpotException.Kind.IO, "HubSpot " + method + " failed: " + e.getClass().getSimpleName(), e);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new HubSpotException(HubSpotException.Kind.IO, "HubSpot " + method + " interrupted", e);
            }
            int s = resp.statusCode();
            if (s == 429 && attempt == 0) {
                long wait = resp.headers().firstValue("Retry-After").map(HubSpotClient::seconds).orElse(1L) * 1000;
                if (wait <= maxRetryWaitMillis) {
                    try { Thread.sleep(wait); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
                    continue;
                }
            }
            if (s < 200 || s >= 300) {
                // The body is deliberately not echoed: it can contain request details.
                throw new HubSpotException(HubSpotException.kindFor(s), s, "HubSpot " + method + " " + path.replaceAll("/[0-9]+$", "/{id}") + " returned HTTP " + s);
            }
            return resp.statusCode() == 204 ? "{}" : resp.body();
        }
    }

    private static long seconds(String v) {
        try { return Math.max(0, Long.parseLong(v.trim())); } catch (NumberFormatException e) { return 1; }
    }
}

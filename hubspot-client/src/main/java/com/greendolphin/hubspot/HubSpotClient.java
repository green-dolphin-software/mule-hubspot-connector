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
        String b = baseUrl == null || baseUrl.isBlank() ? DEFAULT_BASE_URL : baseUrl;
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
        return send("POST", "/crm/v3/objects/" + type(objectType) + "/search", null, searchBodyJson);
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
        if (path == null || !path.startsWith("/") || path.contains("..") || path.contains("?") && path.indexOf('?') != path.lastIndexOf('?')) {
            throw new HubSpotException(HubSpotException.Kind.CLIENT, 0, "Invalid path");
        }
        String m = method == null ? "" : method.toUpperCase(java.util.Locale.ROOT);
        if (!java.util.Set.of("GET", "POST", "PATCH", "PUT", "DELETE").contains(m)) {
            throw new HubSpotException(HubSpotException.Kind.CLIENT, 0, "Invalid method");
        }
        return send(m, path, null, bodyJson);
    }

    private static String type(String t) {
        if (t == null || !OBJECT_TYPE.matcher(t).matches()) {
            throw new HubSpotException(HubSpotException.Kind.CLIENT, 0, "Invalid object type");
        }
        return t;
    }

    private static String id(String i) {
        if (i == null || !OBJECT_ID.matcher(i).matches()) {
            throw new HubSpotException(HubSpotException.Kind.CLIENT, 0, "Invalid object id");
        }
        return URLEncoder.encode(i, StandardCharsets.UTF_8);
    }

    private static String object(String json) {
        String t = json == null ? "" : json.strip();
        if (!t.startsWith("{") || !t.endsWith("}")) {
            throw new HubSpotException(HubSpotException.Kind.CLIENT, 0, "Properties must be a JSON object");
        }
        return t;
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

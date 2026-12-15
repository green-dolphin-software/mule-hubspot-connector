package com.greendolphin.hubspot;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Real HubSpot test against a developer test account. Runs only when GD_HS_TOKEN (an access token for that account)
 * is set in the environment; otherwise it is skipped. The token is never printed. Records it creates are archived.
 */
class HubSpotLiveIT {
    private HubSpotClient live() {
        String t = System.getenv("GD_HS_TOKEN");
        Assumptions.assumeTrue(t != null && !t.isBlank(), "no live HubSpot token");
        return new HubSpotClient(HubSpotClient.DEFAULT_BASE_URL, t);
    }

    private static String field(String json, String name) {
        int i = json.indexOf("\"" + name + "\":\"");
        if (i < 0) return null;
        int s = i + name.length() + 4;
        return json.substring(s, json.indexOf('"', s));
    }

    @Test
    void listContactsPage() {
        HubSpotClient c = live();
        assertTrue(c.list("contacts", 2, null, "email,firstname", null).contains("\"results\""));
    }

    /** Needs a token with crm.objects.contacts.write (a service key in the test account). Skips on 403. */
    @Test
    void contactCreateUpdateSearchDeleteRoundTrip() {
        HubSpotClient c = live();
        String email = "gd-mule-test-" + System.currentTimeMillis() + "@example.com";
        String created;
        try {
            created = c.create("contacts", "{\"email\":\"" + email + "\",\"firstname\":\"GDMule\"}");
        } catch (HubSpotException e) {
            Assumptions.assumeFalse(e.status() == 403, "token has no contacts write scope");
            throw e;
        }
        String id = field(created, "id");
        assertNotNull(id);
        try {
            assertTrue(c.update("contacts", id, "{\"firstname\":\"GDMuleUpdated\"}").contains("GDMuleUpdated"));
            assertTrue(c.get("contacts", id, "firstname,email").contains(email));
            assertTrue(c.search("contacts", "{\"filterGroups\":[{\"filters\":[{\"propertyName\":\"email\",\"operator\":\"EQ\",\"value\":\"" + email + "\"}]}],\"limit\":1}").contains(id));
        } finally {
            assertEquals("{}", c.delete("contacts", id));
        }
    }

    /** Name of a custom object in the test account. The CLI-issued test token can write custom objects but not contacts. */
    private static final String TYPE = "gd_mule_test";

    private String ensureSchema(HubSpotClient c) {
        String listed = c.raw("GET", "/crm/v3/schemas", null);
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("\"fullyQualifiedName\":\"(p\\d+_" + TYPE + ")\"").matcher(listed);
        if (m.find()) return m.group(1);
        String body = "{\"name\":\"" + TYPE + "\",\"labels\":{\"singular\":\"GD Mule test\",\"plural\":\"GD Mule tests\"},"
                + "\"primaryDisplayProperty\":\"label\",\"requiredProperties\":[\"label\"],\"properties\":["
                + "{\"name\":\"label\",\"label\":\"Label\",\"type\":\"string\",\"fieldType\":\"text\"}],\"associatedObjects\":[]}";
        return field(c.raw("POST", "/crm/v3/schemas", body), "fullyQualifiedName");
    }

    @Test
    void createSearchUpdateGetDeleteRoundTripOnACustomObject() throws Exception {
        HubSpotClient c = live();
        String type = ensureSchema(c);
        assertNotNull(type);
        String label = "gd-test-" + System.currentTimeMillis();
        String id = field(c.create(type, "{\"label\":\"" + label + "\"}"), "id");
        assertNotNull(id);
        try {
            assertEquals(id, field(c.get(type, id, "label"), "id"));
            assertTrue(c.update(type, id, "{\"label\":\"" + label + "-2\"}").contains(label + "-2"));
            assertTrue(c.list(type, 5, null, "label", null).contains("\"results\""));
            String body = "{\"filterGroups\":[{\"filters\":[{\"propertyName\":\"label\",\"operator\":\"EQ\",\"value\":\"" + label + "-2\"}]}],\"limit\":1}";
            String found = "";
            for (int i = 0; i < 10 && !found.contains(id); i++) {   // the search index is eventually consistent
                Thread.sleep(2000);
                found = c.search(type, body);
            }
            assertTrue(found.contains(id), "created record should be searchable");
        } finally {
            c.delete(type, id);
        }
        HubSpotException e = assertThrows(HubSpotException.class, () -> c.get(type, id, null));
        assertEquals(HubSpotException.Kind.NOT_FOUND, e.kind());
    }

    @Test
    void badTokenIsAnAuthError() {
        HubSpotException e = assertThrows(HubSpotException.class,
                () -> new HubSpotClient(HubSpotClient.DEFAULT_BASE_URL, "pat-na1-TEST-NOT-A-TOKEN").list("contacts", 1, null, null, null));
        assertEquals(HubSpotException.Kind.AUTH, e.kind());
    }
}

package ai.greendolphin.hubspot.internal;

import com.greendolphin.hubspot.HubSpotClient;

/** Holds the HubSpot client for one connection. */
public final class HubSpotConnection {
    private final HubSpotClient client;

    public HubSpotConnection(HubSpotClient client) {
        this.client = client;
    }

    public HubSpotClient client() {
        return client;
    }
}

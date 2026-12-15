package ai.greendolphin.hubspot.internal;

import com.greendolphin.hubspot.HubSpotClient;
import com.greendolphin.hubspot.HubSpotException;
import org.mule.sdk.api.annotation.Alias;
import org.mule.sdk.api.annotation.param.Optional;
import org.mule.sdk.api.annotation.param.Parameter;
import org.mule.sdk.api.annotation.param.display.DisplayName;
import org.mule.sdk.api.annotation.semantics.security.Password;
import org.mule.sdk.api.connectivity.CachedConnectionProvider;
import org.mule.sdk.api.connectivity.ConnectionValidationResult;

/** Access-token connection (private app token or OAuth access token). By Green Dolphin Software. */
@Alias("access-token")
@DisplayName("Access token")
public class HubSpotConnectionProvider implements CachedConnectionProvider<HubSpotConnection> {

    @Parameter
    @Password
    @DisplayName("Access token")
    private String accessToken;

    @Parameter
    @Optional(defaultValue = "https://api.hubapi.com")
    private String baseUrl;

    @Override
    public HubSpotConnection connect() {
        return new HubSpotConnection(new HubSpotClient(baseUrl, accessToken));
    }

    @Override
    public void disconnect(HubSpotConnection connection) {
        // nothing to close
    }

    @Override
    public ConnectionValidationResult validate(HubSpotConnection connection) {
        try {
            connection.client().list("contacts", 1, null, null, null);
            return ConnectionValidationResult.success();
        } catch (HubSpotException e) {
            return ConnectionValidationResult.failure("HubSpot check failed (HTTP " + e.status() + ")", e);
        }
    }
}

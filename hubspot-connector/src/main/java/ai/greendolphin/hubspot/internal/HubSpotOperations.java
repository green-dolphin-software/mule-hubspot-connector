package ai.greendolphin.hubspot.internal;

import com.greendolphin.hubspot.HubSpotException;
import org.mule.sdk.api.annotation.error.Throws;
import org.mule.sdk.api.annotation.param.Connection;
import org.mule.sdk.api.annotation.param.MediaType;
import org.mule.sdk.api.annotation.param.Optional;
import org.mule.sdk.api.annotation.param.display.DisplayName;
import org.mule.sdk.api.annotation.param.display.Summary;
import org.mule.sdk.api.exception.ModuleException;

import java.util.function.Supplier;

/** CRM v3 object operations. Each returns HubSpot's JSON. */
public class HubSpotOperations {

    @DisplayName("List objects")
    @Summary("One page. Use the 'after' value from paging.next.after of the previous page for the next page.")
    @Throws(HubSpotErrors.class)
    @MediaType(MediaType.APPLICATION_JSON)
    public String listObjects(@Connection HubSpotConnection c, String objectType, @Optional Integer limit,
            @Optional String after, @Optional String properties) {
        return call(() -> c.client().list(objectType, limit, after, properties, null));
    }

    @DisplayName("Get object")
    @Throws(HubSpotErrors.class)
    @MediaType(MediaType.APPLICATION_JSON)
    public String getObject(@Connection HubSpotConnection c, String objectType, String objectId, @Optional String properties) {
        return call(() -> c.client().get(objectType, objectId, properties));
    }

    @DisplayName("Search objects")
    @Summary("Body is HubSpot's search JSON (filterGroups, query, properties, limit, after, sorts).")
    @Throws(HubSpotErrors.class)
    @MediaType(MediaType.APPLICATION_JSON)
    public String searchObjects(@Connection HubSpotConnection c, String objectType, String searchBody) {
        return call(() -> c.client().search(objectType, searchBody));
    }

    @DisplayName("Create object")
    @Summary("Properties is a JSON object such as {\"email\":\"a@example.com\"}.")
    @Throws(HubSpotErrors.class)
    @MediaType(MediaType.APPLICATION_JSON)
    public String createObject(@Connection HubSpotConnection c, String objectType, String properties) {
        return call(() -> c.client().create(objectType, properties));
    }

    @DisplayName("Update object")
    @Throws(HubSpotErrors.class)
    @MediaType(MediaType.APPLICATION_JSON)
    public String updateObject(@Connection HubSpotConnection c, String objectType, String objectId, String properties) {
        return call(() -> c.client().update(objectType, objectId, properties));
    }

    @DisplayName("Delete (archive) object")
    @Throws(HubSpotErrors.class)
    @MediaType(MediaType.APPLICATION_JSON)
    public String deleteObject(@Connection HubSpotConnection c, String objectType, String objectId) {
        return call(() -> c.client().delete(objectType, objectId));
    }

    private static String call(Supplier<String> op) {
        try {
            return op.get();
        } catch (HubSpotException e) {
            HubSpotError type;
            switch (e.kind()) {
                case AUTH: type = HubSpotError.AUTH; break;
                case RATE_LIMIT: type = HubSpotError.RATE_LIMIT; break;
                case NOT_FOUND: type = HubSpotError.NOT_FOUND; break;
                case CLIENT: type = HubSpotError.CLIENT; break;
                case SERVER: type = HubSpotError.SERVER; break;
                default: type = HubSpotError.CONNECTIVITY;
            }
            throw new ModuleException(e.getMessage(), type, e);
        }
    }
}

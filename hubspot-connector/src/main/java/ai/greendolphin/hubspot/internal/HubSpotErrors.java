package ai.greendolphin.hubspot.internal;

import org.mule.sdk.api.annotation.error.ErrorTypeProvider;
import org.mule.sdk.api.error.ErrorTypeDefinition;

import java.util.HashSet;
import java.util.Set;

/** Errors every HubSpot operation can raise. */
public class HubSpotErrors implements ErrorTypeProvider {
    @Override
    public Set<ErrorTypeDefinition> getErrorTypes() {
        Set<ErrorTypeDefinition> s = new HashSet<>();
        for (HubSpotError e : HubSpotError.values()) s.add(e);
        return s;
    }
}

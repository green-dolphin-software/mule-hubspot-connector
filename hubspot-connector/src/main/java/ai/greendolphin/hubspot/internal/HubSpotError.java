package ai.greendolphin.hubspot.internal;

import org.mule.sdk.api.error.ErrorTypeDefinition;

import java.util.Optional;

/** HUBSPOT:AUTH, RATE_LIMIT, NOT_FOUND, CLIENT, SERVER, CONNECTIVITY. */
public enum HubSpotError implements ErrorTypeDefinition<HubSpotError> {
    AUTH, RATE_LIMIT, NOT_FOUND, CLIENT, SERVER, CONNECTIVITY;

    @Override
    public Optional<ErrorTypeDefinition<? extends Enum<?>>> getParent() {
        return Optional.empty();
    }
}

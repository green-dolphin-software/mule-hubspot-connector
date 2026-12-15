package ai.greendolphin.hubspot.internal;

import org.mule.sdk.api.annotation.Operations;
import org.mule.sdk.api.annotation.connectivity.ConnectionProviders;

/** Global configuration: one HubSpot connection plus the operations. */
@Operations(HubSpotOperations.class)
@ConnectionProviders(HubSpotConnectionProvider.class)
public class HubSpotConfiguration {
}

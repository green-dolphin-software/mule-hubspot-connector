package ai.greendolphin.hubspot.internal;

import org.mule.sdk.api.annotation.Configurations;
import org.mule.sdk.api.annotation.Extension;
import org.mule.sdk.api.annotation.JavaVersionSupport;
import org.mule.sdk.api.annotation.dsl.xml.Xml;
import org.mule.sdk.api.annotation.error.ErrorTypes;
import org.mule.sdk.api.meta.JavaVersion;

/** HubSpot for Mule 4, by Green Dolphin Software. */
@JavaVersionSupport({JavaVersion.JAVA_17})
@Xml(prefix = "hubspot")
@Extension(name = "HubSpot")
@Configurations(HubSpotConfiguration.class)
@ErrorTypes(HubSpotError.class)
public class HubSpotExtension {
}

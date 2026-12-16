# HubSpot for Mule 4

A free Mule 4 connector module for the HubSpot CRM API: list, get, search, create, update and delete (archive) records of any object type, by Green Dolphin Software.

We found no general Mule 4 HubSpot connector on Exchange (searched 2026-12-14). MuleSoft has a HubSpot connector for Composer, and CData sells a driver. This module is for Mule 4.6 or later (Java 17). Not affiliated with or endorsed by HubSpot or MuleSoft.

## Install

Download `mule-hubspot-connector-0.1.1-mule-plugin.jar` and `mule-hubspot-connector-0.1.1.pom` from the release and put them in your local Maven repository (the client code is packed inside the jar):

```
mvn install:install-file -Dfile=mule-hubspot-connector-0.1.1-mule-plugin.jar -DpomFile=mule-hubspot-connector-0.1.1.pom -Dclassifier=mule-plugin -Dpackaging=jar
```

Then add it to your Mule app's `pom.xml`:

```xml
<dependency>
  <groupId>ai.greendolphin.connectors</groupId>
  <artifactId>mule-hubspot-connector</artifactId>
  <version>0.1.1</version>
  <classifier>mule-plugin</classifier>
</dependency>
```

**Time limit:** each request is limited to 60 seconds, including reading the reply, and then fails with `HUBSPOT:CONNECTIVITY`. The limit applies separately to the one retry after a 429, so an operation that is retried can take up to about 130 seconds. A create, update or delete that times out may still have been made.

The connector's parent is not in Maven Central: add `https://repository.mulesoft.org/releases/` as a repository and as a plugin repository in your Maven `settings.xml`.

## Operations

| Operation | HubSpot call |
|---|---|
| `hubspot:list-objects` | `GET /crm/v3/objects/{objectType}` (limit, after, properties) |
| `hubspot:get-object` | `GET /crm/v3/objects/{objectType}/{id}` |
| `hubspot:search-objects` | `POST /crm/v3/objects/{objectType}/search` (HubSpot's search JSON) |
| `hubspot:create-object` | `POST /crm/v3/objects/{objectType}` (properties as a JSON object) |
| `hubspot:update-object` | `PATCH /crm/v3/objects/{objectType}/{id}` |
| `hubspot:delete-object` | `DELETE /crm/v3/objects/{objectType}/{id}` (HubSpot archives the record) |

`objectType` is `contacts`, `companies`, `deals`, `tickets` or the name of a custom object. Results are HubSpot's JSON; page with `paging.next.after`. A 429 is retried once when HubSpot's `Retry-After` is 10 seconds or less.

Connection `hubspot:access-token-connection`: a private app access token (or an OAuth access token) and an optional base URL. Typed errors: `HUBSPOT:AUTH`, `RATE_LIMIT`, `NOT_FOUND`, `CLIENT`, `SERVER`, `CONNECTIVITY`. Error messages never contain the token, the record id or HubSpot's response text. For HTTP 400 and 409 the message adds HubSpot's error category when it is a short code (for example `CONFLICT` or `VALIDATION_ERROR`). The token is trimmed, and a missing token or one with characters other than printable ASCII is refused when connecting.

```xml
<hubspot:config name="HubSpot_Config">
  <hubspot:access-token-connection accessToken="${secure::hubspot.token}"/>
</hubspot:config>

<flow name="recentContacts">
  <hubspot:list-objects config-ref="HubSpot_Config" objectType="contacts" limit="20" properties="email,firstname"/>
</flow>
```

## How it was tested

- 19 unit tests on a local mock server: a reply that stalls halfway, verbs, bodies, validation, retry, error mapping, no leaks (message and cause chain, including bad tokens with line breaks or curly quotes), dot-only ids and types, odd paths, https-only base URL (no `?` or `#`), real JSON parsing of properties (extra fields, repeated keys, numbers such as `12345678901234567.89` and `1e400` sent as they came in), a huge `Retry-After`, record ids never shown in messages, HubSpot's error category for 400 and 409, network errors with no cause attached.
- 4 live tests against a HubSpot developer test account (service key): list contacts, a full create / update / get / search / delete round trip on contacts, the same on a custom object, and a bad token giving an auth error.
- A MUnit suite run in a real Mule 4.6 runtime against the same account (5 tests): list contacts, a contact create / update / read / archive round trip, an unknown record raises `HUBSPOT:NOT_FOUND`, a dots-only id and an invalid object type raise `HUBSPOT:CLIENT`.

Safety checks: object types and ids made only of dots are rejected (no path changes), the base URL must be https (plain http only for localhost), and `properties` / `searchBody` must be one real JSON object with no repeated keys. The connection test treats a token without the contacts scope as valid (a deals-only token passes).

Build from source:

```
mvn -f hubspot-client/pom.xml install
mvn -f hubspot-connector/pom.xml install
mvn -f hubspot-example/pom.xml test        # live: set GD_HS_TOKEN in the environment first
```

Needs JDK 17 and Maven 3.9.

---
**Built by [Green Dolphin Software](https://greendolphin.ai)** - we build integrations and plugins for Salesforce, MuleSoft and the tools around them.
Need a custom plugin or an integration built? [Tell us about your project](https://greendolphin.ai/intake?utm_source=mulesoft&utm_medium=plugin&utm_campaign=mule-hubspot-connector)

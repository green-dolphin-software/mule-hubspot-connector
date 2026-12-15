# HubSpot for Mule 4

A free Mule 4 connector module for the HubSpot CRM API: list, get, search, create, update and delete (archive) records of any object type, by Green Dolphin Software.

Exchange has only an older "HubSpot Connector - Mule 3". This module is for Mule 4.6 or later (Java 17). Not affiliated with or endorsed by HubSpot or MuleSoft.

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

Connection `hubspot:access-token-connection`: a private app access token (or an OAuth access token) and an optional base URL. Typed errors: `HUBSPOT:AUTH`, `RATE_LIMIT`, `NOT_FOUND`, `CLIENT`, `SERVER`, `CONNECTIVITY`. Error messages never contain the token or HubSpot's response body.

```xml
<hubspot:config name="HubSpot_Config">
  <hubspot:access-token-connection accessToken="${secure::hubspot.token}"/>
</hubspot:config>

<flow name="recentContacts">
  <hubspot:list-objects config-ref="HubSpot_Config" objectType="contacts" limit="20" properties="email,firstname"/>
</flow>
```

## How it was tested

- 10 unit tests on a local mock server (verbs, bodies, validation, retry, error mapping, no leaks, dot-only ids and types, sneaky paths, https-only base URL, real JSON parsing of properties).
- 4 live tests against a HubSpot developer test account (service key): list contacts, a full create / update / get / search / delete round trip on contacts, the same on a custom object, and a bad token giving an auth error.
- A MUnit suite run in a real Mule 4.6 runtime against the same account (5 tests): list contacts, a contact create / update / read / archive round trip, an unknown record raises `HUBSPOT:NOT_FOUND`, a dots-only id and an invalid object type raise `HUBSPOT:CLIENT`.

Safety checks: object types and ids made only of dots are rejected (no path changes), the base URL must be https (plain http only for localhost), and `properties` / `searchBody` must be one real JSON object.

```
mvn -f hubspot-client/pom.xml install
mvn -f hubspot-connector/pom.xml install
mvn -f hubspot-example/pom.xml test        # live: set GD_HS_TOKEN in the environment first
```

Needs JDK 17 and Maven 3.9.

---
**Built by [Green Dolphin Software](https://greendolphin.ai)** - we build integrations and plugins for Salesforce, MuleSoft and the tools around them.
Need a custom plugin or an integration built? [Tell us about your project](https://greendolphin.ai/intake?utm_source=mulesoft&utm_medium=plugin&utm_campaign=mule-hubspot-connector)

# Green Dolphin connector for use with HubSpot

<img src="assets/icon.svg" alt="" width="96">

A free Mule 4 connector module for the HubSpot CRM API: list, get, search, create, update and delete (archive) records of any object type.

by Green Dolphin Software

Page: [greendolphin.ai/plugins/mule-hubspot](https://greendolphin.ai/plugins/mule-hubspot)

We found no general Mule 4 HubSpot connector on Exchange (searched 2026-12-14). MuleSoft has a HubSpot connector for Composer, and CData sells a driver. This connector is independent of HubSpot, Inc. and MuleSoft and is not endorsed by either; HubSpot is a trademark of HubSpot, Inc.

## What it does

- **Does:** reads and writes HubSpot CRM v3 objects (contacts, companies, deals, tickets or a custom object by name) from a Mule flow. Every operation returns HubSpot's JSON.
- **For:** Mule developers who need HubSpot records in an integration.
- **Needs:** Mule 4.6 or later (Java 17), and a HubSpot service key (or an OAuth access token). Tokens of existing legacy private apps keep working.
- **Does not:** associations, batch endpoints, webhooks, or an OAuth authorization-code connection (planned for later). It cannot list archived records.

## Install

Download `mule-hubspot-connector-0.1.3-mule-plugin.jar` and `mule-hubspot-connector-0.1.3.pom` from the [release](https://github.com/green-dolphin-software/mule-hubspot-connector/releases/latest) and put them in your local Maven repository (the client code is packed inside the jar):

```
mvn install:install-file -Dfile=mule-hubspot-connector-0.1.3-mule-plugin.jar -DpomFile=mule-hubspot-connector-0.1.3.pom -Dclassifier=mule-plugin -Dpackaging=jar
```

Then add it to your Mule app's `pom.xml`:

```xml
<dependency>
  <groupId>ai.greendolphin.connectors</groupId>
  <artifactId>mule-hubspot-connector</artifactId>
  <version>0.1.3</version>
  <classifier>mule-plugin</classifier>
</dependency>
```

**Time limit:** each request is limited to 60 seconds, including reading the reply, and then fails with `HUBSPOT:CONNECTIVITY`. The limit applies separately to the one retry after a 429, so an operation that is retried can take up to about 130 seconds. A create, update or delete that times out may still have been made.

The connector's parent is not in Maven Central: add `https://repository.mulesoft.org/releases/` as a repository and as a plugin repository in your Maven `settings.xml`.

## Setup

Add a config with the `hubspot:access-token-connection`:

| Field | Required | Meaning |
|---|---|---|
| `accessToken` | yes | HubSpot service key, the access token of an existing legacy private app, or an OAuth access token. Sent as a Bearer token on every call. It is trimmed; a missing token, or one with characters other than printable ASCII, is refused when connecting. |
| `baseUrl` | no, default `https://api.hubapi.com` | HubSpot API address. Must be https (plain http only for localhost testing), with no `?` or `#`. |

Where to get the token: since October 26, 2026 HubSpot no longer allows creating new legacy private apps, so new users need a service key. In HubSpot go to Development, then Keys, then Service keys, then Create service key (you need to be a super admin or have the Developer tools access permission), add the scopes you need and copy the key. Tokens of existing private apps keep working (Development, then Legacy apps). Keep it in secure properties or an environment variable, never in the XML or in source control.

Scopes: the token needs the HubSpot CRM scopes for the object types and actions you use, for example `crm.objects.contacts.read` to list, get and search contacts and `crm.objects.contacts.write` to create, update and archive them (same pattern for companies, deals and so on). The smallest set is read for read-only flows, plus write only if you create, update or delete. The connection test accepts a token without the contacts scope (a deals-only token passes).

## Operations

All operations take `objectType` (`contacts`, `companies`, `deals`, `tickets` or a custom object name: 1 to 64 letters, digits, `_`, `.` or `-`, not only dots). `objectId` is 1 to 128 letters, digits, `_`, `.`, `@` or `-`, not only dots. Each operation returns HubSpot's JSON as the payload.

### `hubspot:list-objects` (`GET /crm/v3/objects/{objectType}`)

| Input | Type | Required | Notes |
|---|---|---|---|
| `objectType` | string | yes | |
| `limit` | integer | no | Page size; HubSpot's own maximum applies |
| `after` | string | no | Cursor from `paging.next.after` of the previous page |
| `properties` | string | no | Comma-separated property names to return |

Output (one page, shortened example): `{"results":[{"id":"101","properties":{"email":"a@example.com","firstname":"Ann"}}],"paging":{"next":{"after":"102"}}}`. `paging` is absent on the last page. Real replies also carry `createdAt`, `updatedAt` and `archived` on each record.

### `hubspot:get-object` (`GET /crm/v3/objects/{objectType}/{id}`)

Inputs: `objectType`, `objectId` (required), `properties` (optional, comma-separated). Output (shortened example): `{"id":"101","properties":{"email":"a@example.com"}}`; real replies also carry `createdAt`, `updatedAt` and `archived`.

### `hubspot:search-objects` (`POST /crm/v3/objects/{objectType}/search`)

Inputs: `objectType` and `searchBody` (both required). `searchBody` is HubSpot's search JSON (`filterGroups`, `query`, `properties`, `limit`, `after`, `sorts`). It must be one JSON object with no repeated keys. Output (shortened example; records also carry `createdAt`, `updatedAt` and `archived`): `{"total":1,"results":[{"id":"101","properties":{...}}]}`.

### `hubspot:create-object` (`POST /crm/v3/objects/{objectType}`)

Inputs: `objectType` and `properties` (both required). `properties` is a JSON object such as `{"email":"a@example.com"}`; the connector wraps it as `{"properties":...}`. Numbers are sent exactly as given. Output: the new record (shortened example: `{"id":"101","properties":{...}}`; real replies also carry `createdAt`, `updatedAt` and `archived`).

### `hubspot:update-object` (`PATCH /crm/v3/objects/{objectType}/{id}`)

Inputs: `objectType`, `objectId`, `properties` (all required; same JSON rules as create). Output: the updated record.

### `hubspot:delete-object` (`DELETE /crm/v3/objects/{objectType}/{id}`)

Inputs: `objectType`, `objectId` (required). HubSpot archives the record (it can be restored within 90 days). Output: `{}` (HubSpot answers 204 with no body).

## Example

```xml
<hubspot:config name="HubSpot_Config">
  <hubspot:access-token-connection accessToken="${secure::hubspot.token}"/>
</hubspot:config>

<flow name="contactRoundTrip">
  <hubspot:create-object config-ref="HubSpot_Config" objectType="contacts"
      properties="#[write({email: 'test@example.com', firstname: 'Test'}, 'application/json')]"/>
  <set-variable variableName="id" value="#[payload.id]"/>
  <hubspot:update-object config-ref="HubSpot_Config" objectType="contacts" objectId="#[vars.id]"
      properties="#[write({firstname: 'Updated'}, 'application/json')]"/>
  <hubspot:get-object config-ref="HubSpot_Config" objectType="contacts" objectId="#[vars.id]" properties="firstname,email"/>
  <hubspot:delete-object config-ref="HubSpot_Config" objectType="contacts" objectId="#[vars.id]"/>
</flow>

<flow name="recentContacts">
  <hubspot:list-objects config-ref="HubSpot_Config" objectType="contacts" limit="20" properties="email,firstname"/>
</flow>
```

## Errors and fixes

| Error | Cause | What to do |
|---|---|---|
| `HUBSPOT:AUTH` | HTTP 401 or 403: token wrong, expired or missing a scope | Check the token and add the missing scope to the service key (or legacy private app) |
| `HUBSPOT:RATE_LIMIT` | HTTP 429 (after the one retry, or Retry-After over 10 s) | Slow down and retry later |
| `HUBSPOT:NOT_FOUND` | HTTP 404: unknown record or object type | Check the id and object type |
| `HUBSPOT:CLIENT` | Other 4xx (for example 400 or 409), or input refused before sending: bad object type or id, properties or search body not one JSON object, bad token characters, bad base URL | Fix the input. For 400 and 409 the message adds HubSpot's category when it is a short code (such as `VALIDATION_ERROR` or `CONFLICT`) |
| `HUBSPOT:SERVER` | HTTP 5xx from HubSpot | Retry later |
| `HUBSPOT:CONNECTIVITY` | Network failure, or the call took over 60 seconds | Check the network; a timed-out create, update or delete may still have been made, so check before repeating |

Error messages never contain the token, the record id or HubSpot's response text.

## Limits and privacy

- Each request is limited to 60 seconds, including reading the reply, then fails with `HUBSPOT:CONNECTIVITY`. Connecting has a 10 second limit.
- A 429 is retried once when HubSpot's `Retry-After` is 10 seconds or less (1 second if the header is missing). The limit applies separately to the retry, so a retried operation can take up to about 130 seconds.
- Page size and rate limits are HubSpot's; the connector adds none of its own.
- Privacy: the connector sends your token and request data only to the base URL (HubSpot by default). It stores nothing and has no telemetry.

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

## Versions and support

- 0.1.3: current release (see Install). Display name is now "Green Dolphin connector for use with HubSpot", as HubSpot's trademark rules ask. Nothing else changes: same Maven coordinates, same `hubspot:` prefix, same operations and error codes.
- 0.1.2: Our own icon now shows inside the connector file (Studio and the Mule tools), and the connector file carries full project details (description, MIT licence, authors, source link). No change to what the operations do.
- 0.1.1: fixes a bug where a call could hang when the reply stalled halfway; each call is now limited to 60 seconds.
- 0.1.0: do not use (it has the hang bug above).
- Support: https://greendolphin.ai/contact

License: MIT, Copyright (c) 2026 Green Dolphin Software.

---
**Built by [Green Dolphin Software](https://greendolphin.ai)** - we build integrations and plugins for Salesforce, MuleSoft and the tools around them.
Need a custom plugin or an integration built? [Tell us about your project](https://greendolphin.ai/intake?utm_source=mulesoft&utm_medium=plugin&utm_campaign=mule-hubspot-connector)

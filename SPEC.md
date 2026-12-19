# SPEC - Green Dolphin connector for use with HubSpot (Mule 4, by Green Dolphin Software)

Why: Exchange has only "HubSpot Connector - Mule 3"; no Mule 4 HubSpot connector and none in docs.mulesoft.com/llms.txt (checked 2026-12-14). MuleSoft Composer has its own internal HubSpot connector (not a general Exchange asset).

## v1 scope (CRM objects API v3)
`list-objects`, `get-object`, `search-objects`, `create-object`, `update-object` for any object type (contacts, companies, deals, tickets, custom objects by name).
Connection: Bearer access token (private app token or OAuth access token) + base URL (default https://api.hubapi.com).
Typed errors HUBSPOT:AUTH, RATE_LIMIT, NOT_FOUND, CLIENT, SERVER, CONNECTIVITY.

## Testing
Unit tests on a local mock server; live tests against Green Dolphin's own HubSpot developer test account (env var GD_HS_TOKEN, never committed); MUnit run in a real Mule runtime against the same account.

## Later
Associations, batch endpoints, webhooks, OAuth authorization-code connection.

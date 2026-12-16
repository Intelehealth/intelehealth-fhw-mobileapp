# 0003. Two transports behind one API: direct and gateway

- Status: Accepted
- Date: 2026-12-09

## Context
Patient-facing apps call the CMS with a principal token from the OTP flow.
Health-worker apps need functions that require an API key, and the key and secret
must never ship inside an APK.

## Decision
`DirectTransport` calls the CMS with the principal token. `GatewayTransport` calls the
fiduciary's backend with the app's own session; the backend adds `X-API-Key` and
`X-API-Secret`. The host app picks `AuthMode.Principal` or `AuthMode.Gateway` at init;
feature code never knows which is in use.

## Consequences
- The FHW app uses gateway mode, so the backend must provide the gateway endpoint.
- Which functions accept a principal token is still an open question for the CMS team.

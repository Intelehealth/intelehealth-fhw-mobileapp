# 0006. Legally significant writes go through an offline outbox

- Status: Accepted
- Date: 2026-12-09

## Context
Health workers often register patients offline. Consent must carry the time the person
decided, not the time it synced, and assisted consent exists before the patient has an
OpenMRS ID.

## Decision
`record_consent`, `withdraw_consent` and `record_parent_consent` are written to an
encrypted local outbox first, with `timestamp_updated` set to the decision time.
`SyncEngine` (WorkManager) sends them in order per principal with backoff. Items without
a principal stay parked until `bindPatient(openmrsId)`. Local evidence is deleted only
after both S3 and CMS sync and `confirmLinked(consentId)`.

## Consequences
- The app shows each item as Pending, Synced or Failed.
- Safe retries need an idempotency key from the CMS; treating 409 as "already synced"
  is unsafe until that exists (open question).

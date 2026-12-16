# Security review (Phase 8)

Checked against the architecture doc's "Security, privacy and compliance" table, 11 Dec 2026.

| Area | Rule in the doc | Status |
|---|---|---|
| API key | Key and secret never in the APK; API-key calls only through the gateway | Met. No key or secret anywhere in the SDK or the FHW plugin; `GatewayTransport` sends only the host app's session headers. |
| Credentials | Principal token only on the device, Keystore-backed, cleared on 401 and sign-out | Met (`DefaultAuthManager`, `KeystoreSecureStore`). |
| Transport | TLS only; certificate pins per environment, in config so they rotate without a release | Met. HTTPS required at init by the DPDP pack; pins from `security.certificatePins.<host>` in config, checked for the `sha256/` form and a valid host name. Signed config carries `configVersion` and an older one is refused (no replay). Bootstrap pin for the first config fetch is open (review note from the doc). |
| Local data | Room on SQLCipher, key in Keystore; cached records expire per RetentionPolicy | Met. Expiry added in Phase 8 (`RoomLocalCache`); DPDP sets no limit until legal counsel answers L1. An unreadable stored value is kept, not deleted; the database is rebuilt empty only when it can never be opened: SQLCipher reports a wrong key, or the key is missing or unreadable on 3 starts in a row. Any other error (disk full, I/O, a failed migration, a passing Keystore failure) fails that start and keeps the data. Queued writes are lost only on a rebuild; evidence files never are. |
| Logs | No user_id, OTP, token, request or response body; audit has function, status and latency only | Met. SDK logs only config warnings; FHW plugin logs error types, never patient data. |
| Erasure on device | Erasure or global erasure wipes the principal's cache and outbox | Met (`erasePrincipalLocally`, used by rights and wallet). Since the branch review: also each module's vault files (`CmsModule.onPrincipalErased`; consent deletes the patient's sessions and evidence), the token when it is the signed-in principal, and the content of sent outbox items; the cache drops late writes for an erased principal. |
| Shared devices | Gateway cache keyed per principal and cleared when the visit closes | Met in the SDK: per-principal keys, and `IntelehealthCms.clearCachedData(principal)` added in Phase 8. The FHW app keeps no per-patient cache today (consent writes go to the outbox), so it does not call it yet. |
| OTP lockout | 429 shown as a lockout; no retry into the lock | Met (core refuses calls until the lock ends). |
| Error text | Server message never reaches the UI | Met. Screens and the sample show `cms.messages.forError`. |
| Data residency | Refuse a base URL outside the pack's allowed hosts at init | **Partly.** The SDK refuses a declared region the pack does not allow and any non-HTTPS URL, but does not check the host itself. Needs the list of allowed hosts (B26). |
| Code integrity | R8 consumer rules per module; optional Play Integrity token to the gateway | R8: core keeps every module factory, SQLCipher and the sync worker; the FHW plugin is kept by `features/consent-api` rules. The minified release build of the FHW app succeeds (14 Dec 2026); running it on a phone is still to do. Play Integrity not added (P18). |
| Audio and order photos | Encrypted in app-private storage, SHA-256, never in shared storage | Met (`FileVault`, `cms-evidence`; photo is the camera preview, P11). Photos are JPEG with EXIF (GPS), XMP and comments removed (also between progressive scans), and anything after the image dropped; once released only a marker (id, kind, time, state) is kept. |

## Still to do before 1.0.0

1. Install the minified release on a phone and register a patient with audio consent, to confirm R8 at runtime.
2. Answer B26 and add the host check; decide P18.
3. Bootstrap certificate pin for the first remote-config fetch.

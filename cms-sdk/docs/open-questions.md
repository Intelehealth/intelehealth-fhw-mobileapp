# Open questions

Questions the SDK cannot settle on its own. We are building ahead with the
assumptions noted below; **revisit this list before the 1.0 release** and update the
code wherever an answer differs from the assumption.

Sources: *CMP Android SDK — Architecture Design* (7 Dec 2026, "Open questions"),
*Audio Consent Capture Workflow* (25 Nov 2026), *DPR Consent Withdrawal FRD v0.1*
(24 Nov 2026), and our reviews of them.

## Backend / CMS team

| # | Question | Source | Blocks | Assumption meanwhile |
|---|---|---|---|---|
| B1 | Exact function paths, scopes and allowed caller types (some paths are inferred) | Arch doc | Phase 4 DTOs | Paths follow `/api/v1/{category}/{service}/{func}` |
| B2 | Response schemas are not in the docs yet | Arch doc | Phase 4 DTOs | — |
| B3 | Are `create_` / `record_` calls safe to repeat? No idempotency key is defined; 409 is documented only for duplicate identifiers | Arch doc + review | Phase 3 outbox | Outbox sends a client-generated ID; 409 is **not** treated as "synced" until confirmed |
| B4 | Token lifetime and refresh: does the principal re-enter an OTP when the token expires? | Arch doc | Phase 3 auth | 401 clears the token and asks for OTP again |
| B5 | Which functions accept a principal token and which need an API key (gateway)? | Arch doc | Phase 3 transports | FHW app uses gateway mode for everything |
| B6 | Does the CMS server offer a signed config endpoint, or does each fiduciary host one? | Arch doc | Phase 3 config | Fiduciary hosts it; SDK verifies a signature |
| B7 | Where does `upload_url` live (Intelehealth server or EMR middleware), and what expiry do pre-signed URLs have? | Arch doc | Phase 5 evidence | `POST {gateway}/api/v1/evidence/uploads/upload_url` with `object_key`, `content_type`, `content_length`, `checksum_sha256`; response `{"upload_url": "https://...", "headers": {...}}`; URL requested just before each upload (`EvidenceUploadHandler`) |
| B8 | Should the CMS consent record carry the audio's S3 key and SHA-256, or is the OpenMRS link the only tie? | Arch doc | Phase 5 consent | OpenMRS link only |
| B9 | `record_parent_consent`: `EXISTING_ACCOUNT` (example) or `KYC_PROVIDER` (note)? `guardian_principal_id` is filled with a name, not an ID | Arch doc + workflow | Phase 5 consent | `KYC_PROVIDER`; name as stated in the workflow |
| B10 | `record_consent` body in the workflow has more fields than the public guide (`consent_mechanism`, `jurisdiction`, `policy_version`, ...) | Arch doc | Phase 4 DTOs | Follow the OpenAPI schema once available |
| B11 | Exact `language_selected` codes for the 22 Eighth Schedule languages (e.g. Konkani `kok` or `gom`, Manipuri `mni`) | Phase 2 build | Phase 2 pack | ISO 639-1 where it exists, else ISO 639-2/3 (see `DpdpLanguagePolicy`) |
| B12 | The 72-hour "consent not linked to a patient" server flag can never fire, because uploads happen only after the OpenMRS ID exists | Workflow review | Server design | — |
| B13 | S3 key `consent-audio-YYYY-MM-DD-<patient UUID>` collides for two consents on the same day (age-mismatch restart, re-consent) | Workflow review | Phase 5 evidence | Key format `{kind}-{date}-{patientUuid}-{evidenceId}` (config `evidence.s3KeyFormat`); the local evidence id, because the CMS consent id only exists after the upload |
| B14 | Value the CMS expects in `jurisdiction` on consent records | Phase 2 build | Phase 4 DTOs | `"IN"` (`DpdpIndia.apiJurisdiction`) |
| B15 | S3 only accepts the `x-amz-checksum-sha256` header if the pre-signed URL was signed for it (checksum algorithm SHA256). Will the server presign that way? | Phase 5a build | Phase 5 evidence | Yes; the SDK always sends the header, so S3 rejects a corrupted upload |
| B16 | Which time zone the `{date}` in the S3 key uses (a clip at 02:00 IST is still the previous day in UTC) | Phase 5a build | Phase 5 evidence | UTC |
| B17 | `get_active_policy` response: field names, how a purpose says it is required, and its `data_point_id` (record_consent needs one per purpose) | Phase 5b build | Phase 5 consent | `policy_id`, `policy_version`, `purposes[]` with `purpose_id`, `name`, `description`, `required`, `data_point_id`; unknown fields ignored |
| B18 | Which response field of `record_consent` / `record_parent_consent` holds the new record's id | Phase 5b build | Phase 5 consent | First of `consent_id`, `id`, `parent_consent_id`; without one, the outbox item id is the reference |
| B19 | Values for `consent_status_general` and `data_point_consents[].status` | Phase 5b build | Phase 5 consent | `GRANTED` / `PARTIAL` overall; `GRANTED` / `DENIED` per purpose |
| B20 | Gateway URL and auth for the FHW app: endpoint path, and which session header the backend accepts | Phase 6 build | Phase 6 end-to-end test | `BuildConfig.CMS_GATEWAY_URL` / `CMS_BASE_URL` are placeholders (`.invalid`), which keeps audio consent off and the old consent screen in use; the app sends `Authorization: Bearer <JWT>` |
| B21 | OpenMRS person attribute types for the consent link: "CMS Consent ID", "Consent Policy Version", "Age At Consent" | Phase 6 build | Deleting audio from phones | Names as listed; until they exist on the server, the link is not stored and the audio stays on the phone (encrypted) |
| B22 | `withdraw_consent` and `get_withdrawal_implications` bodies: purpose ids or data point ids, how "withdraw all" is sent, implications response | Phase 7a build | Withdrawal | `user_id`, `purpose_ids`, `data_point_ids`, `withdraw_all`, `reason`, `timestamp_updated`; response `implications` as strings or objects with `description` |
| B23 | Rights and grievance request/response shapes, and whether lists come as an array or wrapped (`items` / `data` / `results`) | Phase 7a build | Rights and grievances | snake_case fields as in `cms-rights/dto` and `cms-grievance/dto`; lists accepted either way |
| B24 | Notification, alert and wallet shapes: field names (`is_read`, `alert_type`, ...), the wallet `sync` path, how each action sends purposes, and the GLOBAL_ERASURE response | Phase 7b build | Notifications and wallet | As in `cms-notifications/dto` and `cms-wallet`; wallet body `{action, user_id, purpose_ids \| purpose_id, timestamp_updated}` at `/api/v1/wallet/wallet/sync` |
| B25 | Auth and directory shapes: OTP request and login bodies (is `fiduciary_id` sent, since there is no credential yet?), which field holds the token, and the fiduciary and persona list fields | Phase 4 build | Principal apps | `user_id`, `fiduciary_id`, `otp`; token from `token` or `access_token`; lists under `fiduciaries` / `personas` or a bare array |
| B26 | Which CMS and gateway hosts are allowed under DPDP data residency (the doc wants the SDK to refuse other hosts at init) | Phase 8 review | Data residency check | Region "IN" and HTTPS are checked; hosts are not |
| B27 | Is the CMS 429 OTP lockout per user_id, or per device or IP? | Branch review | Shared phones | The SDK stores one lockout for the whole phone and blocks every call until it ends, so one patient's lockout blocks the others on a shared phone. If the CMS locks per user, the SDK should keep one lockout per user_id |
| B28 | How does `record_consent` record a witnessed gesture (patient cannot speak): the `consent_mechanism` value, and the field for the witness's name? | PR review | Gesture consents | `consent_mechanism` = `WITNESSED_GESTURE` on every route, and `witness_name` (also in the parent consent's `proof_metadata`) |
| B29 | DPDP Rule 10: on the minor route, how is it shown that the parent is an adult (e.g. an age or birth year on the ID, a DigiLocker or other verified token)? | PR review | Minor consent | Only the ID type and its last 4 characters are captured; nothing shows the parent is 18 or over |
| B30 | Must the purposes be chosen before the recording, so the clip covers exactly what is ticked? Today the flow records first and the purposes are ticked after, and can be changed until Accept. | PR review | Consent flow | Unchanged; at least one purpose must now be granted |
| B31 | Who translates and reviews the consent screens (Hindi first)? The notice is offered in Hindi but every screen is English. | PR review | cms-ui | English only |
| B32 | Must an in-progress consent survive the app being killed (it would need the clip and answers stored encrypted), or is starting again acceptable? | PR review | cms-ui | Process death loses the flow and the clip; the health worker starts again |
| B33 | Align the SDK with the Room the app resolves (2.8.4): needs Kotlin/KSP newer than 2.0.0 (the 2.8 compiler fails on 2.0.0). Until then, smoke-test the SDK database on Room 2.8.4 in the app. | PR review | Build | SDK compiles with Room 2.6.1; the app runs it on 2.8.4 |

## Product

| # | Question | Source | Assumption meanwhile |
|---|---|---|---|
| P1 | Which second country is most likely, so its pack can shape the policy interfaces early? | Arch doc | Interfaces kept general; revisit at Phase 9 |
| P2 | Withdrawal from the FHW app: direct `withdraw_consent` (SDK) or a `WITHDRAWAL_REQUEST` to the DPO (FRD)? The FRD's app path assumes a patient token, but the FHW app is logged in as a health worker | Review | Both paths possible; decide before Phase 7 |
| P3 | Withdrawn consents: can they be switched back on from the DPR form (FRD CW-FR-16, CW-AC-08) when re-giving consent is out of scope? | FRD review | Not supported |
| P4 | Does `TeleconsultationConsentActivity` go away once teleconsultation is the required consent purpose? | Review | Kept until Phase 6 |
| P5 | Who picks the notice language: the health worker (workflow step 1) or the parent/guardian (section 7)? | Workflow review | Health worker selects, on the person's request |
| P6 | Route 1 supporter details: required (section 7) or only if the patient wants a supporter (section 2)? | Workflow review | Optional (`optionalDetails` in the DPDP pack) |
| P7 | "Witnessed gesture" for patients who cannot speak has no steps, fields or `consent_mechanism` value | Workflow review | Allowed by `EvidencePolicy`; capture details TBD |
| P8 | Visit-time re-consent check needs the latest policy version from EMR middleware; what happens offline? | Workflow review | Use the last cached policy version |
| P9 | Audio format: the SDK records 16 kHz mono WAV (about 32 KB/s, so a 20 s clip is about 640 KB). Is that acceptable for upload size and the playback tool, or is compressed AAC needed (about 5x smaller)? | Phase 5a build | WAV for now; AAC is a contained change in cms-evidence |
| P10 | The silence check treats a 20 ms frame as silent below about -36 dBFS. It needs a field test on real phones in noisy rooms | Phase 5a build | Fixed threshold (`SILENCE_RMS`); make it configurable if field tests need it |
| P11 | The order photo is taken with the system camera's preview image so it never touches shared storage; it may be too low-resolution to read the order. A full-size in-memory capture needs CameraX | Phase 5c build | Preview image; revisit with a field test |
| P12 | Screen labels are English only (`cms-ui/src/main/res/values/strings.xml`); translations for the 22 languages are needed | Phase 5c build | English labels; legal texts come from config per language |
| P13 | Notice and per-route script texts (`consent.notice.<lang>`, `consent.script.<route>.<lang>`) must be supplied for every allowed language | Phase 5c build | Without a notice for a language, the screen does not let the notice step finish |
| P14 | Patients registered before audio consent: take audio consent at their next visit? | Phase 6 build | Phase 6 rollout | Not asked; re-consent only for patients who gave audio consent (policy change, minor turned 18) |
| P15 | Which flavors get audio consent | Phase 6 build | Phase 6 rollout | `ida` only (`consentClientFlavors` in app/whitelabel.gradle); other flavors keep the old consent text screen |
| P16 | Dialog texts for age mismatch and re-consent are English only (app `values/strings.xml`) | Phase 6 build | Phase 6 rollout | English; add `values-hi` etc. |
| P17 | In the FHW app, does a health worker withdraw consent through the SDK (`withdraw_consent`, immediate) or raise a DPR request for the DPO (Consent Withdrawal FRD)? | Phase 7a build | Withdrawal in the app | SDK supports both; no FHW screen yet |
| P18 | Send a Play Integrity token to the gateway with assisted-app calls (optional in the doc)? Needs Play Console setup and a backend check | Phase 8 review | Not sent |

## Legal counsel

| # | Question | Source | Assumption meanwhile |
|---|---|---|---|
| L1 | Retention period for consent records, audio and order photos (also sets S3 Object Lock and local retention) | Arch doc + workflow | Not set in the pack (`RetentionPolicy` returns null) |
| L2 | Grievance response time to show users under the DPDP Rules | Phase 2 build | Not set in the pack (`GrievancePolicy.responseSlaDays` is null) |
| L3 | Is the privacy notice wording on recording the consent conversation sufficient? | Workflow | — |
| L4 | Keep the photo of the guardianship order, or only its details? | Workflow | Photo kept, as the workflow states |

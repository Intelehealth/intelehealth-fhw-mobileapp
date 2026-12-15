# Changelog

All notable changes to the CMS SDK. Format: [Keep a Changelog](https://keepachangelog.com/en/1.1.0/);
versions follow [Semantic Versioning](https://semver.org/). Every change to a public API
(`*/api/*.api`) needs an entry here; CI checks this on pull requests.

## [Unreleased]

### Fixed (branch review, 15 Dec 2026)
- Outbox items go out in the order they were queued (new `seq` column, Room migration 1 to 2);
  items queued in the same millisecond could go in random order.
- A permanent failure fails the later items queued under the same binding, so a consent record
  never goes out pointing at an audio upload that failed.
- An exception while sending fails that item only instead of stopping all syncing.
- Principal mode: an item is sent only while its own principal is signed in; others wait without
  retrying, and signing in schedules a sync.
- Discarded and erased items report `OutboxStatus.Discarded` (new) instead of `Synced`.
- A Keystore error no longer deletes the database key; the database is rebuilt only when the key
  is really gone, instead of crashing on every launch.
- A witnessed gesture is recorded without an upload; accepting with one always failed.
- `AuthManager.isGateway` (new) comes from the configured `AuthMode`; auth, wallet and evidence used
  `AuthState.Delegated`, which a 429 lockout replaced.
- `cms-java` consumer rules: `-dontwarn` for the optional feature modules, so R8 does not fail in
  apps that leave one out.
- Erasure also deletes module vault files, the signed-in token and sent item content.
- Medium findings: a second tap on Accept waits and is refused, so one consent is recorded; a
  blank `setDetail` value clears the detail (the consent screen now sends cleared fields); order
  dates must be exactly `yyyy-MM-dd`, and an expired order, an order dated in the future or an
  expiry before the order date is refused at Accept.
- The recorder's `stop()` analyses and encodes on a background thread; `cancel()` releases the
  microphone only after the read loop has ended.
- One unique sync job instead of a growing WorkManager chain: `scheduleSync(immediate = true)`
  (`syncNow`, sign-in) replaces a waiting retry, new writes keep the queued job. A drain also sends
  items queued while it runs. `syncStatus` updates on each success or error, and a clean drain
  clears the last error.
- `cms-java`: a failing stream goes to the new `CmsListener.onError` instead of crashing; calls
  made after `close()` fail at once instead of never calling back.
- The local database opens in the background, not on the main thread inside `Application.onCreate`;
  calls that need it wait for it.
- At each start, consent removes what an interrupted session left (at least a day old): evidence
  that no accepted session uses and was never queued, and parked items without a saved session.
- Grievance attachments: remote config cannot raise `grievance.maxAttachmentBytes` above 10 MB;
  downloads are checked for type and size before the base64 is decoded.
- Each module is created once even when two threads ask for it at once; config refreshes run one
  at a time, so an older download can't replace a newer config.
- Back on the "no valid consent" screen returns `NoValidConsent`, not `Cancelled`.

### Added (branch review)
- `ConsentModule.unlinkedConsents()` (and `JavaConsent.unlinkedConsents`): recorded consents whose
  link is not confirmed, because `ConsentSynced` is not kept for late listeners.
- `CmsModule.onPrincipalErased`, `CoreDependencies.eraseModuleData`, `LocalCache.erasePrincipal`,
  `FileVault.list`, `SecureStore.contains`.
- `CmsModule.cleanUp`, `EvidencePort.unqueuedEvidence`, `Outbox.parkedKeys`.

### Changed (branch review)
- `ConsentModule.discardSession` refuses only a consent the CMS has recorded; a bound but unsent
  one (e.g. after a failed upload) can now be discarded. `Outbox.discard` covers parked, pending
  and failed items.
- `cms-java`: calls that return nothing take a `CmsDoneCallback` (`onDone(error)`, null on
  success) instead of `CmsCallback<Unit>`, so Java code never sees `kotlin.Unit`.
- `ConsentModule.bindPatient` refuses to rebind a session to a different OpenMRS ID; the same ID
  again (a retry) still works.
- `NotificationsModule.notifyAlert` works only in gateway mode.
- Publishing to the Maven repository without `CMS_SIGNING_KEY` fails unless
  `-Pcms.allowUnsigned=true` is passed; `publishToMavenLocal` warns.

### Added
- Project skeleton: 18 modules from the architecture doc, `cms-bom`, convention plugins.
- Shared contracts in `cms-core`: `ModuleId`, `CmsModule`, `CmsModuleFactory`, `CoreDependencies`,
  `CmsResult`, `CmsError.Other`.
- `JurisdictionPack` with ten policies: `LanguagePolicy`, `SubstituteConsentPolicy`,
  `ConsentRoutingPolicy` (`PreScreen`, `ConsentRoute`), `EvidencePolicy`, `ConsentCapturePolicy`,
  `RightsPolicy`, `GrievancePolicy`, `IdentityPolicy`, `RetentionPolicy`, `DataResidencyPolicy`.
- `DpdpIndia` pack: English + 22 Eighth Schedule languages, under-18 parent consent, lawful
  guardians (court, RPwD authority, Local Level Committee), the five pre-screen routes
  (`DpdpConsentRoutes`), 15 s audio evidence with SHA-256, no pre-ticked consent, DPDP rights,
  in-app grievances, India-only endpoints.
- `JurisdictionPackConformanceTest` in `cms-testing`: shared checks every pack must pass.
- Core runtime (Phase 3): `IntelehealthCms.initialize {}` with `CmsBuilder`, `Environment`
  (data-residency checked at init), `AuthMode.Principal` / `AuthMode.Gateway`, `AuthState`,
  `ResolvedConfig` from five layers (pack limits cannot be loosened; host may set `ui.*` only),
  signed remote config (SHA256withECDSA), `CmsError` types and `CmsMessages`, `CmsEvent`,
  `SyncStatus`, and `@InternalCmsApi` contracts for modules (`CmsFunctionClient`, `Outbox`,
  `LocalCache`, `AuthManager`, `EventBus`). Internals: OkHttp with certificate pins, Keystore
  secure store, Room on SQLCipher, ordered per-principal outbox sync on WorkManager with the
  item id as `Idempotency-Key`, ServiceLoader module discovery.
- `CmsModuleFactory.type`; a factory and `META-INF/services` entry in each of the 9 feature modules.
- `cms-evidence` (Phase 5a): `EvidenceModule` with `AudioRecorder` (16 kHz mono, in memory),
  `ClipQuality` check (minimum length, silence ratio), `ClipPlayer`, encrypted `saveClip` /
  `savePhoto`, `recordWitnessedGesture`, `queueUpload` (S3 key from `evidence.s3KeyFormat`,
  parked until the patient is bound), `confirmLinked` and `discard`. Uploads run as an outbox
  step: pre-signed URL through the gateway, then a PUT with `x-amz-checksum-sha256`.
- Core support for module work on the device: `FileVault` (AES-256-GCM, Keystore key),
  `OutboxHandler` and `CmsFunction.local` (device-side outbox steps, kept in queue order),
  `EvidenceUploadStep`, `HttpEngine.put`, `CoreDependencies.vault` / `http`,
  `CmsModuleFactory.outboxHandlers`, `resolveConfig`.
- `cms-testing`: `TestCoreDependencies` and in-memory fakes for testing feature modules.
- `cms-policy` (Phase 5b): `PolicyModule.activePolicy()` (`get_active_policy`, cached for offline use)
  and `cachedPolicy()`. `ActivePolicy`, `Purpose` and `PurposeId` live in `cms-core` so consent can
  use them without depending on the policy module.
- `cms-consent` (Phase 5b): `ConsentModule.startAssistedSession` returns a `ConsentSession` on the
  pack's pre-screen route: language, notice, route details, evidence (clip, witnessed gesture, order
  photo), per-purpose choices (all off at first), `accept()` (refused unless every rule and every
  required purpose is met), `checkAge` (`AgeCheck.Mismatch` discards the session), `bindPatient`,
  `discard`. Accepting queues the evidence uploads, then `record_parent_consent` (guardian routes)
  and `record_consent`, all parked until the OpenMRS ID exists. `ConsentSynced` carries the CMS
  consent id; `confirmLinked` then releases the evidence. `reconsentNeeded` covers a new policy
  version and a minor turning 18.
- Fix: the SDK failed to start in the FHW app and the sample app, because both passed the config
  text to `config { bundled }`, which takes an asset file name. New `config { bundledJson }` takes
  the text; both callers use it. `IntelehealthCms.isInitialized` added; the consent screen now
  returns Cancelled instead of crashing when the SDK is not started, and the FHW app falls back
  to the old consent screen if the SDK fails to start.
- Demo gateway for phone testing: debug builds of the FHW app (switched on with
  `cmsDemoGateway=true` in gradle.properties) answer the SDK's calls on the phone, so the consent screens can be
  tested before the backend exists. Release builds never include it. See docs/testing.md.
- Security review (Phase 8): checked against the doc's security table, see docs/security.md.
  Cached reads now expire per the pack's RetentionPolicy, and
  `IntelehealthCms.clearCachedData(principal)` clears a patient's cached reads when a visit
  closes on a shared phone (queued writes are kept).
- Sample app (Phase 4): shows both modes: principal sign-in with directory, grievances and
  notifications, and gateway-mode assisted consent with the cms-ui screens. Placeholder URLs.
- Auth and directory (Phase 4): `cms-auth` (one-time-code sign-in on top of core's token store
  and 401/429 handling; refused in gateway mode) and `cms-directory` (public fiduciary and persona
  lists, cache first). `cacheThenRefresh` now takes a nullable principal for public lists.
- FHW app: audio consent stays off (old consent text screen) while `CMS_GATEWAY_URL` is the
  `.invalid` placeholder, so registration in the `ida` flavor works until the backend exists.
- Notifications, wallet and Java interop (Phase 7b): `cms-notifications` (notifications and
  alerts, cache first, mark read, acknowledge, notify), `cms-wallet` (wallet sync actions,
  gateway mode only; grant and revoke queued; global erasure wipes the phone) and `cms-java`
  (callback and listener wrappers for every feature module, results on the main thread).
  `PrincipalDataErased` moved to core as `CmsEvent.PrincipalDataErased`, emitted by both
  rights erasure and wallet global erasure (`erasePrincipalLocally`).
- Rights and grievances (Phase 7a): `cms-rights` (erasure with on-device wipe, correction,
  nomination, purge requests), `cms-grievance` (submit, track, messages, Base64 attachments
  checked on the phone, feedback) and withdrawal in `cms-consent` (`ConsentWithdrawal`:
  implications, queued `withdraw`, explicit `withdrawAll`). Core: `cacheThenRefresh` for
  cache-first lists, `isoUtc`, Base64 helpers.
- `PolicyModule.activePolicy()` is now cache first (`refresh = false` by default), matching the
  architecture doc; the consent screen opens without waiting for the network once a policy is cached.
- FHW app integration (Phase 6): `features/consent-api` and `features/ondemand/consent` plugin
  modules, consent before registration, age check, OpenMRS ID binding, link stored as patient
  attributes, re-consent at visit start. See docs/fhw-integration.md.
- `cms-ui` (Phase 5c): assisted consent screens in Jetpack Compose, opened with
  `ConsentFlowContract` (one Activity; returns `ConsentFlowResult.Accepted` with the session id,
  `Refused`, `NoValidConsent` or `Cancelled`). Pre-screen, language, notice and route script from
  config, route details with the order photo, recorder with playback and quality check, witnessed
  gesture, per-purpose switches. Leaving before Accept discards everything.
- `IntelehealthCms.get()` returns the initialised instance; `ConsentModule.checkAge(sessionId, age)`
  checks age for a session taken in the consent screen.
- Core: `EvidencePort` and `CoreDependencies.capability()` / `CmsModuleFactory.provides`, so one
  module can use another's interface without a compile-time dependency. `cms-evidence` provides
  `EvidencePort`; `TestCoreDependencies.capabilities` takes fakes.

### Changed
- Default `evidence.s3KeyFormat` is now `{kind}-{date}-{patientUuid}-{evidenceId}`.
- `docs/open-questions.md`: open backend, product and legal questions with working assumptions.
- Tooling: binary-compatibility validator, Konsist architecture tests, detekt, ktlint,
  Dokka, Maven publishing with optional signing, `newModule` task, CI workflow.

# Changelog

All notable changes to the CMS SDK. Format: [Keep a Changelog](https://keepachangelog.com/en/1.1.0/);
versions follow [Semantic Versioning](https://semver.org/). Every change to a public API
(`*/api/*.api`) needs an entry here; CI checks this on pull requests.

## [Unreleased]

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

### Changed
- Default `evidence.s3KeyFormat` is now `{kind}-{date}-{patientUuid}-{evidenceId}`.
- `docs/open-questions.md`: open backend, product and legal questions with working assumptions.
- Tooling: binary-compatibility validator, Konsist architecture tests, detekt, ktlint,
  Dokka, Maven publishing with optional signing, `newModule` task, CI workflow.

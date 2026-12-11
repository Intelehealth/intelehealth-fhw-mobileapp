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
- `docs/open-questions.md`: open backend, product and legal questions with working assumptions.
- Tooling: binary-compatibility validator, Konsist architecture tests, detekt, ktlint,
  Dokka, Maven publishing with optional signing, `newModule` task, CI workflow.

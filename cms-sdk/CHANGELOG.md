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
- `docs/open-questions.md`: open backend, product and legal questions with working assumptions.
- Tooling: binary-compatibility validator, Konsist architecture tests, detekt, ktlint,
  Dokka, Maven publishing with optional signing, `newModule` task, CI workflow.

# Changelog

All notable changes to the CMS SDK. Format: [Keep a Changelog](https://keepachangelog.com/en/1.1.0/);
versions follow [Semantic Versioning](https://semver.org/). Every change to a public API
(`*/api/*.api`) needs an entry here; CI checks this on pull requests.

## [Unreleased]

### Added
- Project skeleton: 18 modules from the architecture doc, `cms-bom`, convention plugins.
- Shared contracts in `cms-core`: `ModuleId`, `CmsModule`, `CmsModuleFactory`, `CoreDependencies`,
  `CmsResult`, `CmsError.Other`.
- `JurisdictionPack` interface and the `DpdpIndia` pack (id only).
- Tooling: binary-compatibility validator, Konsist architecture tests, detekt, ktlint,
  Dokka, Maven publishing with optional signing, `newModule` task, CI workflow.

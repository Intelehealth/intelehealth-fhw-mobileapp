# Intelehealth CMS SDK

Android SDK for the Intelehealth Consent Management Platform (CMP) IntegratorAPI,
following *Intelehealth CMP Android SDK — Architecture Design* (7 Dec 2026).

This folder is its **own Gradle build**. The FHW app includes it with
`includeBuild("cms-sdk")` in the root `settings.gradle`, and depends on
`org.intelehealth.cms:<module>` coordinates; Gradle builds them from here.

## Modules

| Module | Purpose |
|---|---|
| `cms-bom` | One version for every artifact |
| `cms-core` | Function client, transports, auth, config, store, sync, errors |
| `cms-auth`, `cms-directory`, `cms-policy`, `cms-consent`, `cms-evidence`, `cms-rights`, `cms-grievance`, `cms-notifications`, `cms-wallet` | One feature module per API domain |
| `cms-jurisdiction-api` | `JurisdictionPack` and policy interfaces |
| `cms-jurisdiction-in-dpdp` | India DPDP pack |
| `cms-country-in` | Aggregate: core + 9 modules + DPDP pack |
| `cms-ui` | Optional Compose screens |
| `cms-java` | Callback wrappers for Java callers |
| `cms-testing` | Fakes and the pack conformance suite |
| `sample-app` | Principal and gateway mode demo |

Dependencies point one way: app → modules → core → jurisdiction-api.
A pack depends only on `cms-jurisdiction-api`.

## Rules

1. **Never depend on the FHW app's modules** (`:core`, `:database`, `:config`, ...).
   This keeps the SDK movable to its own repository.
2. No feature module depends on another feature module; shared code goes in `cms-core`.
3. No module hard-codes a legal value; it asks the jurisdiction pack or the config.
4. Explicit API mode is on: everything is `internal` unless a host app needs it.
5. No `data class` in the public API.
6. API key and secret never go in the SDK or any APK.

## Build

From the repository root:

```
./gradlew -p cms-sdk assembleDebug
```

Shared module setup lives in `build-logic/` (`cms.android.library`,
`cms.android.compose`); versions in `gradle/libs.versions.toml`.
Keep `agp` and `kotlin` in step with the host app.

## Checks and tooling

| Command (from the repo root) | What it does |
|---|---|
| `./gradlew -p cms-sdk ktlintCheck` / `ktlintFormat` | Formatting (rules in `.editorconfig`) |
| `./gradlew -p cms-sdk detekt` | Static analysis (rules in `config/detekt/detekt.yml`) |
| `./gradlew -p cms-sdk apiCheck` / `apiDump` | Public API guard; `.api` files in each module's `api/` folder |
| `./gradlew -p cms-sdk test` | Unit tests and Konsist architecture rules (`architecture-tests`) |
| `./gradlew -p cms-sdk dokkaGenerate` | API reference site in `build/dokka/html` |
| `./gradlew -p cms-sdk publishToMavenLocal` | Local publish check |
| `./gradlew -p cms-sdk newModule --name=<area>` | New feature module from the template |

CI runs all of these on pull requests that touch `cms-sdk/` (`.github/workflows/cms-sdk.yml`).
See [CONTRIBUTING.md](CONTRIBUTING.md) and the decisions in [docs/adr](docs/adr).

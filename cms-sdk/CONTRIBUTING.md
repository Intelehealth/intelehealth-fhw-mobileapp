# Contributing to the CMS SDK

Read [README.md](README.md) for the module map, then the decisions in [docs/adr](docs/adr).

## Where each kind of change goes

| Change | Where it goes | Breaks host apps? |
|---|---|---|
| API adds a field to an existing function | Regenerate DTOs from OpenAPI; map it in the module's mapper; add it to the public model with a default | No |
| API adds a function in an existing area | New method on the module interface, with a default body | No |
| API adds a new area (e.g. breach notices) | `./gradlew -p cms-sdk newModule --name=<area>`; add it to the country aggregates | No |
| A country changes a legal rule (age, languages, SLA) | That country's pack, or its config; config changes roll out remotely | No |
| A new country | New pack + config + `cms-country-xx` aggregate; must pass the pack conformance suite | No |
| Turn a module on or off for a fiduciary | Remote config, `modules.enabled` | No |
| Cross-cutting need (tracing, analytics, extra header) | A `CallInterceptor` or an event listener in core | No |
| Replace a library (OkHttp, Room, WorkManager) | Behind its core interface (`HttpEngine`, `SecureStore`, `Scheduler`) | No |
| New look or extra step in a screen | `cms-ui` theme tokens or screen slots | No |
| API moves to `/api/v2/` | New function-client version behind the same module interfaces | Only in a planned major release |
| A new consent route or evidence type | The pack's `ConsentRoutingPolicy` or `EvidencePolicy`, plus script text in config | No |

## Rules

1. The SDK never depends on the FHW app's modules (`org.intelehealth.*` outside `org.intelehealth.cms`).
2. No feature module depends on another; shared code goes in `cms-core`.
3. No module hard-codes a legal value; ask the jurisdiction pack or `ResolvedConfig`.
4. Explicit API mode is on. Keep things `internal` unless a host app needs them.
5. No `data class` in the public API: use plain classes with named, defaulted parameters.
6. DTOs mirror the API exactly (snake_case, no extra keys); responses tolerate unknown values.
7. API key and secret never go in the SDK or any APK.
8. Old APIs get `@Deprecated(replaceWith = ...)`, stay for two minor releases, and go only in a major release.

Rules 1, 2 and 5 (and more) are enforced by `architecture-tests`.

## Before you open a pull request

Run from the repository root:

```
./gradlew -p cms-sdk ktlintFormat
./gradlew -p cms-sdk ktlintCheck detekt apiCheck test assembleDebug
```

- `apiCheck` fails when a public signature changed. If the change is intended, run
  `./gradlew -p cms-sdk apiDump`, commit the `.api` files, and add a `CHANGELOG.md` entry.
- Every public symbol gets KDoc. Preview the reference site with `./gradlew -p cms-sdk dokkaGenerate`
  (output in `cms-sdk/build/dokka/html`).
- A significant design decision gets a short ADR in `docs/adr/` (copy `0000-template.md`).
- A new feature gets a screen in `sample-app`.

## Publishing

Not needed while the FHW app builds the SDK from source. When another app needs it:

```
./gradlew -p cms-sdk publishToMavenLocal          # local check
./gradlew -p cms-sdk publish                      # to cms.maven.url (default: GitHub Packages)
```

Credentials: `gpr.user` / `gpr.key` Gradle properties or `GITHUB_ACTOR` / `GITHUB_TOKEN`.
Signing: `CMS_SIGNING_KEY` / `CMS_SIGNING_PASSWORD` environment variables.

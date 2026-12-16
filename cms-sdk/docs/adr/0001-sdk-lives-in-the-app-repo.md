# 0001. The SDK lives in the FHW app repository as an included build

- Status: Accepted
- Date: 2026-12-09

## Context
The architecture doc assumes a standalone SDK. Today only the FHW app uses it, and
splitting repositories early would make every change need a release before the app
can use it.

## Decision
Keep the SDK in `cms-sdk/` as its own Gradle build, included by the app with
`includeBuild("cms-sdk")`. The app depends on `org.intelehealth.cms:<module>`
coordinates, which Gradle resolves to the local projects.

## Consequences
- One pull request can change the SDK and the app together.
- The SDK must never depend on the app's modules; `architecture-tests` enforces this.
- Moving to its own repository later means moving the folder and publishing; the app
  only drops the `includeBuild` line.

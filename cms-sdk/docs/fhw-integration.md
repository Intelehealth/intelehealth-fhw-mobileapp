# FHW app integration (Phase 6)

> **Temporary test integration.** The task was to build the SDK; it is wired into the FHW app only
> so it can be tested on a device. This integration will be reworked when the SDK is integrated
> for real. Its known gaps are listed at the end and marked `TEMP` in the code.

The FHW app uses the SDK through a plugin, the same way as ABDM:

| Module | Role |
|---|---|
| `features/consent-api` | Contract the app compiles against (`ConsentPlugin`, `ConsentPlugins`). Always included. |
| `features/ondemand/consent` | Implementation on the CMS SDK (`cms-country-in`, `cms-ui`). Added only for flavors in `consentClientFlavors` (app/whitelabel.gradle). |
| `app/.../consent/ConsentIntegration.kt` | App glue: starts the plugin, notice texts, session headers, stores the link on the patient. No-op without the module. |

## Flow

| When | App code | SDK call |
|---|---|---|
| App start | `IntelehealthApplication.onCreate` | `IntelehealthCms.initialize` (gateway mode, DPDP pack, notice texts from `config.json`) |
| Add patient | `PersonalConsentActivity` opens the consent screen instead of the consent text, under a new patient UUID | `ConsentFlowContract` |
| Accepted | Same ABHA choice as before, then registration with that UUID (`PatientRegistrationActivity.NEW_PATIENT_UUID`) | — |
| ABHA finds an existing patient | Consent moves to that patient | `bindPatient` if it already has an OpenMRS ID |
| Personal details saved | `PatientPersonalInfoFragment` checks the age; on mismatch, consent is taken again | `ConsentModule.checkAge(sessionId, age)` |
| Sync returns the OpenMRS ID | `SyncDAO` push response | `ConsentModule.bindPatient` then `syncNow` |
| CMS recorded the consent | Link saved as patient attributes, patient marked for sync | `ConsentSynced`, then `confirmLinked` (deletes the audio) |
| Start visit | `PatientDetailActivity2` asks again if the policy changed or a minor turned 18 | `reconsentNeeded` |

The plugin keeps patient UUID → consent session in private preferences (`cms_consent_links`):
ids, route, policy version and age at consent only.

## Not working yet

- **Audio consent is off until the gateway exists (B20).** While `CMS_GATEWAY_URL` in
  app/build.gradle uses the reserved `.invalid` domain, `ConsentIntegration` treats the plugin as
  absent: the old consent text screen is shown, the age check passes and no re-consent is asked.
  Putting in the real URL switches audio consent on; nothing else changes.
  Until then, debug builds can switch it on against a demo gateway on the phone (`cmsDemoGateway`
  in the project's gradle.properties; docs/testing.md).
- The audio is deleted only after the link is stored in OpenMRS, which needs the attribute types (B21).
- Refused and "no valid consent" return to the screen before, like Decline did; the patient is not registered.

## Known gaps of the test integration

Found in the branch review of 15 Dec 2026. Each is marked `TEMP` in the code; all are to be
reworked with the real integration, not fixed in the test wiring.

| Where | Gap |
|---|---|
| `ConsentPluginImpl.onSynced` | The consent link is never retried. If storing it fails (today always, B21) or the synced event fires while nothing listens, the link is never written and the audio never deleted. |
| `PersonalConsentActivity.onCreate` | The old consent layout stays visible and tappable behind the new flow; tapping Accept before the flow opens skips audio consent. |
| `PatientDetailActivity2.reconsentLauncher` | Re-consent at visit start is released without checking the age against the chosen route. |
| `ConsentPluginImpl.reconsentNeeded`, `ConsentLinkStore` | Re-consent data lives only on this phone (lost after reinstall, or for patients from another phone); entries are never removed. |
| `PatientDetailActivity2.startVisitAfterConsentCheck` | If re-consent is needed but the consent screen can't load offline, the visit cannot start. Needs a product decision. |
| `ConsentIntegration.noticeTexts` | Notice texts are read once at app start; a config that arrives later is not used until restart. |
| `PersonalConsentActivity.abhaSectionActive` | The ABHA flag loads asynchronously; after process death the ABHA choice can be skipped. |

SDK findings from the same review are SDK defects, not part of this list.

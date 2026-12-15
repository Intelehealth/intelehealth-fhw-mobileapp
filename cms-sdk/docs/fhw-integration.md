# FHW app integration (Phase 6)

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

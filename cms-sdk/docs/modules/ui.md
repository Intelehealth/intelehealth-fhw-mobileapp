# cms-ui

**Public API:** `ConsentFlowContract`, `ConsentFlowRequest`, `ConsentFlowResult`

Optional Jetpack Compose screens. The headless modules work without it; apps that want
their own UI (for example React Native) can call `ConsentModule` directly.

## Assisted consent screen

One Activity, started with an `ActivityResultContract`, so Kotlin, Java and React
Native hosts use it the same way:

```kotlin
val consent = registerForActivityResult(ConsentFlowContract()) { result ->
    when (result) {
        is ConsentFlowResult.Accepted -> keepWithPatient(result.sessionId)
        ConsentFlowResult.NoValidConsent -> guideToFacility()
        ConsentFlowResult.Refused, ConsentFlowResult.Cancelled -> Unit // nothing was kept
    }
}
consent.launch(ConsentFlowRequest(patientUuid))
```

Then, in the host app:

1. After the registration form: `ConsentModule.checkAge(sessionId, age)`. On
   `AgeCheck.Mismatch` the consent is discarded; open the screen again.
2. When sync returns the OpenMRS ID: `ConsentModule.bindPatient(sessionId, openmrsId)`.
3. On `ConsentSynced`: store the link in OpenMRS, then `confirmLinked(consentId)`.

| Step | Screen |
|---|---|
| Pre-screen | Up to four yes/no questions; each appears only when the answer before it leads there. |
| No valid consent | Tells the health worker not to register the patient; returns `NoValidConsent`. |
| Language | `languages.allowed`, default first, each in its own script. |
| Notice | `consent.notice.<lang>` and `consent.script.<route>.<lang>` from config. Without notice text for the language, the step cannot be completed. |
| Details | Only the route's fields; the ID field takes at most 4 characters. Lawful guardian: order photo from the camera. |
| Record | Start, stop, timer, level meter, playback; re-record when too short or mostly silent. "Patient cannot speak" records a witnessed gesture instead. |
| Purposes | One switch per purpose, all off; Accept only when every required purpose is on. "Patient declines" returns `Refused`. |

Leaving at any point before Accept discards the session and any unused recording.
Rotation keeps the answers (ViewModel); the session is in memory, so if Android ends
the app process mid-flow the health worker starts again.

## Permissions

The library manifest adds `RECORD_AUDIO` and `CAMERA`; the screen asks for each when
it is first needed.

## Texts

Screen labels are Android string resources (`values/strings.xml`, English); add
`values-<lang>/strings.xml` to translate them. Legal texts (notice, scripts) come only
from config so they can change without an app release.

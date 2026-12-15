# Testing audio consent on a phone

Until the backend gateway exists (open question B20), audio consent is off in the FHW app.
A **demo gateway** lets you test the consent screens anyway: in debug builds it answers the
SDK's calls on the phone itself.

## What the demo gateway does

| SDK call | Demo answer |
|---|---|
| Active policy | A fixed sample: Treatment and Teleconsultation (required), Research and SMS reminders (optional), version `demo-1` |
| Record consent, record parent consent | Success, with a made-up id `DEMO-<uuid>` |
| Audio upload URL, then the upload | Accepted; the audio is dropped, not sent anywhere |
| Anything else | Success with an empty answer |

Nothing leaves the phone, apart from the patient sync to OpenMRS that the app does anyway.
The demo code lives in `features/ondemand/consent/src/debug`; release builds contain a stub
that returns nothing, so the demo can never be switched on in a release APK.

## Switch it on

The project's `gradle.properties` has `cmsDemoGateway=false`, so the app shows the old consent
screen. To test the new flow, set it to `true` there (every debug build of the `ida` flavor),
or for one build:

```powershell
./gradlew :app:installIdaDevDebug -PcmsDemoGateway=true
```

Release builds never include the demo. Remove the line once the real gateway URL is set (B20).

Watch the calls while testing:

```powershell
adb logcat -s CmsDemoGateway ConsentIntegration ConsentPlugin
```

## What to test

| Area | Steps | Expected |
|---|---|---|
| Pre-screen routes | Add Patient; answer the questions for each route | Adult, minor, supported adult and lawful guardian go on to the notice; "no valid consent" shows the guide-to-facility screen and registration stops |
| Language and notice | Pick a language; read the notice | Can't continue until the notice is shown; text comes from the app's notice config |
| Details | Fill the route's details | ID field takes only 4 characters; lawful guardian asks for an order photo (camera permission) |
| Recording | Record under 15 s, then a silent clip, then a proper clip | Re-record prompt for the first two; playback works; microphone permission asked once |
| Cannot speak | Use the witnessed-gesture option | Asks for the witness name; no recording needed |
| Purposes | Look at the switches | All off; Accept disabled until Treatment and Teleconsultation are on |
| Outcomes | Accept; Decline; back button | Accept continues registration with the same patient; Decline and back stop it |
| Rotation | Rotate mid-flow | Answers are kept |
| Age check | Choose the adult route, then enter age 10 in personal details | "Take consent again" dialog |
| Offline then sync | Register with no network; turn network on; sync | After the patient gets an OpenMRS ID, logcat shows `record_consent` and `PUT audio` |
| Start Visit | Open the patient; Start Visit | No re-consent prompt (same policy version) |

## Known limits in demo mode

- **Audio stays on the phone.** After the consent "syncs", the app stores the consent id,
  policy version and age as OpenMRS person attributes, and only then deletes the audio. The
  three attribute types don't exist on the server yet (B21), so logcat shows "Consent
  attribute types missing" and the encrypted audio is kept. This is expected.
- **The policy is cached.** The sample policy stays saved after you switch the demo off. That
  doesn't matter while audio consent is off; clear app data if you want a clean start.
- The notice texts are the placeholders from the app's config until P13 is answered.

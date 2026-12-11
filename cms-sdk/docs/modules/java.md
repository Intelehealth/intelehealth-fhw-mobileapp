# cms-java

**Public API:** `CmsJava`, `CmsCallback`, `CmsListener`, `CmsTask`, `JavaPolicy`,
`JavaConsent`, `JavaRights`, `JavaGrievance`, `JavaNotifications`, `JavaWallet`

Lets Java code use the SDK without coroutines (architecture doc, "Java interop"): each
suspend function becomes a call with a `CmsCallback`, each `Flow` a `CmsListener`. Results
arrive on the main thread. Every call returns a `CmsTask`; cancel it when the screen goes away,
or call `CmsJava.close()` to stop everything.

```java
CmsJava cms = CmsJava.from(IntelehealthCms.get());
JavaConsent consent = cms.consent();          // null if cms-consent is not in the APK
if (consent != null) {
    consent.bindPatient(sessionId, openmrsId, result -> {
        if (result instanceof CmsResult.Success) { /* queued items released */ }
    });
}
CmsTask events = cms.onEvent(event -> { /* ConsentSynced, PrincipalDataErased, ... */ });
```

- cms-java depends on the feature modules **compileOnly**: it adds nothing to the APK beyond
  what the app already includes, and a getter returns null for a module that is missing.
- Principals and purpose ids are plain strings (the CMS `user_id`, e.g. the OpenMRS ID).
- An unexpected exception inside a call is returned as `CmsError.Other`, never thrown on the
  caller's thread.
- Consent sessions themselves are taken with cms-ui's `ConsentFlowContract`, which Java can
  launch like any `ActivityResultContract`.

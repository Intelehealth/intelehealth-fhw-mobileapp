# Consumer R8 rules for cms-java

# The feature modules are compileOnly: an app adds only the ones it uses. The wrappers for
# modules it leaves out reference classes that are not in the app, so R8 must not fail on them.
# CmsJava returns null for those modules (it catches NoClassDefFoundError), so the wrappers are
# never reached at run time.
-dontwarn org.intelehealth.cms.policy.**
-dontwarn org.intelehealth.cms.consent.**
-dontwarn org.intelehealth.cms.rights.**
-dontwarn org.intelehealth.cms.grievance.**
-dontwarn org.intelehealth.cms.notifications.**
-dontwarn org.intelehealth.cms.wallet.**

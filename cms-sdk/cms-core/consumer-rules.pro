# Feature modules are found with ServiceLoader: keep every factory's no-arg constructor.
-keep class * implements org.intelehealth.cms.core.CmsModuleFactory { <init>(); }

# SQLCipher uses JNI.
-keep class net.zetetic.database.** { *; }
-dontwarn net.zetetic.database.**

# WorkManager creates the sync worker by reflection.
-keep class org.intelehealth.cms.core.internal.sync.CmsSyncWorker { <init>(...); }

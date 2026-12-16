# The plugin implementation is looked up by class name (see ConsentPlugins.kt),
# so it must survive minification in every app that bundles it.
-keep class * implements org.intelehealth.consent.api.ConsentPlugin { <init>(); }
-keep class org.intelehealth.consent.api.** { *; }

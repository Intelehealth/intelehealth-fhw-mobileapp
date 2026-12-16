plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.detekt) apply false
    alias(libs.plugins.ktlint) apply false
    alias(libs.plugins.dokka)
    alias(libs.plugins.bcv)
    alias(libs.plugins.cms.root)
}

// Maven coordinates. The host app depends on org.intelehealth.cms:<module>;
// Gradle substitutes the local project while this build is included.
val sdkVersion = libs.versions.cmsSdk.get()
allprojects {
    group = "org.intelehealth.cms"
    version = sdkVersion
}

// Public API guard: ./gradlew -p cms-sdk apiCheck fails if a public signature
// changes without ./gradlew -p cms-sdk apiDump (and a CHANGELOG.md entry).
apiValidation {
    ignoredProjects.addAll(listOf("cms-bom", "sample-app", "architecture-tests"))
    // .internal is not public API. Compose generates public ComposableSingletons classes
    // there, which would otherwise make every screen refactor look like an API change.
    ignoredPackages.addAll(
        listOf(
            "auth", "consent", "core", "directory", "evidence", "grievance", "java",
            "notifications", "policy", "rights", "ui", "wallet",
        ).map { "org.intelehealth.cms.$it.internal" },
    )
}

dokka {
    moduleName.set("Intelehealth CMS SDK")
}

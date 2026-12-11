plugins {
    alias(libs.plugins.cms.android.library)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "org.intelehealth.cms.evidence"
}

dependencies {
    api(project(":cms-core"))
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.okio)
    testImplementation(project(":cms-testing"))
    testImplementation(project(":cms-jurisdiction-in-dpdp"))
    testImplementation(libs.kotlinx.coroutines.test)
}

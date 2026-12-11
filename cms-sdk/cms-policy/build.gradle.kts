plugins {
    alias(libs.plugins.cms.android.library)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "org.intelehealth.cms.policy"
}

dependencies {
    api(project(":cms-core"))
    implementation(libs.kotlinx.serialization.json)
}

dependencies {
    testImplementation(project(":cms-testing"))
    testImplementation(project(":cms-jurisdiction-in-dpdp"))
    testImplementation(libs.kotlinx.coroutines.test)
}

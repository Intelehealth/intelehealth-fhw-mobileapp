plugins {
    alias(libs.plugins.cms.android.library)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "org.intelehealth.cms.core"
}

dependencies {
    api(project(":cms-jurisdiction-api"))
    api(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.okhttp)

    testImplementation(libs.kotlinx.coroutines.test)
}

plugins {
    alias(libs.plugins.cms.android.library)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "org.intelehealth.cms.notifications"
}

dependencies {
    api(project(":cms-core"))
    implementation(libs.kotlinx.serialization.json)
}

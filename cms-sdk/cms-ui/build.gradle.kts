plugins {
    alias(libs.plugins.cms.android.compose)
}

android {
    namespace = "org.intelehealth.cms.ui"
}

dependencies {
    api(project(":cms-core"))
    implementation(project(":cms-consent"))
}

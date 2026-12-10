plugins {
    alias(libs.plugins.cms.android.library)
}

android {
    namespace = "org.intelehealth.cms.java"
}

dependencies {
    api(project(":cms-core"))
}

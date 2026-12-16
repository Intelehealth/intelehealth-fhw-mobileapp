plugins {
    alias(libs.plugins.cms.android.library)
}

android {
    namespace = "org.intelehealth.cms.jurisdiction.india"
}

dependencies {
    api(project(":cms-jurisdiction-api"))
}

dependencies {
    testImplementation(project(":cms-testing"))
}

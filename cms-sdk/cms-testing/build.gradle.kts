plugins {
    alias(libs.plugins.cms.android.library)
}

android {
    namespace = "org.intelehealth.cms.testing"
}

dependencies {
    api(project(":cms-core"))
    api(project(":cms-jurisdiction-api"))
    api(libs.junit)
    api(libs.kotlinx.coroutines.test)
}

plugins {
    alias(libs.plugins.cms.android.compose)
}

android {
    namespace = "org.intelehealth.cms.ui"
}

dependencies {
    api(project(":cms-core"))
    implementation(project(":cms-consent"))
    implementation(project(":cms-evidence"))
    implementation(project(":cms-policy"))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)

    testImplementation(project(":cms-jurisdiction-in-dpdp"))
    testImplementation(libs.kotlinx.coroutines.test)
}

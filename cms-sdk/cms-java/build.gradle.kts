plugins {
    alias(libs.plugins.cms.android.library)
}

android {
    namespace = "org.intelehealth.cms.java"
}

dependencies {
    api(project(":cms-core"))

    // compileOnly: the host app adds the feature modules it uses; a wrapper for a module that
    // is not in the APK returns null from CmsJava instead of pulling the module in.
    compileOnly(project(":cms-policy"))
    compileOnly(project(":cms-consent"))
    compileOnly(project(":cms-rights"))
    compileOnly(project(":cms-grievance"))
    compileOnly(project(":cms-notifications"))
    compileOnly(project(":cms-wallet"))

    testImplementation(libs.kotlinx.coroutines.test)
}

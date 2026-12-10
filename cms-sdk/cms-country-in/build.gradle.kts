plugins {
    alias(libs.plugins.cms.android.library)
}

android {
    namespace = "org.intelehealth.cms.country.india"
}

dependencies {
    // Everything India needs: core, all nine feature modules and the DPDP pack.
    api(project(":cms-core"))
    api(project(":cms-auth"))
    api(project(":cms-directory"))
    api(project(":cms-policy"))
    api(project(":cms-consent"))
    api(project(":cms-evidence"))
    api(project(":cms-rights"))
    api(project(":cms-grievance"))
    api(project(":cms-notifications"))
    api(project(":cms-wallet"))
    api(project(":cms-jurisdiction-in-dpdp"))
}

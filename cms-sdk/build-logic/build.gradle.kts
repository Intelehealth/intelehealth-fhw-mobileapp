plugins {
    `kotlin-dsl`
}

java {
    toolchain.languageVersion.set(JavaLanguageVersion.of(17))
}

dependencies {
    compileOnly(libs.android.gradlePlugin)
    compileOnly(libs.kotlin.gradlePlugin)
    compileOnly(libs.compose.gradlePlugin)
    compileOnly(libs.detekt.gradlePlugin)
    compileOnly(libs.ktlint.gradlePlugin)
    compileOnly(libs.dokka.gradlePlugin)
}

gradlePlugin {
    plugins {
        register("cmsAndroidLibrary") {
            id = "cms.android.library"
            implementationClass = "org.intelehealth.cms.buildlogic.CmsAndroidLibraryPlugin"
        }
        register("cmsAndroidCompose") {
            id = "cms.android.compose"
            implementationClass = "org.intelehealth.cms.buildlogic.CmsAndroidComposePlugin"
        }
        register("cmsQuality") {
            id = "cms.quality"
            implementationClass = "org.intelehealth.cms.buildlogic.CmsQualityPlugin"
        }
        register("cmsPublishing") {
            id = "cms.publishing"
            implementationClass = "org.intelehealth.cms.buildlogic.CmsPublishingPlugin"
        }
        register("cmsRoot") {
            id = "cms.root"
            implementationClass = "org.intelehealth.cms.buildlogic.CmsRootPlugin"
        }
    }
}

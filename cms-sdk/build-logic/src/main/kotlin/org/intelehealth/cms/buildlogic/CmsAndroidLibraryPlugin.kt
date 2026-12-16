package org.intelehealth.cms.buildlogic

import com.android.build.api.dsl.LibraryExtension
import org.gradle.api.JavaVersion
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.dependencies
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.dsl.KotlinAndroidProjectExtension

/**
 * Shared setup for every SDK library module: same SDK levels, Java 17,
 * explicit API mode, consumer R8 rules, static analysis, Dokka and publishing.
 * Modules only set their namespace.
 */
class CmsAndroidLibraryPlugin : Plugin<Project> {
    override fun apply(target: Project) = with(target) {
        pluginManager.apply("com.android.library")
        pluginManager.apply("org.jetbrains.kotlin.android")
        pluginManager.apply("org.jetbrains.dokka")
        pluginManager.apply("cms.quality")
        pluginManager.apply("cms.publishing")

        extensions.configure<LibraryExtension> {
            compileSdk = libs.version("compileSdk").toInt()
            defaultConfig {
                minSdk = libs.version("minSdk").toInt()
                testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
                consumerProguardFiles("consumer-rules.pro")
            }
            compileOptions {
                sourceCompatibility = JavaVersion.VERSION_17
                targetCompatibility = JavaVersion.VERSION_17
            }
        }

        extensions.configure<KotlinAndroidProjectExtension> {
            // Everything is internal unless a host app needs it (architecture doc: "Small public API").
            explicitApi()
            compilerOptions {
                jvmTarget.set(JvmTarget.fromTarget(libs.version("jvmTarget")))
                // SDK modules may use core's @InternalCmsApi; host apps may not.
                if (project.name != "cms-jurisdiction-api" && project.name != "cms-jurisdiction-in-dpdp") {
                    optIn.add("org.intelehealth.cms.core.InternalCmsApi")
                }
            }
        }

        dependencies {
            add("testImplementation", libs.findLibrary("junit").get())
        }
    }
}

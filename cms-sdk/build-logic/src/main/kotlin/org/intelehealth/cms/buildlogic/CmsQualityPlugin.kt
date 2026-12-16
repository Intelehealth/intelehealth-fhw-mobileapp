package org.intelehealth.cms.buildlogic

import io.gitlab.arturbosch.detekt.Detekt
import io.gitlab.arturbosch.detekt.extensions.DetektExtension
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.withType
import org.jlleitschuh.gradle.ktlint.KtlintExtension

/**
 * Static analysis for every SDK module: detekt (bugs and code smells) and
 * ktlint (formatting). Rules live in config/detekt/detekt.yml and .editorconfig.
 */
class CmsQualityPlugin : Plugin<Project> {
    override fun apply(target: Project) = with(target) {
        pluginManager.apply("io.gitlab.arturbosch.detekt")
        pluginManager.apply("org.jlleitschuh.gradle.ktlint")

        extensions.configure<DetektExtension> {
            buildUponDefaultConfig = true
            parallel = true
            config.setFrom(rootProject.file("config/detekt/detekt.yml"))
        }

        // The Kotlin Gradle plugin aligns every org.jetbrains.kotlin dependency to the
        // SDK's Kotlin version. detekt runs on its own Kotlin version, so pin it back.
        val detektKotlin = libs.version("detektKotlin")
        configurations.matching { it.name == "detekt" }.configureEach {
            resolutionStrategy.eachDependency {
                if (requested.group == "org.jetbrains.kotlin") useVersion(detektKotlin)
            }
        }

        tasks.withType<Detekt>().configureEach {
            jvmTarget = libs.version("jvmTarget")
            reports {
                html.required.set(true)
                xml.required.set(true)
                txt.required.set(false)
                sarif.required.set(false)
                md.required.set(false)
            }
        }

        extensions.configure<KtlintExtension> {
            version.set(libs.version("ktlint"))
            filter {
                exclude { it.file.path.contains("${java.io.File.separator}build${java.io.File.separator}") }
            }
        }
    }
}

package org.intelehealth.cms.buildlogic

import com.android.build.api.dsl.LibraryExtension
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.publish.PublishingExtension
import org.gradle.api.publish.maven.MavenPublication
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.create
import org.gradle.kotlin.dsl.getByType
import org.gradle.plugins.signing.SigningExtension

/**
 * Makes a module publishable as org.intelehealth.cms:<module>:<version>.
 *
 * Nothing is published today: the FHW app builds the SDK from source through
 * includeBuild. This is ready for when another app needs the SDK.
 *
 *  - Local check:   ./gradlew -p cms-sdk publishToMavenLocal
 *  - Repository:    Gradle property cms.maven.url (default: GitHub Packages of this repo)
 *  - Credentials:   gpr.user / gpr.key properties, or GITHUB_ACTOR / GITHUB_TOKEN
 *  - Signing:       CMS_SIGNING_KEY / CMS_SIGNING_PASSWORD (ASCII-armoured PGP key);
 *                   without them, artifacts are published unsigned.
 */
class CmsPublishingPlugin : Plugin<Project> {
    override fun apply(target: Project) = with(target) {
        pluginManager.apply("maven-publish")
        pluginManager.apply("signing")

        pluginManager.withPlugin("com.android.library") {
            extensions.configure<LibraryExtension> {
                publishing {
                    singleVariant(RELEASE) {
                        withSourcesJar()
                        withJavadocJar()
                    }
                }
            }
            // The "release" component exists only after AGP has configured variants.
            afterEvaluate { addPublication(components.getByName(RELEASE)) }
        }

        pluginManager.withPlugin("java-platform") {
            afterEvaluate { addPublication(components.getByName("javaPlatform")) }
        }

        extensions.configure<PublishingExtension> {
            repositories {
                maven {
                    name = "CmsMaven"
                    url = uri(
                        providers.gradleProperty("cms.maven.url").orNull
                            ?: "https://maven.pkg.github.com/Intelehealth/intelehealth-fhw-mobileapp",
                    )
                    credentials {
                        username = providers.gradleProperty("gpr.user").orNull
                            ?: providers.environmentVariable("GITHUB_ACTOR").orNull
                        password = providers.gradleProperty("gpr.key").orNull
                            ?: providers.environmentVariable("GITHUB_TOKEN").orNull
                    }
                }
            }
        }

        extensions.configure<SigningExtension> {
            val key = providers.environmentVariable("CMS_SIGNING_KEY").orNull
            isRequired = key != null
            if (key != null) {
                useInMemoryPgpKeys(key, providers.environmentVariable("CMS_SIGNING_PASSWORD").orNull)
                sign(extensions.getByType<PublishingExtension>().publications)
            }
        }
    }

    private fun Project.addPublication(component: org.gradle.api.component.SoftwareComponent) {
        extensions.configure<PublishingExtension> {
            publications {
                create<MavenPublication>(RELEASE) {
                    from(component)
                    artifactId = project.name
                    pom {
                        name.set(project.name)
                        description.set("Intelehealth CMS SDK: ${project.name}")
                        url.set("https://github.com/Intelehealth/intelehealth-fhw-mobileapp")
                    }
                }
            }
        }
    }

    private companion object {
        const val RELEASE = "release"
    }
}

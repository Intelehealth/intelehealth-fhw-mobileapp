package org.intelehealth.cms.buildlogic

import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.register

/**
 * Applied to the cms-sdk root project only:
 *  - aggregates every module's Dokka docs into one site (./gradlew -p cms-sdk dokkaGenerate)
 *  - registers ./gradlew -p cms-sdk newModule --name=<area>
 */
class CmsRootPlugin : Plugin<Project> {
    override fun apply(target: Project) = with(target) {
        pluginManager.apply("org.jetbrains.dokka")

        val root = this
        subprojects {
            val sub = this
            sub.pluginManager.withPlugin("org.jetbrains.dokka") {
                root.dependencies.add("dokka", root.project(sub.path))
            }
        }

        tasks.register<NewModuleTask>("newModule") {
            group = "cms"
            description = "Creates a new SDK feature module: ./gradlew -p cms-sdk newModule --name=<area>"
            rootDirectory.set(layout.projectDirectory)
        }
        Unit
    }
}

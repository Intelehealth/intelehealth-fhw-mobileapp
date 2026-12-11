package org.intelehealth.cms.buildlogic

import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.TaskAction
import org.gradle.api.tasks.options.Option
import java.io.File

/**
 * Generates a feature module with the four standard layers (api, internal, dto,
 * factory), its META-INF/services entry, a unit test and a docs page, then registers
 * it in settings.gradle.kts and the BOM.
 * Example: ./gradlew -p cms-sdk newModule --name=breach-notices
 */
abstract class NewModuleTask : DefaultTask() {

    @get:Input
    @get:Option(option = "name", description = "Module area in kebab-case, e.g. breach-notices")
    abstract val moduleName: Property<String>

    @get:Internal
    abstract val rootDirectory: DirectoryProperty

    @TaskAction
    fun generate() {
        val name = moduleName.orNull?.trim()
            ?: throw GradleException("Pass a name: ./gradlew -p cms-sdk newModule --name=<area>")
        if (!NAME_PATTERN.matches(name)) {
            throw GradleException("'$name' is not valid. Use lower-case kebab-case, e.g. breach-notices.")
        }
        if (name in RESERVED || name.startsWith("country-") || name.startsWith("jurisdiction-")) {
            throw GradleException("'$name' is reserved for a non-feature module.")
        }

        val root = rootDirectory.get().asFile
        val moduleDir = File(root, "cms-$name")
        if (moduleDir.exists()) throw GradleException("${moduleDir.name} already exists.")

        val pascal = name.split('-').joinToString("") { part -> part.replaceFirstChar { it.uppercase() } }
        val pkg = "org.intelehealth.cms.${name.replace("-", "")}"
        val pkgPath = pkg.replace('.', '/')
        val src = File(moduleDir, "src/main/kotlin/$pkgPath")
        val test = File(moduleDir, "src/test/kotlin/$pkgPath")
        val services = File(moduleDir, "src/main/resources/META-INF/services/$FACTORY_INTERFACE")

        write(File(moduleDir, "build.gradle.kts"), buildFile(pkg))
        write(File(moduleDir, "consumer-rules.pro"), "# Consumer R8 rules for cms-$name\n")
        write(File(src, "api/${pascal}Module.kt"), apiFile(pkg, pascal, name))
        write(File(src, "internal/Default${pascal}Module.kt"), implFile(pkg, pascal, name))
        write(File(src, "dto/.gitkeep"), "")
        write(File(src, "${pascal}ModuleFactory.kt"), factoryFile(pkg, pascal, name))
        write(services, "$pkg.${pascal}ModuleFactory\n")
        write(File(test, "${pascal}ModuleFactoryTest.kt"), testFile(pkg, pascal, name))
        write(File(root, "docs/modules/$name.md"), docsFile(name, pascal))

        insertBeforeMarker(File(root, "settings.gradle.kts"), SETTINGS_MARKER, "include(\":cms-$name\")")
        insertBeforeMarker(
            File(root, "cms-bom/build.gradle.kts"),
            BOM_MARKER,
            "        api(\"\${project.group}:cms-$name:\${project.version}\")",
        )

        logger.lifecycle(
            """
            Created cms-$name ($pkg).
            Next:
              1. Add api(project(":cms-$name")) to each cms-country-xx aggregate that needs it.
              2. Add ModuleId("$name") to ModuleId's companion if host apps should refer to it.
              3. Run ./gradlew -p cms-sdk :cms-$name:apiDump and add a CHANGELOG.md entry.
            """.trimIndent(),
        )
    }

    private fun write(file: File, text: String) {
        file.parentFile.mkdirs()
        file.writeText(text)
    }

    private fun insertBeforeMarker(file: File, marker: String, line: String) {
        val text = file.readText()
        val index = text.indexOf(marker)
        if (index < 0) throw GradleException("Marker '$marker' not found in ${file.name}.")
        val lineStart = text.lastIndexOf('\n', index) + 1
        file.writeText(text.substring(0, lineStart) + line + "\n" + text.substring(lineStart))
    }

    private fun buildFile(pkg: String) = """
        |plugins {
        |    alias(libs.plugins.cms.android.library)
        |    alias(libs.plugins.kotlin.serialization)
        |}
        |
        |android {
        |    namespace = "$pkg"
        |}
        |
        |dependencies {
        |    api(project(":cms-core"))
        |    implementation(libs.kotlinx.serialization.json)
        |}
        |
    """.trimMargin()

    private fun apiFile(pkg: String, pascal: String, name: String) = """
        |package $pkg.api
        |
        |import org.intelehealth.cms.core.CmsModule
        |
        |/**
        | * Public interface of the $name module. The implementation stays internal.
        | */
        |public interface ${pascal}Module : CmsModule
        |
    """.trimMargin()

    private fun implFile(pkg: String, pascal: String, name: String) = """
        |package $pkg.internal
        |
        |import org.intelehealth.cms.core.CoreDependencies
        |import org.intelehealth.cms.core.ModuleId
        |import $pkg.api.${pascal}Module
        |
        |internal class Default${pascal}Module(
        |    @Suppress("unused", "UnusedPrivateProperty") private val deps: CoreDependencies,
        |) : ${pascal}Module {
        |    override val id: ModuleId = ModuleId("$name")
        |}
        |
    """.trimMargin()

    private fun factoryFile(pkg: String, pascal: String, name: String) = """
        |package $pkg
        |
        |import org.intelehealth.cms.core.CmsModuleFactory
        |import org.intelehealth.cms.core.CoreDependencies
        |import org.intelehealth.cms.core.ModuleId
        |import $pkg.api.${pascal}Module
        |import $pkg.internal.Default${pascal}Module
        |import kotlin.reflect.KClass
        |
        |/** Registers the $name module; listed in META-INF/services so core finds it. */
        |internal class ${pascal}ModuleFactory : CmsModuleFactory<${pascal}Module> {
        |    override val id: ModuleId = ModuleId("$name")
        |    override val type: KClass<${pascal}Module> = ${pascal}Module::class
        |
        |    override fun create(deps: CoreDependencies): ${pascal}Module = Default${pascal}Module(deps)
        |}
        |
    """.trimMargin()

    private fun testFile(pkg: String, pascal: String, name: String) = """
        |package $pkg
        |
        |import org.intelehealth.cms.core.ModuleId
        |import $pkg.api.${pascal}Module
        |import org.junit.Assert.assertEquals
        |import org.junit.Test
        |
        |class ${pascal}ModuleFactoryTest {
        |    @Test
        |    fun factoryDescribesTheModule() {
        |        val factory = ${pascal}ModuleFactory()
        |        assertEquals(ModuleId("$name"), factory.id)
        |        assertEquals(${pascal}Module::class, factory.type)
        |    }
        |}
        |
    """.trimMargin()

    private fun docsFile(name: String, pascal: String) = """
        |# cms-$name
        |
        |**Public interface:** `${pascal}Module`
        |
        |## What it wraps
        |
        |List the IntegratorAPI functions this module calls.
        |
        |## How a host app uses it
        |
        |```kotlin
        |val module = cms.moduleOrNull<${pascal}Module>()
        |```
        |
        |## Rules it asks the jurisdiction pack
        |
        |List the policies this module reads.
        |
    """.trimMargin()

    private companion object {
        val NAME_PATTERN = Regex("^[a-z][a-z0-9]*(-[a-z0-9]+)*$")
        val RESERVED = setOf("bom", "core", "ui", "java", "testing")
        const val FACTORY_INTERFACE = "org.intelehealth.cms.core.CmsModuleFactory"
        const val SETTINGS_MARKER = "// newModule: feature modules go above this line"
        const val BOM_MARKER = "// newModule: constraints go above this line"
    }
}

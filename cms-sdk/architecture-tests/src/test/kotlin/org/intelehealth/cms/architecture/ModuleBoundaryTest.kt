package org.intelehealth.cms.architecture

import com.lemonappdev.konsist.api.verify.assertFalse
import org.intelehealth.cms.architecture.SdkScope.sdkModule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** README rules 1 and 2 and the one-way dependency direction from the architecture doc. */
class ModuleBoundaryTest {
    /** Guards against an empty scope, which would make every rule below pass silently. */
    @Test
    fun scopeSeesEverySdkSourceFile() {
        val sdkRoot = File(System.getProperty("user.dir")).parentFile
        val onDisk =
            sdkRoot
                .listFiles { dir -> dir.isDirectory && dir.name.startsWith("cms-") }
                .orEmpty()
                .sumOf { module ->
                    File(module, "src/main").walkTopDown().count { it.isFile && it.extension == "kt" }
                }
        assertTrue("Konsist found no cms-core files", SdkScope.files.any { it.sdkModule == "cms-core" })
        assertEquals("Konsist must see every SDK source file", onDisk, SdkScope.files.size)
    }

    @Test
    fun sdkNeverImportsTheHostApp() {
        SdkScope.files.assertFalse(additionalMessage = "The SDK must not depend on the FHW app's modules") { file ->
            file.imports.any { it.name.startsWith("org.intelehealth.") && !it.name.startsWith(SdkScope.SDK_PACKAGE) }
        }
    }

    @Test
    fun featureModulesDoNotDependOnEachOther() {
        SdkScope.featurePackages.forEach { (module, ownPackage) ->
            val otherFeatures = SdkScope.featurePackages.values - ownPackage
            SdkScope.files
                .filter { it.sdkModule == module }
                .assertFalse(
                    additionalMessage = "$module imports another feature module; shared code goes in cms-core",
                ) { file ->
                    file.imports.any { import -> otherFeatures.any { import.name.startsWith("$it.") } }
                }
        }
    }

    @Test
    fun coreDoesNotDependOnFeatureModules() {
        SdkScope.files
            .filter { it.sdkModule == "cms-core" }
            .assertFalse(additionalMessage = "cms-core must not import a feature module") { file ->
                file.imports.any { import -> SdkScope.featurePackages.values.any { import.name.startsWith("$it.") } }
            }
    }

    @Test
    fun jurisdictionPacksUseOnlyTheJurisdictionApi() {
        SdkScope.files
            .filter { it.sdkModule.startsWith("cms-jurisdiction-") }
            .assertFalse(additionalMessage = "A pack may depend only on cms-jurisdiction-api") { file ->
                file.imports.any {
                    it.name.startsWith(SdkScope.SDK_PACKAGE) && !it.name.startsWith("${SdkScope.JURISDICTION_PACKAGE}.")
                }
            }
    }
}

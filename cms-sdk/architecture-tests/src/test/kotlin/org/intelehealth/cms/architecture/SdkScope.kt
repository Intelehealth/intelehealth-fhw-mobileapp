package org.intelehealth.cms.architecture

import com.lemonappdev.konsist.api.Konsist
import com.lemonappdev.konsist.api.declaration.KoFileDeclaration
import java.io.File

/**
 * Production Kotlin files of the SDK's library modules (cms-*), excluding tests,
 * build-logic and the sample app.
 *
 * Konsist roots its scan at the repository (where gradlew is), so inside the FHW
 * repo it also sees the app. We keep only files under the SDK's own root, which is
 * the parent of this test module, and derive module names from the path. This works
 * the same if the SDK moves to its own repository.
 */
internal object SdkScope {
    private val sdkRoot: String = File(System.getProperty("user.dir")).parentFile.canonicalPath.normalised()

    val files: List<KoFileDeclaration> by lazy {
        Konsist
            .scopeFromProject()
            .files
            .filter { it.path.normalised().startsWith("$sdkRoot/") }
            .filter { it.path.normalised().contains("/src/main/") }
            .filter { it.sdkModule.startsWith("cms-") }
    }

    /** Feature modules and the root package each one owns. */
    val featurePackages: Map<String, String> =
        listOf("auth", "directory", "policy", "consent", "evidence", "rights", "grievance", "notifications", "wallet")
            .associate { "cms-$it" to "org.intelehealth.cms.$it" }

    const val JURISDICTION_PACKAGE = "org.intelehealth.cms.jurisdiction"
    const val SDK_PACKAGE = "org.intelehealth.cms."

    /** Gradle module of a file, e.g. "cms-consent", taken from its path under the SDK root. */
    val KoFileDeclaration.sdkModule: String
        get() = path.normalised().removePrefix("$sdkRoot/").substringBefore('/')

    private fun String.normalised() = replace('\\', '/')
}

package org.intelehealth.cms.architecture

import com.lemonappdev.konsist.api.ext.list.classes
import com.lemonappdev.konsist.api.ext.list.interfaces
import com.lemonappdev.konsist.api.verify.assertTrue
import org.junit.Test

/** Coding rules from the architecture doc ("Coding rules that keep change cheap"). */
class PublicApiTest {
    @Test
    fun noDataClassInThePublicApi() {
        SdkScope.files
            .classes(includeNested = true)
            .filter { it.hasDataModifier }
            .assertTrue(
                additionalMessage = "Public models are plain classes; data classes must be internal or private",
            ) {
                it.hasInternalModifier || it.hasPrivateModifier
            }
    }

    @Test
    fun classesInInternalPackagesAreInternal() {
        SdkScope.files
            .filter { it.packagee?.name?.contains(".internal") == true }
            .classes(includeNested = false)
            .assertTrue(additionalMessage = "Classes in an internal package must be marked internal") {
                it.hasInternalModifier || it.hasPrivateModifier
            }
    }

    @Test
    fun moduleInterfacesExtendCmsModule() {
        SdkScope.files
            .filter { it.packagee?.name?.endsWith(".api") == true }
            .interfaces()
            .filter { it.name.endsWith("Module") }
            .assertTrue(additionalMessage = "A feature module's public interface must extend CmsModule") {
                it.hasParentWithName("CmsModule")
            }
    }
}

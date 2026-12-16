package org.intelehealth.cms.java

import org.intelehealth.cms.core.ActivePolicy
import org.intelehealth.cms.core.CmsResult
import org.intelehealth.cms.java.internal.JavaRunner
import org.intelehealth.cms.policy.api.PolicyModule

/** [PolicyModule] for Java callers. */
public class JavaPolicy internal constructor(
    private val module: PolicyModule,
    private val runner: JavaRunner,
) {
    /** Cache first unless [refresh] is true. */
    public fun activePolicy(
        refresh: Boolean,
        callback: CmsCallback<ActivePolicy>,
    ): CmsTask = runner.call(callback) { module.activePolicy(refresh) }

    /** The copy saved on the phone; the result is a failure only if reading it fails. */
    public fun cachedPolicy(callback: CmsCallback<ActivePolicy?>): CmsTask =
        runner.call(callback) { CmsResult.Success(module.cachedPolicy()) }
}

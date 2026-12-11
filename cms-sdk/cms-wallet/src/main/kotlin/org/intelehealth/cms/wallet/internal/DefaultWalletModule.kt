package org.intelehealth.cms.wallet.internal

import org.intelehealth.cms.core.CoreDependencies
import org.intelehealth.cms.core.ModuleId
import org.intelehealth.cms.wallet.api.WalletModule

/** TODO: implement the wallet functions in its roadmap phase (architecture doc, "Build order"). */
internal class DefaultWalletModule(
    @Suppress("unused", "UnusedPrivateProperty") private val deps: CoreDependencies,
) : WalletModule {
    override val id: ModuleId = ModuleId.WALLET
}

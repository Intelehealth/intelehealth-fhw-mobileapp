package org.intelehealth.cms.wallet

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.intelehealth.cms.core.CmsFunction
import org.intelehealth.cms.core.CmsModuleFactory
import org.intelehealth.cms.core.CoreDependencies
import org.intelehealth.cms.core.ModuleId
import org.intelehealth.cms.wallet.api.WalletModule
import org.intelehealth.cms.wallet.internal.DefaultWalletModule
import kotlin.reflect.KClass

/** Registers the wallet module; listed in META-INF/services so core finds it. */
internal class WalletModuleFactory : CmsModuleFactory<WalletModule> {
    override val id: ModuleId = ModuleId.WALLET
    override val type: KClass<WalletModule> = WalletModule::class

    override fun create(deps: CoreDependencies): WalletModule = DefaultWalletModule(deps)

    /** A queued purpose revocation; grants are not sent before an erasure. */
    override fun isWithdrawal(
        function: CmsFunction,
        body: JsonObject,
    ): Boolean =
        function == DefaultWalletModule.SYNC &&
            (body["action"] as? JsonPrimitive)?.content == DefaultWalletModule.REVOKE_PURPOSE
}

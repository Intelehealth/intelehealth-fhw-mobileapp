package org.intelehealth.cms.core

import kotlinx.serialization.json.JsonElement
import org.intelehealth.cms.core.internal.config.ConfigLayer
import org.intelehealth.cms.core.internal.config.ConfigResolver
import org.intelehealth.cms.core.internal.config.Layer
import org.intelehealth.cms.jurisdiction.JurisdictionPack

/**
 * Resolves a config the way init does, from a pack and bundled-file values given as
 * dotted keys (e.g. "evidence.minClipSeconds"). For cms-testing and tools; refused
 * values are dropped just as at init.
 */
@InternalCmsApi
public fun resolveConfig(
    pack: JurisdictionPack,
    bundled: Map<String, JsonElement> = emptyMap(),
): ResolvedConfig = ConfigResolver(pack).resolve(listOf(ConfigLayer(Layer.BUNDLED, bundled))).config

package org.intelehealth.cms.core.internal.runtime

import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import org.intelehealth.cms.core.Clock
import org.intelehealth.cms.core.CmsEvent
import org.intelehealth.cms.core.EventBus
import org.intelehealth.cms.core.IdGenerator
import java.util.UUID

private const val EVENT_BUFFER = 64

internal object SystemClock : Clock {
    override fun nowMillis(): Long = System.currentTimeMillis()
}

internal object UuidGenerator : IdGenerator {
    override fun newId(): String = UUID.randomUUID().toString()
}

internal class SharedFlowEventBus : EventBus {
    private val flow =
        MutableSharedFlow<CmsEvent>(extraBufferCapacity = EVENT_BUFFER, onBufferOverflow = BufferOverflow.DROP_OLDEST)

    override val events: SharedFlow<CmsEvent> = flow.asSharedFlow()

    override fun emit(event: CmsEvent) {
        flow.tryEmit(event)
    }
}

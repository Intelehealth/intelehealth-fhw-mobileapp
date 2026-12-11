package org.intelehealth.cms.ui.internal.consent

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.intelehealth.cms.core.IntelehealthCms

/** Keeps the flow across rotation; a flow left unfinished is discarded when the screen closes. */
internal class ConsentViewModel(
    services: ConsentServices,
    patientUuid: String,
) : ViewModel() {
    val flow: ConsentFlow = ConsentFlow(services, viewModelScope, patientUuid, cleanupScope).also { it.start() }

    override fun onCleared() = flow.release()

    companion object {
        /** viewModelScope is cancelled before onCleared, so discards run here. */
        private val cleanupScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

        fun factory(patientUuid: String): ViewModelProvider.Factory =
            viewModelFactory {
                initializer { ConsentViewModel(SdkConsentServices(IntelehealthCms.get()), patientUuid) }
            }
    }
}

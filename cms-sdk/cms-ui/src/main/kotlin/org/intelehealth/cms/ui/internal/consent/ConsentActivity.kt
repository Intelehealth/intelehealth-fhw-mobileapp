package org.intelehealth.cms.ui.internal.consent

import android.Manifest
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import org.intelehealth.cms.core.IntelehealthCms
import org.intelehealth.cms.ui.R
import org.intelehealth.cms.ui.consent.ConsentFlowContract
import org.intelehealth.cms.ui.consent.ConsentFlowResult
import java.io.ByteArrayOutputStream

/**
 * Hosts the consent screens; start it through [ConsentFlowContract]. Adds what the flow
 * cannot do without Android: permissions, the camera, and the Activity result.
 */
internal class ConsentActivity : ComponentActivity() {
    private val viewModel: ConsentViewModel by viewModels {
        ConsentViewModel.factory(intent.getStringExtra(EXTRA_PATIENT_UUID).orEmpty())
    }
    private val flow: ConsentFlow get() = viewModel.flow

    private val microphone =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) {
                flow.startRecording()
            } else {
                denied(Manifest.permission.RECORD_AUDIO, R.string.cms_consent_mic_denied)
            }
        }

    // A preview bitmap stays in memory; a full-size photo would be written to shared storage first.
    private val photo =
        registerForActivityResult(ActivityResultContracts.TakePicturePreview()) { bitmap ->
            bitmap?.let { flow.orderPhotoTaken(it.toJpeg()) }
        }

    private val camera =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) photo.launch(null) else denied(Manifest.permission.CAMERA, R.string.cms_consent_camera_denied)
        }

    /**
     * Shows why the permission is needed. Once Android stops asking ("don't ask again"), asking
     * again does nothing, so the health worker is offered the app's settings page instead.
     */
    private fun denied(
        permission: String,
        reason: Int,
    ) {
        flow.show(getString(reason))
        if (shouldShowRequestPermissionRationale(permission)) return
        AlertDialog
            .Builder(this)
            .setMessage(reason)
            .setPositiveButton(R.string.cms_consent_open_settings) { _, _ ->
                startActivity(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)),
                )
            }.setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Without a started SDK there is nothing to record against: return Cancelled, don't crash.
        if (!IntelehealthCms.isInitialized) {
            finish()
            return
        }
        onBackPressedDispatcher.addCallback(
            this,
            object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() = flow.back()
            },
        )
        val actions =
            ConsentActions(
                flow = flow,
                takePhoto = { camera.launch(Manifest.permission.CAMERA) },
                startRecording = { microphone.launch(Manifest.permission.RECORD_AUDIO) },
                play = flow::play,
            )
        setContent {
            MaterialTheme {
                Surface {
                    val state by flow.state.collectAsStateWithLifecycle()
                    ConsentScreen(state, actions)
                }
            }
        }
        lifecycleScope.launch {
            flow.state.collect { state -> state.result?.let(::finishWith) }
        }
    }

    private fun finishWith(result: ConsentFlowResult) {
        if (isFinishing) return
        val data = Intent().putExtra(ConsentFlowContract.EXTRA_OUTCOME, outcome(result))
        if (result is ConsentFlowResult.Accepted) {
            data
                .putExtra(ConsentFlowContract.EXTRA_SESSION_ID, result.sessionId)
                .putExtra(ConsentFlowContract.EXTRA_ROUTE_ID, result.routeId)
                .putExtra(ConsentFlowContract.EXTRA_POLICY_VERSION, result.policyVersion)
        }
        setResult(RESULT_OK, data)
        finish()
    }

    private fun outcome(result: ConsentFlowResult): String =
        when (result) {
            is ConsentFlowResult.Accepted -> ConsentFlowContract.OUTCOME_ACCEPTED
            ConsentFlowResult.Refused -> ConsentFlowContract.OUTCOME_REFUSED
            ConsentFlowResult.NoValidConsent -> ConsentFlowContract.OUTCOME_NO_VALID_CONSENT
            ConsentFlowResult.Cancelled -> ConsentFlowContract.OUTCOME_CANCELLED
        }

    companion object {
        private const val EXTRA_PATIENT_UUID = "org.intelehealth.cms.ui.consent.PATIENT_UUID"
        private const val JPEG_QUALITY = 90

        fun intent(
            context: Context,
            patientUuid: String,
        ): Intent = Intent(context, ConsentActivity::class.java).putExtra(EXTRA_PATIENT_UUID, patientUuid)

        private fun Bitmap.toJpeg(): ByteArray =
            ByteArrayOutputStream().use { out ->
                compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)
                out.toByteArray()
            }
    }
}

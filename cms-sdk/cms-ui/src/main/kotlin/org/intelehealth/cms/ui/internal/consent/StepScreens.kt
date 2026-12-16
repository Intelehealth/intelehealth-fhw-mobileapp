package org.intelehealth.cms.ui.internal.consent

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import org.intelehealth.cms.jurisdiction.ConsentDetail
import org.intelehealth.cms.ui.R
import java.util.Locale

@Composable
internal fun DetailsStep(
    state: FlowState,
    flow: ConsentFlow,
    takePhoto: () -> Unit,
) {
    val photoMissing = stringResource(R.string.cms_consent_photo_missing)
    StepScaffold(
        title = stringResource(R.string.cms_consent_details_title),
        message = state.message ?: photoMissing.takeIf { state.photoMissing },
        onBack = flow::back,
        primaryLabel = stringResource(R.string.cms_consent_continue),
        primaryEnabled = true,
        onPrimary = flow::confirmDetails,
    ) {
        state.detailFields.forEach { detail -> DetailField(state, detail, flow) }
        if (state.needsOrderPhoto) {
            Text(stringResource(R.string.cms_consent_order_photo), style = MaterialTheme.typography.titleMedium)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                val taken = state.orderPhotoTaken
                val label = if (taken) R.string.cms_consent_retake_photo else R.string.cms_consent_take_photo
                ActionButton(label, takePhoto)
                if (state.orderPhotoTaken) Text(stringResource(R.string.cms_consent_photo_taken))
            }
        }
    }
}

/** A detail with a fixed set of values, e.g. who issued the guardianship order. */
@Composable
private fun OptionField(
    state: FlowState,
    detail: ConsentDetail,
    options: List<String>,
    flow: ConsentFlow,
) {
    val value = state.details[detail].orEmpty()
    val required = detail in state.requiredDetails
    Column(Modifier.fillMaxWidth().selectableGroup()) {
        Text(detailLabel(detail) + if (required) " *" else "", style = MaterialTheme.typography.bodyLarge)
        options.forEach { option ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .selectable(selected = option == value, role = Role.RadioButton) {
                            flow.editDetail(detail, option)
                        },
            ) {
                RadioButton(selected = option == value, onClick = null)
                Text(optionLabel(option))
            }
        }
        if (detail in state.detailErrors) {
            Text(stringResource(R.string.cms_consent_required), color = MaterialTheme.colorScheme.error)
        }
    }
}

@Composable
private fun DetailField(
    state: FlowState,
    detail: ConsentDetail,
    flow: ConsentFlow,
) {
    val options = state.detailOptions[detail]
    if (options != null) return OptionField(state, detail, options, flow)
    val value = state.details[detail].orEmpty()
    val error = detail in state.detailErrors
    val required = detail in state.requiredDetails
    OutlinedTextField(
        value = value,
        onValueChange = { input ->
            // Only the last characters of an ID may be stored, so the field takes no more.
            val limited = if (detail == ConsentDetail.ID_PROOF_LAST_DIGITS) input.take(ID_DIGITS) else input
            flow.editDetail(detail, limited)
        },
        label = { Text(detailLabel(detail) + if (required) " *" else "") },
        isError = error,
        supportingText =
            if (error) {
                {
                    val problem = if (value.isBlank()) R.string.cms_consent_required else R.string.cms_consent_invalid
                    Text(stringResource(problem))
                }
            } else {
                null
            },
        keyboardOptions = KeyboardOptions(keyboardType = keyboardFor(detail)),
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
}

private const val ID_DIGITS = 4

private fun keyboardFor(detail: ConsentDetail): KeyboardType =
    when (detail) {
        ConsentDetail.MOBILE -> KeyboardType.Phone
        ConsentDetail.ORDER_DATE, ConsentDetail.ORDER_EXPIRY -> KeyboardType.Number
        else -> KeyboardType.Text
    }

@Composable
internal fun RecordStep(
    state: FlowState,
    actions: ConsentActions,
) {
    val flow = actions.flow
    var witness by rememberSaveable { mutableStateOf<String?>(null) }
    StepScaffold(
        title = stringResource(R.string.cms_consent_record_title),
        message = state.message,
        onBack = flow::back,
        primaryLabel = stringResource(R.string.cms_consent_record_use).takeIf { state.clip == ClipStatus.READY },
        primaryEnabled = true,
        onPrimary = { flow.useEvidence() },
    ) {
        Text(stringResource(R.string.cms_consent_record_hint, state.minClipSeconds))
        val seconds = state.clipMillis / MILLIS_PER_SECOND
        val clock = String.format(Locale.ROOT, "%d:%02d", seconds / SECONDS_PER_MINUTE, seconds % SECONDS_PER_MINUTE)
        Text(clock, style = MaterialTheme.typography.displaySmall)
        when (state.clip) {
            ClipStatus.RECORDING -> {
                LinearProgressIndicator(progress = { state.level.coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth())
                ActionButton(R.string.cms_consent_record_stop, flow::stopRecording)
            }
            ClipStatus.READY ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ActionButton(R.string.cms_consent_record_play, actions.play)
                    ActionButton(R.string.cms_consent_record_again, actions.startRecording)
                }
            ClipStatus.TOO_SHORT, ClipStatus.MOSTLY_SILENT -> {
                val problem =
                    if (state.clip == ClipStatus.TOO_SHORT) {
                        R.string.cms_consent_record_too_short
                    } else {
                        R.string.cms_consent_record_silent
                    }
                Text(stringResource(problem), color = MaterialTheme.colorScheme.error)
                ActionButton(R.string.cms_consent_record_again, actions.startRecording)
            }
            ClipStatus.NONE -> ActionButton(R.string.cms_consent_record_start, actions.startRecording)
        }
        if (state.clip != ClipStatus.RECORDING) {
            val name = witness
            if (name == null) {
                TextButton(onClick = { witness = "" }) { Text(stringResource(R.string.cms_consent_gesture)) }
            } else {
                OutlinedTextField(
                    value = name,
                    onValueChange = { witness = it },
                    label = { Text(stringResource(R.string.cms_consent_gesture_hint)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedButton(onClick = { flow.useEvidence(name) }, enabled = name.isNotBlank()) {
                    Text(stringResource(R.string.cms_consent_gesture_use))
                }
            }
        }
    }
}

private const val MILLIS_PER_SECOND = 1000
private const val SECONDS_PER_MINUTE = 60

@Composable
internal fun PurposesStep(
    state: FlowState,
    flow: ConsentFlow,
) {
    StepScaffold(
        title = stringResource(R.string.cms_consent_purposes_title),
        message = state.message,
        onBack = flow::back,
        primaryLabel = stringResource(R.string.cms_consent_accept),
        primaryEnabled = state.canAccept,
        onPrimary = flow::accept,
        secondary = { TextButton(onClick = flow::decline) { Text(stringResource(R.string.cms_consent_decline)) } },
    ) {
        Text(stringResource(R.string.cms_consent_purposes_hint))
        state.purposes.forEach { purpose ->
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(Modifier.weight(1f)) {
                    Text(purpose.name, style = MaterialTheme.typography.titleMedium)
                    purpose.description?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
                    if (purpose.required) {
                        Text(
                            stringResource(R.string.cms_consent_purpose_required),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
                Switch(
                    checked = state.choices[purpose.id] == true,
                    onCheckedChange = { flow.setChoice(purpose.id, it) },
                    modifier = Modifier.semantics { contentDescription = purpose.name },
                )
            }
        }
    }
}

@Composable
private fun ActionButton(
    label: Int,
    onClick: () -> Unit,
) {
    OutlinedButton(onClick = onClick) { Text(stringResource(label)) }
}

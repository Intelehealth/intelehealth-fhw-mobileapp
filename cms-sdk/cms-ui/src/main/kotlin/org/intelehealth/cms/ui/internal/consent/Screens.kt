package org.intelehealth.cms.ui.internal.consent

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import org.intelehealth.cms.jurisdiction.LanguageCode
import org.intelehealth.cms.ui.R
import java.util.Locale

@Composable
internal fun ConsentScreen(
    state: FlowState,
    actions: ConsentActions,
) {
    val flow = actions.flow
    when (state.step) {
        Step.LOADING -> Busy(R.string.cms_consent_loading)
        Step.ACCEPTING, Step.FINISHED -> Busy(null)
        Step.LOAD_FAILED ->
            StepScaffold(
                title = stringResource(R.string.cms_consent_title),
                message = state.message,
                onBack = flow::cancel,
                primaryLabel = stringResource(R.string.cms_consent_retry),
                primaryEnabled = true,
                onPrimary = flow::start,
            ) {}
        Step.PRE_SCREEN -> PreScreenStep(state, flow)
        Step.NO_VALID_CONSENT ->
            StepScaffold(
                title = stringResource(R.string.cms_consent_no_valid_title),
                message = null,
                onBack = null,
                primaryLabel = stringResource(R.string.cms_consent_close),
                primaryEnabled = true,
                onPrimary = flow::closeNoValidConsent,
            ) { Text(stringResource(R.string.cms_consent_no_valid_body)) }
        Step.LANGUAGE -> LanguageStep(state, flow)
        Step.NOTICE -> NoticeStep(state, flow)
        Step.DETAILS -> DetailsStep(state, flow, actions.takePhoto)
        Step.RECORD -> RecordStep(state, actions)
        Step.PURPOSES -> PurposesStep(state, flow)
    }
}

@Composable
private fun Busy(label: Int?) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            CircularProgressIndicator()
            if (label != null) Text(stringResource(label))
        }
    }
}

@Composable
private fun PreScreenStep(
    state: FlowState,
    flow: ConsentFlow,
) {
    StepScaffold(
        title = stringResource(R.string.cms_consent_prescreen_title),
        message = state.message,
        onBack = flow::cancel,
        primaryLabel = stringResource(R.string.cms_consent_continue),
        primaryEnabled = state.answers.isComplete,
        onPrimary = flow::confirmPreScreen,
    ) {
        state.answers.questions.forEach { question ->
            YesNoQuestion(
                question = stringResource(questionText(question)),
                answer = state.answers.answer(question),
                onAnswer = { flow.answer(question, it) },
            )
        }
    }
}

private fun questionText(question: Question): Int =
    when (question) {
        Question.UNDER_18 -> R.string.cms_consent_q_under18
        Question.NEEDS_SUPPORT -> R.string.cms_consent_q_needs_support
        Question.CAN_DECIDE_WITH_SUPPORT -> R.string.cms_consent_q_can_decide
        Question.HAS_LAWFUL_GUARDIAN -> R.string.cms_consent_q_guardian
    }

@Composable
private fun LanguageStep(
    state: FlowState,
    flow: ConsentFlow,
) {
    var chosen by rememberSaveable { mutableStateOf(state.language?.value) }
    StepScaffold(
        title = stringResource(R.string.cms_consent_language_title),
        message = state.message,
        onBack = flow::back,
        primaryLabel = stringResource(R.string.cms_consent_continue),
        primaryEnabled = chosen != null,
        onPrimary = { chosen?.let { flow.chooseLanguage(LanguageCode(it)) } },
    ) {
        Text(stringResource(R.string.cms_consent_language_hint))
        state.languages.forEach { language ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .selectable(
                        selected = chosen == language.value,
                        role = Role.RadioButton,
                        onClick = { chosen = language.value },
                    ),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(selected = chosen == language.value, onClick = null)
                Text(languageName(language), Modifier.weight(1f))
            }
        }
    }
}

/** The language's own name (e.g. हिन्दी), or the code when the device cannot name it. */
private fun languageName(language: LanguageCode): String {
    val locale = Locale.forLanguageTag(language.value)
    val own = locale.getDisplayName(locale).replaceFirstChar { it.titlecase(locale) }
    val unnamed = own.isBlank() || own.equals(language.value, ignoreCase = true)
    return if (unnamed) language.value else "$own (${language.value})"
}

@Composable
private fun NoticeStep(
    state: FlowState,
    flow: ConsentFlow,
) {
    val missing = stringResource(R.string.cms_consent_notice_missing)
    StepScaffold(
        title = stringResource(R.string.cms_consent_notice_title),
        message = state.message ?: missing.takeIf { state.notice == null },
        onBack = flow::back,
        primaryLabel = stringResource(R.string.cms_consent_notice_read),
        primaryEnabled = state.notice != null,
        onPrimary = flow::noticeRead,
    ) {
        state.notice?.let { Text(it, style = MaterialTheme.typography.bodyLarge) }
        state.script?.let {
            Text(stringResource(R.string.cms_consent_script_title), style = MaterialTheme.typography.titleMedium)
            Text(it, style = MaterialTheme.typography.bodyLarge)
        }
    }
}

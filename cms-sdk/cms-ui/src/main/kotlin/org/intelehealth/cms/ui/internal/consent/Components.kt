package org.intelehealth.cms.ui.internal.consent

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import org.intelehealth.cms.jurisdiction.ConsentDetail
import org.intelehealth.cms.ui.R

/**
 * The frame every step uses: a heading, scrolling content, an error line and the
 * buttons at the bottom, kept above the keyboard.
 */
@Composable
internal fun StepScaffold(
    title: String,
    message: String?,
    onBack: (() -> Unit)?,
    primaryLabel: String?,
    primaryEnabled: Boolean,
    onPrimary: () -> Unit,
    secondary: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(Modifier.fillMaxSize().imePadding().padding(16.dp)) {
        Text(
            title,
            style = MaterialTheme.typography.headlineSmall,
            modifier = Modifier.semantics { heading() },
        )
        Spacer(Modifier.height(12.dp))
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = content,
        )
        if (message != null) {
            Text(
                message,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(vertical = 8.dp),
            )
        }
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (onBack != null) TextButton(onClick = onBack) { Text(stringResource(R.string.cms_consent_back)) }
            Spacer(Modifier.weight(1f))
            secondary?.invoke()
            if (primaryLabel != null) {
                Button(onClick = onPrimary, enabled = primaryEnabled) { Text(primaryLabel) }
            }
        }
    }
}

/** A question answered with two buttons; the chosen one is filled. */
@Composable
internal fun YesNoQuestion(
    question: String,
    answer: Boolean?,
    onAnswer: (Boolean) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(question, style = MaterialTheme.typography.bodyLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ChoiceButton(stringResource(R.string.cms_consent_yes), answer == true) { onAnswer(true) }
            ChoiceButton(stringResource(R.string.cms_consent_no), answer == false) { onAnswer(false) }
        }
    }
}

@Composable
internal fun ChoiceButton(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    if (selected) {
        Button(onClick = onClick) { Text(label) }
    } else {
        OutlinedButton(onClick = onClick) { Text(label) }
    }
}

@Composable
internal fun detailLabel(detail: ConsentDetail): String =
    stringResource(
        when (detail) {
            ConsentDetail.NAME -> R.string.cms_consent_detail_NAME
            ConsentDetail.RELATIONSHIP -> R.string.cms_consent_detail_RELATIONSHIP
            ConsentDetail.MOBILE -> R.string.cms_consent_detail_MOBILE
            ConsentDetail.ID_PROOF_TYPE -> R.string.cms_consent_detail_ID_PROOF_TYPE
            ConsentDetail.ID_PROOF_LAST_DIGITS -> R.string.cms_consent_detail_ID_PROOF_LAST_DIGITS
            ConsentDetail.VERIFIED_BY -> R.string.cms_consent_detail_VERIFIED_BY
            ConsentDetail.ORDER_ISSUING_BODY -> R.string.cms_consent_detail_ORDER_ISSUING_BODY
            ConsentDetail.ORDER_NUMBER -> R.string.cms_consent_detail_ORDER_NUMBER
            ConsentDetail.ORDER_DATE -> R.string.cms_consent_detail_ORDER_DATE
            ConsentDetail.ORDER_SCOPE -> R.string.cms_consent_detail_ORDER_SCOPE
            ConsentDetail.ORDER_EXPIRY -> R.string.cms_consent_detail_ORDER_EXPIRY
            else -> R.string.cms_consent_details_title
        },
    )

/** A detail option's label: known guardian authorities are translated, others shown readably. */
@Composable
internal fun optionLabel(option: String): String =
    when (option) {
        "COURT" -> stringResource(R.string.cms_consent_authority_COURT)
        "RPWD_DESIGNATED_AUTHORITY" -> stringResource(R.string.cms_consent_authority_RPWD_DESIGNATED_AUTHORITY)
        "LOCAL_LEVEL_COMMITTEE" -> stringResource(R.string.cms_consent_authority_LOCAL_LEVEL_COMMITTEE)
        else -> option.replace('_', ' ').lowercase().replaceFirstChar { it.uppercase() }
    }

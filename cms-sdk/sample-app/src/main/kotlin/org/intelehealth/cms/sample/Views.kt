package org.intelehealth.cms.sample

import android.content.Context
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import org.intelehealth.cms.core.AuthState
import java.util.Date

internal fun Context.button(
    label: String,
    onClick: () -> Unit,
): View =
    Button(this).apply {
        text = label
        setOnClickListener { onClick() }
    }

internal fun Context.field(
    hint: String,
    type: Int,
): EditText =
    EditText(this).apply {
        this.hint = hint
        inputType = type
    }

internal fun Context.note(text: String): View = TextView(this).apply { this.text = text }

internal fun AuthState.label(): String =
    when (this) {
        is AuthState.SignedIn -> "signed in as ${principal.value}"
        is AuthState.OtpSent -> "code sent"
        is AuthState.LockedOut -> "locked out until ${Date(untilEpochMillis)}"
        AuthState.SignedOut -> "signed out"
        AuthState.Delegated -> "gateway"
    }

package org.intelehealth.cms.sample

import android.content.Intent
import android.os.Bundle
import android.text.InputType
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import org.intelehealth.cms.auth.api.AuthModule
import org.intelehealth.cms.core.AuthState
import org.intelehealth.cms.core.CmsResult
import org.intelehealth.cms.core.IntelehealthCms
import org.intelehealth.cms.core.PrincipalId
import org.intelehealth.cms.directory.api.DirectoryModule
import org.intelehealth.cms.grievance.api.GrievanceModule
import org.intelehealth.cms.notifications.api.NotificationsModule
import org.intelehealth.cms.ui.consent.ConsentFlowContract
import org.intelehealth.cms.ui.consent.ConsentFlowRequest
import org.intelehealth.cms.ui.consent.ConsentFlowResult
import java.util.UUID
import kotlin.system.exitProcess

/**
 * One screen per mode (architecture doc: "A sample app in the repo shows both modes").
 * Principal mode: sign in with a one-time code, then read the directory, grievances and
 * notifications. Gateway mode: take an assisted consent with the cms-ui screens.
 */
class MainActivity : ComponentActivity() {
    private val cms get() = IntelehealthCms.get()
    private val mode by lazy { SampleMode.read(this) }
    private lateinit var log: TextView

    private val consent =
        registerForActivityResult(ConsentFlowContract()) { result ->
            show(
                when (result) {
                    is ConsentFlowResult.Accepted -> "Consent accepted, session ${result.sessionId}"
                    ConsentFlowResult.Refused -> "Consent refused"
                    ConsentFlowResult.NoValidConsent -> "No one can give valid consent"
                    ConsentFlowResult.Cancelled -> "Consent cancelled"
                },
            )
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val column = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        column.setPadding(PADDING, PADDING, PADDING, PADDING)
        column.addView(TextView(this).apply { text = "Mode: ${mode.name.lowercase()}" })
        column.addView(button("Switch mode (restarts the app)") { switchMode() })
        when (mode) {
            SampleMode.PRINCIPAL -> principalScreen(column)
            SampleMode.GATEWAY -> gatewayScreen(column)
        }
        log = TextView(this)
        column.addView(log)
        setContentView(ScrollView(this).apply { addView(column) })
    }

    private fun principalScreen(column: LinearLayout) {
        val auth = cms.moduleOrNull(AuthModule::class) ?: return column.addView(note("cms-auth not installed"))
        val userId = field("User id (e.g. OpenMRS ID)", InputType.TYPE_CLASS_TEXT)
        val otp = field("One-time code", InputType.TYPE_CLASS_NUMBER)
        column.addView(userId)
        column.addView(button("Send code") { run { auth.requestOtp(userId.text.toString()) } })
        column.addView(otp)
        column.addView(button("Sign in") { run { auth.login(userId.text.toString(), otp.text.toString()) } })
        column.addView(button("Sign out") { auth.signOut() })
        column.addView(button("Fiduciaries") { list(cms.moduleOrNull(DirectoryModule::class)?.fiduciaries()) })
        val grievances = cms.moduleOrNull(GrievanceModule::class)
        val notifications = cms.moduleOrNull(NotificationsModule::class)
        column.addView(button("My grievances") { signedIn(auth) { list(grievances?.grievances(it)) } })
        column.addView(button("Notifications") { signedIn(auth) { list(notifications?.notifications(it)) } })
        lifecycleScope.launch { auth.state.collect { show("Auth: ${it.label()}") } }
    }

    private fun gatewayScreen(column: LinearLayout) {
        column.addView(note("Takes consent for a new local patient, as the FHW app does at registration."))
        column.addView(button("Take consent") { consent.launch(ConsentFlowRequest(UUID.randomUUID().toString())) })
        column.addView(button("Sync now") { cms.syncNow() })
    }

    private fun signedIn(
        auth: AuthModule,
        block: (PrincipalId) -> Unit,
    ) {
        val state = auth.state.value
        if (state is AuthState.SignedIn) block(state.principal) else show("Sign in first")
    }

    private fun run(call: suspend () -> CmsResult<*>) {
        lifecycleScope.launch { show(call().describe()) }
    }

    private fun list(flow: Flow<CmsResult<out List<*>>>?) {
        if (flow == null) return show("Module not installed")
        lifecycleScope.launch { flow.collect { show(it.describe()) } }
    }

    private fun CmsResult<*>.describe(): String =
        when (this) {
            is CmsResult.Success -> "OK: ${(value as? List<*>)?.joinToString() ?: value}"
            // Show the localised message, never the server's text (architecture doc, error model).
            is CmsResult.Failure -> "Failed: ${cms.messages.forError(error)}"
        }

    private fun switchMode() {
        val next = if (mode == SampleMode.PRINCIPAL) SampleMode.GATEWAY else SampleMode.PRINCIPAL
        SampleMode.write(this, next)
        val restart = Intent(this, MainActivity::class.java)
        startActivity(restart.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK or Intent.FLAG_ACTIVITY_NEW_TASK))
        // The SDK is initialised once per process, so a new mode needs a new process.
        exitProcess(0)
    }

    private fun show(line: String) {
        log.text = "$line\n${log.text}"
    }

    private companion object {
        const val PADDING = 32
    }
}

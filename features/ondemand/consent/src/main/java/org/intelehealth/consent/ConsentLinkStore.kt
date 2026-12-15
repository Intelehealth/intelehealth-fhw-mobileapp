package org.intelehealth.consent

import android.content.Context
import org.json.JSONObject

/**
 * Which consent session belongs to which local patient, until the link is stored in
 * OpenMRS. Holds ids, the policy version and the age at consent; no names or audio.
 *
 * TEMP: entries are never removed and [bySession] scans them all; rework with the real
 * integration (store per-patient data in OpenMRS, keep only unlinked sessions here).
 */
internal class ConsentLinkStore(context: Context) {
    private val prefs = context.getSharedPreferences("cms_consent_links", Context.MODE_PRIVATE)

    class Entry(
        val patientUuid: String,
        val sessionId: String,
        val routeId: String,
        val policyVersion: String,
        val ageAtConsent: Int?,
        val bound: Boolean,
        val consentId: String?,
        val linked: Boolean,
    )

    @Synchronized
    fun get(patientUuid: String): Entry? = prefs.getString(KEY_PREFIX + patientUuid, null)?.let { read(patientUuid, it) }

    @Synchronized
    fun bySession(sessionId: String): Entry? =
        prefs.all.entries
            .filter { it.key.startsWith(KEY_PREFIX) }
            .mapNotNull { (key, value) -> (value as? String)?.let { read(key.removePrefix(KEY_PREFIX), it) } }
            .firstOrNull { it.sessionId == sessionId }

    /** A new consent for this patient; replaces any earlier one. */
    @Synchronized
    fun accepted(patientUuid: String, sessionId: String, routeId: String, policyVersion: String) =
        put(Entry(patientUuid, sessionId, routeId, policyVersion, null, false, null, false))

    @Synchronized
    fun update(patientUuid: String, change: (Entry) -> Entry) {
        get(patientUuid)?.let { put(change(it)) }
    }

    @Synchronized
    fun remove(patientUuid: String) = prefs.edit().remove(KEY_PREFIX + patientUuid).apply()

    @Synchronized
    fun move(from: String, to: String) {
        val entry = get(from) ?: return
        remove(from)
        put(entry.copyWith(patientUuid = to))
    }

    /** The patient whose consent screen is open, so the result survives process death. */
    var pendingPatient: String?
        @Synchronized get() = prefs.getString(KEY_PENDING, null)

        @Synchronized set(value) = prefs.edit().putString(KEY_PENDING, value).apply()

    private fun put(entry: Entry) {
        val json =
            JSONObject()
                .put("session", entry.sessionId)
                .put("route", entry.routeId)
                .put("policy", entry.policyVersion)
                .put("bound", entry.bound)
                .put("linked", entry.linked)
        entry.ageAtConsent?.let { json.put("age", it) }
        entry.consentId?.let { json.put("consent", it) }
        prefs.edit().putString(KEY_PREFIX + entry.patientUuid, json.toString()).apply()
    }

    private fun read(patientUuid: String, raw: String): Entry {
        val json = JSONObject(raw)
        return Entry(
            patientUuid = patientUuid,
            sessionId = json.getString("session"),
            routeId = json.getString("route"),
            policyVersion = json.getString("policy"),
            ageAtConsent = if (json.has("age")) json.getInt("age") else null,
            bound = json.optBoolean("bound"),
            consentId = json.optString("consent").ifEmpty { null },
            linked = json.optBoolean("linked"),
        )
    }

    private companion object {
        const val KEY_PREFIX = "patient:"
        const val KEY_PENDING = "pending_patient"
    }
}

internal fun ConsentLinkStore.Entry.copyWith(
    patientUuid: String = this.patientUuid,
    policyVersion: String = this.policyVersion,
    ageAtConsent: Int? = this.ageAtConsent,
    bound: Boolean = this.bound,
    consentId: String? = this.consentId,
    linked: Boolean = this.linked,
) = ConsentLinkStore.Entry(patientUuid, sessionId, routeId, policyVersion, ageAtConsent, bound, consentId, linked)

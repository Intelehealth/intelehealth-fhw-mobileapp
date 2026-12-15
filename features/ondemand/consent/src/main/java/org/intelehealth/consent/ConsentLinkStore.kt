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

    /**
     * A new consent for this patient. An earlier one is kept aside until the new one is released
     * ([released]), so a new consent discarded by the age check ([discardLatest]) leaves the patient
     * with what they had, e.g. the re-consent check at their next visit still asks.
     */
    @Synchronized
    fun accepted(patientUuid: String, sessionId: String, routeId: String, policyVersion: String) {
        keepAside(patientUuid, prefs.getString(KEY_PREFIX + patientUuid, null))
        put(Entry(patientUuid, sessionId, routeId, policyVersion, null, false, null, false))
    }

    /** The new consent was released: the one kept aside is replaced for good. */
    @Synchronized
    fun released(patientUuid: String) {
        update(patientUuid) { it.copyWith(bound = true) }
        prefs.edit().remove(PREVIOUS_PREFIX + patientUuid).apply()
    }

    /** The new consent was discarded: the one kept aside, if any, is the patient's again. */
    @Synchronized
    fun discardLatest(patientUuid: String) {
        val previous = prefs.getString(PREVIOUS_PREFIX + patientUuid, null)
        val edit = prefs.edit().remove(PREVIOUS_PREFIX + patientUuid)
        val key = KEY_PREFIX + patientUuid
        if (previous != null) edit.putString(key, previous) else edit.remove(key)
        edit.apply()
    }

    @Synchronized
    fun update(patientUuid: String, change: (Entry) -> Entry) {
        get(patientUuid)?.let { put(change(it)) }
    }

    /** Moves an unreleased consent to another patient (ABHA found them); their own one is kept aside. */
    @Synchronized
    fun move(from: String, to: String) {
        val entry = get(from) ?: return
        prefs.edit().remove(KEY_PREFIX + from).remove(PREVIOUS_PREFIX + from).apply()
        keepAside(to, prefs.getString(KEY_PREFIX + to, null))
        put(entry.copyWith(patientUuid = to))
    }

    private fun keepAside(patientUuid: String, raw: String?) {
        // Only a released consent is worth restoring. An unreleased one is replaced outright, and
        // a released one already kept aside behind it stays.
        val released = raw?.let { runCatching { JSONObject(it).optBoolean("bound") }.getOrDefault(false) } == true
        if (released) prefs.edit().putString(PREVIOUS_PREFIX + patientUuid, raw).apply()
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
        const val PREVIOUS_PREFIX = "previous:"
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

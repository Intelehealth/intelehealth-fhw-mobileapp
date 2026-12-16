package org.intelehealth.consent

import android.content.Context
import org.json.JSONObject

/**
 * Which consent session belongs to which local patient, until the link is stored in
 * OpenMRS. Holds ids, the policy version and the age at consent; no names or audio.
 *
 * Each patient has a current entry, and may have one kept aside while a newer consent awaits its
 * age check ([accepted], [discardLatest]). A consent that is replaced before its link is stored
 * waits under its session id until [ConsentSynced][org.intelehealth.cms.consent.api.ConsentSynced]
 * links it, so its audio is still released.
 *
 * TEMP: linked entries are never removed and [bySession] scans them all; rework with the real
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
    fun get(patientUuid: String): Entry? =
        prefs.getString(KEY_PREFIX + patientUuid, null)?.let { read(it, patientUuid) }

    /** The entry for [sessionId] wherever it is kept: current, kept aside or waiting for its link. */
    @Synchronized
    fun bySession(sessionId: String): Entry? = findSession(sessionId)?.second

    /** Changes the entry for [sessionId] where it is kept; one waiting only for its link goes once linked. */
    @Synchronized
    fun updateSession(sessionId: String, change: (Entry) -> Entry) {
        val (key, entry) = findSession(sessionId) ?: return
        val changed = change(entry)
        if (key.startsWith(UNLINKED_PREFIX) && changed.linked) {
            prefs.edit().remove(key).apply()
        } else {
            prefs.edit().putString(key, write(changed)).apply()
        }
    }

    /**
     * A new consent for this patient. An earlier released one is kept aside until the new one is
     * released ([released]), so a new consent discarded by the age check ([discardLatest]) leaves the
     * patient with what they had, e.g. the re-consent check at their next visit still asks.
     */
    @Synchronized
    fun accepted(patientUuid: String, sessionId: String, routeId: String, policyVersion: String) {
        keepAside(patientUuid)
        put(Entry(patientUuid, sessionId, routeId, policyVersion, null, false, null, false))
    }

    /** The new consent was released: the one kept aside is replaced, and waits only for its link. */
    @Synchronized
    fun released(patientUuid: String) {
        update(patientUuid) { it.copyWith(bound = true) }
        retire(PREVIOUS_PREFIX + patientUuid)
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
        prefs.edit().remove(KEY_PREFIX + from).apply()
        retire(PREVIOUS_PREFIX + from)
        keepAside(to)
        put(entry.copyWith(patientUuid = to))
    }

    /**
     * Before a new consent replaces the patient's current one: a released one is kept aside (one
     * already aside is retired), an unreleased one is replaced outright.
     */
    private fun keepAside(patientUuid: String) {
        val current = get(patientUuid)?.takeIf { it.bound } ?: return
        retire(PREVIOUS_PREFIX + patientUuid)
        prefs.edit().putString(PREVIOUS_PREFIX + patientUuid, write(current)).apply()
    }

    /** Removes the entry at [key]; if its link is not stored yet, it waits under its session id. */
    private fun retire(key: String) {
        val entry = prefs.getString(key, null)?.let { readAt(key, it) }
        val edit = prefs.edit().remove(key)
        if (entry != null && entry.bound && !entry.linked) {
            edit.putString(UNLINKED_PREFIX + entry.sessionId, write(entry))
        }
        edit.apply()
    }

    private fun findSession(sessionId: String): Pair<String, Entry>? =
        prefs.all.entries
            .filter { (key, _) -> PREFIXES.any(key::startsWith) }
            .firstNotNullOfOrNull { (key, value) ->
                (value as? String)?.let { readAt(key, it) }?.takeIf { it.sessionId == sessionId }?.let { key to it }
            }

    /** The patient whose consent screen is open, so the result survives process death. */
    var pendingPatient: String?
        @Synchronized get() = prefs.getString(KEY_PENDING, null)

        @Synchronized set(value) = prefs.edit().putString(KEY_PENDING, value).apply()

    private fun put(entry: Entry) {
        prefs.edit().putString(KEY_PREFIX + entry.patientUuid, write(entry)).apply()
    }

    private fun write(entry: Entry): String {
        val json =
            JSONObject()
                .put("patient", entry.patientUuid)
                .put("session", entry.sessionId)
                .put("route", entry.routeId)
                .put("policy", entry.policyVersion)
                .put("bound", entry.bound)
                .put("linked", entry.linked)
        entry.ageAtConsent?.let { json.put("age", it) }
        entry.consentId?.let { json.put("consent", it) }
        return json.toString()
    }

    /** Patient and kept-aside keys end in the patient uuid; waiting ones end in the session id. */
    private fun readAt(key: String, raw: String): Entry? =
        read(raw, key.substringAfter(':').takeUnless { key.startsWith(UNLINKED_PREFIX) })

    /**
     * Entries written before the patient uuid was stored in them take it from their key. An entry
     * that cannot be read (corrupt, or missing a field) is skipped rather than failing every lookup.
     */
    private fun read(raw: String, keyPatient: String?): Entry? =
        runCatching { parse(raw, keyPatient) }.getOrNull()

    private fun parse(raw: String, keyPatient: String?): Entry? {
        val json = JSONObject(raw)
        val patientUuid = json.optString("patient").ifEmpty { keyPatient } ?: return null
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
        const val UNLINKED_PREFIX = "unlinked:"
        val PREFIXES = listOf(KEY_PREFIX, PREVIOUS_PREFIX, UNLINKED_PREFIX)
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

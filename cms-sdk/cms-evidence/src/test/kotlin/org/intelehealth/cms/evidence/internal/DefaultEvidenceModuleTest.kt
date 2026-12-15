package org.intelehealth.cms.evidence.internal

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonPrimitive
import org.intelehealth.cms.core.Binding
import org.intelehealth.cms.core.CmsError
import org.intelehealth.cms.core.CmsResult
import org.intelehealth.cms.core.EvidenceUploadStep
import org.intelehealth.cms.core.PrincipalId
import org.intelehealth.cms.evidence.api.ClipPlayer
import org.intelehealth.cms.evidence.api.ClipQuality
import org.intelehealth.cms.evidence.api.Evidence
import org.intelehealth.cms.evidence.api.EvidenceKind
import org.intelehealth.cms.evidence.api.EvidenceState
import org.intelehealth.cms.evidence.api.RecordedClip
import org.intelehealth.cms.jurisdiction.india.DpdpIndia
import org.intelehealth.cms.testing.TestCoreDependencies
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DefaultEvidenceModuleTest {
    private val deps = TestCoreDependencies(DpdpIndia)
    private var played: ByteArray? = null
    private val module =
        DefaultEvidenceModule(
            deps,
            players = { audio, duration ->
                played = audio
                FakePlayer(duration)
            },
        )

    private fun goodClip(): RecordedClip {
        val samples = clip(16.0)
        val quality = ClipQualityCheck.analyze(samples, samples.size, SAMPLE_RATE, 15, 0.5)
        return RecordedClip(Wav.encode(samples, samples.size, SAMPLE_RATE), quality.durationMillis, quality)
    }

    private suspend fun saved(): Evidence = (module.saveClip(goodClip()) as CmsResult.Success).value

    @Test
    fun savesAnAcceptableClipEncryptedWithItsHashAndWipesMemory() =
        runTest {
            val clip = goodClip()
            val wav = clip.wav.copyOf()
            val evidence = (module.saveClip(clip) as CmsResult.Success).value

            assertEquals(EvidenceKind.AUDIO, evidence.kind)
            assertEquals(EvidenceState.STORED, evidence.state)
            assertEquals(Sha256(wav).hex, evidence.sha256)
            assertEquals(16_000L, evidence.durationMillis)
            assertArrayEquals(wav, deps.vault.files["evidence/${evidence.id}.bin"])
            assertTrue(clip.isDiscarded)
        }

    @Test
    fun refusesAClipThatFailedTheCheck() =
        runTest {
            val short = RecordedClip(ByteArray(10), 3_000, ClipQuality.TooShort(3_000, 15_000))
            val result = module.saveClip(short)
            assertTrue((result as CmsResult.Failure).error is CmsError.PolicyViolation)
            assertTrue(deps.vault.files.isEmpty())
        }

    @Test
    fun photoMustBeAnImageWithinTheSizeLimit() =
        runTest {
            val pdf = module.savePhoto(ByteArray(10), "application/pdf")
            assertTrue((pdf as CmsResult.Failure).error is CmsError.Validation)
            val tooBig = ByteArray((deps.config.value.maxAttachmentBytes + 1).toInt())
            val big = module.savePhoto(tooBig, "image/jpeg")
            assertTrue((big as CmsResult.Failure).error is CmsError.AttachmentTooLarge)
            assertTrue(module.savePhoto(ByteArray(10) { 7 }, "image/jpeg") is CmsResult.Failure)
            assertTrue(module.savePhoto(JpegMetadataTest.withGps(), "image/png") is CmsResult.Failure)
            val photo = (module.savePhoto(JpegMetadataTest.withGps(), "image/jpeg") as CmsResult.Success).value
            assertEquals(EvidenceKind.ORDER_PHOTO, photo.kind)
            val stored = EvidenceStore(deps.vault).data(photo.id)!!
            assertFalse(stored.decodeToString(throwOnInvalidSequence = false).contains("GPS"))
        }

    @Test
    fun witnessedGestureNeedsANameAndHasNothingToUpload() =
        runTest {
            assertTrue((module.recordWitnessedGesture("  ") as CmsResult.Failure).error is CmsError.Validation)
            val gesture = (module.recordWitnessedGesture("Asha Devi") as CmsResult.Success).value
            assertEquals("Asha Devi", gesture.witnessName)
            assertTrue(module.queueUpload(gesture.id, "p-1", PrincipalId("P1"), null) is CmsResult.Failure)
            module.confirmLinked(gesture.id)
            assertEquals(EvidenceState.RELEASED, module.get(gesture.id)?.state)
        }

    @Test
    fun queueUploadParksUnderTheBindingWithAFixedKey() =
        runTest {
            val evidence = saved()
            val binding = Binding("reg-7", listOf("user_id"))
            val queued = (module.queueUpload(evidence.id, "p-1", null, binding) as CmsResult.Success).value

            assertEquals("consent-audio-2026-12-11-p-1-${evidence.id}", queued.objectKey)
            val item = deps.outbox.items.single()
            assertEquals(EvidenceUploadStep.FUNCTION, item.function)
            assertTrue(item.isParked)
            assertEquals(queued.objectKey, item.body[EvidenceUploadStep.OBJECT_KEY]?.jsonPrimitive?.content)
            assertEquals(EvidenceState.QUEUED, module.get(evidence.id)?.state)

            // Queueing again returns the same upload instead of a second one.
            val again = (module.queueUpload(evidence.id, "p-1", null, binding) as CmsResult.Success).value
            assertEquals(queued.ticketId, again.ticketId)
            assertEquals(1, deps.outbox.items.size)
        }

    @Test
    fun localCopyGoesOnlyAfterUploadAndLink() =
        runTest {
            val evidence = saved()
            val store = EvidenceStore(deps.vault)
            module.confirmLinked(evidence.id)
            assertTrue("evidence/${evidence.id}.bin" in deps.vault.files)

            store.update(evidence.id) { it.uploaded = true }
            assertFalse("evidence/${evidence.id}.bin" in deps.vault.files)
            assertEquals(EvidenceState.RELEASED, module.get(evidence.id)?.state)
        }

    @Test
    fun aReleasedItemKeepsNoObjectKeyHashOrWitness() =
        runTest {
            val evidence = saved()
            module.queueUpload(evidence.id, "p-1", PrincipalId("P1"), null)
            module.confirmLinked(evidence.id)
            EvidenceStore(deps.vault).update(evidence.id) { it.uploaded = true }
            val released = module.get(evidence.id)!!
            assertEquals(EvidenceState.RELEASED, released.state)
            assertNull(released.objectKey)
            assertNull(released.sha256)
            assertTrue(module.queueUpload(evidence.id, "p-1", PrincipalId("P1"), null) is CmsResult.Failure)
            assertEquals(1, deps.outbox.items.size)

            val gesture = (module.recordWitnessedGesture("Asha Devi") as CmsResult.Success).value
            module.confirmLinked(gesture.id)
            assertNull(module.get(gesture.id)!!.witnessName)
        }

    @Test
    fun queueingAgainAfterTheUploadWasDiscardedMakesANewOne() =
        runTest {
            val evidence = saved()
            val binding = Binding("reg-7", emptyList())
            val first = (module.queueUpload(evidence.id, "p-1", null, binding) as CmsResult.Success).value
            deps.outbox.discard("reg-7")

            val again = (module.queueUpload(evidence.id, "p-1", null, binding) as CmsResult.Success).value
            assertTrue(first.ticketId != again.ticketId)
            assertEquals(1, deps.outbox.items.size)
        }

    @Test
    fun discardLeavesNoTrace() =
        runTest {
            val evidence = saved()
            module.discard(evidence.id)
            assertTrue(deps.vault.files.isEmpty())
            assertNull(module.get(evidence.id))
        }

    @Test
    fun playerReadsTheDecryptedAudio() =
        runTest {
            val evidence = saved()
            val player = (module.player(evidence.id) as CmsResult.Success).value
            assertEquals(16_000L, player.durationMillis)
            assertEquals(evidence.sizeBytes, played?.size?.toLong())
            assertTrue(module.player("missing") is CmsResult.Failure)
        }

    @Test
    fun configCanRaiseTheMinimumClipLength() =
        runTest {
            val strict = TestCoreDependencies(DpdpIndia, mapOf("evidence.minClipSeconds" to JsonPrimitive(20)))
            val config = strict.config.value
            val samples = clip(16.0)
            val minSeconds = config.minClipSeconds
            assertEquals(20, minSeconds)
            val silence = config.maxSilenceRatio
            val quality = ClipQualityCheck.analyze(samples, samples.size, SAMPLE_RATE, minSeconds, silence)
            assertTrue(quality is ClipQuality.TooShort)
        }

    private class FakePlayer(
        override val durationMillis: Long,
    ) : ClipPlayer {
        override val isPlaying = MutableStateFlow(false)

        override fun play() {
            isPlaying.value = true
        }

        override fun pause() {
            isPlaying.value = false
        }

        override fun stop() = pause()

        override fun release() = pause()
    }
}

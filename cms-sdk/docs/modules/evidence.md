# cms-evidence

**Public interface:** `EvidenceModule`

Consent evidence for assisted registration: the audio clip, the photo of a lawful
guardian's order, or a witnessed gesture for a patient who cannot speak.

## Lifecycle

| Step | Call | What happens |
|---|---|---|
| Record | `newRecorder()`, `start()`, `stop()` | 16 kHz mono audio, kept in memory only. `stop()` returns a `RecordedClip` with its `ClipQuality`. |
| Check | `clip.quality` | At least `evidence.minClipSeconds` (pack minimum 15 s) and at most `evidence.maxSilenceRatio` silent (pack maximum 0.5). Re-record with a new recorder. |
| Play back | `player(id)` | Decrypts into memory and plays; nothing is written to disk. |
| Save | `saveClip`, `savePhoto`, `recordWitnessedGesture` | Encrypted in the core vault (AES-256-GCM, Keystore key, no-backup storage) with its SHA-256. |
| Queue | `queueUpload(id, patientUuid, principal, binding)` | Fixes the S3 object key and queues the upload step in the outbox, parked under `binding` until the patient has an OpenMRS ID. |
| Upload | (background) | `EvidenceUploadHandler` gets a pre-signed URL through the gateway, then PUTs to S3 with `x-amz-checksum-sha256`. Retries network errors and expired URLs. |
| Link | `confirmLinked(id)` | The host stored the link in OpenMRS. The local file is deleted once the upload is done. |
| Discard | `discard(id)` | Deletes file and metadata at once (consent refused, age mismatch). |

## Ordering with the consent record

The upload is an outbox step (`EvidenceUploadStep`, handled on the device). Queued under
the same principal before `record_consent`, it always runs first, so the object key in
the consent's proof metadata points at a file that is already in S3. A failed upload
holds the consent record behind it.

## What it calls

| Call | Where | Notes |
|---|---|---|
| `evidence/uploads/upload_url` | Intelehealth server, through the gateway | Open question B7 |
| `PUT <pre-signed URL>` | S3 | Open questions B15, B16 |

Uploads need `AuthMode.Gateway`; in principal mode the step is refused.

## Rules it asks the jurisdiction pack

`EvidencePolicy`: minimum clip length, maximum silence, whether a witnessed gesture is
allowed. Config may tighten these, never loosen them.

## Host app checklist

- Ask for `RECORD_AUDIO` before `start()`.
- Pass the locally generated patient UUID to `queueUpload`.
- Call `confirmLinked(id)` after saving the link in OpenMRS.

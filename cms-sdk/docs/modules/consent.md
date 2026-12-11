# cms-consent

**Public interface:** `ConsentModule`, `ConsentSession`

Assisted consent at registration (Audio Consent Capture Workflow). Consent is taken
before any personal details, and nothing reaches the CMS until the patient has an
OpenMRS ID.

## Session steps

| Step | Call | Rule |
|---|---|---|
| Pre-screen | `startAssistedSession(preScreen, policy, patientUuid)` | The pack picks the route. On `NO_VALID_CONSENT` (`route.canConsent == false`) guide the patient to a facility. |
| Language | `selectLanguage(code)` | Must be in `languages.allowed`. A new language means reading the notice again. |
| Notice | `markNoticeRead()` | Required before any evidence is attached. |
| Details | `setDetail(detail, value)` | Only the route's details. ID proof: last 4 characters only. Dates as `yyyy-MM-dd`. |
| Evidence | `attachEvidence(id)`, `attachOrderPhoto(id)` | Ids from `EvidenceModule`. A new clip replaces and deletes the earlier one. Order photo only on the lawful guardian route. |
| Purposes | `setChoice(purpose, granted)` | Every purpose starts off; nothing is pre-ticked. |
| Accept | `accept()` | Refused unless every rule passes and every required purpose is granted. Queues the uploads, then `record_parent_consent` (guardian routes) and `record_consent`, parked under one binding. |
| Age | `checkAge(age)` | `AgeCheck.Mismatch` discards the session; restart on the right route. |
| Age, later | `ConsentModule.checkAge(sessionId, age)` | The same check for a session taken in the cms-ui screen. |
| Bind | `bindPatient(openmrsId)` or `ConsentModule.bindPatient(sessionId, openmrsId)` | Fills `user_id` / `child_principal_id` and releases the queue. The module form works after an app restart. |
| Synced | `ConsentSynced` event | Store `consentId`, `ageAtConsent` and `policyVersion` in OpenMRS. |
| Linked | `confirmLinked(consentId)` | Local evidence is deleted once uploaded. |

`discard()` wipes an unbound session and its evidence. A bound consent can only be
withdrawn (`cms-rights`).

## Re-consent

`reconsentNeeded(policyVersionAtConsent, latestPolicyVersion, ageAtConsent, ageNow)`
returns `POLICY_CHANGED` or `REACHED_MAJORITY` (pack age of majority), or null.

## Provisional

Request bodies follow the workflow doc until the OpenAPI schema is published: open
questions B1, B9, B10, B17, B18, B19.

## Withdrawal

`ConsentModule` also implements `ConsentWithdrawal` (architecture doc: `withdraw_consent` and
`get_withdrawal_implications` belong to cms-consent).

| Call | What it does |
|---|---|
| `withdrawalImplications(principal, purposes)` | Asks the CMS what stops; show it before confirming. Empty list = all purposes. |
| `withdraw(principal, purposes, reason)` | Queued in the outbox with the time of the decision. At least one purpose. |
| `withdrawAll(principal, reason)` | Every consent. A separate call so an empty list can never mean "everything". |

Refused when the pack does not list withdrawal as a right. Body shape is provisional (B22).
How the FHW app offers withdrawal (this call, or a DPR request to the DPO) is open (P17).

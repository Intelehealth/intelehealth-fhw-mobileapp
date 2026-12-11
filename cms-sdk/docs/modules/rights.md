# cms-rights

**Public API:** `RightsModule`, `RightsRequest`, `Correction`, `CorrectionRecord`, `Nominee`,
`Nomination`, `PurgeRequest` (emits `CmsEvent.PrincipalDataErased`)

The data principal's rights besides consent (DPDP Act, Sections 11 to 14). Withdrawal is in
`ConsentModule` (architecture doc, API table).

| Call | CMS function | Notes |
|---|---|---|
| `requestErasure(principal, reason)` | `erasure_request` | On success, deletes the principal's cache and queued writes on the phone and emits `CmsEvent.PrincipalDataErased`. |
| `requestCorrection(principal, correction)` | `submit_correction` | Field and corrected value required. |
| `corrections(principal)` | `list_corrections` | `Flow`: cache first, then refreshed. |
| `nominate(principal, nominee)` | `create_nomination` | Name and relationship required. |
| `nominations(principal)` | `list_nominations` | `Flow`: cache first, then refreshed. |
| `revokeNomination(principal, id)` | `revoke_nomination` | |
| `purgeRequests(principal)` | `list_purge_requests` | Read only; purge confirmation stays on the backend (PURGE scope). |

Every call is refused with `PolicyViolation` when the jurisdiction pack does not list the
right. One-shot requests are not queued offline: the principal sees the result at once.

Request and response shapes are provisional (open questions B1, B23).

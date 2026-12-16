# cms-wallet

**Public API:** `WalletModule`, `WalletConsent`

The consent wallet is one CMS function, wallet `sync`, with an `action` per call. It needs the
API key scope, so it works only in **gateway mode**; in principal mode every call returns
`CmsError.ModuleUnavailable`.

| Call | Action | Notes |
|---|---|---|
| `consentDetails(principal)` | `GET_CONSENT_DETAILS` | Consent status per purpose. |
| `policyPurposes(principal)` | `GET_POLICY_PURPOSES` | Returned as core `Purpose`s. |
| `grant(principal, purposeIds)` | `GRANT_CONSENT` | Queued in the outbox with the time of the decision. At least one purpose. |
| `revoke(principal, purposeId)` | `REVOKE_PURPOSE` | Queued in the outbox with the time of the decision. |
| `globalErasure(principal)` | `GLOBAL_ERASURE` | On success, deletes the principal's data on the phone and emits `CmsEvent.PrincipalDataErased`. |

Path and shapes are provisional (open questions B1, B24).

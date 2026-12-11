# cms-auth

**Public API:** `AuthModule`

One-time-code sign-in for patient-facing apps (`AuthMode.Principal`).

| Call | CMS function | Notes |
|---|---|---|
| `requestOtp(userId)` | `request_principal_otp` (public) | State becomes `OtpSent`. |
| `login(userId, otp)` | `principal_login` (public) | Code checked on the phone first (4 to 8 digits). The token is stored with an Android Keystore key; state becomes `SignedIn`. |
| `signOut()` | — | Forgets the token on the phone. |
| `state` | — | `StateFlow<AuthState>`: SignedOut, OtpSent, SignedIn, LockedOut. |

Handled in core for every call: a 401 clears the token (state `SignedOut`); a 429 sets
`LockedOut` with its end time, and the SDK makes no call until it ends, so it never extends
the lock. Nothing about the user id, code or token is logged.

In gateway mode the host app owns the session: every call returns `ModuleUnavailable`.

Shapes, token lifetime and refresh are open (B4, B25).

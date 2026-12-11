# cms-policy

**Public interface:** `PolicyModule`

The fiduciary's active privacy policy: its version and the purposes a consent asks about.

- `activePolicy()` is cache first, as in the architecture doc: it uses the copy kept on the
  phone when there is one, and calls `get_active_policy` only when there is none.
- `activePolicy(refresh = true)` calls `get_active_policy` and caches the result. When
  offline (network or server error) it returns the cached copy; other errors are returned.
  Host apps call it in the background at start-up (the FHW plugin does) to keep the copy current.
- `cachedPolicy()` reads the cache only.

`ActivePolicy`, `Purpose` and `PurposeId` are in `cms-core`, so `cms-consent` uses them
without depending on this module. The response shape is provisional (open question B17).

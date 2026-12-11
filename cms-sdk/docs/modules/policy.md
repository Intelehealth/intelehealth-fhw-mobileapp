# cms-policy

**Public interface:** `PolicyModule`

The fiduciary's active privacy policy: its version and the purposes a consent asks about.

- `activePolicy(refresh = true)` calls `get_active_policy` and caches the result. When
  offline (network or server error) it returns the cached copy; other errors are returned.
- `activePolicy(refresh = false)` uses the cached copy without a call when there is one.
- `cachedPolicy()` reads the cache only.

`ActivePolicy`, `Purpose` and `PurposeId` are in `cms-core`, so `cms-consent` uses them
without depending on this module. The response shape is provisional (open question B17).

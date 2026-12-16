# cms-directory

**Public API:** `DirectoryModule`, `Fiduciary`, `Persona`

Public lists that need no sign-in, cached on the phone (cache first, then refreshed).

| Call | CMS function |
|---|---|
| `fiduciaries()` | `list_active_fiduciaries` |
| `personas(fiduciaryId)` | `list_fiduciary_personas` |

Entries the CMS returns without an id are skipped. Shapes are provisional (B1, B25).

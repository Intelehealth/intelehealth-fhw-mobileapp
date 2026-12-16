# 0004. Country rules live in jurisdiction packs

- Status: Accepted
- Date: 2026-12-09

## Context
Legal rules (age of consent, languages, guardians, grievance SLAs, data residency)
differ by country and change over time.

## Decision
Each rule is a small policy interface in `cms-jurisdiction-api`. A country implements
them all in a pack (`cms-jurisdiction-in-dpdp` first). Modules ask the pack; they never
hard-code a legal value. A pack depends only on `cms-jurisdiction-api`. A shared
conformance suite in `cms-testing` runs against every pack.

## Consequences
- A new country is a new pack and config file, not a fork.
- The policy interfaces must be general enough for the second country; build that pack
  early to prove them.

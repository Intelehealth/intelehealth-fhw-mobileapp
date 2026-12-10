# 0002. One Gradle module per API domain on a shared core

- Status: Accepted
- Date: 2026-12-09

## Context
Apps need different parts of the CMP IntegratorAPI, and countries need different features.

## Decision
Nine feature modules (`cms-auth` ... `cms-wallet`) depend only on `cms-core`, never on
each other. All modules release together under `cms-bom`. Country aggregates
(`cms-country-in`) bundle what a country needs.

## Consequences
- An app ships only what it uses; a module can be added or dropped alone.
- Shared needs must go into core, which needs care to keep small.

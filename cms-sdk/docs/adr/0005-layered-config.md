# 0005. Layered configuration with locked legal keys

- Status: Accepted
- Date: 2026-12-09

## Context
Fiduciaries need to switch modules, languages and UI per deployment without app
releases, but must not be able to switch off legal requirements.

## Decision
One JSON document, validated against a schema in core, resolved in five layers:
SDK defaults, pack defaults (locked legal minimums), bundled `cms-config.json`, signed
remote config (cached, last good copy kept), host-app overrides (UI and behaviour only).
A later layer wins only for keys an earlier layer marks as overridable. The result is an
immutable `ResolvedConfig` exposed as a `StateFlow`.

## Consequences
- Rules can roll out remotely.
- The remote config endpoint and its signing key need an owner (open question).

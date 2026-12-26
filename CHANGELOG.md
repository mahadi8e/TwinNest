# TwinSpace changes

[Project](README.md) · [বাংলা গাইড](Docs.md) · [Build and verification](docs/build.md)

## 4.0.7 · 26 December 2026

- Removed an activity scan, an extra Gservices lookup and reflection probes from account startup. Removed raw Android ID logging during Play Store and Play services startup.
- Use the recorded result recipient in the same Space for caller queries. A plain launch has no result recipient. Android handles launch identity.
- Removed the authenticator permission overrides at startup and service binding. The ActivityManager proxy now passes permission checks through to Android and preserves broadcast permission requirements. Some guests may now report a denied permission.
- Report unusable or lost account-service bindings and release them once, including when the callback arrives before the bind returns.
- Include the app version in exported diagnostics. Measure account preparation, connection and first callback separately.

**Known limitation** — Google check-in and the full sign-in flow inside a Space remain unverified. The lab stops before account entry.

## 4.0.6 · 26 December 2026

- Batched app picker lookups, deferred icons and refreshed changed modules.
- Reduced repeated Binder health checks and exposed account service errors.

## 4.0.5 · 24 December 2026

- Waited for Space services before launching an app and handled interrupted loads.

# AI providers

[English](README.md) · [Türkçe](README.tr.md) · [Deutsch](README.de.md) · [العربية](README.ar.md)

Provider-neutral execution contracts and adapter-specific configuration. Each adapter declares capabilities, supported tools, cost/time budgets, data access, network constraints and credentials handling. Select only evaluated providers allowed for the task classification. Local, commercial and open-weight options are supported design goals; no provider is currently implemented. Codex is one candidate, not a dependency. Provider configs must contain references to secrets, never secret values.

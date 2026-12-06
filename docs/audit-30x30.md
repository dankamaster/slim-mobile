# 30×30 v0.2

30 backend families × 30 deterministic cases, fresh SQLite databases. Baseline loaded from immutable v0.1 commit. The audit compares JSON schema, privacy allowlists, evidence, transactions, links and interval reporting. The baseline's missing interval report is an unimplemented capability, not a bug. Variants share rules; 900 passes do not represent 900 independent feature tests. Android tests and physical acceptance remain separate. CI saves full per-case results as artifacts. Run `python3 server/audit_30x30.py --baseline` from repository root.

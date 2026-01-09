# Review: “Global Multi-Region Launch” proposal

## Summary (quick take) ✅
The proposal correctly targets availability and perceived-latency improvements, but it conflicts with our current single-region, single-primary design and the synchronous notification behavior in `OrderService`. Implementing it as‑is would introduce significant operational, correctness, security, and cost risks — **reject as-is**; require an RFC + small refactor and a 2-region pilot.

---

## Why this conflicts with the current implementation 🔍
- The codebase is single-region with a single primary datastore (`OrderRepository`, `OrderService`) and synchronous flows for checkout/notification.
- `RabbitMQConfig.java` and current messaging patterns assume a single control plane — they don't provide cross-region replication, transactional outboxes, or CDC.
- Proposal assumes distributed-consistency guarantees that are not present in the current architecture.

---

## Major risks & trade-offs ⚠️

| Proposal item | Primary risk | Impact / example |
|---|---:|---|
| 10+ independent K8s clusters | Data divergence, operational complexity | Cross-region write conflicts, complex runbooks, significant SRE burden |
| Full-scale debug logging globally | PII leakage, cost, signal noise | GDPR violations, high egress/logging costs, alert fatigue |
| Same DB logic across AWS & Azure | Hidden incompatibilities | Different managed DB semantics, networking/IAM mismatch |
| Send notifications inside DB tx | Data inconsistency, long tx | Transaction timeouts, duplicate notifications on retry |


---

## Technical objections & safer alternatives 🛠️
- Sending notifications inside DB tx — unacceptable. Use a Transactional Outbox or CDC + idempotent consumer instead.
- Multi-region active‑active — don’t start there. Pilot with geo-read replicas or active‑passive failover; evaluate distributed SQL (CockroachDB/YugabyteDB) before active‑active.
- Full debug logging — implement sampled, structured logs with PII redaction and dynamic log-levels behind a feature flag.
- Multi-cloud DB parity — prefer cloud-agnostic deployment + single logical primary or a true multi-region DB; do not duplicate DB logic across providers without an abstraction and tests.

---

## Decision (short) ✅/❌/⏳
- Decision: **Reject the proposal as‑is.**
- Path to approval: accept an RFC + prototype (transactional outbox + 2-region pilot) that satisfies the acceptance criteria below.

---

## Required changes (must be in the RFC + prototype) 📋
1. Architecture RFC with diagrams: data partitioning, consistency model, failure modes, and runbooks.  
2. Prototype PR (small scope):
   - `Outbox` entity + `OutboxRepository` and background relay worker.
   - `OrderService.java` writes order + outbox in the same DB tx; publishing happens asynchronously.
   - Integration tests for delivery guarantees and idempotency.
   - 2-region pilot (read-replicas or distributed DB) — no broad 10+ rollout.
3. Observability & safety: log sampling, PII redaction, dynamic log-levels, SLO dashboards, alerts.
4. Security & compliance: data residency, encryption, IAM, and threat model.
5. Cost estimate, rollback plan, and canary strategy.

---

## Concrete implementation suggestions (developer-level) 🔧
- Pattern: Transactional Outbox → Broker relay (or CDC via Debezium) → idempotent notifier.
- Files to add/modify:
  - `OrderService.java` — write `Order` + `OutboxEvent` in one tx.
  - Add `Outbox` entity and `OutboxRepository`.
  - Add `OutboxRelay` component to publish to `RabbitMQ` safely with idempotency keys.
  - Add integration tests under `src/test/java/...` validating ordering, retries, and duplicate suppression.
- Logging: structured logs, configurable `logging.level.*` in `application.properties`, and scrubbing of sensitive fields from `User`/payment objects.

---

## Rollout plan (high level) 🚀
1. RFC + architecture review (block PR until RFC accepted) — ~1 week.  
2. Pilot: outbox + 2-region read-replica (no cross-region writes) — validate under failure — 2–4 weeks.  
3. Canary: 5–10% traffic to region B, measure SLOs, rollback on signals — 1 week.  
4. Iterate and only then expand regions incrementally with full runbooks.

---

## Acceptance criteria for follow-up PR (must-haves) ✅
- Unit + integration tests proving notification delivery guarantees and idempotency.
- Performance/regression tests showing acceptable checkout latency change (define threshold in RFC).
- Observability: dashboards + alerts for replication lag, error rate, and outbox queue depth.
- Completed security & compliance checklist.
- Documented rollback + migration plan.

---

## Next steps ▶️
1. Open an RFC covering data model, consistency, cost, and runbooks (use this file as the review summary).  
2. Create a small scoped PR that implements the transactional outbox + relay and adds integration tests for correctness.  

> I appreciate the contributor's ambition — global scale is the right long‑term goal. The safe path is incremental: pilot, measure, and iterate. 💡

---

If useful, I can also draft the RFC template and a starter PR that implements the outbox + relay and tests.
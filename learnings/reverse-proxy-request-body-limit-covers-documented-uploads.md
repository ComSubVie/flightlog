# Reverse-Proxy Request-Body Limit Must Cover Documented Upload Limits

A reverse proxy on the documented deployment path must allow the largest request body that an approved specification accepts.

## What Happened

In FlightLog Compliance-01 run `Compliance-01-20261228-2230`, Auditor pass 1 found that `frontend/nginx.conf:5` sets `client_max_body_size 6m;`, while `docs/SPEC.md:323`, `docs/SPEC.md:346`, `backend/SPEC.md:176`, `backend/SPEC.md:216`, and `backend/SPEC.md:229` accept multipart files up to 64 MiB, and `compose.yaml:49-50` publishes only the frontend Nginx port (`8081`). Every deployed `/api` request therefore passes the proxy, which rejects request bodies above 6 MiB before backend validation or parsing runs. The Auditor opened follow-up ticket `harness/tickets/Bug-T31.md` and recorded the finding in `harness/runs/Compliance-01-20261228-2230/report.md` Finding 1. The Orchestrator independently checked the cited configuration and specification lines. The `413` behavior rests on the proxy directive and published-port evidence; no runtime request was sent through the Nginx container in this audit.

## Takeaway

When a specification raises or documents a request-body limit, check every reverse-proxy and server limit on the documented deployment entry path as well as the backend multipart limits. A proxy limit rejects valid documented requests before application validation runs and returns a different error shape than the application contract. When a check inspects deployment configuration, compare the proxy directive with the owning specification limit and the published ports that route requests through it.

## History

- 2026-12-28 (FlightLog/Compliance-01, run `Compliance-01-20261228-2230`, Auditor pass 1 candidate verified by Orchestrator): initial.

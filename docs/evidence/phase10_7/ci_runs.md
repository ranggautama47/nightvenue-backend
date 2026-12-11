# Phase 10.7 — GitHub Actions CI Runs

**Status:** `PARTIAL — ci-ml.yml push run #14 SUCCESS; ci-api.yml, docker.yml, and secret-scan.yml awaiting Draft PR targeting main`

| Workflow | Trigger | Run URL | Commit SHA | Job Result | Python Version | Evidence Link | Status |
|---|---|---|---|---|---|---|---|
| `ci-api.yml` | `push` to `main` (`api/**`, `.github/workflows/ci-api.yml`); `pull_request` to `main` | _pending_ | _pending_ | _pending_ | N/A | _pending_ | `NOT RUN` |
| `ci-ml.yml` | `push` to `main`, `feature/**` (`ml-service/**`, `.github/workflows/ci-ml.yml`); `pull_request` to `main` | [Run #14](https://github.com/ranggautama47/nightvenue-backend/actions/runs/48655251102) | `ca06112ea340d6a9df75913a8fd92253d7876bc2` | `lint-test`: `SUCCESS` (13/13 steps) | `3.12.9` | [Run #14](https://github.com/ranggautama47/nightvenue-backend/actions/runs/48655251102) | `PASS (push run on ca06112, ci-ml only)` |
| `docker.yml` | `push` / `pull_request` to `main` | _pending_ | _pending_ | _pending_ | N/A | _pending_ | `NOT RUN` |
| `secret-scan.yml` | `push` / `pull_request` to `main` | _pending_ | _pending_ | _pending_ | N/A | _pending_ | `NOT RUN` |

ca06112 modifies CI workflow triggers; Owner review of that change pending.

## Owner Steps to Populate This File

1. Push `feature/phase10-7-release-hardening` to `origin` (triggers `ci-ml.yml`).
2. Open a **Draft PR** into `main` (triggers `ci-api.yml`, `docker.yml`, `secret-scan.yml`, and `ci-ml.yml`).
3. Record each workflow's Run URL, Commit SHA, job result, and Python version in the table above.

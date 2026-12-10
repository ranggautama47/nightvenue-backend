# Phase 10.7 — GitHub Actions CI Runs

**Status:** `NOT RUN — awaiting Owner push and GitHub Actions results`

| Workflow | Trigger | Run URL | Commit SHA | Job Result | Python Version | Evidence Link | Status |
|---|---|---|---|---|---|---|---|
| `ci-api.yml` | `push` / `pull_request` to `main` | _pending_ | _pending_ | _pending_ | N/A | _pending_ | `NOT RUN` |
| `ci-ml.yml` | `push` to `main`, `feature/**`; `pull_request` to `main` | _pending_ | _pending_ | _pending_ | `3.12.9` (configured) | _pending_ | `NOT RUN` |
| `docker.yml` | `push` / `pull_request` to `main` | _pending_ | _pending_ | _pending_ | N/A | _pending_ | `NOT RUN` |
| `secret-scan.yml` | `push` / `pull_request` to `main` | _pending_ | _pending_ | _pending_ | N/A | _pending_ | `NOT RUN` |

## Owner Steps to Populate This File

1. Push `feature/phase10-7-release-hardening` to `origin` (triggers `ci-ml.yml`).
2. Open a **Draft PR** into `main` (triggers `ci-api.yml`, `docker.yml`, `secret-scan.yml`, and `ci-ml.yml`).
3. Record each workflow's Run URL, Commit SHA, job result, and Python version in the table above.

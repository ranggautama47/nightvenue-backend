# Phase 10.7 — GitHub Actions CI Runs

**Status:** `PASS` for the four reported PR workflows on PR #21 (head `405c9a5`, merged as `b513e3f`). Docker's GHCR login step was skipped on the pull request as expected; the Docker workflow run succeeded.

| Workflow | Trigger | Run | Commit | Result | Notes | Status |
|---|---|---:|---|---|---|---|
| `ci-api.yml` | PR #21 | #44 | `405c9a5` | `SUCCESS` | | `PASS` |
| `ci-ml.yml` | PR #21 | #15 | `405c9a5` | `SUCCESS` | | `PASS` |
| `docker.yml` | PR #21 | #45 | `405c9a5` | `SUCCESS` | GHCR login skipped on PR, expected | `PASS` |
| `secret-scan.yml` | PR #21 | #45 | `405c9a5` | `SUCCESS` | | `PASS` |

## PR #22 (Final Merged Candidate)

- **PR:** [#22](https://github.com/ranggautama47/nightvenue-backend/pull/22) (merged 2026-12-15)
- **Head SHA:** `59b82eb8d0e7d132d2d5e3fe530d1419c6fe7146`
- **Merge SHA:** `102d5f3afe4f3c89f43e60c54f995b13b45566b9`

| Workflow | Trigger | Run | Commit | Result | Notes | Status |
|---|---|---:|---|---|---|---|
| `ci-api.yml` | PR #22 | #46 | `59b82eb` | `SUCCESS` | Compile, Tests, Package, Docker build verification | `PASS` |
| `ci-ml.yml` | PR #22 | #17 | `59b82eb` | `SUCCESS` | Ruff, pytest, exact leakage, near-dup gate, Model K smoke, B2 reproducibility, container smoke | `PASS` |
| `docker.yml` | PR #22 | #47 | `59b82eb` | `SUCCESS` | API & ML image builds; GHCR login skipped on PR, expected | `PASS` |
| `secret-scan.yml` | PR #22 | #47 | `59b82eb` | `SUCCESS` | Gitleaks | `PASS` |

The workflow results are scoped to this PR run set. They do not establish production runtime configuration or global OpenAPI implementation/spec parity (`A14` remains **UNPROVEN / DEFERRED**).

## Documentation-only main release

- Main commit: `890c84989b00627279961131723026f6bfb624f3`.
- Docker workflow run #49 (`49529322722`): SUCCESS.
- Secret Scan workflow run #49 (`49529322942`): SUCCESS.
- API and ML push workflows were not triggered because their path filters exclude documentation-only changes. Their existing code-validation evidence remains PR #22 API #46 and ML #17 above.


## Final acceptance commit

- Main commit: `3d5c44e01ae59ad0eda513165532214a6c69538b` (pushed to `origin/main`).
- Docker workflow run #50 (`49592718632`): SUCCESS (API and ML image builds).
- Secret Scan workflow run #50 (`49592718372`): SUCCESS.
- API and ML push workflows were not triggered because their path filters exclude documentation-only changes; existing PR #22 API #46 and ML #17 remain the code-validation evidence.

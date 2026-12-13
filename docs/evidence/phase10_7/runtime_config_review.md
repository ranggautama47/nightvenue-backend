# Phase 10.7 Runtime Configuration Review

Static review only. No runtime, Docker, Maven, database, network, or provider commands were run. The evidence here supports configuration-file behavior only; it does not establish the effective configuration or reachability of any deployment.

| # | Area | Finding | Severity | Final status | Before | Change and after | Evidence / remaining decision |
|---|---|---|---|---|---|---|---|
| 1 | Published API port | API host mapping binds loopback and is suitable for the local Compose stack. | MEDIUM | **FIXED** | Earlier mapping `8080:8080` published on default host interfaces. | Commit `a5efd06` changed the mapping to `127.0.0.1:8080:8080`; Docker Compose is local-development configuration only. | `docker-compose.yml:38`; commit `a5efd06`. Production hosting remains undecided under ADR-019. |
| 2 | Profile and cookie security | No `application-prod.yml` exists; production profile and cookie enforcement cannot be verified from this repository's current hosting decision. | MEDIUM | **UNVERIFIED (accepted scope limitation)** | Compose uses local `dev` defaults with `AUTH_COOKIE_SECURE=false`; base application config defaults secure cookies to true and rejects false outside `dev`/`test`. | No production profile was added. Hosting remains undecided under ADR-019, so production-profile and cookie enforcement are accepted as unverified scope. | `docker-compose.yml:40,51`; `api/src/main/resources/application.yml:74`; `api/src/main/resources/application-dev.yml:1-3`; `api/src/main/java/com/nightvenue/api/auth/AuthSecurityConfiguration.java:53-55`; ADR-019. |
| 3 | Environment template coverage | `.env.example` omitted active application placeholders and Compose settings, including chat/ML tuning and Xendit timeout/reconciliation properties. | MEDIUM | **FIXED** | Several accepted application settings were absent; Compose also referenced deprecated Midtrans keys missing from the template. | Added documented names and their existing non-secret defaults; added blank Xendit callback-token placeholder with external-supply note; removed unused deprecated Midtrans pass-throughs from the API service. Secret values remain blank. | `.env.example:8-9,28-51,65-85`; `docker-compose.yml:54-73`; `api/src/main/resources/application.yml:29-66`. |
| 4 | Compose environment propagation | Selected template knobs for cache TTL, model lists, shift cutoff, and Xendit configuration were not forwarded to the API. | MEDIUM | **FIXED** | Compose passed none of those listed overrides, so API YAML fallback values were used inside the container. | Added explicit Compose mappings for the named supported knobs with defaults matching `application.yml`. Did not forward every application property: only identified deployment-facing settings previously documented in the template. | `docker-compose.yml:62-69`; `api/src/main/resources/application.yml:46,49,54-56,69`; `.env.example:19,68-69,81-85`. Effective container values are **UNVERIFIED**. |

## Other reviewed findings

| # | Area | Finding | Severity | Final status | Evidence / disposition |
|---|---|---|---|---|---|
| 5 | Healthchecks / volumes / restart | All services define healthchecks; only PostgreSQL has a named persistent volume; no restart policy is declared. | LOW | **UNVERIFIED** | `docker-compose.yml:13-19,27-32,74-78,90-101`. Static declarations were not runtime-tested; persistence intent and recovery behavior need operational confirmation. |
| 6 | Container images | Dockerfiles use version-tagged base images and run final images as non-root; tags are not immutable digests. | LOW | **FIXED** (repository configuration review) | `api/Dockerfile:2,7-8,18,22,29-37`; `ml-service/Dockerfile:2,10,14-16,20,23-36`. Finding retained as previously reviewed; runtime image identity is not verified. |
| 9 | Actuator exposure | Web exposure is limited to health/info; health details are hidden; environment/config properties are not exposed. | LOW | **FIXED** (repository configuration review) | `api/src/main/resources/application.yml:93-107`; `api/src/main/java/com/nightvenue/api/auth/AuthSecurityConfiguration.java:126,135`. Live endpoint behavior is unverified. |
| 10 | CORS / chat authorization | CORS is driven by configured origins; chat POST is explicitly public and rate limited by remote address. | OK | **FIXED** (repository configuration review) | `api/src/main/java/com/nightvenue/api/auth/AuthSecurityConfiguration.java:86-93,126-135`; `api/src/main/resources/application.yml:34`; `api/src/main/java/com/nightvenue/api/chat/ChatRateLimitInterceptor.java:28-39`. |
| 11 | ML token / BYOK key logging | ML token validation rejects absent/incorrect values and compares in constant time; BYOK key redacts in `toString`; request detail logging is disabled. | OK | **FIXED** (repository configuration review) | `ml-service/app/security.py:7-26`; `api/src/main/java/com/nightvenue/api/forecast/MlClient.java:54`; `api/src/main/java/com/nightvenue/api/chat/LlmCredentials.java:11,61`; `api/src/main/resources/application.yml:20-22`. Runtime log sinks were not inspected. |
| 12 | Example values | Secret values in `.env.example` are blank; service URLs and other defaults are non-secret configuration. | OK | **FIXED** | `.env.example:1-95`. Newly documented secrets remain blank. |

## Validation and limitations

- YAML indentation and structure were reviewed statically; no YAML parser or application build was run.
- Environment placeholders were compared statically across `application.yml`, `application-dev.yml`, Compose, and `.env.example`. Compose-only `ML_INTERNAL_TOKEN` is documented in the template; PostgreSQL interpolation uses the corresponding datasource variables. No unresolved active placeholder was found in the reviewed files.
- No secret values were added. New secret placeholders are blank; all added non-secret values match existing application YAML defaults.
- `git diff --check` was run; result is reported by the implementation handoff.
- Runtime deployment values, port exposure, profile activation, and actual API environment are **UNVERIFIED** because runtime/deployment access was prohibited.

## Overall status

**PARTIAL — finding 1 is fixed; finding 2 remains UNVERIFIED as an accepted scope limitation.** Findings 3 and 4 are fixed in repository configuration. No overall PASS is claimed.

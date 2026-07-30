# OWASP Dependency-Check — results

Scan: `mvn -Psecurity-scan dependency-check:check` (plugin 12.2.2, NVD database of 2026-07-30).
Full reports: `dependency-check-report.html` (for browsing) and `.json` (machine-readable) in this directory.

## Effect of the Spring Boot 3.5.0 → 3.5.16 bump

| | CVEs total | Critical | High | Medium | Low |
|---|---:|---:|---:|---:|---:|
| **Before** (Spring Boot 3.5.0) | 90 | 15 | 32 | 37 | 6 |
| **After** (Spring Boot 3.5.16) | **13** | **4** | **1** | 8 | 0 |

Bumping the parent lifted (via the BOM) `spring-core` 6.2.7→6.2.19,
`spring-security-*` 6.5.0→6.5.11, `jackson-databind` 2.19.0→2.21.4,
`tomcat-embed-core` 10.1.41→10.1.55 — and cleared the **entire** CVE debt in spring-core,
spring-security and oauth2-resource-server.

## State after the bump (13 CVEs)

| Dependency | max CVSS | Crit | High | Med | Note |
|---|---:|---:|---:|---:|---|
| `tomcat-embed-core` 10.1.55 | 9.1 | 4 | 1 | 3 | `provided` scope — on BTP Tomcat is supplied by the buildpack |
| `log4j-api` 2.24.3 | 6.9 | 0 | 0 | 3 | pinned by the BOM (3.5.16 still ships 2.24.3) |
| `commons-lang3` 3.17.0 | 5.3 | 0 | 0 | 1 | pinned by the BOM |
| `jackson-databind` 2.21.4 | 5.3 | 0 | 0 | 1 | pinned by the BOM |

Remaining Critical/High (all in `tomcat-embed-core` 10.1.55):
`CVE-2026-59084`, `CVE-2026-59083`, `CVE-2026-55276`, `CVE-2026-53434` (9.1),
`CVE-2026-53404` (7.3).

## Recommendation for the leftovers

1. **tomcat-embed-core (4 Crit + 1 High):** this is a `provided` jar — it is not packaged
   into the deployed WAR; at runtime on BTP the Tomcat from the SAP buildpack is used.
   The real exposure depends on the buildpack's Tomcat version, not on this artifact.
   These CVEs (2026-5xxxx) are very recent — most likely no patched Tomcat release exists
   yet. **Actions:** track the Tomcat version in the buildpack, and in the scan document/
   suppress these entries in `dependency-check-suppressions.xml` with a "provided — runtime
   Tomcat from the buildpack" note, rather than suppressing them silently.
2. **log4j-api / commons-lang3 / jackson-databind (Medium):** below the CI gate threshold
   (`failBuildOnCVSS=7`). They will clear with future Spring Boot patches.

## Final state — gate green (5 CVEs, all Medium)

After (1) bumping Spring Boot to 3.5.16, (2) suppressing the 5 Critical/High CVEs in
`tomcat-embed-*` (`provided` scope, runtime Tomcat from the buildpack) and (3) bumping
`log4j2.version` to 2.26.1 (which clears CVE-2026-34479, CVSSv3 7.5) — **`mvn -Psecurity-scan`
ends with `BUILD SUCCESS`**, no CVE ≥ 7.

The remaining **5 CVEs, all Medium** (below the `failBuildOnCVSS=7` gate):

| Dependency | Highest CVSSv3 |
|---|---:|
| `tomcat-embed-core` 10.1.55 | 6.5 (CVE-2026-55956/55955), 6.1 (CVE-2026-50229) |
| `jackson-databind` 2.21.4 | 5.3 (CVE-2026-54515) |
| `commons-lang3` 3.17.0 | 5.3 (CVE-2025-48924) |

They will clear with future Spring Boot / library patches.

> Methodological note: in the gate message DC prints the CVSSv4 score but gates on CVSSv3
> (for CVE-2026-34479 that was 6.9 vs 7.5 respectively) — when reading the report, look at CVSSv3.

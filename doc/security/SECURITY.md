# Security

This document describes the security posture of the Poland VAT payer validation
application and how to run its security tooling. It reflects the hardening work done
on the `fix/robustness-and-logging` branch.

## Reporting a vulnerability

For issues in this sample, follow the support channels in the [README](README.md#how-to-obtain-support)
(SAP Note 3034848, the FI-LOC-OVF support component, or the SAP Community). Do not
disclose exploit details in public issues before a fix is available.

## Threat model

The application is a stateless service that:

- accepts a caller-controlled XML request on `/validate` (and `/validate2`),
- downloads a ~200 MB 7-Zip archive from the Polish tax authority on `/download`
  (and `/download2`), extracts and parses it in memory,
- returns an XML response, including the SHA-512 checksum of the source file as proof
  of validation.

The primary attack surface is therefore **untrusted XML input** and **resource
consumption**. The list file host (`plikplaski.mf.gov.pl`) is fixed and fetched over
HTTPS, so it is treated as trusted.

## Controls in place

| Area | Control | Where |
| --- | --- | --- |
| XXE / entity expansion (CWE-611, CWE-776) | `DocumentBuilderFactory` hardened: DOCTYPE disallowed, external general/parameter entities off, secure processing on, XInclude off. Response `TransformerFactory` blocks external DTD/stylesheet access. | `service/XMLUtils.java` |
| Information disclosure (CWE-209) | Exceptions are logged server-side; callers receive a generic `<Error>` instead of a stack trace. | `controllers/DefaultController.java` |
| XML injection into responses (CWE-91) | Error messages are XML-escaped before being wrapped in `<Error>`. | `controllers/ErrorXml.java` and the exception classes |
| Denial of service (CWE-400) | Raw request size is bounded before parsing (`MAX_REQUEST_CHARS`); the number of `<Req>` per call is bounded (`MAX_REQUEST_COUNT`) to cap SHA-512 amplification. | `controllers/DefaultController.java`, `service/WhitelistServiceImpl.java` |
| Sensitive data in logs (CWE-532) | Tax numbers, bank account numbers and computed hashes are never logged. Remaining diagnostics are at `debug` and must stay off in production. | `service/ValidatorMem.java` |
| 7-Zip extraction | Entries are read fully (looped `read`) and the archive/channel are closed via try-with-resources. | `service/SevenZip.java` |
| Correct publication date | The key date is derived in `Europe/Warsaw`, independent of the container time zone. | `service/KeyDate.java` |
| Complete error logging | Every error path is recorded server-side: 5xx with stack trace, client 4xx at `warn`, and a whitelist-lookup `RuntimeException` (previously swallowed and returned as "not found") now logs before returning. | `controllers/DefaultController.java`, `service/ValidatorMem.java`, `service/WhitelistServiceImpl.java` |

### Authentication (draft, not yet enabled by default)

Endpoint authentication is provided as a **reviewable draft** using an XSUAA-backed
OAuth2 resource server:

- `config/SecurityConfiguration.java` requires an authenticated caller for every endpoint
  (stateless, JWT bearer token).
- `xs-security.json` defines the xsuaa instance (scope `$XSAPPNAME.Validate`).
- The manifests bind an `plwl-xsuaa` service instance.

This **changes the calling contract**: the SAP S/4HANA Online Validation Framework must
send a bearer token, and an xsuaa instance must be created and bound. Without a binding
the application fails closed (context does not start). See the deployment checklist in the
pull-request note before enabling it.

## Tuning knobs

- `MAX_REQUEST_CHARS` (`DefaultController`) — max raw payload size, default 20 MiB.
- `MAX_REQUEST_COUNT` (`WhitelistServiceImpl`) — max `<Req>` per call, default 50 000.

Set both to match legitimate mass-validation batch sizes for your landscape.

## Software composition analysis (SCA)

OWASP Dependency-Check is wired into a dedicated Maven profile so it does not affect
normal builds:

```bash
mvn -Psecurity-scan verify -DnvdApiKey=$NVD_API_KEY
```

- Off by default; enable with `-Psecurity-scan`.
- Fails the build on a dependency with CVSS >= 7 (High/Critical). **Currently green.**
- Reports (HTML + JSON) are written under `target/`; the latest snapshot is archived in `doc/security/`.
- Documented suppressions live in `dependency-check-suppressions.xml`.

An [NVD API key](https://nvd.nist.gov/developers/request-an-api-key) is strongly
recommended; without one the first database download takes hours and is heavily
rate-limited.

> Note: the `org.tukaani:xz` (pure-Java) dependency is **not** affected by the
> `xz-utils` backdoor CVE-2024-3094, which was in the native `liblzma` C library.

### Latest scan results

A full scan (NVD 2026-07-30) is archived under `doc/security/` (HTML + JSON report
and `SCA-SUMMARY.md`). Three changes took the findings from **90 CVEs (15 Critical /
32 High, gate red)** to **5 (all Medium, gate green)**:

1. **Spring Boot parent 3.5.0 → 3.5.16** — lifts the BOM-managed stack (spring-core,
   spring-security, jackson-databind, tomcat-embed-core): 90 → 13.
2. **Suppress the `tomcat-embed-*` Critical/High** (provided scope — see below): 13 → 8.
3. **Log4j 2.24.3 → 2.26.1** (`log4j2.version` override) — clears CVE-2026-34479
   (CVSSv3 7.5) in `log4j-api`: 8 → 5.

The remaining 5 are all Medium (max 6.5, below the CVSS ≥ 7 gate) in `tomcat-embed-core`,
`jackson-databind` and `commons-lang3`; they clear with future library patches. Keeping
the Spring Boot patch version current is the single most effective SCA control here.

> Reading the report: dependency-check prints the CVSSv4 score in the gate message but
> gates on CVSSv3 — always check the CVSSv3 score (e.g. CVE-2026-34479 is 6.9 v4 / 7.5 v3).

#### Tomcat findings and the buildpack

The Critical/High CVEs mapped to the `tomcat-embed-*` jars (core, websocket, …) are
suppressed in `dependency-check-suppressions.xml` (with a note), because those jars are
**`provided` scope**: they are not packaged into the deployed WAR. On SAP BTP the servlet
container is supplied by the `sap_java_buildpack_jakarta` buildpack, which SAP patches
independently, so the runtime exposure depends on the **buildpack's Tomcat version, not on
this artifact**. New `tomcat-embed-*` CVEs still surface for review.

**Operational task:** track the Tomcat version delivered by the buildpack and keep the
buildpack current, since that — not this build — determines the running Tomcat.

## Building and testing

```bash
mvn -DskipTests=false test    # unit tests, incl. an XXE regression test
mvn -DskipTests package       # produce the deployable WAR
```

Requires JDK 17 and Maven 3.9+.

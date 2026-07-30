# Deploying to SAP BTP Cloud Foundry (DEV / QST / PRD)

This app is stateless but has two hard runtime dependencies on Cloud Foundry:

- an **xsuaa** service instance (authentication, finding #4 — the context fails to
  start without it),
- a **logging** service instance for durable, searchable logs.

Bind both **in every space** (DEV, QST, PRD). Build the WAR once and promote the same
artifact across environments; only the service bindings and manifest values differ.

## 1. Build

```bash
mvn -DskipTests package        # target/whitelist-0.0.1-SNAPSHOT.war
```

## 2. Log in and target the environment

```bash
cf api https://api.cf.<region>.hana.ondemand.com
cf login --sso
cf target -o <org> -s <space>   # repeat per environment: DEV, QST, PRD
```

## 3. Create the services (once per space)

```bash
# Authentication (from xs-security.json). If DEV/QST/PRD share one subaccount,
# give each a unique xsappname (edit xs-security.json or use -c with a per-env file).
cf create-service xsuaa application plwl-xsuaa -c xs-security.json

# Durable logging. Pick ONE of the following depending on what your landscape offers:
#   a) Application Logging Service (Kibana)
cf create-service application-logs standard plwl-logs
#   b) SAP Cloud Logging (OpenSearch Dashboards) — follow its onboarding, then bind
#      the resulting instance in place of plwl-logs below.
```

Check readiness:

```bash
cf services            # both should show 'create succeeded'
```

## 4. Push

The manifests already reference the services (`plwl-xsuaa`, and an optional logging
instance) and set `SPRING_PROFILES_ACTIVE: cloud`, which turns on JSON logging.

```bash
cf push -f manifest.yml            # set the app name / route per environment
# or, from Business Application Studio:
cf push -f src/manifest_bas.yml
```

If the logging instance name differs from `plwl-logs`, bind it explicitly and restage:

```bash
cf bind-service plwl-<env> plwl-logs
cf restage plwl-<env>
```

## 5. Logs

```bash
cf logs plwl-<env> --recent     # quick, ephemeral buffer (lost on restart)
cf logs plwl-<env>              # live tail
```

For persistence and search, use the bound logging service's dashboard
(Kibana / OpenSearch) from the BTP cockpit of that space. With
`SPRING_PROFILES_ACTIVE=cloud` the app emits **one JSON event per log line**, so a
stack trace stays a single searchable event (see `logback-spring.xml`).

Temporarily raise the log level without rebuilding:

```bash
cf set-env plwl-<env> LOGGING_LEVEL_COM_SAP_POLAND_WHITELIST DEBUG
cf restage plwl-<env>
```

Keep **PRD at INFO** (the `debug` traces in `ValidatorMem` are verbose; they contain no
tax/account numbers, but they are noise in production).

## 6. Per-environment checklist

| Step | DEV | QST | PRD |
| --- | :---: | :---: | :---: |
| `cf create-service xsuaa … -c xs-security.json` | ✅ | ✅ | ✅ |
| unique `xsappname` (only if the 3 envs share one subaccount) | ✅ | ✅ | ✅ |
| `cf create-service` logging + bind | optional | ✅ | ✅ |
| `SPRING_PROFILES_ACTIVE=cloud` (JSON logs) | ✅ | ✅ | ✅ |
| Egress to `https://plikplaski.mf.gov.pl` reachable | verify | verify | **verify** |
| `instances: 1` (the whitelist is in-memory per instance — not cluster-safe) | ✅ | ✅ | ✅ |
| OVF destination → this env's `APP_ROUTE` | DEV→DEV | QST→QST | PRD→PRD |
| Same WAR promoted from the level below | — | from DEV | from QST |
| Alert on `Validation failed` / `Download … failed` in the log | — | optional | ✅ |

> Note on `instances`: `/download` loads the list into the memory of the instance that
> served the request. With more than one instance, other instances still report
> "data not downloaded". Keep a single instance, or add a shared trigger/store before
> scaling out.
<<<<<<< HEAD

## 7. Health endpoint

Spring Boot Actuator exposes `GET /actuator/health` (public — permitted in
`SecurityConfiguration` even when XSUAA is on). A custom `whitelist` component reports
per-instance data freshness:

```json
{ "status": "UP",
  "components": {
    "whitelist": { "status": "UP",
      "details": { "expectedDate": "20260730", "loadedDate": "20260730", "current": true } } } }
```

- `current: true` (HTTP 200) once today's list is loaded via `/download`.
- `current: false` (HTTP 503) before the daily download — the app is up but not yet ready
  to validate.

Because a not-yet-loaded list makes the aggregate `DOWN`, **leave the CF container
health-check on the default (port)** so this does not trigger restarts:

```yaml
# manifest — do NOT do this unless the list is auto-loaded on startup:
# health-check-type: http
# health-check-http-endpoint: /actuator/health
```

Use `/actuator/health` for monitoring/dashboards and, per environment, to confirm each
instance has today's list.
=======
>>>>>>> 0f246ed44ff928225bdc69bf4d28dd0d725a6f20

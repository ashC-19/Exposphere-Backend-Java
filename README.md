# Exposphere Backend

The Exposphere REST API (Java 21, Spring Boot 3.5.6). It currently contains the shared boilerplate:
the layered package structure, a standard response envelope, central error handling, correlation IDs
and OpenAPI. Business features are added on top of it.

Part of the ExpoSphere workspace: the public website (`Exposphere-web`, port 3000) and the admin
application (`Exposphere-Admin`, port 3001) call this API. It runs on **port 8080** by default.

## Prerequisites

- JDK 21 (Maven is not needed; use the bundled wrapper `mvnw` / `mvnw.cmd`).
- PostgreSQL 17 on port 5433 with the databases `exposphere` and `exposphere_test` (see Local PostgreSQL below).

## Run

Set up the local PostgreSQL first (below), then:

```
mvnw.cmd spring-boot:run
```

- Health check: http://localhost:8080/api/v1/health
- Swagger UI: http://localhost:8080/swagger-ui
- OpenAPI JSON: http://localhost:8080/v3/api-docs

API endpoints live under `/api/v1/`. There is no servlet context path by default.

## Health check

`GET /api/v1/health` returns the standard envelope and nothing else about the server:

```json
{ "status": "200", "respBody": [ { "status": "UP", "database": "UP" } ], "errors": [], "message": "ExpoSphere API is running" }
```

If the database does not answer `SELECT 1` within a few seconds it returns **503** with
`{ "status": "DOWN", "database": "DOWN" }` and the message "ExpoSphere API is running but the database is unavailable".
The database error is logged on the server only (exception type, no connection details).

## Local PostgreSQL

Uses PostgreSQL 17 on port **5433** for both the application (`exposphere`) and the tests (`exposphere_test`).
PostgreSQL 15 on 5432 is not used. One-time setup:

1. Create the database and its user. psql asks for the `postgres` password, then for a new password for `exposphere_app`:
   ```
   & "C:\Program Files\PostgreSQL\17\bin\psql.exe" -h localhost -p 5433 -U postgres -f db\local-setup.sql
   ```
2. Copy `.env.example` to `.env` and set `DB_PASSWORD` to the password you chose. `.env` is git-ignored.
3. Create the test database (tests never use `exposphere`):
   ```
   & "C:\Program Files\PostgreSQL\17\bin\psql.exe" -h localhost -p 5433 -U postgres -f db\test-setup.sql
   ```
4. Run: `mvnw.cmd spring-boot:run`. Flyway applies the migrations on startup.

Settings come from real environment variables first, then `.env`, then these defaults:

| Variable | Default | Purpose |
|---|---|---|
| `DB_URL` | `jdbc:postgresql://localhost:5433/exposphere` | JDBC URL |
| `DB_USERNAME` | `exposphere_app` | Database user (not a superuser) |
| `DB_PASSWORD` | none, required | Database password |
| `DB_CONNECTION_TIMEOUT_MS` | `5000` | Give up connecting after this long |
| `APP_NAME` | `Exposphere` | Application name and API title |
| `SERVER_PORT` | `8080` | HTTP port |
| `CONTEXT_PATH` | empty | Servlet context path (leave empty; endpoints are under `/api/v1/`) |
| `CORS_ALLOWED_ORIGINS` | `http://localhost:3000,http://localhost:3001` | Frontends allowed to call the API from a browser: exact origins, comma-separated. A wildcard (`*`) stops startup; other origins get 403 |
| `API_SERVER_URL` | empty | Public URL shown in Swagger (e.g. a gateway) |
| `API_DESCRIPTION`, `API_VERSION`, `API_CONTACT_NAME`, `API_CONTACT_EMAIL` | | Swagger metadata |
| `DB_TEST_URL` | `jdbc:postgresql://localhost:5433/exposphere_test` | Tests only: the test database (same user and password) |

### Schema changes (Flyway)

- Every change is a new SQL file in `src/main/resources/db/migration`, named `V<next number>__<what_it_does>.sql`
  (e.g. `V3__add_enquiry_history.sql`). Never edit a migration that has already run; add a new one.
- `V1__baseline.sql` creates nothing: it marks the starting point. `V2__create_enquiries.sql` creates the
  `enquiries` table (references `EXP-YYMM-XXXXXX`, UTC `timestamptz` times, database-level checks).
- Hibernate only validates (`ddl-auto=validate`) in every profile; it never changes tables itself.

## Test

```
mvnw.cmd test
```

Every test that needs a database runs on the local PostgreSQL 17 database **`exposphere_test`**, port 5433 (profile `test`,
`src/test/resources/application-test.properties`) with the same `DB_USERNAME` / `DB_PASSWORD` as the application,
so the real dialect and the Flyway migrations are tested. The development database `exposphere` is never touched.
Enquiry tests roll back their changes. Without `DB_PASSWORD` the suite stops with a clear message.

## Enquiries API (Phase 3)

`POST /api/v1/enquiries` stores an enquiry from the website's contact form (details and error codes in Swagger).
An optional `contextProject` (the case study the visitor came from, 5.6) is kept only when it is the slug of a
published project; anything else is dropped silently. Staff see it as "Came from" in the enquiry detail.

| Setting | Default | Meaning |
|---|---|---|
| `ENQUIRIES_ENABLED` | `false` | Off: the API answers 503 `ENQ_503` and stores nothing. Switch on only together with the published Privacy Policy |
| `PRIVACY_POLICY_VERSION` | `draft-2026-12` | Stored with each enquiry; the server sets it, never the browser |
| `MAIL_ENABLED` | `false` | Off: emails are not sent; the log shows the reference only |
| `MAIL_HOST`, `MAIL_PORT`, `MAIL_USERNAME`, `MAIL_PASSWORD` | – / 587 | SMTP server (STARTTLS required) |
| `ENQUIRY_MAIL_FROM` | – | Sender of both emails (shown as "ExpoSphere Events") |
| `ENQUIRY_NOTIFY_TO` | – | Team addresses for new-enquiry notifications, comma-separated |

With `MAIL_ENABLED=true` the three settings `MAIL_HOST`, `ENQUIRY_MAIL_FROM` and `ENQUIRY_NOTIFY_TO` are required.

Protection: a hidden `website` field (filled → quietly dropped), a minimum of 3 seconds to fill in the form
(`fillTimeMs`; faster → asked to send again) and at most 5 enquiries per 10 minutes and 20 per day per address
(429 with `Retry-After`). Addresses are kept only as salted hashes in memory, never stored or logged.
`X-Forwarded-For` is ignored until a trusted proxy is configured (Phase 7); limits are per backend instance.

Emails go out in the background after the enquiry is stored: a notification to the team (reply goes to the visitor)
and an acknowledgement to the visitor (reference and contact details only). Templates: `src/main/resources/templates/email`.
A failed email never loses the enquiry; `notified_at` / `acknowledged_at` record what was sent.

## Admin sign-in (Phase 4)

Staff sign in to the admin app with a server-side session (cookie `EXPOSPHERE_SESSION`, HttpOnly, SameSite=Strict)
and a CSRF token. Endpoints: `GET /api/v1/auth/csrf`, `POST /api/v1/auth/login`, `POST /api/v1/auth/logout`,
`GET /api/v1/auth/me`, `POST /api/v1/auth/password`. Every `/api/v1/admin/**` endpoint needs a signed-in ADMIN or STAFF
user and, for changes, the `X-CSRF-TOKEN` header. The public endpoints (`/health`, `POST /enquiries`) are unchanged.

- Sessions end after 30 minutes without activity and 8 hours after sign-in. They live in memory: a restart signs
  everybody out.
- 5 failed sign-ins lock the account for 15 minutes; failed sign-ins per network address are limited too. Every
  refusal gives the same message.
- Passwords: 12 to 64 characters, not a common password, not the email name; stored as BCrypt hashes.
- A temporary password (set by an ADMIN) must be changed before anything else.
- Sign-in, sign-out, lockouts, password and user changes are written to the `audit_log` table.

| Setting | Default | Meaning |
|---|---|---|
| `CORS_ADMIN_ORIGINS` | `http://localhost:3001` | The admin app's origin(s); the only ones that may send the session cookie |
| `SESSION_COOKIE_SECURE` | `false` | `true` wherever the site runs on HTTPS (everything except local development) |
| `BCRYPT_STRENGTH` | `12` | Password hashing cost |

### Admin enquiry and user endpoints (4.2)

All under `/api/v1/admin`, signed in; changes need `X-CSRF-TOKEN`. Changes to an enquiry or user send the `version`
last seen; a newer one gives `409 RES_412` ("someone else changed this").

| Endpoint | Who | What |
|---|---|---|
| `GET /enquiries` | ADMIN, STAFF | List. `q`, `status`, `type`, `service`, `assignee` (id or `none`), `from`/`to` (India dates), `since` (ISO moment), `sort` (`newest`/`oldest`), `page`, `size` (25, max 100); totals in `X-Total-*` headers |
| `GET /enquiries/{reference}` | ADMIN, STAFF | Detail with allowed next statuses, history and notes |
| `PATCH /enquiries/{reference}/status` | ADMIN, STAFF | `{status, version, reason?}`; New → In progress → Contacted → Closed, Spam from any, reopen to In progress |
| `PUT /enquiries/{reference}/assignee` | ADMIN, STAFF | `{userId or null, version}` |
| `POST /enquiries/{reference}/notes` | ADMIN, STAFF | `{body}` up to 2,000 characters |
| `POST /enquiries/{reference}/resend-acknowledgement` | ADMIN, STAFF | Sends the visitor's acknowledgement again |
| `DELETE /enquiries/{reference}?confirm={reference}` | ADMIN | Permanent, with history and notes |
| `GET /assignees` | ADMIN, STAFF | Active users to assign to |
| `GET/POST /users`, `PATCH /users/{id}`, `POST /users/{id}/reset-password` | ADMIN | Accounts; new and reset accounts get a temporary password, returned once |

Nightly at 03:30 India time, enquiries older than `ENQUIRY_RETENTION_DAYS` are deleted; `0` (default) switches this
off until the client sets a retention period. Every change is written to `audit_log` without visitor data.

### Create the first ADMIN

There is no sign-up page. Create the first account once with the `create-admin` command; it asks for the password
twice and does not show it:

```powershell
.\mvnw.cmd -q package -DskipTests
java -jar target\exposphere-backend-0.0.1-SNAPSHOT.jar create-admin --email=you@example.com --name="Your Name"
```

Add `--role=STAFF` for a staff account. In scripts, `--password-stdin` reads the password from standard input
instead (never put a password in a file or on the command line). Further users are added by an ADMIN in the admin app.

## Media library (Phase 5)

Staff upload images in the admin app: `POST /api/v1/admin/media` (multipart field `file`), with list, edit and delete
under the same path. Every upload is checked by its content: JPEG, PNG or WebP only (never SVG), up to 20 MB, and
1,200 to 8,000 pixels on the longer side. JPEG and PNG are saved again without metadata (location, camera), after the
camera's orientation is applied, so anything appended to the picture is dropped. WebP is kept as uploaded, so it may
contain only the parts of a still image (no unknown or trailing data, no animation); a WebP with camera or location
data is refused, with advice to export it as JPEG. Picture sizes are read from the header before anything is decoded
(a tiny file claiming a huge picture is refused).

Files are kept in `MEDIA_DIR` (default `./media`, git-ignored; a cloud store follows in Phase 7) under random names,
and served at `GET /media/{key}`:
- to everyone, only when published content uses them (cached for a week);
- otherwise only to signed-in staff (`no-store`).

| Setting | Default | Meaning |
|---|---|---|
| `MEDIA_DIR` | `./media` | Folder for media files; created on start |

## Projects and gallery (Phase 5)

**Staff APIs** (`/api/v1/admin/projects`, `/api/v1/admin/gallery`, signed in, CSRF):
- list, get, create, save (with the version read; 409 when someone else saved first);
- workflow `POST …/{id}/actions` `{action, version}`:
  - Draft → In review → Approved → Published; Unpublish → Approved; Archive; Restore → Draft;
  - STAFF: SUBMIT and RETURN; ADMIN: everything, plus order (`PUT …/order`) and delete (offline records only).
- **Publish rules:** cover and images with alt text and not stock; a complete permission record (who, date, how);
  never placeholder content unless `CONTENT_SHOW_PLACEHOLDERS=true`. `publishProblems` in each record lists what is
  missing.
- **Live version:** saving a published project keeps the live version on the website (a snapshot taken at publishing)
  until the change is approved and published. The address (slug) is fixed after the first publication.
- **Preview:** `POST /api/v1/admin/projects/{id}/preview-link` gives a 30-minute signed link for the website's
  `/preview/our-work/{slug}?token=…`.

**Public read** (no sign-in, `Cache-Control: public, max-age=300`):
- `GET /api/v1/projects` (`category`, `featured`, `service`, paging headers);
- `GET /api/v1/projects/{slug}` (images, services, live related projects, previous / next);
- `GET /api/v1/gallery`;
- `GET /api/v1/content/summary` (counts for the navigation thresholds);
- `GET /api/v1/preview/projects/{slug}?token=…` (`no-store`, `noindex`).

**Development seed** (development database only; refuses any other database name):

```
java -jar target/exposphere-backend-0.0.1-SNAPSHOT.jar seed-dev-content           # loads dev-seed/
java -jar target/exposphere-backend-0.0.1-SNAPSHOT.jar seed-dev-content --remove  # removes all placeholder content
```

It loads 9 fictional projects and 14 gallery images, built from free-licence photos (`dev-seed/SOURCES.md`). All of
it is marked placeholder and stock, and it shows on the website only with `CONTENT_SHOW_PLACEHOLDERS=true`.

| Setting | Default | Meaning |
|---|---|---|
| `CONTENT_SHOW_PLACEHOLDERS` | `false` | `true` only on a development system: placeholder records may be shown |
| `CONTENT_PREVIEW_SECRET` | empty | Signs preview links; empty = a new random one at each start |

## Hosted demo (Docker)

The `Dockerfile` builds the jar with Maven and runs it on a Java 21 runtime as an unprivileged user. The host (Render)
builds it from this repository; Docker is not needed on a development computer. The image listens on port 8080
(`SERVER_PORT`), keeps media in `MEDIA_DIR=/var/data/media` (mount a persistent disk there) and includes `dev-seed/`.
Commands run through the same entrypoint, for example:

```sh
/app/entrypoint.sh seed-dev-content /app/dev-seed
/app/entrypoint.sh create-admin --email=you@example.com --name="Your Name"
```

On a host without a persistent disk (Render free plan), set `DEMO_SAMPLE_CONTENT=true`: after start-up the backend
seeds the sample content if there is none, and otherwise re-creates missing sample photos under their existing keys.
The image build prepares those photos once (`prepare-sample-photos`, no database needed), so a restart only copies them.

Settings for the demo are listed in the docs repository: `Docs/Demo/Demo_Deployment_Scope_Test_Cases_and_Setup_Guide.md`.

## Structure

Package root: `com.nasrotech.exposphere`

```
controllers     thin REST endpoints, return ResponseEntity<BaseResponse>
service         interfaces only
serviceImpl     implementations, transactions, entity <-> DTO mapping
repositories    Spring Data JPA
specifications  optional search filters
entities        JPA entities, extend BaseAuditEntity
models          DTOs, request bodies, BaseResponse
config          AppProperties, CORS, OpenAPI, CorrelationIdFilter, GlobalExceptionHandler
security        sign-in, sessions, CSRF, roles, password rules, create-admin command
enums           ErrorCode
exceptions      BusinessException, ResourceNotFoundException
utils           ResponseBuilder
```

Every service is an interface in `service` with its implementation in `serviceImpl`
(e.g. `HealthService` / `HealthServiceImpl`). Controllers depend on the interface. Packages without
classes yet (`repositories`, `specifications`) are created with the first feature that needs them.

## Conventions

- **Responses**: always build them with `ResponseBuilder` (`success`, `created`, `page`, `error`).
  The body is `{ status, respBody, errors, message }`. Paged endpoints put the content in `respBody`
  and the paging details in `X-Total-Elements`, `X-Total-Pages`, `X-Page`, `X-Size`.
- **Errors**: throw `ResourceNotFoundException` (404) or `BusinessException` (400, with an `ErrorCode`).
  `GlobalExceptionHandler` converts every exception into the envelope; controllers never build errors.
- **Correlation IDs**: `X-Correlation-Id` is read from the request or generated, added to every log
  line and every error item, and echoed on the response.
- **Validation**: bean validation annotations with explicit messages on request DTOs, `@Valid` on the
  body, `@Validated` on the controller for parameter constraints.
- **Settings**: add a nested class to `AppProperties` and an `app.*` property with an environment
  placeholder. No secrets or machine-specific paths in `application.properties`.
- **Injection**: constructor injection through `@RequiredArgsConstructor`; logging through `@Slf4j`.
- **Logging and personal data**: never log user-entered values (names, emails, phone numbers, message text). Log field names, error codes and the correlation id instead.

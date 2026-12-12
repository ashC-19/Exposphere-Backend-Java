# Exposphere Backend

The Exposphere REST API (Java 21, Spring Boot 3.5.6). It currently contains the shared boilerplate:
the layered package structure, a standard response envelope, central error handling, correlation IDs
and OpenAPI. Business features are added on top of it.

Part of the ExpoSphere workspace: the public website (`Exposphere-web`, port 3000) and the admin
application (`Exposphere-Admin`, port 3001) call this API. It runs on **port 8080** by default.

## Prerequisites

- JDK 21 (Maven is not needed; use the bundled wrapper `mvnw` / `mvnw.cmd`).
- PostgreSQL only for the default profile (local instance on port 5433, configured in sub-module 1.3).

## Run

No setup needed with the `local` profile (in-memory H2):

```
mvnw.cmd spring-boot:run -Dspring-boot.run.profiles=local
```

- Swagger UI: http://localhost:8080/exposphere/swagger-ui
- OpenAPI JSON: http://localhost:8080/exposphere/v3/api-docs

Without a profile the app expects PostgreSQL and reads its settings from the environment:

| Variable | Default | Purpose |
|---|---|---|
| `DB_URL` | `jdbc:postgresql://localhost:5432/exposphere` | JDBC URL |
| `DB_USERNAME` | `postgres` | Database user |
| `DB_PASSWORD` | none, required | Database password |
| `JPA_DDL_AUTO` | `update` | Hibernate schema mode |
| `APP_NAME` | `Exposphere` | Application name and API title |
| `SERVER_PORT` | `8080` | HTTP port |
| `CONTEXT_PATH` | `/exposphere` | Servlet context path |
| `CORS_ALLOWED_ORIGINS` | `*` | Comma-separated allowed origins |
| `API_SERVER_URL` | empty | Public URL shown in Swagger (e.g. a gateway) |
| `API_DESCRIPTION`, `API_VERSION`, `API_CONTACT_NAME`, `API_CONTACT_EMAIL` | | Swagger metadata |
| `MAX_UPLOAD_SIZE` | `25MB` | Multipart limit |

## Test

```
mvnw.cmd test
```

Tests run against H2 and need no external services.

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
enums           ErrorCode
exceptions      BusinessException, ResourceNotFoundException
utils           ResponseBuilder
```

Packages without classes yet (`controllers`, `service`, `serviceImpl`, `repositories`,
`specifications`) are created with the first feature.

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

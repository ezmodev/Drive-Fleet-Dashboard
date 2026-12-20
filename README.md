# Drive Fleet Dashboard

Backend API for the Drive Fleet driver app and the manager dashboard, plus the dashboard itself (Angular, in
`src/webapp`). Structure, security and conventions follow CLINIC-APP.

## Run locally

Needs Java 21, Maven and PostgreSQL (database `drivefleet`).

```bash
# git-ignored: src/main/resources/application-local.properties
#   DB password and a JWT secret (Base64, 32+ bytes), e.g. from: openssl rand -base64 48
#   spring.datasource.password=...
#   jwt.secret.value=...
mvn spring-boot:run
```

- API: http://localhost:8090 · Swagger UI: http://localhost:8090/fleet.html
- Liquibase creates the tables on start (`src/main/resources/db/changelog`); Hibernate only validates them.
- Tests: `mvn verify` (uses the same database settings: `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`).

## Sign-in

| Who | Endpoint | Token |
|---|---|---|
| Manager (dashboard) | `POST /api/v1/auth/login` (user name or e-mail) | HttpOnly cookie `fleet_token`; writes need header `X-Requested-With` |
| Driver (app) | `POST /api/v1/auth/driver/login` | `Authorization: Bearer`, 15 min, renewed with a one-time refresh token |

Wrong passwords lock an account for 15 minutes after 3 tries (doubling, up to a day); 20 failures from one IP in
15 minutes block that IP. Every company-owned record is read through the company in the token.

## API

- Dashboard: `/api/v1/company`, `/api/v1/company/work-schedule`, `/api/v1/vehicles`, `/api/v1/drivers`
  (assignment, password, work hours). Swagger lists them all.
- Driver app: see [docs/driver-api-v1.md](docs/driver-api-v1.md).

## Environment (production)

`SPRING_PROFILES_ACTIVE=prod`, `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`, `JWT_SECRET_VALUE`, `CORS_ORIGINS`,
`SESSION_DEPLOYMENT_ID` (e.g. the git commit). Never commit secrets.

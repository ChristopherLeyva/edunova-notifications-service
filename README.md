# EduNova · Notifications Microservice

Notifications service of **EduNova**, a school-management platform built on microservices.
It stores and delivers notices, conversations, read receipts and broadcasts, controls
access from the parents' mobile app (**Educom**) and runs the absence-justification flow.

> Portfolio copy of a team project developed at Valle Grande (2026).
> Deployment-specific configuration, internal hosts and secrets were removed.
> Detailed technical reference (Spanish): [`docs/technical-reference.es.md`](docs/technical-reference.es.md).

![Architecture](docs/arquitectura.svg)

## My role

Main developer of this service and of the Educom mobile app
([edunova-educom-app](https://github.com/ChristopherLeyva/edunova-educom-app)), as one of eight members of the EduNova team. Other microservices of the platform
were built by the rest of the team.

## Tech stack

| Area | Technology |
|---|---|
| Runtime | Java 21, Spring Boot 3.4 (WebFlux, reactive) |
| Data | PostgreSQL with Spring Data R2DBC |
| Identity | OAuth2 resource server, Keycloak JWT validation |
| Resilience | Resilience4j circuit breaker, bounded retries |
| Observability | Spring Boot Actuator, Micrometer / Prometheus |
| API docs | OpenAPI (springdoc) |
| CI/CD | GitLab CI, Docker, SonarCloud, JMeter load tests |

## Security controls

![Security chain](docs/seguridad.svg)

- **Trusted gateway identity:** requests are accepted only when the gateway's shared internal secret is valid; user, role and tenant headers sent directly by clients are not trusted.
- **JWT validation:** Keycloak-issued tokens (issuer, audience) and signed mobile session tokens with expiration and revocation.
- **Role-based access:** Actuator and Swagger require `ADMIN`; parents can only manage their own sessions and devices.
- **Tenant isolation:** every query is scoped to a verified school; a missing tenant never grants a global query.
- **Rate limiting** and input validation on public mobile endpoints (access requests, session renewal).
- **Sensitive-data hygiene:** tokens, passwords and personal identifiers are masked in logs (covered by tests).
- **Runtime isolation:** the container publishes no ports and is reachable only through the private backend network ([evidence](docs/security/evidence)).
- **OWASP API Security Top 10** review, a Postman security collection ([`postman/`](postman)) and secret detection in the CI pipeline.

## Quality

- Hexagonal architecture enforced by `ArchitectureTest`.
- 963 automated tests (unit, integration with disposable PostgreSQL, contract and security tests); 89% line coverage with JaCoCo.
- Load tests with JMeter (green / yellow / red thresholds) in CI.

## Run locally

Requirements: JDK 21 and Docker.

```bash
cp .env.example .env          # fill in local values; never commit real secrets
./mvnw test                   # full test suite
./mvnw spring-boot:run        # starts on port 5088
```

OpenAPI UI: `http://localhost:5088/swagger-ui/index.html` (requires an `ADMIN` identity).

## What I learned

- Designing a service that trusts identity only from a verified source, not from client headers.
- Treating tenant isolation as a security boundary and proving it with tests.
- Keeping secrets out of code and repositories, and checking it automatically in CI.

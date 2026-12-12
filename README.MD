# Psyllabus Platform API

![Java](https://img.shields.io/badge/java-21-%23ED8B00.svg?style=for-the-badge&logo=openjdk&logoColor=white)
![Spring](https://img.shields.io/badge/spring_boot-3.5-%236DB33F.svg?style=for-the-badge&logo=spring&logoColor=white)
![Postgres](https://img.shields.io/badge/postgres-16-%23316192.svg?style=for-the-badge&logo=postgresql&logoColor=white)
![Redis](https://img.shields.io/badge/redis-7-%23DD0031.svg?style=for-the-badge&logo=redis&logoColor=white)
![RabbitMQ](https://img.shields.io/badge/rabbitmq-3-FF6600?style=for-the-badge&logo=rabbitmq&logoColor=white)
![Docker](https://img.shields.io/badge/docker-compose-%230db7ed.svg?style=for-the-badge&logo=docker&logoColor=white)
[![License](https://img.shields.io/badge/License-Proprietary-red.svg?style=for-the-badge)](#license)

The backend for **Psyllabus**, a multi-tenant SaaS platform for running Kenyan schools. Each school is a tenant, isolated by `tenant_id` and reached on its own subdomain. The platform covers:

- school provisioning
- academic structure (years, terms, classes, subjects)
- bulk onboarding of staff, students and guardians from CSV
- assignments and grading (CBC and IGCSE)
- attendance
- notices and email notifications
- per-school provider credentials
- subscription-based feature gating
- an audit trail designed around the Kenya Data Protection Act

---

## Quick start

You need **JDK 21** and **Docker** (with Compose v2).

```bash
git clone git@github.com:Stephen-Salano/tenant-school-back-end.git && cd tenant-school-back-end
cp .env.example .env          # set DEV_SIGNING_KEY (openssl rand -base64 32) and Mailtrap credentials
docker compose up -d          # Postgres, Redis, RabbitMQ (+ Prometheus, Grafana, Loki, Alloy)
set -a; source .env; set +a
./mvnw spring-boot:run        # http://localhost:8080
```

Then try it:

```bash
curl -s -X POST http://localhost:8080/api/auth/login \
  -H 'Content-Type: application/json' -H 'X-Tenant-ID: stmary' \
  -d '{"username":"EMP-0001","password":"Teacher@123"}'
```

Swagger UI is at http://localhost:8080/swagger-ui/index.html. The dev profile seeds two demo schools, `stmary` and `riverside`; their accounts are listed in [docs/LOCAL_DEVELOPMENT.md](docs/LOCAL_DEVELOPMENT.md#6-seeded-accounts).

## Documentation

| Document | Read it when you want to… |
|----------|---------------------------|
| [docs/LOCAL_DEVELOPMENT.md](docs/LOCAL_DEVELOPMENT.md) | set up a machine, run the API, find the seeded logins, fix setup problems |
| [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) | understand multi-tenancy, auth, the request pipeline, RabbitMQ, the email outbox, CSV imports, caching, auditing |
| [docs/CONFIGURATION.md](docs/CONFIGURATION.md) | look up any environment variable or profile setting |
| [docs/DATABASE.md](docs/DATABASE.md) | add a Flyway migration, run migrations locally, baseline an existing database |
| [docs/DEPLOYMENT.md](docs/DEPLOYMENT.md) | build the jar and get staging or production ready |
| [docs/MANUAL_TESTING.md](docs/MANUAL_TESTING.md) | walk through every role's flows with the Postman collection and the CSV fixtures |
| [docs/design/](docs/design/README.md) | read the original design specs behind onboarding comms, assignments, exams/analytics and attendance |
| [MILESTONES.md](MILESTONES.md) | see what's done and what's next |
| [CHANGELOG.MD](CHANGELOG.MD) | see what changed |
| [CONTRIBUTING.MD](CONTRIBUTING.MD) | follow the branch, commit and PR conventions |

## Technology

| Area | Choice |
|------|--------|
| Runtime | Java 21 (virtual threads), Spring Boot 3.5.9, Maven wrapper |
| Web and security | Spring Web, Spring Security, JJWT 0.13 (HS256 access tokens, rotating HttpOnly refresh cookie), SpringDoc OpenAPI |
| Data | PostgreSQL 16, Spring Data JPA / Hibernate, Flyway, Hypersistence Utils (JSONB), MapStruct, Lombok |
| Cache | Redis 7 through Spring Cache |
| Messaging | RabbitMQ: topic exchanges, retries, DLQs; transactional outbox for email |
| Email | SMTP through Resend (prod) or a Mailtrap sandbox (dev); Thymeleaf templates |
| SMS (scaffolding) | Africa's Talking |
| Observability | Micrometer + Prometheus, Grafana, Loki + Alloy (JSON logs), Sentry (optional) |
| Tests | JUnit 5, Mockito, Spring Security Test, Testcontainers (PostgreSQL), ArchUnit |

## Repository layout

```
src/main/java/io/psyllabus/platform/
  common/          filters, security, config, errors, tenant context, dev seeder, scheduled maintenance
  auth/            login, JWT, refresh tokens, claims, temporary credentials
  platformadmin/   platform-admin auth and cross-tenant operations
  school/ tenant/ branch/ subscription/
  academic/ staff/ student/ guardian/ onboarding/
  assignment/ grading/ attendance/ messaging/ audit/
  ai/ analytics/ assessment/ payments/      empty stubs for planned work
src/main/resources/
  application*.yml        config per profile (dev, staging, prod, test)
  db/migration/           Flyway migrations V1–V21
  templates/emails/       Thymeleaf email templates
  templates/csv/          CSV import templates served by /api/onboarding/templates
src/test/                 unit tests, Testcontainers integration tests, ArchUnit rules
compose.yaml              local infrastructure
docker/                   Prometheus (and Grafana) config
postman/                  Postman collection + CSV test fixtures
tools/                    Postman collection generator
docs/                     everything linked above
```

## Common commands

```bash
./mvnw test                                    # all tests (Testcontainers tests need Docker)
./mvnw clean package -DskipTests               # build target/platform-api-0.0.1-SNAPSHOT.jar
SPRING_PROFILES_ACTIVE=prod java -jar target/platform-api-0.0.1-SNAPSHOT.jar
python3 tools/export_postman_from_source.py    # regenerate the Postman collection from the controllers
docker compose down -v                         # stop infrastructure and delete its volumes
```

## Team

- **Lead Developer, Backend**: Stephen Salano
- **Lead Developer, Frontend**: Jeff James
- **Business Lead**: Nur Khadija

## License

Copyright © 2026 [Name to Be set]. All rights reserved. This is proprietary software. Copying, distributing or modifying it without permission is prohibited.

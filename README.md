# InternHub

Student internship management system for the Internet Programming course.

The foundation contains a Spring Boot REST backend, an Angular student portal, and separate Servlet/JSP portals for faculty and companies. Only the backend connects to PostgreSQL. Authentication and business workflows are delivered in subsequent milestones; the initial pages show actual service availability.

## Requirements

- Java 21 and Maven 3.9+
- Node.js 24.15+ within major version 24, with npm
- Docker Engine with Docker Compose
- Python 3 for the foundation integration check

Pinned application dependencies are defined in the Maven POM files and `student-web/package-lock.json`.

## Build and run locally

Run commands from the repository root. No API key or paid service is required.

```bash
mvn verify
cd student-web
npm ci
npm run build
cd ..
docker compose up -d --wait database
docker compose up -d portals
```

Start the backend in a terminal:

```bash
./scripts/run-backend.sh
```

Start the student portal in another terminal:

```bash
./scripts/run-student.sh
```

| Component | Address |
| --- | --- |
| Student portal | http://localhost:4200 |
| Faculty portal | http://localhost:8081/faculty/ |
| Company portal | http://localhost:8081/company/ |
| Backend status | http://localhost:8080/api/system/status |

The student development server forwards `/api` calls to the backend. JSP controllers call the backend through `host.docker.internal`, configured by Compose for Linux. For Tomcat running directly on the host, change each portal's `src/main/resources/application.properties` backend URL to `http://localhost:8080` and rebuild.

If this workspace has its project-specific Node installation, `run-student.sh` discovers it automatically. For manual npm commands, ensure a compatible Linux Node and npm are on `PATH`.

## Configuration and data

Backend defaults are in `backend/src/main/resources/application.properties`. Copy `config/backend.example.properties` to `config/backend.local.properties` to override local settings. This local override is ignored by Git. Backend scripts run from the repository root so the override resolves consistently. Portal backend URL and request timeout are in each portal's `application.properties`.

The default `dev` profile applies schema migrations and synthetic demonstration data. To create schema in a fresh database without demo data, select an explicit non-development profile, for example `java -jar backend/target/internhub-backend.jar --spring.profiles.active=production`, with appropriately overridden database configuration. Local database credentials in Compose are demonstration credentials, not production configuration.

Demo accounts are prepared for the authentication milestone:

| Username | Role | Active |
| --- | --- | --- |
| faculty.demo | FACULTY | Yes |
| student.demo | STUDENT | Yes |
| company.demo | COMPANY | Yes |
| company.inactive | COMPANY | No |

All demo accounts use `InternHub123!`, stored as BCrypt hashes. Login is not implemented in the foundation. Three example applications cover pending, accepted and rejected statuses. SQL migrations are the authoritative relational model; the relationship diagram is in `docs/architecture.md`.

AI integration is disabled. A consumer Gemini subscription does not establish this application's API quota. At the recommendations milestone, verify an actual free API tier without billing activation or card entry; the provider and model remain configurable.

## Verify and stop

After all four applications are running:

```bash
python3 scripts/verify-foundation.py
```

The check verifies live service responses, server-rendered JSP content, demo data, database constraint enforcement and absence of custom database logic. Constraint checks run in rolled-back transactions.

Stop frontend and backend terminals with Ctrl+C, then stop infrastructure with `docker compose stop`. Database contents persist in a named volume. After rebuilding WARs, restart Tomcat with `docker compose restart portals`.

## Project documentation

- [Requirements](docs/requirements.md)
- [Architecture and data model](docs/architecture.md)
- [Milestone plan and progress](docs/plan.md)
- [Project structure](docs/project-map.md)

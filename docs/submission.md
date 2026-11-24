# Submission and demonstration guide

## Submission contents

The submission consists of the complete source for `backend/`, `student-web/`, `faculty-web/` and `company-web/`, the root Maven project, `compose.yaml`, configuration examples, utility/verification scripts and this documentation.

- **Data model:** [Architecture](architecture.md) contains the relationship diagram. SQL files in `backend/src/main/resources/db/migration/` define the exact schema, keys, indexes and constraints; apply them through backend startup rather than importing individual files manually.
- **Test data:** `backend/src/main/resources/db/devdata/` contains synthetic development-only accounts, a structured CV, internships, applications, diaries and evaluations. [README](../README.md#configuration-and-data) lists the accounts. They all use the demonstration password `InternHub123!`.
- **Import example:** [students.csv](examples/students.csv) documents the UTF-8 faculty import format and contains fictional credentials.
- **Coverage and evidence:** [Requirements coverage](requirements-coverage.md) maps features to source and checks. [Milestone plan](plan.md) records actual verification results and their limits.
- **Dependencies:** Maven POM files and `student-web/package-lock.json` identify the application dependencies. The bundled PDF fonts include their distribution license.

Local API keys and configuration, workflow files, `.git`, database volumes, generated packages, `node_modules` and test screenshots do not belong in a source submission. The receiving developer configures their own free AI account or local model; the supplied source must work with AI disabled.

From a Git checkout with the intended changes committed, create a source package outside the project directory:

```bash
python3 scripts/package-submission.py /tmp/InternHub-submission.zip
```

The command exports the allowed project files from committed `HEAD`, writes a companion `.zip.sha256` checksum and refuses to overwrite an existing destination. Uncommitted changes are excluded; verify the selected commit before packaging. The ZIP extracts into an `InternHub/` directory and preserves executable script permissions. Packaging requires Git; building and running the extracted source does not.

## Clean setup

Use Java 21, Maven 3.9+, Node.js 24.15+ in major version 24, npm, Docker Engine and Docker Compose. Python 3 is needed for verification scripts. The initial build and image download require internet access. Check that ports 4200, 5432, 8080 and 8081 are free.

From an extracted source directory or a fresh checkout:

```bash
mvn verify
cd student-web
npm ci
npm run build
cd ..
docker compose up -d --wait database
docker compose up -d portals
```

Start `./scripts/run-backend.sh` and `./scripts/run-student.sh` in separate terminals, both from the repository root. Wait for backend startup and Tomcat WAR deployment before opening the portals:

| Portal | Address | Account |
| --- | --- | --- |
| Student | http://localhost:4200 | `student.demo` |
| Faculty | http://localhost:8081/faculty/ | `faculty.demo` |
| Company | http://localhost:8081/company/ | `company.demo` |

The default `dev` profile creates the schema and synthetic data on the first startup and applies only pending migrations on later starts. Existing migrations are not edited or replayed. The database volume persists after `docker compose stop`; this preserves changes made during a demonstration. Empty-schema verification has its own temporary schema and does not reset the main demo database.

Run `python3 scripts/verify-foundation.py` once all applications are available. The check should report live backend, Angular proxy, JSP, schema and demonstration-data success. Further integration and browser commands are listed by feature in the README.

`python3 scripts/verify-release.py` runs the API/database checks sequentially, including a temporary-schema startup and isolated recommendation fixtures. It requires the additional test-only PDF packages from the README. With Node, Playwright and Chromium installed, `--browser` also runs the six ordinary portal workflows. Set `PYTHONPATH`, `PLAYWRIGHT_MODULE_PATH` and optional `SCREENSHOT_DIR` as documented in the README; the runner passes the environment to its checks. Recommendation browser fixtures still use the separate fixture backend procedure because they temporarily replace port 8080. The release runner does not build packages or start the normal applications.

Do not enter any card or enable billing for AI. The application starts with AI disabled. To demonstrate live recommendations, follow [AI recommendation setup](../README.md#ai-recommendation-setup), configure a free API key only in ignored local configuration and restart the backend. Local protocol fixtures verify error handling separately and do not demonstrate real-model quality or quota.

## Demonstration sequence

Use separate browser profiles or private windows for the three roles so their sessions can be demonstrated independently. All UI text and source identifiers are in English.

1. **Faculty administration:** Sign in as `faculty.demo`. Show paginated companies and students, the CSV example and company activation. The `company.inactive` account demonstrates rejection of inactive accounts. Create temporary records for edits/imports instead of changing the baseline demonstration accounts.
2. **Company advertisements:** Sign in as `company.demo`. Open the internship list, view descriptions, technologies and dates, then create a separate draft advertisement. Show publish/close controls and the read-only faculty overview. Open `http://localhost:8080/rss/internships.xml`; only available advertisements appear.
3. **Student CV:** Sign in as `student.demo`. Open **My CV**, show structured sections, saved preview and search, then download the PDF. A JPEG/PNG photograph can be uploaded after saving text; an image is not required for startup.
4. **Student catalog and history:** Show title search, company/technology filters, pagination and an internship detail. **My applications** retains pending, accepted and rejected records. Use a newly created advertisement to demonstrate applying without changing the three baseline examples.
5. **Company decision and private CV:** Open that advertisement's **Applicant CVs**, inspect the current CV and PDF, then accept or reject the new pending application. Reload the student's history to show the decision. The decision is final.
6. **Practice tracking:** Open the accepted **Java Backend Internship** under student **My practices**. Show weekly activities and both evaluations. Company and faculty open **Practices → View diary** to show their independent feedback/grade forms. New diary entries use a Monday whose week overlaps the displayed internship dates.
7. **Recommendations:** With a configured free provider, open **Recommendations** after saving a CV. Show ranked cards, explanations, match estimates, title search, pagination and detail links. Current results are cached; CV/catalog changes require generation again. Provider quota failures offer an explicit retry and leave ordinary catalog use available.
8. **Account/session behavior:** Show logout and guest redirects. Demonstrate password changes with a disposable company account: the change ends its existing sessions and requires signing in with the new password.

Creating or changing advertisements affects the AI catalog fingerprint. Demonstrate recommendations after finishing advertisement edits to avoid unnecessary free-tier calls. Searches and pagination reuse current results. AI scores are estimates rather than guaranteed assessments.

## Verification and practical limits

Build checks, repository/service/HTTP tests, live PostgreSQL integration and Chromium viewport checks cover different boundaries. A mocked repository or local model fixture is not evidence of actual database persistence or a real external model; the plan distinguishes these results. Browser checks at 390-by-844 emulate a narrow screen and do not replace a physical-device check.

The current environment uses local HTTP. Physical mobile-device and HTTPS deployment testing remain pending. Secure-cookie configuration must be enabled for an HTTPS deployment; this source submission does not include hosting or a TLS certificate. Sessions are held in backend memory and expire on restart. Generation coordination targets one backend process. Gemini/Ollama transports have fixture coverage, while actual Groq inference was separately verified on 2026-11-24.

Demo advertisement dates are relative to the first database initialization; they do not move forward on every startup. An old persistent demo database may therefore have expired advertisements. Update dates through the company portal when preparing a later presentation; history and diaries remain retained.

Stop backend and Angular with Ctrl+C and run `docker compose stop`. After rebuilding a WAR, use `docker compose restart portals` so Tomcat deploys the new version.

## Troubleshooting

| Symptom | Check |
| --- | --- |
| Backend cannot connect to PostgreSQL | Run `docker compose ps`; wait for the database health check; check port 5432 and local properties. |
| JSP portal cannot reach backend | Start the backend on its default interface; Compose uses `host.docker.internal:8080`. A backend bound only to `127.0.0.1` is inaccessible from Tomcat's container. |
| JSP path returns 404 after initial startup | Wait for Tomcat to deploy the WAR; confirm both files exist under their modules' `target/` directories; inspect `docker compose logs portals`. |
| Docker installed through Snap cannot find Compose files in `/tmp` | Extract the source under your home directory; Snap confinement may hide temporary directories. |
| Angular API requests fail | Start the backend and use `run-student.sh`, which configures the development API proxy. |
| Login is lost after restart | Sign in again; backend sessions are in memory. |
| Recommendations are unconfigured or rate-limited | Check the selected provider and local key, restart the backend after configuration edits, and respect the displayed retry interval. Do not activate billing. |
| A submitted form reports a conflict | Reload the current record, review the other change and resubmit intentionally; stale edits do not overwrite saved data. |

Inspect startup logs locally when needed. Do not include local configuration or provider credentials in a submitted diagnostic report.

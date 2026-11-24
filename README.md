# InternHub

Student internship management system for the Internet Programming course.

InternHub contains a Spring Boot REST backend, an Angular student portal, and separate Servlet/JSP portals for faculty and companies. Only the backend connects to PostgreSQL. The portals support account administration, internship advertisements and applications, CV editing and PDF export, weekly diaries, independent evaluations and configurable AI recommendations.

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

Demo accounts are available for sign-in:

| Username | Role | Active |
| --- | --- | --- |
| faculty.demo | FACULTY | Yes |
| student.demo | STUDENT | Yes |
| company.demo | COMPANY | Yes |
| company.inactive | COMPANY | No |

All demo accounts use `InternHub123!`, stored as BCrypt hashes. Use each account in its matching portal; the inactive company account is rejected. Three example applications cover pending, accepted and rejected statuses. The accepted Java placement includes two explicitly synthetic diary entries and independent company/faculty evaluations. SQL migrations are the authoritative relational model; the relationship diagram is in `docs/architecture.md`.

AI integration is disabled by default and enabled only in local configuration. A consumer Gemini subscription does not establish this application's API quota. Use an actual Free-tier API account without billing activation/card entry, or a locally hosted Ollama model. Provider defaults and setup are described below; live-provider verification is recorded separately from fixture tests in `docs/plan.md`.

## Verify and stop

After all four applications are running:

```bash
python3 scripts/verify-foundation.py
```

The check verifies live service responses, server-rendered JSP content, demo data, database constraint enforcement and absence of custom database logic. Constraint checks run in rolled-back transactions.

For a complete sequential API/database regression, use `python3 scripts/verify-release.py` after installing the test-only PDF packages described below. Add `--browser` with Node, Playwright and Chromium configured to include six portal browser workflows. Recommendation browser fixtures run separately as described at the end of this README. These checks require the running local demonstration setup and create temporary records; run them sequentially.

Stop frontend and backend terminals with Ctrl+C, then stop infrastructure with `docker compose stop`. Database contents persist in a named volume. After rebuilding WARs, restart Tomcat with `docker compose restart portals`.

## Project documentation

- [Requirements](docs/requirements.md)
- [Architecture and data model](docs/architecture.md)
- [Milestone plan and progress](docs/plan.md)
- [Project structure](docs/project-map.md)
- [Submission and demonstration guide](docs/submission.md)
- [Requirements coverage](docs/requirements-coverage.md)

## Authentication checks

With all applications running, run `python3 scripts/verify-authentication.py`. This tests authentication, role boundaries, CSRF and session revocation against the development database. It briefly deactivates `company.demo` and restores it in a finally block; run it against local demonstration data only.

Optional browser checks require Playwright and Chromium. For an installation outside the repository:

```bash
npm install --prefix /tmp/internhub-browser playwright
/tmp/internhub-browser/node_modules/.bin/playwright install chromium
PLAYWRIGHT_MODULE_PATH=/tmp/internhub-browser/node_modules/playwright/index.mjs node scripts/verify-authentication-browser.mjs
```

The browser check exercises login, invalid credentials, reload, logout, guest redirects and a mobile viewport in all three portals. Authentication never stores passwords or bearer tokens in browser storage. Restarting the backend expires its in-memory sessions; users sign in again.

## Faculty management

Sign in at `http://localhost:8081/faculty/` with `faculty.demo` / `InternHub123!`. The faculty workspace provides company account creation, activation/deactivation, student records and CSV import. Lists are paginated without search controls.

Company creation also creates the company login account. Deactivating its account prevents sign-in and revokes existing backend sessions on their next request. Student creation creates the student account and record together. Student edits change profile fields; the username stays unchanged. Deletion is refused when an internship application or recommendation history references the student. This preserves history; removing an unreferenced student also removes its CV data and login account.

CSV imports use UTF-8, comma separation and exactly this header:

```csv
username,password,indexNumber,firstName,lastName,email
```

A fictional example is available in [docs/examples/students.csv](docs/examples/students.csv). Passwords in that file are demonstration credentials only. CSV quoting supports embedded commas, and a UTF-8 byte-order mark is accepted. The default limits are 1 MiB and 100 student records per upload. The header is row 1; validation errors identify the affected record. Any invalid row or duplicate rejects the entire file, with no partial import. Existing students are not overwritten.

New accounts require a username of up to 100 letters, digits, dots, underscores or hyphens and a password of at least eight characters, bounded to 72 UTF-8 bytes for BCrypt. Profile field limits follow the database schema. Authoritative validation and transactions run in the backend.

With the backend running against local demonstration data, run `python3 scripts/verify-faculty-management.py` for faculty management integration checks. The script creates uniquely named temporary records and removes them in a finally block. The existing authentication and foundation checks remain available.

For browser verification of faculty management, run `PLAYWRIGHT_MODULE_PATH=/tmp/internhub-browser/node_modules/playwright/index.mjs node scripts/verify-faculty-browser.mjs` after the optional Playwright setup above. Run the management API and browser checks sequentially against local demonstration data. Both clean up their uniquely named test accounts.

## Internships and RSS

Sign in at `http://localhost:8081/company/` with `company.demo` / `InternHub123!`, then open **Internships**. Create a draft, provide its title, description, dates and comma-separated technologies, and select Published when it should become available. Requirements are optional. Each company manages only its own advertisements.

The faculty portal adds **Internships**, a read-only list and details of all advertisements, including drafts, closed and archived records. Both JSP portals use pagination without search controls. On narrow screens, tables scroll horizontally to expose every column and action.

Saving an edit submits the revision loaded with the form. A conflict means another edit has already been saved; reload the record before trying again. An advertisement with application or recommendation history must be closed or archived to preserve those references. Unreferenced advertisements can be deleted after confirmation.

Open `http://localhost:8080/rss/internships.xml` for the RSS feed. It includes published, unexpired internships from active companies; its item links open the public detail API. Drafts, closed/archived advertisements, ended practices and inactive companies are excluded. RSS settings, public URLs, limits and the business time zone are configured in backend properties.

With the local development backend running, `python3 scripts/verify-internships.py` checks company ownership, lifecycle, faculty visibility and RSS. It creates temporary companies/advertisements and removes them after the check. Run live data-mutating verification scripts sequentially against demonstration data.

For the matching browser workflow check, use `PLAYWRIGHT_MODULE_PATH=/tmp/internhub-browser/node_modules/playwright/index.mjs node scripts/verify-internships-browser.mjs` after the optional Playwright setup above. Run it from the repository root against local demonstration data; it provisions a temporary company and removes its records afterwards.

## CV, photograph and PDF

Open the student portal and choose **My CV**. Personal/contact fields in the CV can differ from the faculty registry record. Add education or training, work or internship experience, skills and interests, then save. The **Preview** page shows the saved document and allows searching its displayed sections; **Download PDF** always exports the entire saved CV.

Save text changes before uploading or removing a photograph. Accepted images are JPEG/PNG up to 2 MiB and 2048 pixels per side, with at most 4,194,304 pixels. The backend validates image content and re-encodes it before storing it. Saving an older version produces a conflict; reload the current version before editing again.

In the company portal, open one of your internships, choose **Applicant CVs**, then **View CV**. Only existing applicants to that company's internships are accessible. The seeded applications provide examples of every decision status. The viewer provides an authorized photo and PDF download. No CV is exposed through the public internship API or RSS.

PDFs are generated locally without an external service. Font files and their distribution license are bundled in `backend/src/main/resources/fonts`. Default limits allow 20 education records, 20 experience records, 50 skills and 20 interests; backend properties define supported limits.

CV API/PDF verification requires test-only Python packages, separate from application runtime:

```bash
python3 -m pip install --target /tmp/internhub-pdf-tools pypdf pypdfium2 Pillow
PYTHONPATH=/tmp/internhub-pdf-tools python3 scripts/verify-cv.py
```

Run against the local development database. The script creates temporary accounts and application fixtures, checks private access and image/PDF content, and removes its test records afterwards. Migration V3 is applied automatically during backend startup; the existing faculty/student data is preserved.

For browser CV checks, run `PLAYWRIGHT_MODULE_PATH=/tmp/internhub-browser/node_modules/playwright/index.mjs node scripts/verify-cv-browser.mjs` using the optional Playwright setup above. `python3 scripts/verify-fresh-database.py` verifies initial migrations in a temporary schema and launches a short-lived second backend; it leaves the main development schema unchanged. Run data-mutating checks sequentially.

## Internship applications

In the student portal, choose **Internships** to search titles and filter by company and technology. The paginated table links to a separate details page. Choose **Apply for internship** to submit one pending application. A saved CV is encouraged but is not required. An existing application is shown instead of another apply button.

**My applications** includes pending, accepted and rejected applications. Search by title and open an application to see its dates, current advertisement details and decision. History remains accessible if the company is deactivated or the advertisement is closed, archived or no longer within its available dates. History shows current advertisement/CV content rather than immutable submission snapshots.

In the company portal, open **Internships → View → Applicant CVs**. Review the CV, then choose **Accept** or **Reject** for a pending application. Decisions are final; an older open tab displays a conflict if someone has already decided. Only applications to the signed-in company's internships can be changed. Application and decision timestamps are retained. Company/faculty screens have no search controls.

Migration V4 adds an index for ordered student application history without changing existing applications. Search/page limits are configurable in backend properties. The catalog uses the same availability rules as RSS: published advertisement, active company and an end date on or after today's business date.

With all applications running, verify the live API/database flow and the browser flow sequentially:

```bash
python3 scripts/verify-applications.py
PLAYWRIGHT_MODULE_PATH=/tmp/internhub-browser/node_modules/playwright/index.mjs node scripts/verify-applications-browser.mjs
```

Both checks create temporary accounts and advertisements and remove them afterwards. The API check includes competing submissions/decisions using independent sessions. The browser check covers actual student filters, application forms, company decisions, stale tabs, closed/inactive history and a 390-by-844 viewport. Optional `SCREENSHOT_DIR=/tmp/internhub-applications-screenshots` saves browser screenshots outside the repository.

## Practice diaries, evaluations and company password

Students open **My practices** or **Open practice diary** on an accepted application. Search practices by title, open a diary, and choose the Monday of a week that overlaps the practice period. Save activities, edit an existing week, or confirm its deletion. Search activities and page through entries. If another tab has changed an entry, the draft remains visible until **Reload current entry** is selected. Copy any unsaved text before reloading.

Company and faculty portals provide **Practices → View diary**. Both can read the diary and the two independent evaluations. The company records feedback with an optional grade; faculty records a grade with optional feedback. The default grade range is 1–10 and can be changed in backend properties. Students see both results and can use **Refresh feedback** without changing their diary draft. These pages remain available after an advertisement closes; student/faculty history also remains after company deactivation.

Companies open **Change password**, enter the current password and confirm a different new password. The successful change signs out the current portal and revokes other old sessions on their next request. Sign in using the new password. Passwords are not returned in forms or responses, and the existing BCrypt length limit of 72 UTF-8 bytes applies.

The seeded accepted **Java Backend Internship** provides a diary to try. Development-only migration V7 adds two clearly labeled synthetic entries and company/faculty evaluations, preserving existing entries and evaluations. New accepted applications appear automatically. Migration V5 provides record revisions and preserves existing accounts and practice data. No external service is used by these features.

With all applications running, run these checks sequentially against local demonstration data:

```bash
python3 scripts/verify-tracking.py
PLAYWRIGHT_MODULE_PATH=/tmp/internhub-browser/node_modules/playwright/index.mjs node scripts/verify-tracking-browser.mjs
```

The checks create and remove temporary accounts, applications, diaries and evaluations. Password changes affect only temporary test companies. Optional `SCREENSHOT_DIR=/tmp/internhub-tracking-screenshots` saves mobile screenshots outside the repository.

## AI recommendation setup

Create `config/backend.local.properties` (already ignored by Git), or copy the existing example. Select one provider and add its key locally:

```properties
internhub.ai.enabled=true
internhub.ai.provider=groq
internhub.ai.api-key=YOUR_LOCAL_API_KEY
```

Groq keys are created in [Groq Console](https://console.groq.com/keys). Stay on its Free tier; the Developer tier is a paid upgrade. Read the current [rate limits](https://console.groq.com/docs/rate-limits) and [billing FAQ](https://console.groq.com/docs/billing-faqs). The default endpoint is `https://api.groq.com/openai/v1`, with `openai/gpt-oss-20b` as the default model.

For Gemini, change `internhub.ai.provider=gemini` and use a key from [Google AI Studio](https://aistudio.google.com/apikey). Confirm the project's Free tier without linking billing or buying credits. Its API key/project is separate from using the Gemini consumer app; see [API keys](https://ai.google.dev/gemini-api/docs/api-key), [billing](https://ai.google.dev/gemini-api/docs/billing) and [pricing](https://ai.google.dev/gemini-api/docs/pricing). The default endpoint is `https://generativelanguage.googleapis.com/v1beta/openai`, with `gemini-3.5-flash-lite` as the default model. These provider defaults were selected from official documentation on 2026-11-23; actual model access and quota must be checked with the account being used.

An optional local alternative uses `internhub.ai.provider=ollama`, `internhub.ai.base-url=http://localhost:11434` and `internhub.ai.model=qwen3:1.7b`; it does not require a key. Install/run Ollama and download the chosen local model yourself before selecting it. Models and runtime files remain outside this repository. See [Ollama local API](https://docs.ollama.com/api/chat). Ollama transport is covered by local protocol tests; live checks for each provider are listed in the plan.

Leave URL/model settings blank to use the selected provider's defaults, or override them in the local file. `INTERNHUB_AI_API_KEY` is also supported as an environment variable. Never put an actual key in source, a commit, the browser or a chat message. Restart the backend after changing configuration. The application does not enable billing or switch providers automatically.

## Student recommendation flow

Save a CV and open **Recommendations**. Missing or stale recommendations are generated automatically once per visit. The backend sends the relevant CV sections and descriptions of every advertisement in complete batches, validates all scores/explanations, and saves the complete result. The final ranking includes up to five currently available internships. Cards have title search and pagination, match estimates, explanations and links to internship details/application history.

Current results are reused without another model request. CV or catalog changes invalidate them. **Refresh recommendations** rechecks current state; **Retry recommendations** retries a failed generation after any quota countdown. Limits, timeout and invalid model responses produce readable errors; catalog browsing/application remains available. Contact fields and photographs are not explicitly included in the model input, although free-text CV content is sent as entered.

Provider properties bound individual and overall timeouts, output tokens, response bytes, batch sizes and retries. Oversized text is rejected without truncation. Defaults use batches of at most eight advertisements and 20,000 request characters, 2,048 output tokens, 256 KiB responses, 30-second requests and a 180-second overall deadline. At most two short transient retries are permitted; long quota waits are returned to the browser.

## Recommendation fixture verification

These checks use an explicit local HTTP model fixture and temporary accounts; they do not call Groq/Gemini or prove a real model's quality/quota. With PostgreSQL running and the backend built:

```bash
python3 scripts/verify-recommendations.py
```

The API check starts its own short-lived backend on a free port. It checks full-catalog coverage, minimized profile fields, cache/ranking/pagination, source changes, concurrent generation and invalid/quota/timeout responses, then removes its records.

For browser checks, stop the normal backend and start this fixture backend on port 8080:

```bash
python3 scripts/recommendation_test_support.py --backend-port 8080
```

Keep Angular running in another terminal, then run:

```bash
PLAYWRIGHT_MODULE_PATH=/tmp/internhub-browser/node_modules/playwright/index.mjs node scripts/verify-recommendations-browser.mjs
```

The browser check verifies that port 8080 is owned by this fixture configuration before proceeding. It tests automatic generation, cards, cache reuse, search/pagination/back navigation, quota countdowns and safe failures at 390-by-844. Stop the fixture with Ctrl+C; run the normal backend afterwards to use local provider settings. `SCREENSHOT_DIR` optionally saves screenshots outside the repository. Real-provider validation is performed separately with the selected Free-tier account.

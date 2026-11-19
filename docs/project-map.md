# Project map

## Foundation directories

- `backend/` — Spring Boot REST backend and database integration.
- `student-web/` — Angular student portal.
- `faculty-web/` — Servlet/JSP Model 2 faculty portal.
- `company-web/` — Servlet/JSP company portal.
- `config/` — local service configuration and deployment support.
- `scripts/` — project utility scripts.
- `docs/requirements.md` — assignment requirements and proposed business rules.
- `docs/architecture.md` — component boundaries and data-model overview.
- `docs/plan.md` — milestones, status and open decisions.

## Planned capabilities

Authentication, account and domain management, internship applications, CV/PDF, diaries, evaluations, RSS and AI recommendations are planned for later milestones. Directory names identify the intended ownership of these capabilities and do not by themselves indicate that they have been implemented. Consult the milestone plan and the source for current implementation status.

## Important foundation files

| File or class | Responsibility |
| --- | --- |
| `pom.xml` | Maven reactor for all Java modules and common build settings. |
| `compose.yaml` | Local PostgreSQL and Tomcat services, persistent database volume and loopback port mappings. |
| `backend/.../InternHubApplication.java` | Starts the Spring Boot application. |
| `backend/.../system/SystemStatusController.java` | Checks a real database connection and returns a public service status; hides connection failure details. |
| `backend/src/main/resources/application.properties` | Backend defaults and optional local property overrides. |
| `backend/src/main/resources/application-dev.properties` | Enables development-only demonstration data. |
| `backend/src/main/resources/db/migration/V1__create_initial_schema.sql` | Authoritative initial tables, foreign keys, unique and check constraints. |
| `backend/src/main/resources/db/devdata/V2__insert_demo_data.sql` | Synthetic accounts, CV, internships and applications for local development. |
| `backend/.../SystemStatusControllerTest.java` | Verifies successful status and safe handling of database failures. |
| `student-web/src/main.ts` | Bootstraps the standalone Angular application and HttpClient. |
| `student-web/src/app/app.component.ts` | Loads backend availability and updates the student foundation view. |
| `student-web/proxy.conf.json` | Forwards development API requests to the backend. |
| `faculty-web/.../HomeServlet.java`, `company-web/.../HomeServlet.java` | Model 2 controllers: obtain status and forward to a protected JSP view. |
| `faculty-web/.../BackendStatusClient.java`, `company-web/.../BackendStatusClient.java` | Read property configuration and call backend REST with bounded timeouts. |
| `*/src/main/webapp/WEB-INF/views/home.jsp` | Render server-provided portal data using escaped JSTL expressions. |
| `scripts/run-backend.sh`, `scripts/run-student.sh` | Start applications from consistent working directories. |
| `scripts/verify-foundation.py` | Exercise live portal integration, migrations, fixtures and database constraints. |

Ellipses in Java paths represent the normal `src/main/java/com/internhub` or `src/test/java/com/internhub` package path. The foundation currently uses a small JDBC query for status; domain repositories and services arrive with their corresponding milestones.

## Authentication files

- `backend/.../auth/AccountRepository.java` reads accounts using parameterized JDBC queries.
- `AccountPrincipal.java` and `Role.java` represent the safe public identity and allowed roles.
- `AuthenticationService.java` checks credentials, role and active status with BCrypt.
- `AuthenticationController.java` exposes CSRF, login and current-user endpoints and saves authenticated sessions.
- `SecurityConfiguration.java` defines access rules, logout, CSRF and session handling.
- `AccountStatusFilter.java` rejects and invalidates sessions after account revocation or identity changes.
- `SecurityErrors.java` provides consistent public error responses; `DashboardController.java` exposes role-protected workspace endpoints.
- Each JSP portal adds `BackendAuthClient`, `PortalSecurity`, `AuthFilter`, `LoginServlet` and `LogoutServlet` for session-scoped REST access, form protection and login routing.
- Angular `auth.service.ts`, `auth.guard.ts`, `login.component.ts` and `dashboard.component.ts` provide session restoration, protected navigation and the sign-in/sign-out UI.
- `scripts/verify-authentication.py` checks real backend sessions and database-driven revocation. `scripts/verify-authentication-browser.mjs` checks login flows in all three portals with Chromium.

## Faculty management files

- `backend/.../faculty/FacultyController.java` exposes company and student administration endpoints, including multipart CSV import.
- `FacultyModels.java` defines paginated public records and password-redacted creation requests.
- `FacultyValidation.java` validates fields before persistence; `StudentCsvReader.java` parses bounded UTF-8 CSV uploads and reports safe row errors.
- `FacultyService.java` coordinates account/profile transactions, duplicate checks, history-preserving deletion and atomic import.
- `FacultyRepository.java` executes parameterized JDBC queries, bounded pagination and bulk duplicate lookups.
- `FacultyErrors.java` and `FacultyException.java` provide public validation/conflict/not-found errors without exposing database internals.
- Faculty `ManagementServlet.java` handles administration forms and tables. `BackendAuthClient.java` provides session-scoped JSON and multipart REST requests.
- Faculty `form.jsp`, `list.jsp`, `import.jsp`, `error.jsp` and `header.jspf` provide escaped, consistent administration views.
- `docs/examples/students.csv` demonstrates the import format. `scripts/verify-faculty-management.py` and `scripts/verify-faculty-browser.mjs` exercise API/database and browser workflows using temporary records.

## Internship management and RSS files

- `backend/.../internships/InternshipModels.java` defines advertisement records, statuses, paginated responses and revision-bearing write requests.
- `InternshipValidation.java` validates dates, text, technology names and revisions. `InternshipService.java` coordinates ownership, transactional changes and availability.
- `InternshipRepository.java` performs scoped JDBC queries, revision checks and shared technology associations.
- `CompanyInternshipController.java`, `FacultyInternshipController.java` and `PublicInternshipController.java` expose company CRUD, faculty read-only and public eligible-detail endpoints respectively.
- `InternshipConfiguration.java` defines the configured business clock. `RssController.java` serves the public feed; `RssWriter.java` creates XML with separate HTML/XML escaping and RSS metadata. `InternshipErrors.java` and `InternshipException.java` provide safe validation, ownership, stale-version and retained-history errors.
- Each JSP portal's `InternshipServlet.java` renders the applicable internship pages through its existing authenticated backend client. Company forms handle creation, stale-edit conflicts, status changes and confirmed deletion; faculty views are read-only.
- `scripts/verify-internships.py` checks ownership, data changes and RSS against PostgreSQL. `scripts/verify-internships-browser.mjs` exercises actual company forms and faculty views with temporary records.

## CV and PDF files

- `backend/.../cv/CvModels.java` defines the saved CV, section records, revision-bearing input, photograph and candidate responses.
- `CvRepository.java` reads and writes the private CV tables and checks company-to-application ownership. `CvService.java` applies revision checks and transactional section/photo changes.
- `CvValidation.java` validates bounded sections, dates and text; `CvPhotoSanitizer.java` verifies image dimensions/content and re-encodes JPEG/PNG without original metadata.
- `StudentCvController.java` exposes owned student CV/photo operations; company CV endpoints expose authorized candidate data. `CvErrors.java`, `CvException.java` and `CvResponses.java` provide safe private responses.
- `cv/pdf/CvPdfRenderer.java` lays out the saved data, optional portrait and paginated text using embedded fonts. `CvPdfController.java` exposes authorized student and company downloads within one database snapshot.
- `db/migration/V3__extend_cv_profiles.sql` backfills CV identity fields and adds education/training classification.
- `resources/fonts/` contains the DejaVu font files and their redistribution license.
- Angular `cv.component.ts` / `cv.component.html` implement dynamic reactive forms, saved preview, text search, photo changes and PDF download.
- Company `CandidateServlet.java`, `candidates.jsp` and `candidate-cv.jsp` provide the read-only applicant entry point, escaped CV display and authorized binary proxies.
- `scripts/verify-cv.py` and `scripts/verify-cv-browser.mjs` exercise API/PDF and browser workflows using temporary fixture records.

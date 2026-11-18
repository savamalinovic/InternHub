# Milestone plan

Milestones 1 and 2 were reviewed and merged. Milestone 3 is implemented and verified, awaiting review. Each subsequent milestone requires approval before work begins.

| # | Milestone | Status | Scope and review evidence |
|---|---|---|---|
| 1 | Foundation | COMPLETE | Establish the four application foundations, local PostgreSQL and Tomcat setup, initial data model, configuration and documentation. Verify builds and integration. |
| 2 | Authentication | COMPLETE | Role-based login, account status and backend authorization for the three portals. |
| 3 | Faculty management | AWAITING_REVIEW | Company and student CRUD, company account activation, and student CSV import. |
| 4 | Internships and RSS | PLANNED | Company internship CRUD, faculty overview and backend RSS feed. |
| 5 | CV and PDF | PLANNED | Student Europass CV and photo, company CV viewing and PDF download. |
| 6 | Applications | PLANNED | Student search, filters, application and complete history; company applicant decisions. |
| 7 | Practice tracking | PLANNED | Weekly diaries, company feedback and faculty grades. |
| 8 | Recommendations | PLANNED | Configurable free AI integration, scoring, ranking and student recommendation cards. |
| 9 | Final validation and submission | PLANNED | End-to-end validation, test data, data model and submission readiness. |

## Decisions to confirm

Confirm the proposed one-application rule, status values, association of diaries with accepted applications, and faculty grade scale before their implementation. Verify availability, quota and no-card eligibility of the selected AI API at integration time; a Gemini consumer subscription does not establish API quota.

## Open issue

Repository access is available. The foundation has been merged; authentication is the current milestone.

## Dependencies and completion criteria

| Milestone | Dependencies | Completion evidence and visible result |
| --- | --- | --- |
| 1 | Approved plan | All builds pass, migrations and live connectivity work; initial pages open in all portals. |
| 2 | 1 | Three roles can sign in and out; invalid credentials, wrong roles and inactive companies are rejected. |
| 3 | 2 | Faculty can manage company accounts and students and import a CSV with actionable validation errors. |
| 4 | 3 | A company can manage its own advertisements; faculty can view all advertisements; RSS exposes their public information. |
| 5 | 2, 3 | CV sections and photo survive reload; Europass-style PDF includes expected content and supported characters. |
| 6 | 4, 5 | A student searches and applies; company reviews CV and decides; student retains every application status. |
| 7 | 6 | Weekly diary, company feedback and faculty evaluation are visible only to authorized participants. |
| 8 | 4, 5 | A real free API returns validated scores, up to five cards display, and quota or provider failures are handled. |
| 9 | All prior milestones | Clean-environment startup, role scenarios, responsive layouts, source, model and test data are ready for submission. |

## Foundation verification — 2026-11-18

- `mvn verify`: all Java modules built; two backend tests passed.
- `npm run build` in `student-web`: Angular production build passed on Node 24.22.3.
- Fresh local PostgreSQL initialization applied schema and development-data migrations successfully.
- `python3 scripts/verify-foundation.py`: passed backend HTTP, Angular API proxy, both rendered JSP pages and their styles, four demo accounts, all three application statuses, six rejected invalid-data transactions, and absence of custom database routines/triggers.
- No browser rendering or mobile-device visual review was performed; responsive CSS is present, and visual review remains open.
- No live model API was called; integration is intentionally deferred to milestone 8.

Current step: milestone 2, authentication and authorization. Next after its review: faculty management.

## Authentication verification — 2026-11-18

- Full Maven verification passed: nine tests, including real HTTP requests against an embedded server, cookie/session rotation, role boundaries, CSRF, failed re-login, account revocation, idle expiry and password-safe logging. Repository responses are mocked in this test suite; live PostgreSQL is checked separately.
- Live PostgreSQL checks passed for all three roles, generic credential rejection, wrong-portal credentials, inactive companies, session revocation, logout and CSRF. JSP checks passed for form-token rejection, browser-session isolation and protected-page redirects.
- Chromium checks passed at a 390-by-844 viewport in all three portals: guest redirect, invalid credentials, successful login, reload persistence, HttpOnly/SameSite cookies, logout and no horizontal overflow or browser runtime errors. Student and faculty dashboard screenshots were also inspected.
- Angular production build and both JSP WAR packages passed. The foundation integration check remains passing with anonymous JSP routes now redirecting to login.
- Real mobile-device testing and HTTPS deployment were not performed; local development uses HTTP. Persistent sessions across backend restarts are outside this milestone.

Next step after review: milestone 3, faculty management of student and company accounts and CSV import.

## Faculty management verification — 2026-11-18

- Backend package passed all 20 tests: nine authentication/status tests and 11 CSV/service tests. Faculty WAR packaging passed. No schema migration was required.
- Live PostgreSQL/API management checks passed faculty-only authorization, CSRF, bounded pagination, company creation/duplicates/status/revocation, student create/read/update/delete/login, duplicate rejection, and retained-history deletion protection.
- CSV checks passed atomic rejection for invalid rows, in-file duplicates and existing conflicts, plus successful UTF-8 BOM and quoted-field imports. Temporary test accounts were cleaned up.
- Chromium passed actual faculty forms for company creation/status changes and company-session revocation, student CRUD, history conflict display, failed import with row errors and successful import. The mobile table uses an internal horizontal scroll region; student-list screenshots were inspected at 390-by-844.
- Existing authentication, JSP session-isolation/CSRF and foundation integration scripts remain passing.
- Real mobile-device and HTTPS testing remain pending. CSV imports accept at most 100 data records / 1 MiB by default; the portal container has a 1 MiB hard upload ceiling. These are implementation defaults, not additional course requirements.

Next step after review: milestone 4, company internship CRUD, faculty advertisement overview and RSS.

# Milestone plan

Only milestone 1 is approved for implementation. Each subsequent milestone requires approval before work begins. Milestone 1 is implemented and verified locally, awaiting review. Work on milestone 2 has not started.

| # | Milestone | Status | Scope and review evidence |
|---|---|---|---|
| 1 | Foundation | AWAITING_REVIEW | Establish the four application foundations, local PostgreSQL and Tomcat setup, initial data model, configuration and documentation. Verify builds and integration. |
| 2 | Authentication | PLANNED | Role-based login, account status and backend authorization for the three portals. |
| 3 | Faculty management | PLANNED | Company and student CRUD, company account activation, and student CSV import. |
| 4 | Internships and RSS | PLANNED | Company internship CRUD, faculty overview and backend RSS feed. |
| 5 | CV and PDF | PLANNED | Student Europass CV and photo, company CV viewing and PDF download. |
| 6 | Applications | PLANNED | Student search, filters, application and complete history; company applicant decisions. |
| 7 | Practice tracking | PLANNED | Weekly diaries, company feedback and faculty grades. |
| 8 | Recommendations | PLANNED | Configurable free AI integration, scoring, ranking and student recommendation cards. |
| 9 | Final validation and submission | PLANNED | End-to-end validation, test data, data model and submission readiness. |

## Decisions to confirm

Confirm the proposed one-application rule, status values, association of diaries with accepted applications, and faculty grade scale before their implementation. Verify availability, quota and no-card eligibility of the selected AI API at integration time; a Gemini consumer subscription does not establish API quota.

## Open issue

Repository access is available. The foundation is ready for review before the authentication milestone.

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

Next step after review: milestone 2, authentication and authorization. The foundation is submitted for repository review before the next milestone.

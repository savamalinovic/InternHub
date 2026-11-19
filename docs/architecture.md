# Architecture

## Components

- **Backend:** Java 21, Spring Boot REST and Maven. It owns business rules, validation, authorization, persistence, RSS, PDF and AI integration.
- **Student portal:** Angular 21 with standalone components, served locally on port 4200, calling the backend REST API.
- **Faculty portal:** plain Servlet 6 and JSP with JSTL 3, following Model 2. Controllers call backend REST services and forward to JSP views.
- **Company portal:** plain Servlet 6 and JSP with JSTL 3. Controllers call backend REST services and forward to JSP views.
- **Database:** one PostgreSQL instance, accessed only by the backend. PostgreSQL and Tomcat run through Docker Compose; Tomcat 10.1 hosts the WARs at `/faculty` and `/company` on port 8081. The backend listens locally on port 8080.

The three portals never connect directly to PostgreSQL. The backend must enforce role and ownership checks independently of portal controls. Database constraints protect data integrity, but database functions, procedures, and triggers are prohibited. Configuration uses `.properties` files; local secrets and API keys are ignored by version control.

## Data model overview

The model below describes intended relationships; implementation evolves across milestones. It does not require support for multiple faculties. Exact attributes, optionality, and constraints must be reviewed alongside the migrations.

```mermaid
erDiagram
    user_accounts ||--o| students : identifies
    user_accounts ||--o| companies : identifies
    students ||--o| cv_profiles : owns
    cv_profiles ||--o{ cv_education : contains
    cv_profiles ||--o{ cv_experience : contains
    cv_profiles ||--o{ cv_interests : contains
    cv_profiles ||--o{ cv_skills : has
    skills ||--o{ cv_skills : classifies
    companies ||--o{ internships : offers
    internships ||--o{ internship_technologies : uses
    technologies ||--o{ internship_technologies : classifies
    students ||--o{ applications : submits
    internships ||--o{ applications : receives
    applications ||--o{ weekly_entries : records
    applications ||--o| company_evaluations : receives
    applications ||--o| faculty_evaluations : receives
    students ||--o{ recommendation_runs : requests
    recommendation_runs ||--o{ recommendation_items : contains
    internships ||--o{ recommendation_items : ranks
```

## Integration decisions

RSS is served by the backend. The recommendation integration will send a textual CV and descriptions of all internships to a configurable free AI API, validate scores and explanations, and rank available internships for the student. Requests may be split to fit provider limits. Free access without a payment card and actual API quota must be confirmed during integration; a consumer Gemini subscription does not itself provide API quota. Groq's free tier is an initial option, with no model fixed in advance. AI credentials belong in ignored local configuration.

Authentication and domain workflows are planned for later milestones; the foundation does not imply their implementation.

## Authentication and authorization

Spring Security stores authentication in an HTTP session, with a configurable 30-minute inactivity timeout. The backend cookie is `INTERNHUBSESSION`, HttpOnly and SameSite=Lax. Local HTTP development does not set Secure; enable it when serving through HTTPS. Passwords are checked using BCrypt and never returned to clients. Login requests include the expected portal role, so valid credentials for a different portal are rejected.

`GET /api/auth/csrf` returns a session-bound token and its header name. Clients send that header for `POST /api/auth/login` and `POST /api/auth/logout`. Successful login rotates the session identifier and CSRF token. `GET /api/auth/me` restores the current identity. Separate role-protected dashboard endpoints exercise backend authorization. All other routes are denied unless explicitly configured.

The Angular guard restores the session before opening the student dashboard. JSP portals keep a separate backend HTTP client and cookie store inside each portal session; credentials and backend cookies are never placed in rendered HTML. Portal forms have their own CSRF tokens, and each protected page revalidates its identity through the backend. The backend checks the account's active flag and role on authenticated requests; revocation invalidates the existing session.

Username input is bounded to 100 characters. Password input is bounded to 128 characters and 72 UTF-8 bytes, matching BCrypt's input bound. These are validation limits rather than a new password-strength policy; password changes belong to a later milestone.

## Faculty account management

Faculty management remains a Servlet/JSP Model 2 workflow. Controllers validate form shape and local CSRF tokens, call REST using the current portal session, and forward escaped view data or redirect after success. The backend authorizes all faculty endpoints independently of the UI. Student and company tables use bounded, stable pagination; no faculty search UI is required.

Creating an account and its student or company profile is one transaction. Database uniqueness constraints resolve concurrent duplicate creation, with a safe conflict response. Student deletion preserves referenced internship and recommendation history; unreferenced student/CV/account deletion is atomic. Company activation changes the existing account flag and reuses authentication revalidation for session revocation.

CSV parsing follows RFC 4180 with UTF-8 and optional BOM. The import validates all rows and both in-file and existing-data duplicates before hashing credentials or inserting accounts. A valid batch is committed as one transaction. Runtime file, record and paging limits are properties; imports have a longer configurable portal-to-backend timeout because BCrypt hashing runs for each account. Responses never include passwords, hashes or database error text.

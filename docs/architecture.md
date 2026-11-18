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

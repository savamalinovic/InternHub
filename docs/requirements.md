# Requirements

## Scope

The system manages student internships through a single shared database and three role-specific web applications. A Spring Boot application exposes REST services to those applications. The assignment is an individual project; submission must include complete source code, a data model, and test data.

## Student portal

- Students sign in using accounts stored in the database; there is no self-registration.
- Students create a Europass-format CV with personal information, a photo, education and training, work and internship experience, skills, and interests.
- Students browse available internships in a table, view details, search and filter by company and technology, and apply. Application history retains every status, including rejected applications.
- Students view up to five AI-recommended internships as cards and enter weekly work activities in a diary.
- Every student data-listing page supports searching at least one displayed column. Tables use pagination or lists use virtual scrolling. Pages have a consistent appearance.

## Faculty portal

After signing in, faculty users manage companies and company login accounts, activate or deactivate company accounts, view all internship advertisements, manage students with CRUD and CSV upload, and review student diaries and company feedback to grade students. The portal uses Servlet/JSP Model 2 and is primarily designed for small screens.

## Company portal

Only faculty-approved companies may sign in. Companies manage internships with descriptions, technologies, dates, and additional conditions or restrictions. They review applicants and their CVs, accept or reject applications, download CVs as PDFs, review diaries and provide comments or evaluations, and change their passwords. The JSP portal is primarily designed for small screens.

## Backend and cross-cutting requirements

- One database serves all applications; PostgreSQL is the selected implementation, and only the backend accesses it. Database logic is limited to tables and constraints: no stored procedures, functions, or triggers.
- The backend publishes an RSS feed of internship information; no separate RSS client is required.
- The backend sends a textual student CV and descriptions of all internships to an AI API, possibly in multiple requests. The AI returns a compatibility score from 0 to 1 and a short explanation for each internship; the backend ranks the results and returns at most five available internships.
- External AI use must remain free and require no payment card. Credentials stay outside tracked files. A consumer Gemini subscription alone does not establish API quota; a free API tier must be verified before use. Groq's free tier is an initial configurable option, subject to verification.
- Parameters belong in properties files. Client validation is mandatory; server validation must be efficient. Interfaces should use consistent styling and intuitive controls.

## Application workflow decisions

The application workflow uses one application per student and internship, with `PENDING`, `ACCEPTED`, and `REJECTED` statuses. Companies decide only pending applications; accepted and rejected decisions are final. These are implementation choices, not additional assignment requirements. A saved CV is encouraged but is not a prerequisite for applying. Company CV views always show the student's currently saved CV.

## Proposed rules awaiting confirmation

Diary entries associated with an accepted application and faculty grades from 1 to 10 remain proposals to review when implementing practice tracking.

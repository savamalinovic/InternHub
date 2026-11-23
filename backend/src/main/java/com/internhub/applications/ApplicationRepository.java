package com.internhub.applications;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Date;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;
import static com.internhub.applications.ApplicationModels.*;

@Repository
public class ApplicationRepository {
    private static final String AVAILABLE = "i.status='PUBLISHED' AND ca.active=TRUE AND i.end_date>=:today";
    private static final String FIELDS = """
            i.id,i.company_id,c.name AS company_name,i.title,i.description,i.requirements,i.start_date,i.end_date,
            (i.status='PUBLISHED' AND ca.active=TRUE AND i.end_date>=:today) AS available,
            app.id AS application_id,app.status AS application_status,
            ARRAY(SELECT t.name FROM internship_technologies it JOIN technologies t ON t.id=it.technology_id
                  WHERE it.internship_id=i.id ORDER BY t.name) AS technologies
            """;
    private static final String CATALOG = """
            FROM internships i JOIN companies c ON c.id=i.company_id JOIN user_accounts ca ON ca.id=c.account_id
            LEFT JOIN applications app ON app.internship_id=i.id AND app.student_id=:studentId
            """;
    private static final String HISTORY = """
            FROM applications app JOIN internships i ON i.id=app.internship_id
            JOIN companies c ON c.id=i.company_id JOIN user_accounts ca ON ca.id=c.account_id
            """;
    private final JdbcTemplate jdbc;
    private final NamedParameterJdbcTemplate named;

    public ApplicationRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
        this.named = new NamedParameterJdbcTemplate(jdbc);
    }

    public Optional<Long> studentForAccount(long accountId, boolean lock) {
        return jdbc.query("SELECT id FROM students WHERE account_id=?" + (lock ? " FOR KEY SHARE" : ""),
                (r, n) -> r.getLong(1), accountId).stream().findFirst();
    }
    public List<Internship> catalog(long studentId, Query query, LocalDate today) {
        return named.query("SELECT " + FIELDS + CATALOG + " WHERE " + AVAILABLE + filters(query)
                + " ORDER BY i.created_at DESC,i.id DESC LIMIT :size OFFSET :offset",
                parameters(studentId, query, today), (r, n) -> internship(r));
    }
    public long catalogCount(long studentId, Query query, LocalDate today) {
        return named.queryForObject("SELECT COUNT(*) " + CATALOG + " WHERE " + AVAILABLE + filters(query),
                parameters(studentId, query, today), Long.class);
    }
    public Optional<Internship> available(long studentId, long internshipId, LocalDate today) {
        return named.query("SELECT " + FIELDS + CATALOG + " WHERE i.id=:id AND " + AVAILABLE,
                base(studentId, today).addValue("id", internshipId), (r, n) -> internship(r)).stream().findFirst();
    }
    public Filters filters(LocalDate today) {
        var parameters = new MapSqlParameterSource("today", Date.valueOf(today));
        String from = " FROM internships i JOIN companies c ON c.id=i.company_id JOIN user_accounts ca ON ca.id=c.account_id ";
        var companies = named.query("SELECT DISTINCT c.id,c.name" + from + " WHERE " + AVAILABLE + " ORDER BY c.name,c.id",
                parameters, (r, n) -> new Option(r.getLong(1), r.getString(2)));
        var technologies = named.query("SELECT DISTINCT t.id,t.name" + from
                + " JOIN internship_technologies it ON it.internship_id=i.id JOIN technologies t ON t.id=it.technology_id WHERE "
                + AVAILABLE + " ORDER BY t.name,t.id", parameters, (r, n) -> new Option(r.getLong(1), r.getString(2)));
        return new Filters(companies, technologies);
    }
    public List<Application> history(long studentId, Query query, LocalDate today) {
        return named.query("SELECT " + FIELDS + ",app.applied_at,app.decided_at " + HISTORY
                + " WHERE app.student_id=:studentId" + filters(query)
                + " ORDER BY app.applied_at DESC,app.id DESC LIMIT :size OFFSET :offset",
                parameters(studentId, query, today), (r, n) -> application(r));
    }
    public long historyCount(long studentId, Query query, LocalDate today) {
        return named.queryForObject("SELECT COUNT(*) " + HISTORY + " WHERE app.student_id=:studentId" + filters(query),
                parameters(studentId, query, today), Long.class);
    }
    public Optional<Application> applicationForStudent(long studentId, long applicationId, LocalDate today) {
        return named.query("SELECT " + FIELDS + ",app.applied_at,app.decided_at " + HISTORY
                + " WHERE app.student_id=:studentId AND app.id=:id", base(studentId, today).addValue("id", applicationId),
                (r, n) -> application(r)).stream().findFirst();
    }
    public Optional<Application> applicationForCompany(long accountId, long applicationId, LocalDate today) {
        return named.query("SELECT " + FIELDS + ",app.applied_at,app.decided_at " + HISTORY
                + " WHERE c.account_id=:accountId AND app.id=:id",
                base(0, today).addValue("accountId", accountId).addValue("id", applicationId), (r, n) -> application(r)).stream().findFirst();
    }

    public Optional<Long> companyAccountForInternship(long internshipId) {
        return jdbc.query("SELECT c.account_id FROM internships i JOIN companies c ON c.id=i.company_id WHERE i.id=?",
                (r, n) -> r.getLong(1), internshipId).stream().findFirst();
    }
    public boolean lockActiveCompanyAccount(long accountId) {
        // Lock the account before the internship so activation cannot race application creation.
        return !jdbc.queryForList("SELECT id FROM user_accounts WHERE id=? AND active=TRUE AND role='COMPANY' FOR SHARE", accountId).isEmpty();
    }
    public boolean lockAvailableInternship(long internshipId, long companyAccountId, LocalDate today) {
        return !jdbc.queryForList("""
                SELECT i.id FROM internships i JOIN companies c ON c.id=i.company_id
                WHERE i.id=? AND c.account_id=? AND i.status='PUBLISHED' AND i.end_date>=? FOR UPDATE OF i
                """, internshipId, companyAccountId, Date.valueOf(today)).isEmpty();
    }
    public Optional<Long> insert(long studentId, long internshipId) {
        return jdbc.query("""
                INSERT INTO applications(student_id,internship_id) VALUES (?,?)
                ON CONFLICT (student_id,internship_id) DO NOTHING RETURNING id
                """, (r, n) -> r.getLong(1), studentId, internshipId).stream().findFirst();
    }
    public Optional<Status> lockCompanyApplication(long accountId, long applicationId) {
        return jdbc.query("""
                SELECT app.status FROM applications app JOIN internships i ON i.id=app.internship_id
                JOIN companies c ON c.id=i.company_id WHERE c.account_id=? AND app.id=? FOR UPDATE OF app
                """, (r, n) -> Status.valueOf(r.getString(1)), accountId, applicationId).stream().findFirst();
    }
    public void decide(long applicationId, Status status) {
        jdbc.update("UPDATE applications SET status=?,decided_at=CURRENT_TIMESTAMP WHERE id=? AND status='PENDING'",
                status.name(), applicationId);
    }

    static String likePattern(String title) {
        // A dedicated escape character makes backslashes literal, too.
        return "%" + title.replace("!", "!!").replace("%", "!%").replace("_", "!_") + "%";
    }
    private static String filters(Query query) {
        return (query.title().isEmpty() ? "" : " AND LOWER(i.title) LIKE LOWER(:query) ESCAPE '!' ")
                + (query.companyId() == null ? "" : " AND i.company_id=:companyId")
                + (query.technologyId() == null ? "" : " AND EXISTS(SELECT 1 FROM internship_technologies ft WHERE ft.internship_id=i.id AND ft.technology_id=:technologyId)");
    }
    private static MapSqlParameterSource base(long studentId, LocalDate today) {
        return new MapSqlParameterSource("studentId", studentId).addValue("today", Date.valueOf(today));
    }
    private static MapSqlParameterSource parameters(long studentId, Query query, LocalDate today) {
        return base(studentId, today).addValue("query", likePattern(query.title())).addValue("companyId", query.companyId())
                .addValue("technologyId", query.technologyId()).addValue("size", query.size()).addValue("offset", (long) query.page() * query.size());
    }
    private static Internship internship(ResultSet row) throws SQLException {
        var array = row.getArray("technologies");
        List<String> technologies = new ArrayList<>();
        try { for (Object name : (Object[]) array.getArray()) technologies.add((String) name); }
        finally { array.free(); }
        long applicationId = row.getLong("application_id");
        Long nullableId = row.wasNull() ? null : applicationId;
        return new Internship(row.getLong("id"), row.getLong("company_id"), row.getString("company_name"), row.getString("title"),
                row.getString("description"), row.getString("requirements"), row.getObject("start_date", LocalDate.class),
                row.getObject("end_date", LocalDate.class), List.copyOf(technologies), row.getBoolean("available"),
                nullableId, row.getString("application_status"));
    }
    private static Application application(ResultSet row) throws SQLException {
        var decided = row.getTimestamp("decided_at");
        return new Application(row.getLong("application_id"), internship(row), Status.valueOf(row.getString("application_status")),
                row.getTimestamp("applied_at").toInstant(), decided == null ? null : decided.toInstant());
    }
}

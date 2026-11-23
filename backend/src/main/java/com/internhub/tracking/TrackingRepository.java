package com.internhub.tracking;

import com.internhub.auth.Role;
import java.sql.Date;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;
import static com.internhub.tracking.TrackingModels.*;

@Repository
public class TrackingRepository {
    private static final String PRACTICE_FIELDS = """
            app.id AS application_id,i.id AS internship_id,i.title,c.name AS company_name,
            s.first_name,s.last_name,s.index_number,i.start_date,i.end_date
            """;
    private static final String PRACTICES = """
            FROM applications app JOIN internships i ON i.id=app.internship_id
            JOIN companies c ON c.id=i.company_id JOIN students s ON s.id=app.student_id
            WHERE app.status='ACCEPTED'
            """;
    private final JdbcTemplate jdbc;
    private final NamedParameterJdbcTemplate named;

    public TrackingRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
        this.named = new NamedParameterJdbcTemplate(jdbc);
    }

    public List<Practice> practices(Role role, long accountId, Query query) {
        return named.query("SELECT " + PRACTICE_FIELDS + PRACTICES + scope(role) + search("i.title", query)
                + " ORDER BY app.applied_at DESC,app.id DESC LIMIT :size OFFSET :offset",
                parameters(accountId, query), (r, n) -> practice(r));
    }
    public long practiceCount(Role role, long accountId, Query query) {
        return named.queryForObject("SELECT COUNT(*) " + PRACTICES + scope(role) + search("i.title", query),
                parameters(accountId, query), Long.class);
    }
    public Optional<Practice> practice(Role role, long accountId, long applicationId, boolean lock) {
        // Sharing the advertisement lock keeps its dates stable during week validation.
        return named.query("SELECT " + PRACTICE_FIELDS + PRACTICES + scope(role) + " AND app.id=:applicationId"
                + (lock ? " FOR UPDATE OF app FOR SHARE OF i" : ""),
                new MapSqlParameterSource("accountId", accountId).addValue("applicationId", applicationId),
                (r, n) -> practice(r)).stream().findFirst();
    }
    public List<Entry> entries(long applicationId, Query query) {
        return named.query("SELECT e.id,e.week_start,e.activities,e.revision,e.updated_at FROM weekly_entries e"
                + " WHERE e.application_id=:applicationId" + search("e.activities", query)
                + " ORDER BY e.week_start DESC,e.id DESC LIMIT :size OFFSET :offset",
                parameters(0, query).addValue("applicationId", applicationId), (r, n) -> entry(r));
    }
    public long entryCount(long applicationId, Query query) {
        return named.queryForObject("SELECT COUNT(*) FROM weekly_entries e WHERE e.application_id=:applicationId"
                + search("e.activities", query), parameters(0, query).addValue("applicationId", applicationId), Long.class);
    }
    public Optional<Entry> entry(long applicationId, LocalDate weekStart) {
        return jdbc.query("SELECT id,week_start,activities,revision,updated_at FROM weekly_entries WHERE application_id=? AND week_start=?",
                (r, n) -> entry(r), applicationId, Date.valueOf(weekStart)).stream().findFirst();
    }
    public Optional<Integer> nextDiaryRevision(long applicationId) {
        // Keep versions increasing across deletion/recreation of a week to reject old drafts.
        return jdbc.query("UPDATE applications SET diary_revision=diary_revision+1 WHERE id=? AND diary_revision<2147483647 RETURNING diary_revision",
                (r, n) -> r.getInt(1), applicationId).stream().findFirst();
    }
    public Optional<Entry> insertEntry(long applicationId, LocalDate weekStart, String activities, int revision) {
        return jdbc.query("""
                INSERT INTO weekly_entries(application_id,week_start,activities,revision) VALUES (?,?,?,?)
                ON CONFLICT (application_id,week_start) DO NOTHING
                RETURNING id,week_start,activities,revision,updated_at
                """, (r, n) -> entry(r), applicationId, Date.valueOf(weekStart), activities, revision).stream().findFirst();
    }
    public Optional<Entry> updateEntry(long applicationId, LocalDate weekStart, EntryRequest request, int revision) {
        return jdbc.query("""
                UPDATE weekly_entries SET activities=?,revision=?,updated_at=CURRENT_TIMESTAMP
                WHERE application_id=? AND week_start=? AND revision=?
                RETURNING id,week_start,activities,revision,updated_at
                """, (r, n) -> entry(r), request.activities(), revision, applicationId, Date.valueOf(weekStart), request.revision()).stream().findFirst();
    }
    public boolean deleteEntry(long applicationId, LocalDate weekStart, int revision) {
        return jdbc.update("DELETE FROM weekly_entries WHERE application_id=? AND week_start=? AND revision=?",
                applicationId, Date.valueOf(weekStart), revision) == 1;
    }
    public Evaluation evaluation(Role evaluatorRole, long applicationId) {
        return jdbc.query("SELECT feedback,grade,revision,updated_at FROM " + evaluationTable(evaluatorRole) + " WHERE application_id=?",
                (r, n) -> evaluation(r), applicationId).stream().findFirst().orElseGet(Evaluation::empty);
    }
    public Optional<Evaluation> insertEvaluation(Role role, long evaluatorAccountId, long applicationId, EvaluationRequest request) {
        String columns = role == Role.FACULTY ? ",evaluator_id" : "";
        String values = role == Role.FACULTY ? ",:evaluatorId" : "";
        return named.query("INSERT INTO " + evaluationTable(role) + "(application_id,feedback,grade" + columns + ")"
                + " VALUES (:applicationId,:feedback,:grade" + values + ") ON CONFLICT (application_id) DO NOTHING"
                + " RETURNING feedback,grade,revision,updated_at", evaluationParameters(evaluatorAccountId, applicationId, request),
                (r, n) -> evaluation(r)).stream().findFirst();
    }
    public Optional<Evaluation> updateEvaluation(Role role, long evaluatorAccountId, long applicationId, EvaluationRequest request) {
        return named.query("UPDATE " + evaluationTable(role) + " SET feedback=:feedback,grade=:grade,revision=revision+1,updated_at=CURRENT_TIMESTAMP"
                + (role == Role.FACULTY ? ",evaluator_id=:evaluatorId" : "")
                + " WHERE application_id=:applicationId AND revision=:revision RETURNING feedback,grade,revision,updated_at",
                evaluationParameters(evaluatorAccountId, applicationId, request), (r, n) -> evaluation(r)).stream().findFirst();
    }

    static String likePattern(String value) { return "%" + value.replace("!", "!!").replace("%", "!%").replace("_", "!_") + "%"; }
    private static String scope(Role role) {
        return switch (role) {
            case STUDENT -> " AND s.account_id=:accountId";
            case COMPANY -> " AND c.account_id=:accountId";
            case FACULTY -> "";
        };
    }
    private static String evaluationTable(Role role) {
        return switch (role) {
            case COMPANY -> "company_evaluations";
            case FACULTY -> "faculty_evaluations";
            default -> throw new IllegalArgumentException("Unsupported evaluator role");
        };
    }
    private static String search(String column, Query query) {
        return query.search().isEmpty() ? "" : " AND LOWER(" + column + ") LIKE LOWER(:query) ESCAPE '!'";
    }
    private static MapSqlParameterSource parameters(long accountId, Query query) {
        return new MapSqlParameterSource("accountId", accountId).addValue("query", likePattern(query.search()))
                .addValue("size", query.size()).addValue("offset", (long) query.page() * query.size());
    }
    private static MapSqlParameterSource evaluationParameters(long evaluatorId, long applicationId, EvaluationRequest request) {
        return new MapSqlParameterSource("applicationId", applicationId).addValue("evaluatorId", evaluatorId)
                .addValue("feedback", request.feedback()).addValue("grade", request.grade()).addValue("revision", request.revision());
    }
    private static Practice practice(ResultSet row) throws SQLException {
        return new Practice(row.getLong("application_id"), row.getLong("internship_id"), row.getString("title"), row.getString("company_name"),
                row.getString("first_name"), row.getString("last_name"), row.getString("index_number"),
                row.getObject("start_date", LocalDate.class), row.getObject("end_date", LocalDate.class));
    }
    private static Entry entry(ResultSet row) throws SQLException {
        return new Entry(row.getLong("id"), row.getObject("week_start", LocalDate.class), row.getString("activities"),
                row.getInt("revision"), row.getTimestamp("updated_at").toInstant());
    }
    private static Evaluation evaluation(ResultSet row) throws SQLException {
        return new Evaluation(row.getString("feedback"), row.getObject("grade", Integer.class), row.getInt("revision"), row.getTimestamp("updated_at").toInstant());
    }
}

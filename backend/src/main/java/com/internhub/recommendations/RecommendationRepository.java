package com.internhub.recommendations;

import java.sql.Date;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import static com.internhub.recommendations.AiScorer.*;
import static com.internhub.recommendations.RecommendationModels.*;

@Repository
public class RecommendationRepository {
    private final JdbcTemplate jdbc;
    public RecommendationRepository(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    public List<InternshipInput> catalog(LocalDate today, int maximum) {
        return jdbc.query("""
                SELECT i.id,c.name AS company_name,i.title,i.description,i.requirements,i.start_date,i.end_date,i.status,i.revision,
                       (i.status='PUBLISHED' AND a.active=TRUE AND i.end_date>=?) AS available,
                       ARRAY(SELECT t.name FROM internship_technologies it JOIN technologies t ON t.id=it.technology_id
                             WHERE it.internship_id=i.id ORDER BY t.name) AS technologies
                FROM internships i JOIN companies c ON c.id=i.company_id JOIN user_accounts a ON a.id=c.account_id
                ORDER BY i.id LIMIT ?
                """, (row, number) -> {
                    var array = row.getArray("technologies");
                    List<String> technologies = new ArrayList<>();
                    try { for (Object name : (Object[]) array.getArray()) technologies.add((String) name); }
                    finally { array.free(); }
                    return new InternshipInput(row.getLong("id"), row.getString("company_name"), row.getString("title"),
                            row.getString("description"), row.getString("requirements"), row.getObject("start_date", LocalDate.class),
                            row.getObject("end_date", LocalDate.class), row.getString("status"), row.getBoolean("available"),
                            row.getInt("revision"), List.copyOf(technologies));
                }, Date.valueOf(today), maximum + 1);
    }
    public Map<Long, Application> applications(long studentId) {
        Map<Long, Application> result = new LinkedHashMap<>();
        jdbc.query("SELECT id,internship_id,status FROM applications WHERE student_id=?", row -> {
            result.put(row.getLong("internship_id"), new Application(row.getLong("id"), row.getString("status")));
        }, studentId);
        return Map.copyOf(result);
    }
    public Optional<Run> cached(long studentId, int cvRevision, String fingerprint, String provider, String model) {
        return jdbc.query("""
                SELECT id,created_at FROM recommendation_runs
                WHERE student_id=? AND cv_revision=? AND catalog_fingerprint=? AND provider=? AND model=?
                ORDER BY id DESC LIMIT 1
                """, (row, number) -> new Run(row.getLong("id"), row.getTimestamp("created_at").toInstant(), scores(row.getLong("id"))),
                studentId, cvRevision, fingerprint, provider, model).stream().findFirst();
    }
    public boolean hasHistory(long studentId) {
        return Boolean.TRUE.equals(jdbc.queryForObject("SELECT EXISTS(SELECT 1 FROM recommendation_runs WHERE student_id=?)",
                Boolean.class, studentId));
    }
    private List<Score> scores(long runId) {
        return jdbc.query("SELECT internship_id,score,explanation FROM recommendation_items WHERE run_id=? ORDER BY internship_id",
                (row, number) -> new Score(row.getLong("internship_id"), row.getBigDecimal("score"), row.getString("explanation")), runId);
    }
    public void insert(long studentId, int cvRevision, String fingerprint, String provider, String model, List<Score> scores) {
        long runId = jdbc.queryForObject("""
                INSERT INTO recommendation_runs(student_id,cv_revision,catalog_fingerprint,provider,model)
                VALUES (?,?,?,?,?) RETURNING id
                """, Long.class, studentId, cvRevision, fingerprint, provider, model);
        jdbc.batchUpdate("INSERT INTO recommendation_items(run_id,internship_id,score,explanation) VALUES (?,?,?,?)",
                scores, Math.max(1, scores.size()), (statement, score) -> {
                    statement.setLong(1, runId);
                    statement.setLong(2, score.internshipId());
                    statement.setBigDecimal(3, score.score());
                    statement.setString(4, score.explanation());
                });
    }
}

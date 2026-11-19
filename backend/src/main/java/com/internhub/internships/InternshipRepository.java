package com.internhub.internships;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;
import static com.internhub.internships.InternshipModels.*;

@Repository
public class InternshipRepository {
    private static final String SELECT = """
            SELECT i.id,i.company_id,c.name AS company_name,i.title,i.description,i.requirements,
                   i.start_date,i.end_date,i.status,i.revision,i.created_at,
                   ARRAY(SELECT t.name FROM internship_technologies it JOIN technologies t ON t.id=it.technology_id
                         WHERE it.internship_id=i.id ORDER BY t.name) AS technologies
            FROM internships i JOIN companies c ON c.id=i.company_id
            JOIN user_accounts a ON a.id=c.account_id
            """;
    private static final String ELIGIBLE = "i.status='PUBLISHED' AND a.active=TRUE AND i.end_date>=?";
    private static final RowMapper<Internship> MAPPER = (row, number) -> map(row);
    private final JdbcTemplate jdbc;

    public InternshipRepository(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    public Optional<Long> companyForAccount(long accountId) {
        return jdbc.query("SELECT id FROM companies WHERE account_id=?", (row, number) -> row.getLong(1), accountId).stream().findFirst();
    }
    public List<Internship> companyList(long companyId, int page, int size) {
        return jdbc.query(SELECT + " WHERE i.company_id=? ORDER BY i.created_at DESC,i.id DESC LIMIT ? OFFSET ?", MAPPER, companyId, size, (long) page * size);
    }
    public long companyCount(long companyId) { return jdbc.queryForObject("SELECT COUNT(*) FROM internships WHERE company_id=?", Long.class, companyId); }
    public List<Internship> facultyList(int page, int size) {
        return jdbc.query(SELECT + " ORDER BY i.created_at DESC,i.id DESC LIMIT ? OFFSET ?", MAPPER, size, (long) page * size);
    }
    public long count() { return jdbc.queryForObject("SELECT COUNT(*) FROM internships", Long.class); }
    public Optional<Internship> own(long companyId, long id) { return one(SELECT + " WHERE i.company_id=? AND i.id=?", companyId, id); }
    public Optional<Internship> detail(long id) { return one(SELECT + " WHERE i.id=?", id); }
    public Optional<Internship> published(long id, LocalDate today) { return one(SELECT + " WHERE i.id=? AND " + ELIGIBLE, id, today); }
    public List<Internship> feed(LocalDate today, int limit) {
        return jdbc.query(SELECT + " WHERE " + ELIGIBLE + " ORDER BY i.created_at DESC,i.id DESC LIMIT ?", MAPPER, today, limit);
    }
    public boolean lockOwn(long companyId, long id) {
        return !jdbc.queryForList("SELECT id FROM internships WHERE company_id=? AND id=? FOR UPDATE", companyId, id).isEmpty();
    }
    public long insert(long companyId, WriteRequest request) {
        return jdbc.queryForObject("""
                INSERT INTO internships(company_id,title,description,requirements,start_date,end_date,status)
                VALUES (?,?,?,?,?,?,?) RETURNING id
                """, Long.class, companyId, request.title(), request.description(), request.requirements(),
                request.startDate(), request.endDate(), request.status().name());
    }
    public boolean update(long companyId, long id, WriteRequest request) {
        return jdbc.update("""
                UPDATE internships i SET title=?,description=?,requirements=?,start_date=?,end_date=?,status=?,revision=i.revision+1
                FROM companies c WHERE i.company_id=c.id AND c.id=? AND i.id=? AND i.revision=?
                """, request.title(), request.description(), request.requirements(), request.startDate(), request.endDate(),
                request.status().name(), companyId, id, request.revision()) == 1;
    }
    public void replaceTechnologies(long id, List<String> names) {
        jdbc.update("DELETE FROM internship_technologies WHERE internship_id=?", id);
        // Sort lock acquisition to avoid deadlocks when concurrent posts reuse multiple names.
        for (String name : names.stream().sorted().toList()) {
            jdbc.update("INSERT INTO technologies(name) VALUES (?) ON CONFLICT (name) DO NOTHING", name);
            jdbc.update("INSERT INTO internship_technologies(internship_id,technology_id) SELECT ?,id FROM technologies WHERE name=?", id, name);
        }
    }
    public boolean hasHistory(long id) {
        return Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS(SELECT 1 FROM applications WHERE internship_id=?)
                    OR EXISTS(SELECT 1 FROM recommendation_items WHERE internship_id=?)
                """, Boolean.class, id, id));
    }
    public void delete(long companyId, long id) { jdbc.update("DELETE FROM internships WHERE company_id=? AND id=?", companyId, id); }

    private Optional<Internship> one(String sql, Object... arguments) { return jdbc.query(sql, MAPPER, arguments).stream().findFirst(); }
    private static Internship map(ResultSet row) throws SQLException {
        var array = row.getArray("technologies");
        List<String> technologies = new ArrayList<>();
        try {
            for (Object name : (Object[]) array.getArray()) technologies.add((String) name);
        } finally { array.free(); }
        return new Internship(row.getLong("id"), row.getLong("company_id"), row.getString("company_name"),
                row.getString("title"), row.getString("description"), row.getString("requirements"),
                row.getObject("start_date", LocalDate.class), row.getObject("end_date", LocalDate.class),
                Status.valueOf(row.getString("status")), row.getInt("revision"),
                row.getTimestamp("created_at").toInstant(), List.copyOf(technologies));
    }
}

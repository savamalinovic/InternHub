package com.internhub.cv;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import static com.internhub.cv.CvModels.*;

@Repository
public class CvRepository {
    private final JdbcTemplate jdbc;
    public CvRepository(JdbcTemplate jdbc) { this.jdbc = jdbc; }
    public Optional<Long> studentForAccount(long accountId, boolean lock) {
        return jdbc.query("SELECT id FROM students WHERE account_id=?" + (lock ? " FOR UPDATE" : ""),
                (row, number) -> row.getLong(1), accountId).stream().findFirst();
    }
    public Optional<Long> studentForApplication(long accountId, long applicationId) {
        return jdbc.query("""
                SELECT a.student_id FROM applications a JOIN internships i ON i.id=a.internship_id
                JOIN companies c ON c.id=i.company_id WHERE c.account_id=? AND a.id=?
                """, (row, number) -> row.getLong(1), accountId, applicationId).stream().findFirst();
    }
    public Optional<Cv> read(long studentId) {
        var profiles = jdbc.query("""
                SELECT s.id AS student_id,s.index_number,COALESCE(cv.first_name,s.first_name) AS first_name,
                COALESCE(cv.last_name,s.last_name) AS last_name,COALESCE(cv.email,s.email) AS email,
                COALESCE(cv.phone,'') AS phone,COALESCE(cv.address,'') AS address,COALESCE(cv.summary,'') AS summary,
                COALESCE(cv.revision,0) AS revision,cv.photo IS NOT NULL AS has_photo,cv.id AS cv_id
                FROM students s LEFT JOIN cv_profiles cv ON cv.student_id=s.id WHERE s.id=?
                """, (row, number) -> {
                    long id = row.getLong("cv_id");
                    return new Cv(row.getLong("student_id"), row.getString("index_number"), row.getString("first_name"),
                            row.getString("last_name"), row.getString("email"), row.getString("phone"), row.getString("address"),
                            row.getString("summary"), row.getInt("revision"), row.getBoolean("has_photo"),
                            education(id), experience(id), skills(id), interests(id));
                }, studentId);
        return profiles.stream().findFirst();
    }
    private List<Education> education(long id) {
        return jdbc.query("SELECT * FROM cv_education WHERE cv_id=? ORDER BY start_date DESC,end_date DESC NULLS FIRST,id DESC",
                (r, n) -> new Education(r.getString("type"), r.getString("institution"), r.getString("qualification"),
                        r.getString("description"), r.getObject("start_date", LocalDate.class), r.getObject("end_date", LocalDate.class)), id);
    }
    private List<Experience> experience(long id) {
        return jdbc.query("SELECT * FROM cv_experience WHERE cv_id=? ORDER BY start_date DESC,end_date DESC NULLS FIRST,id DESC",
                (r, n) -> new Experience(r.getString("type"), r.getString("organization"), r.getString("position"),
                        r.getString("description"), r.getObject("start_date", LocalDate.class), r.getObject("end_date", LocalDate.class)), id);
    }
    private List<Skill> skills(long id) {
        return jdbc.query("SELECT s.name,cs.description FROM cv_skills cs JOIN skills s ON s.id=cs.skill_id WHERE cs.cv_id=? ORDER BY s.name",
                (r, n) -> new Skill(r.getString(1), r.getString(2)), id);
    }
    private List<String> interests(long id) {
        return jdbc.query("SELECT description FROM cv_interests WHERE cv_id=? ORDER BY id", (r, n) -> r.getString(1), id);
    }
    public long insert(long studentId, WriteRequest request) {
        return jdbc.queryForObject("""
                INSERT INTO cv_profiles(student_id,first_name,last_name,email,phone,address,summary)
                VALUES (?,?,?,?,?,?,?) RETURNING id
                """, Long.class, studentId, request.firstName(), request.lastName(), request.email(), request.phone(), request.address(), request.summary());
    }
    public Optional<Long> update(long studentId, WriteRequest request) {
        return jdbc.query("""
                UPDATE cv_profiles SET first_name=?,last_name=?,email=?,phone=?,address=?,summary=?,revision=revision+1,updated_at=CURRENT_TIMESTAMP
                WHERE student_id=? AND revision=? RETURNING id
                """, (r, n) -> r.getLong(1), request.firstName(), request.lastName(), request.email(), request.phone(), request.address(), request.summary(), studentId, request.revision()).stream().findFirst();
    }
    public boolean exists(long studentId) {
        return Boolean.TRUE.equals(jdbc.queryForObject("SELECT EXISTS(SELECT 1 FROM cv_profiles WHERE student_id=?)", Boolean.class, studentId));
    }
    public void replaceSections(long cvId, WriteRequest request) {
        jdbc.update("DELETE FROM cv_education WHERE cv_id=?", cvId);
        jdbc.update("DELETE FROM cv_experience WHERE cv_id=?", cvId);
        jdbc.update("DELETE FROM cv_skills WHERE cv_id=?", cvId);
        jdbc.update("DELETE FROM cv_interests WHERE cv_id=?", cvId);
        for (var item : request.education()) jdbc.update("""
                INSERT INTO cv_education(cv_id,type,institution,qualification,description,start_date,end_date) VALUES (?,?,?,?,?,?,?)
                """, cvId, item.type(), item.institution(), item.qualification(), item.description(), item.startDate(), item.endDate());
        for (var item : request.experience()) jdbc.update("""
                INSERT INTO cv_experience(cv_id,type,organization,position,description,start_date,end_date) VALUES (?,?,?,?,?,?,?)
                """, cvId, item.type(), item.organization(), item.position(), item.description(), item.startDate(), item.endDate());
        // Acquire shared skill-name locks consistently when separate students save concurrently.
        for (var item : request.skills().stream().sorted(java.util.Comparator.comparing(Skill::name)).toList()) {
            jdbc.update("INSERT INTO skills(name) VALUES (?) ON CONFLICT (name) DO NOTHING", item.name());
            jdbc.update("INSERT INTO cv_skills(cv_id,skill_id,description) SELECT ?,id,? FROM skills WHERE name=?", cvId, item.description(), item.name());
        }
        for (String interest : request.interests()) jdbc.update("INSERT INTO cv_interests(cv_id,description) VALUES (?,?)", cvId, interest);
    }
    public Optional<Photo> photo(long studentId) {
        return jdbc.query("SELECT photo,photo_content_type FROM cv_profiles WHERE student_id=? AND photo IS NOT NULL",
                (r, n) -> new Photo(r.getBytes(1), r.getString(2)), studentId).stream().findFirst();
    }
    public boolean setPhoto(long studentId, int revision, Photo photo) {
        return jdbc.update("""
                UPDATE cv_profiles SET photo=?,photo_content_type=?,revision=revision+1,updated_at=CURRENT_TIMESTAMP
                WHERE student_id=? AND revision=?
                """, photo == null ? null : photo.bytes(), photo == null ? null : photo.contentType(), studentId, revision) == 1;
    }
    public boolean ownsInternship(long companyAccountId, long internshipId) {
        return Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS(SELECT 1 FROM internships i JOIN companies c ON c.id=i.company_id WHERE c.account_id=? AND i.id=?)
                """, Boolean.class, companyAccountId, internshipId));
    }
    public List<Candidate> candidates(long internshipId, int page, int size) {
        return jdbc.query("""
                SELECT a.id,s.id AS student_id,s.first_name,s.last_name,a.status,cv.id IS NOT NULL AS has_cv
                FROM applications a JOIN students s ON s.id=a.student_id LEFT JOIN cv_profiles cv ON cv.student_id=s.id
                WHERE a.internship_id=? ORDER BY a.applied_at DESC,a.id DESC LIMIT ? OFFSET ?
                """, (r, n) -> new Candidate(r.getLong("id"), r.getLong("student_id"), r.getString("first_name"),
                        r.getString("last_name"), r.getString("status"), r.getBoolean("has_cv")), internshipId, size, (long) page * size);
    }
    public long candidateCount(long internshipId) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM applications WHERE internship_id=?", Long.class, internshipId);
    }
}

package com.internhub.faculty;

import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;
import static com.internhub.faculty.FacultyModels.*;

@Repository
public class FacultyRepository {
    private static final String STUDENTS = "SELECT s.id, s.account_id, a.username, s.index_number, s.first_name, s.last_name, s.email, a.active FROM students s JOIN user_accounts a ON a.id=s.account_id";
    private static final String COMPANIES = "SELECT c.id, c.account_id, a.username, c.name, c.email, c.description, c.address, a.active FROM companies c JOIN user_accounts a ON a.id=c.account_id";
    private static final RowMapper<Student> STUDENT = (row, number) -> new Student(row.getLong("id"), row.getLong("account_id"), row.getString("username"), row.getString("index_number"), row.getString("first_name"), row.getString("last_name"), row.getString("email"), row.getBoolean("active"));
    private static final RowMapper<Company> COMPANY = (row, number) -> new Company(row.getLong("id"), row.getLong("account_id"), row.getString("username"), row.getString("name"), row.getString("email"), row.getString("description"), row.getString("address"), row.getBoolean("active"));
    private final JdbcTemplate jdbc;
    private final NamedParameterJdbcTemplate named;

    public FacultyRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
        this.named = new NamedParameterJdbcTemplate(jdbc);
    }

    public List<Student> students(int page, int size) {
        return jdbc.query(STUDENTS + " ORDER BY s.id LIMIT ? OFFSET ?", STUDENT, size, (long) page * size);
    }
    public List<Company> companies(int page, int size) {
        return jdbc.query(COMPANIES + " ORDER BY c.id LIMIT ? OFFSET ?", COMPANY, size, (long) page * size);
    }
    public long studentCount() { return jdbc.queryForObject("SELECT COUNT(*) FROM students", Long.class); }
    public long companyCount() { return jdbc.queryForObject("SELECT COUNT(*) FROM companies", Long.class); }
    public Optional<Student> student(long id) { return jdbc.query(STUDENTS + " WHERE s.id=?", STUDENT, id).stream().findFirst(); }
    public Optional<Company> company(long id) { return jdbc.query(COMPANIES + " WHERE c.id=?", COMPANY, id).stream().findFirst(); }
    public void lockStudent(long id) { jdbc.queryForList("SELECT id FROM students WHERE id=? FOR UPDATE", id); }
    public boolean hasHistory(long id) {
        return Boolean.TRUE.equals(jdbc.queryForObject("SELECT EXISTS(SELECT 1 FROM applications WHERE student_id=?) OR EXISTS(SELECT 1 FROM recommendation_runs WHERE student_id=?)", Boolean.class, id, id));
    }
    public void deleteStudent(Student student) {
        jdbc.update("DELETE FROM cv_profiles WHERE student_id=?", student.id());
        jdbc.update("DELETE FROM students WHERE id=?", student.id());
        jdbc.update("DELETE FROM user_accounts WHERE id=?", student.accountId());
    }
    public long createAccount(String username, String passwordHash, String role, boolean active) {
        return jdbc.queryForObject("INSERT INTO user_accounts(username,password_hash,role,active) VALUES (?,?,?,?) RETURNING id", Long.class, username, passwordHash, role, active);
    }
    public long createStudent(long accountId, CreateStudent request) {
        return jdbc.queryForObject("INSERT INTO students(account_id,index_number,first_name,last_name,email) VALUES (?,?,?,?,?) RETURNING id", Long.class, accountId, request.indexNumber(), request.firstName(), request.lastName(), request.email());
    }
    public long createCompany(long accountId, CreateCompany request) {
        return jdbc.queryForObject("INSERT INTO companies(account_id,name,email,description,address) VALUES (?,?,?,?,?) RETURNING id", Long.class, accountId, request.name(), request.email(), request.description() == null ? "" : request.description(), request.address() == null ? "" : request.address());
    }
    public void updateStudent(long id, UpdateStudent request) {
        jdbc.update("UPDATE students SET index_number=?,first_name=?,last_name=?,email=? WHERE id=?", request.indexNumber(), request.firstName(), request.lastName(), request.email(), id);
    }
    public void companyStatus(long accountId, boolean active) { jdbc.update("UPDATE user_accounts SET active=? WHERE id=?", active, accountId); }
    public boolean usernameExists(String username) { return Boolean.TRUE.equals(jdbc.queryForObject("SELECT EXISTS(SELECT 1 FROM user_accounts WHERE username=?)", Boolean.class, username)); }
    public boolean studentConflict(String indexNumber, String email, long excludedId) {
        return Boolean.TRUE.equals(jdbc.queryForObject("SELECT EXISTS(SELECT 1 FROM students WHERE id<>? AND (index_number=? OR email=?))", Boolean.class, excludedId, indexNumber, email));
    }
    public Existing existingStudents(Collection<String> usernames, Collection<String> indexes, Collection<String> emails) {
        var parameters = new MapSqlParameterSource().addValue("usernames", usernames).addValue("indexes", indexes).addValue("emails", emails);
        Set<String> existingUsernames = new HashSet<>(named.queryForList("SELECT username FROM user_accounts WHERE username IN (:usernames)", parameters, String.class));
        Set<String> existingIndexes = new HashSet<>();
        Set<String> existingEmails = new HashSet<>();
        named.query("SELECT index_number,email FROM students WHERE index_number IN (:indexes) OR email IN (:emails)", parameters, row -> {
            existingIndexes.add(row.getString("index_number"));
            existingEmails.add(row.getString("email"));
        });
        return new Existing(existingUsernames, existingIndexes, existingEmails);
    }
    public record Existing(Set<String> usernames, Set<String> indexes, Set<String> emails) {}
}

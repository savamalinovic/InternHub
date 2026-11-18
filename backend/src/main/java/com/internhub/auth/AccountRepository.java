package com.internhub.auth;

import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class AccountRepository {
    private final JdbcTemplate jdbc;

    public AccountRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public Optional<Account> findByUsername(String username) {
        return find("username", username);
    }

    public Optional<Account> findById(long id) {
        return find("id", id);
    }

    private Optional<Account> find(String column, Object value) {
        return jdbc.query("SELECT id, username, password_hash, role, active FROM user_accounts WHERE "
                + column + " = ?", (row, index) -> new Account(row.getLong("id"),
                row.getString("username"), row.getString("password_hash"),
                Role.valueOf(row.getString("role")), row.getBoolean("active")), value)
                .stream().findFirst();
    }

    public record Account(long id, String username, String passwordHash, Role role, boolean active) {}
}

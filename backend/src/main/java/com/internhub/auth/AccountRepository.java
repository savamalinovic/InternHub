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
        return jdbc.query("SELECT id, username, password_hash, role, active, credential_version FROM user_accounts WHERE "
                + column + " = ?", (row, index) -> new Account(row.getLong("id"),
                row.getString("username"), row.getString("password_hash"),
                Role.valueOf(row.getString("role")), row.getBoolean("active"), row.getLong("credential_version")), value)
                .stream().findFirst();
    }

    public Optional<Account> lockCompany(long id) {
        return jdbc.query("SELECT id,username,password_hash,role,active,credential_version FROM user_accounts WHERE id=? AND role='COMPANY' AND active=TRUE FOR UPDATE",
                (row, index) -> new Account(row.getLong("id"), row.getString("username"), row.getString("password_hash"),
                        Role.valueOf(row.getString("role")), row.getBoolean("active"), row.getLong("credential_version")), id).stream().findFirst();
    }

    public void changePassword(long id, String hash) {
        jdbc.update("UPDATE user_accounts SET password_hash=?,credential_version=credential_version+1 WHERE id=?", hash, id);
    }

    public record Account(long id, String username, String passwordHash, Role role, boolean active, long credentialVersion) {
        public Account(long id, String username, String passwordHash, Role role, boolean active) {
            this(id, username, passwordHash, role, active, 0);
        }
    }
}

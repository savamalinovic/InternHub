package com.internhub.auth;

import java.nio.charset.StandardCharsets;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PasswordChangeService {
    private final AccountRepository accounts;
    private final PasswordEncoder passwords;

    public PasswordChangeService(AccountRepository accounts, PasswordEncoder passwords) {
        this.accounts = accounts;
        this.passwords = passwords;
    }

    @Transactional
    public void change(AccountPrincipal principal, ChangeRequest request) {
        if (request == null || !valid(request.currentPassword()) || !valid(request.newPassword()) || request.newPassword().isBlank())
            throw new ChangeException(HttpStatus.BAD_REQUEST, "Passwords are required and must not exceed 72 UTF-8 bytes or 128 characters");
        var account = accounts.lockCompany(principal.id()).orElseThrow(() -> new ChangeException(HttpStatus.UNAUTHORIZED, "Sign in again"));
        if (principal.role() != Role.COMPANY || account.credentialVersion() != principal.credentialVersion())
            throw new ChangeException(HttpStatus.UNAUTHORIZED, "Sign in again");
        if (!passwords.matches(request.currentPassword(), account.passwordHash()))
            throw new ChangeException(HttpStatus.BAD_REQUEST, "The current password is incorrect");
        if (request.currentPassword().equals(request.newPassword()))
            throw new ChangeException(HttpStatus.BAD_REQUEST, "Choose a new password different from the current password");
        accounts.changePassword(account.id(), passwords.encode(request.newPassword()));
    }

    private static boolean valid(String value) {
        return value != null && !value.isEmpty() && value.length() <= 128 && value.getBytes(StandardCharsets.UTF_8).length <= 72;
    }

    public record ChangeRequest(String currentPassword, String newPassword) {
        @Override public String toString() { return "ChangeRequest[credentials=redacted]"; }
    }
    public static final class ChangeException extends RuntimeException {
        private final HttpStatus status;
        ChangeException(HttpStatus status, String message) { super(message); this.status = status; }
        HttpStatus status() { return status; }
    }
}

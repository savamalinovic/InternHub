package com.internhub.auth;

import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;
import static com.internhub.auth.PasswordChangeService.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class PasswordChangeServiceTest {
    private AccountRepository accounts;
    private PasswordEncoder passwords;
    private PasswordChangeService service;
    private final AccountPrincipal principal = new AccountPrincipal(7, "company", Role.COMPANY, 3);

    @BeforeEach void prepare() {
        accounts = mock(AccountRepository.class);
        passwords = mock(PasswordEncoder.class);
        service = new PasswordChangeService(accounts, passwords);
    }

    @Test void boundedInputAndRedactedRepresentationProtectCredentials() {
        for (String invalid : List.of("", " ", "x".repeat(73), "č".repeat(37), "x".repeat(129)))
            assertThatThrownBy(() -> service.change(principal, new ChangeRequest("current", invalid))).isInstanceOf(ChangeException.class);
        assertThatThrownBy(() -> service.change(principal, null)).isInstanceOf(ChangeException.class);
        assertThat(new ChangeRequest("private-old", "private-new").toString()).doesNotContain("private-old", "private-new");
        verifyNoInteractions(accounts, passwords);
    }
    @Test void incorrectCurrentPasswordDoesNotWriteOrEncodeANewPassword() {
        when(accounts.lockCompany(7)).thenReturn(Optional.of(account(3)));
        when(passwords.matches("incorrect", "stored-hash")).thenReturn(false);
        assertThatThrownBy(() -> service.change(principal, new ChangeRequest("incorrect", "new"))).isInstanceOf(ChangeException.class);
        verify(accounts, never()).changePassword(anyLong(), anyString());
        verify(passwords, never()).encode(any());
    }
    @Test void staleSessionOrRevokedAccountCannotChangeCredentials() {
        when(accounts.lockCompany(7)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.change(principal, new ChangeRequest("old", "new"))).isInstanceOf(ChangeException.class);
        when(accounts.lockCompany(7)).thenReturn(Optional.of(account(4)));
        assertThatThrownBy(() -> service.change(principal, new ChangeRequest("old", "new"))).isInstanceOf(ChangeException.class);
        verifyNoInteractions(passwords);
        verify(accounts, never()).changePassword(anyLong(), anyString());
    }
    @Test void matchingCurrentPasswordWritesEncodedReplacementAndRejectsUnchangedPassword() {
        when(accounts.lockCompany(7)).thenReturn(Optional.of(account(3)));
        when(passwords.matches("old", "stored-hash")).thenReturn(true);
        assertThatThrownBy(() -> service.change(principal, new ChangeRequest("old", "old"))).isInstanceOf(ChangeException.class);
        when(passwords.encode("new")).thenReturn("replacement-hash");
        service.change(principal, new ChangeRequest("old", "new"));
        verify(accounts).changePassword(7, "replacement-hash");
    }
    private static AccountRepository.Account account(long version) {
        return new AccountRepository.Account(7, "company", "stored-hash", Role.COMPANY, true, version);
    }
}

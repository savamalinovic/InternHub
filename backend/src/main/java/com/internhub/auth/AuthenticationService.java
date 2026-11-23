package com.internhub.auth;

import java.util.List;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

@Service
public class AuthenticationService {
    private final AccountRepository accounts;
    private final PasswordEncoder passwords;
    private final String dummyHash;

    public AuthenticationService(AccountRepository accounts, PasswordEncoder passwords) {
        this.accounts = accounts;
        this.passwords = passwords;
        this.dummyHash = passwords.encode("Account lookup timing protection");
    }

    public Authentication authenticate(String username, String password, Role requestedRole) {
        var account = accounts.findByUsername(username);
        boolean passwordMatches = passwords.matches(password,
                account.map(AccountRepository.Account::passwordHash).orElse(dummyHash));
        if (account.isEmpty() || !passwordMatches || !account.get().active()
                || account.get().role() != requestedRole) {
            throw new BadCredentialsException("Invalid credentials");
        }
        var user = account.get();
        var principal = new AccountPrincipal(user.id(), user.username(), user.role(), user.credentialVersion());
        return UsernamePasswordAuthenticationToken.authenticated(principal, null,
                List.of(new SimpleGrantedAuthority("ROLE_" + user.role().name())));
    }
}

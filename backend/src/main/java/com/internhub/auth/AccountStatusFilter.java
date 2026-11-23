package com.internhub.auth;

import java.io.IOException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

/** Revalidate persisted authentication before any protected request is authorized. */
final class AccountStatusFilter extends OncePerRequestFilter {
    private final AccountRepository accounts;

    AccountStatusFilter(AccountRepository accounts) {
        this.accounts = accounts;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
            FilterChain chain) throws ServletException, IOException {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.getPrincipal() instanceof AccountPrincipal principal) {
            var account = accounts.findById(principal.id());
            if (account.isEmpty() || !account.get().active() || account.get().role() != principal.role()
                    || !account.get().username().equals(principal.username())
                    || account.get().credentialVersion() != principal.credentialVersion()) {
                var session = request.getSession(false);
                if (session != null) {
                    session.invalidate();
                }
                SecurityContextHolder.clearContext();
                SecurityErrors.write(response, 401);
                return;
            }
        }
        chain.doFilter(request, response);
    }
}

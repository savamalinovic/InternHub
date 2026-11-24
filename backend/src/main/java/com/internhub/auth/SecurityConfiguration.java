package com.internhub.auth;

import java.util.List;
import jakarta.servlet.DispatcherType;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.session.ChangeSessionIdAuthenticationStrategy;
import org.springframework.security.web.authentication.session.CompositeSessionAuthenticationStrategy;
import org.springframework.security.web.authentication.session.SessionAuthenticationStrategy;
import org.springframework.security.web.context.DelegatingSecurityContextRepository;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.RequestAttributeSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.context.SecurityContextHolderFilter;
import org.springframework.security.web.csrf.CsrfAuthenticationStrategy;
import org.springframework.security.web.csrf.CsrfTokenRequestAttributeHandler;
import org.springframework.security.web.csrf.HttpSessionCsrfTokenRepository;
import org.springframework.security.web.savedrequest.NullRequestCache;

@Configuration
public class SecurityConfiguration {
    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(12);
    }

    @Bean
    HttpSessionCsrfTokenRepository csrfTokenRepository() {
        var repository = new HttpSessionCsrfTokenRepository();
        repository.setHeaderName("X-CSRF-TOKEN");
        return repository;
    }

    @Bean
    SecurityContextRepository securityContextRepository() {
        return new DelegatingSecurityContextRepository(new RequestAttributeSecurityContextRepository(),
                new HttpSessionSecurityContextRepository());
    }

    @Bean
    SessionAuthenticationStrategy sessionAuthenticationStrategy(HttpSessionCsrfTokenRepository csrf) {
        return new CompositeSessionAuthenticationStrategy(List.of(
                new ChangeSessionIdAuthenticationStrategy(), new CsrfAuthenticationStrategy(csrf)));
    }

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http, AccountRepository accounts,
            HttpSessionCsrfTokenRepository csrf, SecurityContextRepository contexts) throws Exception {
        return http
                .httpBasic(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .requestCache(cache -> cache.requestCache(new NullRequestCache()))
                .securityContext(context -> context.securityContextRepository(contexts).requireExplicitSave(true))
                .sessionManagement(session -> session.sessionFixation(fixation -> fixation.changeSessionId()))
                .csrf(config -> config.csrfTokenRepository(csrf)
                        .csrfTokenRequestHandler(new CsrfTokenRequestAttributeHandler()))
                .exceptionHandling(errors -> errors
                        .authenticationEntryPoint((request, response, exception) -> SecurityErrors.write(response, 401))
                        .accessDeniedHandler((request, response, exception) -> SecurityErrors.write(response, 403)))
                .authorizeHttpRequests(authorize -> authorize
                        .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/system/status", "/api/auth/csrf").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/auth/login").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/auth/me").authenticated()
                        .requestMatchers(HttpMethod.GET, "/api/student/dashboard").hasRole("STUDENT")
                        .requestMatchers(HttpMethod.GET, "/api/student/cv", "/api/student/cv/photo", "/api/student/cv.pdf").hasRole("STUDENT")
                        .requestMatchers(HttpMethod.PUT, "/api/student/cv").hasRole("STUDENT")
                        .requestMatchers(HttpMethod.POST, "/api/student/cv/photo").hasRole("STUDENT")
                        .requestMatchers(HttpMethod.DELETE, "/api/student/cv/photo").hasRole("STUDENT")
                        .requestMatchers(HttpMethod.GET, "/api/student/internships", "/api/student/internships/*",
                                "/api/student/applications", "/api/student/applications/*").hasRole("STUDENT")
                        .requestMatchers(HttpMethod.POST, "/api/student/internships/*/applications").hasRole("STUDENT")
                        .requestMatchers(HttpMethod.POST, "/api/company/applications/*/decision").hasRole("COMPANY")
                        .requestMatchers(HttpMethod.POST, "/api/company/password").hasRole("COMPANY")
                        .requestMatchers(HttpMethod.GET, "/api/student/recommendations").hasRole("STUDENT")
                        .requestMatchers(HttpMethod.POST, "/api/student/recommendations").hasRole("STUDENT")
                        .requestMatchers(HttpMethod.GET, "/api/student/practices", "/api/student/practices/*",
                                "/api/student/practices/*/entries", "/api/student/practices/*/entries/*").hasRole("STUDENT")
                        .requestMatchers(HttpMethod.PUT, "/api/student/practices/*/entries/*").hasRole("STUDENT")
                        .requestMatchers(HttpMethod.DELETE, "/api/student/practices/*/entries/*").hasRole("STUDENT")
                        .requestMatchers(HttpMethod.GET, "/api/company/practices", "/api/company/practices/*",
                                "/api/company/practices/*/entries", "/api/company/practices/*/entries/*").hasRole("COMPANY")
                        .requestMatchers(HttpMethod.PUT, "/api/company/practices/*/evaluation").hasRole("COMPANY")
                        .requestMatchers(HttpMethod.GET, "/api/faculty/practices", "/api/faculty/practices/*",
                                "/api/faculty/practices/*/entries", "/api/faculty/practices/*/entries/*").hasRole("FACULTY")
                        .requestMatchers(HttpMethod.PUT, "/api/faculty/practices/*/evaluation").hasRole("FACULTY")
                        .requestMatchers("/api/faculty/practices", "/api/faculty/practices/**").denyAll()
                        .requestMatchers(HttpMethod.GET, "/api/company/internships/*/candidates", "/api/company/applications/*/cv",
                                "/api/company/applications/*/cv/photo", "/api/company/applications/*/cv.pdf").hasRole("COMPANY")
                        .requestMatchers(HttpMethod.GET, "/rss/internships.xml", "/api/public/internships/*").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/faculty/internships", "/api/faculty/internships/*").hasRole("FACULTY")
                        .requestMatchers("/api/faculty/internships", "/api/faculty/internships/**").denyAll()
                        .requestMatchers("/api/faculty/**").hasRole("FACULTY")
                        .requestMatchers(HttpMethod.GET, "/api/company/internships", "/api/company/internships/*").hasRole("COMPANY")
                        .requestMatchers(HttpMethod.POST, "/api/company/internships").hasRole("COMPANY")
                        .requestMatchers(HttpMethod.PUT, "/api/company/internships/*").hasRole("COMPANY")
                        .requestMatchers(HttpMethod.DELETE, "/api/company/internships/*").hasRole("COMPANY")
                        .requestMatchers(HttpMethod.GET, "/api/company/dashboard").hasRole("COMPANY")
                        .anyRequest().denyAll())
                .logout(logout -> logout.logoutUrl("/api/auth/logout")
                        .invalidateHttpSession(true).clearAuthentication(true)
                        .deleteCookies("INTERNHUBSESSION")
                        .logoutSuccessHandler((request, response, authentication) -> response.setStatus(204)))
                .addFilterAfter(new AccountStatusFilter(accounts), SecurityContextHolderFilter.class)
                .build();
    }
}

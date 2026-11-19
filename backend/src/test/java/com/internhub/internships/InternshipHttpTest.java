package com.internhub.internships;

import com.internhub.auth.AccountRepository;
import com.internhub.auth.Role;
import java.net.CookieManager;
import java.net.CookiePolicy;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import tools.jackson.databind.ObjectMapper;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.flyway.enabled=false", "spring.config.import=", "debug=false", "logging.level.root=WARN"})
class InternshipHttpTest {
    private static final String PASSWORD = "Test-password-42";
    @LocalServerPort private int port;
    @Autowired private ObjectMapper json;
    @Autowired private PasswordEncoder passwords;
    @MockitoBean private AccountRepository accounts;
    @MockitoBean private JdbcTemplate jdbc;
    @MockitoBean private InternshipService service;
    private HttpClient client;

    @BeforeEach
    void prepare() {
        client = HttpClient.newBuilder().cookieHandler(new CookieManager(null, CookiePolicy.ACCEPT_ALL)).build();
        when(service.feed()).thenReturn(List.of());
    }

    @Test
    void anonymousFeedAndDetailArePublicAndErrorsStaySafe() throws Exception {
        var feed = request("GET", "/rss/internships.xml", null, null);
        assertThat(feed.statusCode()).isEqualTo(200);
        assertThat(feed.headers().firstValue("content-type").orElseThrow()).contains("application/rss+xml", "UTF-8");
        assertThat(feed.headers().firstValue("cache-control").orElseThrow()).contains("no-store");
        when(service.published(99)).thenThrow(InternshipException.missing());
        assertThat(request("GET", "/api/public/internships/99", null, null).statusCode()).isEqualTo(404);
        doThrow(new DataAccessResourceFailureException("jdbc:postgresql://private password=secret")).when(service).published(99);
        var unavailable = request("GET", "/api/public/internships/99", null, null);
        assertThat(unavailable.statusCode()).isEqualTo(503);
        assertThat(unavailable.body()).doesNotContain("postgresql", "secret", "password");
        when(service.feed()).thenThrow(new DataAccessResourceFailureException("private database detail"));
        var feedFailure = request("GET", "/rss/internships.xml", null, null);
        assertThat(feedFailure.statusCode()).isEqualTo(503);
        assertThat(feedFailure.body()).doesNotContain("private database detail");
        assertThat(request("GET", "/api/company/internships", null, null).statusCode()).isEqualTo(401);
    }

    @Test
    void companyRoutesDeriveAccountFromPrincipalAndRequireCsrf() throws Exception {
        String csrf = login(Role.COMPANY);
        when(service.companyList(42, 0, null)).thenReturn(new InternshipModels.Page(List.of(), 0, 10, 0, 0));
        assertThat(request("GET", "/api/company/internships", null, null).statusCode()).isEqualTo(200);
        verify(service).companyList(42, 0, null);
        assertThat(request("DELETE", "/api/company/internships/10", null, null).statusCode()).isEqualTo(403);
        assertThat(request("DELETE", "/api/company/internships/10", null, csrf).statusCode()).isEqualTo(204);
        verify(service).delete(42, 10);
        assertThat(request("GET", "/api/faculty/internships", null, null).statusCode()).isEqualTo(403);
        assertThat(request("POST", "/api/company/internships", "{", csrf).statusCode()).isEqualTo(400);
        assertThat(request("GET", "/api/company/internships?page=not-a-number", null, null).statusCode()).isEqualTo(400);
    }

    @Test
    void facultyCanReadAllInternshipsButCannotMutateThroughEitherNamespace() throws Exception {
        String csrf = login(Role.FACULTY);
        when(service.facultyList(0, null)).thenReturn(new InternshipModels.Page(List.of(), 0, 10, 0, 0));
        assertThat(request("GET", "/api/faculty/internships", null, null).statusCode()).isEqualTo(200);
        for (String method : List.of("POST", "PUT", "DELETE", "PATCH")) {
            String path = method.equals("POST") ? "/api/faculty/internships" : "/api/faculty/internships/10";
            assertThat(request(method, path, "{}", csrf).statusCode()).isEqualTo(403);
        }
        assertThat(request("DELETE", "/api/company/internships/10", null, csrf).statusCode()).isEqualTo(403);
        verify(service, never()).delete(anyLong(), anyLong());
    }

    @Test
    void studentsCannotReadOrMutateManagementNamespaces() throws Exception {
        String csrf = login(Role.STUDENT);
        for (String path : List.of("/api/company/internships", "/api/faculty/internships")) {
            assertThat(request("GET", path, null, null).statusCode()).isEqualTo(403);
            assertThat(request("POST", path, "{}", csrf).statusCode()).isEqualTo(403);
        }
        verifyNoInteractions(service);
    }

    private String login(Role role) throws Exception {
        var account = new AccountRepository.Account(42, "test.user", passwords.encode(PASSWORD), role, true);
        when(accounts.findByUsername(account.username())).thenReturn(Optional.of(account));
        when(accounts.findById(42)).thenReturn(Optional.of(account));
        var response = request("POST", "/api/auth/login", json.writeValueAsString(Map.of("username", account.username(), "password", PASSWORD, "role", role.name())), csrf());
        assertThat(response.statusCode()).isEqualTo(200);
        return csrf();
    }
    private String csrf() throws Exception {
        return json.readTree(request("GET", "/api/auth/csrf", null, null).body()).get("token").asText();
    }
    private HttpResponse<String> request(String method, String path, String body, String csrf) throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .method(method, body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body));
        if (path.startsWith("/rss/")) request.header("Accept", "application/rss+xml");
        if (body != null) request.header("Content-Type", "application/json");
        if (csrf != null) request.header("X-CSRF-TOKEN", csrf);
        return client.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }
}

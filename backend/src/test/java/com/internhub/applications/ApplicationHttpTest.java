package com.internhub.applications;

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
import static com.internhub.applications.ApplicationModels.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.flyway.enabled=false", "spring.config.import=", "debug=false", "logging.level.root=WARN"})
class ApplicationHttpTest {
    private static final String PASSWORD = "Test-password-42";
    @LocalServerPort private int port;
    @Autowired private ObjectMapper json;
    @Autowired private PasswordEncoder passwords;
    @MockitoBean private AccountRepository accounts;
    @MockitoBean private JdbcTemplate jdbc;
    @MockitoBean private ApplicationService service;
    private HttpClient client;

    @BeforeEach
    void prepare() {
        client = HttpClient.newBuilder().cookieHandler(new CookieManager(null, CookiePolicy.ACCEPT_ALL)).build();
    }

    @Test
    void anonymousAndWrongRolesCannotReadStudentDataOrSubmitDecisions() throws Exception {
        for (String path : List.of("/api/student/internships", "/api/student/internships/filters", "/api/student/internships/10",
                "/api/student/applications", "/api/student/applications/12"))
            assertThat(request("GET", path, null, null).statusCode()).isEqualTo(401);
        for (Role role : List.of(Role.COMPANY, Role.FACULTY)) {
            String token = login(role);
            assertThat(request("GET", "/api/student/internships", null, null).statusCode()).isEqualTo(403);
            assertThat(request("GET", "/api/student/applications", null, null).statusCode()).isEqualTo(403);
            assertThat(request("POST", "/api/student/internships/10/applications", "{}", token).statusCode()).isEqualTo(403);
            if (role == Role.FACULTY)
                assertThat(request("POST", "/api/company/applications/12/decision", "{\"status\":\"ACCEPTED\"}", token).statusCode()).isEqualTo(403);
        }
        verifyNoInteractions(service);
    }

    @Test
    void studentRoutesUseSessionIdentityAndCsrfAndReturnPrivateResponses() throws Exception {
        String token = login(Role.STUDENT);
        when(service.catalog(42, 0, null, null, null, null)).thenReturn(new Page<>(List.of(), 0, 10, 0, 0));
        when(service.filters(42)).thenReturn(new Filters(List.of(), List.of()));
        when(service.history(42, 0, null, "Title")).thenReturn(new Page<>(List.of(), 0, 10, 0, 0));
        var catalog = request("GET", "/api/student/internships", null, null);
        assertThat(catalog.statusCode()).isEqualTo(200);
        assertThat(catalog.headers().firstValue("cache-control").orElseThrow()).contains("no-store");
        assertThat(request("GET", "/api/student/internships/filters", null, null).statusCode()).isEqualTo(200);
        assertThat(request("GET", "/api/student/applications?q=Title", null, null).statusCode()).isEqualTo(200);
        verify(service).catalog(42, 0, null, null, null, null);
        verify(service).history(42, 0, null, "Title");
        assertThat(request("POST", "/api/student/internships/10/applications", "{}", null).statusCode()).isEqualTo(403);
        assertThat(request("POST", "/api/student/internships/10/applications", "{\"studentId\":999,\"status\":\"ACCEPTED\"}", token).statusCode()).isEqualTo(201);
        verify(service).apply(42, 10);
        assertThat(request("POST", "/api/company/applications/12/decision", "{\"status\":\"ACCEPTED\"}", token).statusCode()).isEqualTo(403);
        assertThat(request("DELETE", "/api/student/applications/12", null, token).statusCode()).isEqualTo(403);
    }

    @Test
    void companyDecisionUsesPrincipalAndRequiresCsrfWithStrictEnumInput() throws Exception {
        String token = login(Role.COMPANY);
        String path = "/api/company/applications/12/decision";
        assertThat(request("POST", path, "{\"status\":\"ACCEPTED\"}", null).statusCode()).isEqualTo(403);
        assertThat(request("POST", path, "{\"status\":\"ACCEPTED\",\"companyId\":999}", token).statusCode()).isEqualTo(200);
        verify(service).decide(42, 12, new Decision(Status.ACCEPTED));
        assertThat(request("POST", path, "{\"status\":\"UNKNOWN\"}", token).statusCode()).isEqualTo(400);
        assertThat(request("POST", path, "{", token).statusCode()).isEqualTo(400);
    }

    @Test
    void businessErrorsAndInvalidParametersAreSafeAndDoNotLeakDatabaseDetails() throws Exception {
        login(Role.STUDENT);
        when(service.detail(42, 10)).thenThrow(ApplicationException.missing());
        assertThat(request("GET", "/api/student/internships/10", null, null).statusCode()).isEqualTo(404);
        assertThat(request("GET", "/api/student/internships?companyId=invalid", null, null).statusCode()).isEqualTo(400);
        assertThat(request("GET", "/api/student/applications?page=invalid", null, null).statusCode()).isEqualTo(400);
        when(service.history(anyLong(), anyInt(), any(), any())).thenThrow(new DataAccessResourceFailureException("jdbc:postgresql private password=secret"));
        var failure = request("GET", "/api/student/applications", null, null);
        assertThat(failure.statusCode()).isEqualTo(503);
        assertThat(failure.headers().firstValue("cache-control").orElseThrow()).contains("no-store");
        assertThat(failure.body()).doesNotContain("postgresql", "private", "password", "secret");
    }

    private String login(Role role) throws Exception {
        client = HttpClient.newBuilder().cookieHandler(new CookieManager(null, CookiePolicy.ACCEPT_ALL)).build();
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
        if (body != null) request.header("Content-Type", "application/json");
        if (csrf != null) request.header("X-CSRF-TOKEN", csrf);
        return client.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }
}

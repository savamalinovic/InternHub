package com.internhub.tracking;

import com.internhub.auth.AccountRepository;
import com.internhub.auth.Role;
import java.net.CookieManager;
import java.net.CookiePolicy;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Instant;
import java.time.LocalDate;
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
import static com.internhub.tracking.TrackingModels.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.flyway.enabled=false", "spring.config.import=", "debug=false", "logging.level.root=WARN"})
class TrackingHttpTest {
    private static final String PASSWORD = "Test-password-42";
    private static final LocalDate MONDAY = LocalDate.of(2026, 11, 23);
    @LocalServerPort private int port;
    @Autowired private ObjectMapper json;
    @Autowired private PasswordEncoder passwords;
    @MockitoBean private AccountRepository accounts;
    @MockitoBean private JdbcTemplate jdbc;
    @MockitoBean private TrackingService service;
    private HttpClient client;

    @BeforeEach
    void prepare() { client = client(); }

    @Test
    void anonymousAndWrongPortalRolesCannotReadTrackingOrWriteAnotherRoleData() throws Exception {
        for (String path : List.of("/api/student/practices", "/api/company/practices/12", "/api/faculty/practices/12/entries"))
            assertThat(request("GET", path, null, null).statusCode()).isEqualTo(401);
        for (Role role : Role.values()) {
            String token = login(role);
            for (Role other : Role.values()) {
                if (other == role) continue;
                String portal = other.name().toLowerCase(java.util.Locale.ROOT);
                assertThat(request("GET", "/api/" + portal + "/practices", null, null).statusCode()).isEqualTo(403);
                assertThat(request("GET", "/api/" + portal + "/practices/12/entries", null, null).statusCode()).isEqualTo(403);
            }
            if (role != Role.STUDENT)
                assertThat(request("PUT", "/api/student/practices/12/entries/2026-11-23", "{\"activities\":\"Work\",\"revision\":0}", token).statusCode()).isEqualTo(403);
            if (role == Role.STUDENT)
                assertThat(request("PUT", "/api/company/practices/12/evaluation", "{\"feedback\":\"Review\",\"revision\":0}", token).statusCode()).isEqualTo(403);
        }
        verifyNoInteractions(service);
    }

    @Test
    void studentReadsAndWritesUseSessionIdentityAndRequireCsrf() throws Exception {
        String token = login(Role.STUDENT);
        when(service.practices(Role.STUDENT, 42, 0, null, "Java")).thenReturn(new Page<>(List.of(), 0, 10, 0, 0));
        when(service.entries(Role.STUDENT, 42, 12, 0, null, "SQL")).thenReturn(new Page<>(List.of(), 0, 10, 0, 0));
        var response = request("GET", "/api/student/practices?q=Java", null, null);
        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.headers().firstValue("cache-control").orElseThrow()).contains("no-store");
        assertThat(request("GET", "/api/student/practices/12/entries?q=SQL", null, null).statusCode()).isEqualTo(200);
        verify(service).practices(Role.STUDENT, 42, 0, null, "Java");
        verify(service).entries(Role.STUDENT, 42, 12, 0, null, "SQL");
        String path = "/api/student/practices/12/entries/2026-11-23";
        String body = "{\"activities\":\"SQL tasks\",\"revision\":0,\"studentId\":999}";
        assertThat(request("PUT", path, body, null).statusCode()).isEqualTo(403);
        when(service.saveEntry(42, 12, MONDAY, new EntryRequest("SQL tasks", 0)))
                .thenReturn(new Entry(30, MONDAY, "SQL tasks", 3, Instant.EPOCH));
        assertThat(request("PUT", path, body, token).statusCode()).isEqualTo(200);
        verify(service).saveEntry(42, 12, MONDAY, new EntryRequest("SQL tasks", 0));
        assertThat(request("DELETE", path + "?revision=3", null, null).statusCode()).isEqualTo(403);
        var deleted = request("DELETE", path + "?revision=3", null, token);
        assertThat(deleted.statusCode()).isEqualTo(204);
        assertThat(deleted.headers().firstValue("cache-control").orElseThrow()).contains("no-store");
        verify(service).deleteEntry(42, 12, MONDAY, 3);
    }

    @Test
    void eachEvaluatorHasItsOwnEndpointAndUsesTheAuthenticatedAccount() throws Exception {
        for (Role role : List.of(Role.COMPANY, Role.FACULTY)) {
            String token = login(role);
            String portal = role.name().toLowerCase(java.util.Locale.ROOT);
            String path = "/api/" + portal + "/practices/12/evaluation";
            var body = "{\"feedback\":\"Review\",\"grade\":9,\"revision\":0,\"evaluatorId\":999}";
            assertThat(request("PUT", path, body, null).statusCode()).isEqualTo(403);
            assertThat(request("PUT", path, body, token).statusCode()).isEqualTo(200);
            verify(service).saveEvaluation(role, 42, 12, new EvaluationRequest("Review", 9, 0));
            when(service.detail(role, 42, 12)).thenReturn(new Detail(practice(), Evaluation.empty(), Evaluation.empty(), 1, 10));
            var detail = request("GET", "/api/" + portal + "/practices/12", null, null);
            assertThat(detail.statusCode()).isEqualTo(200);
            assertThat(json.readTree(detail.body()).get("gradeMax").asInt()).isEqualTo(10);
            assertThat(detail.headers().firstValue("x-content-type-options").orElseThrow()).isEqualTo("nosniff");
        }
    }

    @Test
    void malformedDatesPagesBodiesAndMissingRevisionsAreRejectedSafely() throws Exception {
        String token = login(Role.STUDENT);
        assertThat(request("GET", "/api/student/practices?page=bad", null, null).statusCode()).isEqualTo(400);
        assertThat(request("GET", "/api/student/practices/12/entries/not-a-date", null, null).statusCode()).isEqualTo(400);
        assertThat(request("PUT", "/api/student/practices/12/entries/2026-11-23", "{", token).statusCode()).isEqualTo(400);
        assertThat(request("DELETE", "/api/student/practices/12/entries/2026-11-23", null, token).statusCode()).isEqualTo(400);
        assertThat(request("PUT", "/api/student/practices/12/entries/2026-11-23", "{\"activities\":\"Work\",\"revision\":\"bad\"}", token).statusCode()).isEqualTo(400);
        verifyNoInteractions(service);
    }

    @Test
    void fractionalGradesAndRevisionsAreRejectedInsteadOfSilentlyTruncated() throws Exception {
        String studentToken = login(Role.STUDENT);
        assertThat(request("PUT", "/api/student/practices/12/entries/2026-11-23",
                "{\"activities\":\"Work\",\"revision\":0.9}", studentToken).statusCode()).isEqualTo(400);
        String companyToken = login(Role.COMPANY);
        assertThat(request("PUT", "/api/company/practices/12/evaluation",
                "{\"feedback\":\"Review\",\"grade\":8.9,\"revision\":0}", companyToken).statusCode()).isEqualTo(400);
        verifyNoInteractions(service);
    }

    @Test
    void businessAndDatabaseFailuresKeepPrivateDataAndInternalDetailsOutOfErrors() throws Exception {
        String token = login(Role.STUDENT);
        when(service.detail(Role.STUDENT, 42, 12)).thenThrow(TrackingException.missing());
        assertThat(request("GET", "/api/student/practices/12", null, null).statusCode()).isEqualTo(404);
        when(service.saveEntry(eq(42L), eq(12L), eq(MONDAY), any())).thenThrow(TrackingException.stale());
        assertThat(request("PUT", "/api/student/practices/12/entries/2026-11-23", "{\"activities\":\"Work\",\"revision\":1}", token).statusCode()).isEqualTo(409);
        when(service.entries(any(), anyLong(), anyLong(), anyInt(), any(), any())).thenThrow(new DataAccessResourceFailureException("jdbc:postgresql private password=secret"));
        var failed = request("GET", "/api/student/practices/12/entries", null, null);
        assertThat(failed.statusCode()).isEqualTo(503);
        assertThat(failed.body()).doesNotContain("postgresql", "private", "password", "secret");
        assertThat(failed.headers().firstValue("cache-control").orElseThrow()).contains("no-store");
    }

    private static Practice practice() { return new Practice(12, 20, "Internship", "Company", "Ana", "Student", "2025/1", MONDAY, MONDAY.plusWeeks(6)); }
    private HttpClient client() { return HttpClient.newBuilder().cookieHandler(new CookieManager(null, CookiePolicy.ACCEPT_ALL)).build(); }
    private String login(Role role) throws Exception {
        client = client();
        var account = new AccountRepository.Account(42, "test.user", passwords.encode(PASSWORD), role, true);
        when(accounts.findByUsername(account.username())).thenReturn(Optional.of(account));
        when(accounts.findById(42)).thenReturn(Optional.of(account));
        var response = request("POST", "/api/auth/login", json.writeValueAsString(Map.of("username", account.username(), "password", PASSWORD, "role", role.name())), csrf());
        assertThat(response.statusCode()).isEqualTo(200);
        return csrf();
    }
    private String csrf() throws Exception { return json.readTree(request("GET", "/api/auth/csrf", null, null).body()).get("token").asText(); }
    private HttpResponse<String> request(String method, String path, String body, String csrf) throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .method(method, body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body));
        if (body != null) request.header("Content-Type", "application/json");
        if (csrf != null) request.header("X-CSRF-TOKEN", csrf);
        return client.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }
}

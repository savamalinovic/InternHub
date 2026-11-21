package com.internhub.applications;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import static com.internhub.applications.ApplicationModels.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class ApplicationServiceTest {
    private ApplicationRepository repository;
    private ApplicationService service;
    private static final LocalDate TODAY = LocalDate.of(2026, 11, 19);

    @BeforeEach
    void prepare() {
        repository = mock(ApplicationRepository.class);
        service = new ApplicationService(repository,
                Clock.fixed(Instant.parse("2026-11-18T23:30:00Z"), ZoneId.of("Europe/Sarajevo")), 10, 50, 100);
    }

    @Test
    void catalogUsesStudentIdentityBusinessDateAndNormalizedBoundedFilters() {
        when(repository.studentForAccount(42, false)).thenReturn(Optional.of(7L));
        var query = new Query(1, 10, "Java", 5L, 9L);
        when(repository.catalog(7, query, TODAY)).thenReturn(List.of(internship(true)));
        when(repository.catalogCount(7, query, TODAY)).thenReturn(21L);
        var result = service.catalog(42, 1, null, " Java ", 5L, 9L);
        assertThat(result).isEqualTo(new Page<>(List.of(internship(true)), 1, 10, 21, 3));
        verify(repository).catalog(7, query, TODAY);
    }

    @Test
    void historyRetainsFinalStatusesAndUnavailableInternships() {
        when(repository.studentForAccount(42, false)).thenReturn(Optional.of(7L));
        var query = new Query(0, 10, "", null, null);
        var accepted = application(Status.ACCEPTED, false);
        when(repository.history(7, query, TODAY)).thenReturn(List.of(accepted));
        when(repository.historyCount(7, query, TODAY)).thenReturn(1L);
        assertThat(service.history(42, 0, null, null).items()).containsExactly(accepted);
        when(repository.applicationForStudent(7, 12, TODAY)).thenReturn(Optional.of(accepted));
        assertThat(service.application(42, 12)).isEqualTo(accepted);
        assertStatus(() -> service.application(42, 13), 404);
    }

    @Test
    void filterChoicesAndDetailsAreLimitedToAvailableCatalogUsingSameBusinessDate() {
        when(repository.studentForAccount(42, false)).thenReturn(Optional.of(7L));
        var filters = new Filters(List.of(new Option(5, "Company")), List.of(new Option(9, "Java")));
        when(repository.filters(TODAY)).thenReturn(filters);
        assertThat(service.filters(42)).isEqualTo(filters);
        when(repository.available(7, 20, TODAY)).thenReturn(Optional.of(internship(true)));
        assertThat(service.detail(42, 20)).isEqualTo(internship(true));
        assertStatus(() -> service.detail(42, 21), 404);
    }

    @Test
    void applyLocksStudentThenCompanyAccountThenCurrentInternshipBeforeWriting() {
        when(repository.studentForAccount(42, true)).thenReturn(Optional.of(7L));
        when(repository.companyAccountForInternship(20)).thenReturn(Optional.of(8L));
        when(repository.lockActiveCompanyAccount(8)).thenReturn(true);
        when(repository.lockAvailableInternship(20, 8, TODAY)).thenReturn(true);
        when(repository.insert(7, 20)).thenReturn(Optional.of(12L));
        var application = application(Status.PENDING, true);
        when(repository.applicationForStudent(7, 12, TODAY)).thenReturn(Optional.of(application));
        assertThat(service.apply(42, 20)).isEqualTo(application);
        var order = inOrder(repository);
        order.verify(repository).studentForAccount(42, true);
        order.verify(repository).companyAccountForInternship(20);
        order.verify(repository).lockActiveCompanyAccount(8);
        order.verify(repository).lockAvailableInternship(20, 8, TODAY);
        order.verify(repository).insert(7, 20);
        order.verify(repository).applicationForStudent(7, 12, TODAY);
    }

    @Test
    void applyRejectsMissingInactiveClosedAndDuplicateWithoutCreatingHistory() {
        when(repository.studentForAccount(42, true)).thenReturn(Optional.of(7L));
        assertStatus(() -> service.apply(42, 20), 404);
        when(repository.companyAccountForInternship(20)).thenReturn(Optional.of(8L));
        assertStatus(() -> service.apply(42, 20), 404);
        verify(repository, never()).lockAvailableInternship(anyLong(), anyLong(), any());
        when(repository.lockActiveCompanyAccount(8)).thenReturn(true);
        assertStatus(() -> service.apply(42, 20), 404);
        verify(repository, never()).insert(anyLong(), anyLong());
        when(repository.lockAvailableInternship(20, 8, TODAY)).thenReturn(true);
        assertStatus(() -> service.apply(42, 20), 409);
        verify(repository, never()).applicationForStudent(anyLong(), anyLong(), any());
    }

    @Test
    void companyDecisionLocksOwnedPendingApplicationAndReturnsTheUpdatedRecord() {
        for (Status status : List.of(Status.ACCEPTED, Status.REJECTED)) {
            reset(repository);
            when(repository.lockActiveCompanyAccount(8)).thenReturn(true);
            when(repository.lockCompanyApplication(8, 12)).thenReturn(Optional.of(Status.PENDING));
            var result = application(status, false);
            when(repository.applicationForCompany(8, 12, TODAY)).thenReturn(Optional.of(result));
            assertThat(service.decide(8, 12, new Decision(status))).isEqualTo(result);
            var order = inOrder(repository);
            order.verify(repository).lockActiveCompanyAccount(8);
            order.verify(repository).lockCompanyApplication(8, 12);
            order.verify(repository).decide(12, status);
            order.verify(repository).applicationForCompany(8, 12, TODAY);
        }
    }

    @Test
    void companyCannotDecideForeignApplicationsOrChangeEitherFinalStatus() {
        assertStatus(() -> service.decide(8, 12, new Decision(Status.ACCEPTED)), 404);
        when(repository.lockActiveCompanyAccount(8)).thenReturn(true);
        assertStatus(() -> service.decide(8, 12, new Decision(Status.ACCEPTED)), 404);
        for (Status status : List.of(Status.ACCEPTED, Status.REJECTED)) {
            when(repository.lockCompanyApplication(8, 12)).thenReturn(Optional.of(status));
            assertStatus(() -> service.decide(8, 12, new Decision(Status.ACCEPTED)), 409);
            assertStatus(() -> service.decide(8, 12, new Decision(Status.REJECTED)), 409);
        }
        verify(repository, never()).decide(anyLong(), any());
    }

    @Test
    void badPagesFiltersQueriesAndDecisionsFailBeforeAnyDatabaseAccess() {
        assertStatus(() -> service.catalog(42, -1, 10, null, null, null), 400);
        assertStatus(() -> service.catalog(42, 0, 0, null, null, null), 400);
        assertStatus(() -> service.catalog(42, 0, 51, null, null, null), 400);
        assertStatus(() -> service.catalog(42, 0, 10, null, 0L, null), 400);
        assertStatus(() -> service.catalog(42, 0, 10, null, null, -1L), 400);
        for (String title : List.of("x".repeat(101), "bad\u0000text", "bad\uD800"))
            assertStatus(() -> service.history(42, 0, 10, title), 400);
        assertStatus(() -> service.detail(42, 0), 400);
        assertStatus(() -> service.application(42, -1), 400);
        assertStatus(() -> service.apply(42, 0), 400);
        assertStatus(() -> service.decide(8, 12, null), 400);
        assertStatus(() -> service.decide(8, 12, new Decision(null)), 400);
        assertStatus(() -> service.decide(8, 12, new Decision(Status.PENDING)), 400);
        verifyNoInteractions(repository);
    }

    @Test
    void searchPatternTreatsWildcardsEscapeMarkersAndBackslashesAsLiteralText() {
        assertThat(ApplicationRepository.likePattern("100%_\\!" )).isEqualTo("%100!%!_\\!!%");
        when(repository.studentForAccount(42, false)).thenReturn(Optional.of(7L));
        service.history(42, 0, 10, "😀".repeat(100));
        verify(repository).history(eq(7L), eq(new Query(0, 10, "😀".repeat(100), null, null)), eq(TODAY));
    }

    @Test
    void missingStudentProfileCannotAccessAnyStudentDataOrCreateAnApplication() {
        assertStatus(() -> service.catalog(42, 0, null, null, null, null), 404);
        assertStatus(() -> service.history(42, 0, null, null), 404);
        assertStatus(() -> service.filters(42), 404);
        assertStatus(() -> service.detail(42, 20), 404);
        assertStatus(() -> service.application(42, 12), 404);
        assertStatus(() -> service.apply(42, 20), 404);
        verify(repository, never()).catalog(anyLong(), any(), any());
        verify(repository, never()).history(anyLong(), any(), any());
        verify(repository, never()).insert(anyLong(), anyLong());
    }

    private static Internship internship(boolean available) {
        return new Internship(20, 5, "Company", "Title", "Description", "", TODAY, TODAY.plusMonths(1),
                List.of("Java"), available, 12L, "PENDING");
    }
    private static Application application(Status status, boolean available) {
        var i = internship(available);
        return new Application(12, new Internship(i.id(), i.companyId(), i.companyName(), i.title(), i.description(), i.requirements(),
                i.startDate(), i.endDate(), i.technologies(), available, 12L, status.name()), status,
                Instant.parse("2026-11-18T12:00:00Z"), status == Status.PENDING ? null : Instant.parse("2026-11-19T12:00:00Z"));
    }
    private static void assertStatus(Runnable action, int status) {
        assertThatThrownBy(action::run).isInstanceOf(ApplicationException.class)
                .extracting(error -> ((ApplicationException) error).status().value()).isEqualTo(status);
    }
}

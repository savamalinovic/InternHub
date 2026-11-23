package com.internhub.tracking;

import com.internhub.auth.Role;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import static com.internhub.tracking.TrackingModels.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class TrackingServiceTest {
    private static final LocalDate MONDAY = LocalDate.of(2026, 11, 23);
    private static final Practice PRACTICE = new Practice(12, 20, "Internship", "Company", "Ana", "Student", "2025/1", MONDAY.plusDays(2), MONDAY.plusDays(9));
    private TrackingRepository repository;
    private TrackingService service;

    @BeforeEach
    void prepare() {
        repository = mock(TrackingRepository.class);
        service = new TrackingService(repository, 10, 50, 100, 5000, 5000, 1, 10);
    }

    @Test
    void paginatedPracticeSearchUsesStudentScopeAndLiteralTitleWhileOtherPortalsDoNotSearch() {
        var query = new Query(1, 10, "Java%_");
        when(repository.practices(Role.STUDENT, 42, query)).thenReturn(List.of(PRACTICE));
        when(repository.practiceCount(Role.STUDENT, 42, query)).thenReturn(21L);
        assertThat(service.practices(Role.STUDENT, 42, 1, null, " Java%_ "))
                .isEqualTo(new Page<>(List.of(PRACTICE), 1, 10, 21, 3));
        service.practices(Role.COMPANY, 8, 0, 10, "ignored");
        verify(repository).practices(Role.COMPANY, 8, new Query(0, 10, ""));
        service.practices(Role.FACULTY, 9, 0, 10, "ignored");
        verify(repository).practices(Role.FACULTY, 9, new Query(0, 10, ""));
        assertThat(TrackingRepository.likePattern("100%_\\!" )).isEqualTo("%100!%!_\\!!%");
    }

    @Test
    void practiceDetailLoadsSeparateCompanyAndFacultyEvaluationsWithConfiguredGradeBounds() {
        when(repository.practice(Role.STUDENT, 42, 12, false)).thenReturn(Optional.of(PRACTICE));
        var company = new Evaluation("Good progress", null, 1, Instant.EPOCH);
        var faculty = new Evaluation("Final review", 9, 2, Instant.EPOCH);
        when(repository.evaluation(Role.COMPANY, 12)).thenReturn(company);
        when(repository.evaluation(Role.FACULTY, 12)).thenReturn(faculty);
        assertThat(service.detail(Role.STUDENT, 42, 12)).isEqualTo(new Detail(PRACTICE, company, faculty, 1, 10));
        assertThat(Evaluation.empty()).isEqualTo(new Evaluation("", null, 0, null));
    }

    @Test
    void readAuthorizationIsRequiredBeforeDiaryOrEvaluationDataIsFetched() {
        for (Role role : Role.values()) {
            assertStatus(() -> service.detail(role, 42, 12), 404);
            assertStatus(() -> service.entries(role, 42, 12, 0, null, ""), 404);
            assertStatus(() -> service.entry(role, 42, 12, MONDAY), 404);
        }
        verify(repository, never()).entries(anyLong(), any());
        verify(repository, never()).entryCount(anyLong(), any());
        verify(repository, never()).entry(anyLong(), any());
        verify(repository, never()).evaluation(any(), anyLong());
    }

    @Test
    void entryListingAndReadUseOwnedAcceptedPracticeAndMissingEntryReturnsNotFound() {
        when(repository.practice(Role.STUDENT, 42, 12, false)).thenReturn(Optional.of(PRACTICE));
        var query = new Query(0, 10, "SQL");
        var entry = entry(3);
        when(repository.entries(12, query)).thenReturn(List.of(entry));
        when(repository.entryCount(12, query)).thenReturn(1L);
        assertThat(service.entries(Role.STUDENT, 42, 12, 0, null, "SQL"))
                .isEqualTo(new Page<>(List.of(entry), 0, 10, 1, 1));
        when(repository.entry(12, MONDAY)).thenReturn(Optional.of(entry));
        assertThat(service.entry(Role.STUDENT, 42, 12, MONDAY)).isEqualTo(entry);
        assertStatus(() -> service.entry(Role.STUDENT, 42, 12, MONDAY.plusWeeks(1)), 404);
    }

    @Test
    void createAndEditAllocatePersistentDiaryVersionsUnderTheOwnedApplicationLock() {
        when(repository.practice(Role.STUDENT, 42, 12, true)).thenReturn(Optional.of(PRACTICE));
        when(repository.nextDiaryRevision(12)).thenReturn(Optional.of(3));
        var created = entry(3);
        when(repository.insertEntry(12, MONDAY, "SQL tasks", 3)).thenReturn(Optional.of(created));
        assertThat(service.saveEntry(42, 12, MONDAY, new EntryRequest(" SQL tasks ", 0))).isEqualTo(created);
        var order = inOrder(repository);
        order.verify(repository).practice(Role.STUDENT, 42, 12, true);
        order.verify(repository).nextDiaryRevision(12);
        order.verify(repository).insertEntry(12, MONDAY, "SQL tasks", 3);
        when(repository.nextDiaryRevision(12)).thenReturn(Optional.of(8));
        var updated = entry(8);
        when(repository.updateEntry(12, MONDAY, new EntryRequest("Revised tasks", 3), 8)).thenReturn(Optional.of(updated));
        assertThat(service.saveEntry(42, 12, MONDAY, new EntryRequest("Revised tasks", 3))).isEqualTo(updated);
    }

    @Test
    void weeksCanOverlapEitherBoundaryButCannotFallOutsideInternshipDates() {
        when(repository.practice(Role.STUDENT, 42, 12, true)).thenReturn(Optional.of(PRACTICE));
        when(repository.nextDiaryRevision(12)).thenReturn(Optional.of(1));
        when(repository.insertEntry(eq(12L), any(), eq("Work"), eq(1))).thenReturn(Optional.of(entry(1)));
        service.saveEntry(42, 12, MONDAY, new EntryRequest("Work", 0));
        service.saveEntry(42, 12, MONDAY.plusWeeks(1), new EntryRequest("Work", 0));
        assertStatus(() -> service.saveEntry(42, 12, MONDAY.minusWeeks(1), new EntryRequest("Work", 0)), 400);
        assertStatus(() -> service.saveEntry(42, 12, MONDAY.plusWeeks(2), new EntryRequest("Work", 0)), 400);
        verify(repository, times(2)).nextDiaryRevision(12);
    }

    @Test
    void duplicateStaleOrExhaustedVersionsCannotReplaceAnEntryAndDeletionRequiresTheLoadedVersion() {
        when(repository.practice(Role.STUDENT, 42, 12, true)).thenReturn(Optional.of(PRACTICE));
        assertStatus(() -> service.saveEntry(42, 12, MONDAY, new EntryRequest("Work", 0)), 409);
        when(repository.nextDiaryRevision(12)).thenReturn(Optional.of(4));
        assertStatus(() -> service.saveEntry(42, 12, MONDAY, new EntryRequest("Work", 0)), 409);
        assertStatus(() -> service.saveEntry(42, 12, MONDAY, new EntryRequest("Work", 2)), 409);
        assertStatus(() -> service.deleteEntry(42, 12, MONDAY, 2), 409);
        when(repository.deleteEntry(12, MONDAY, 3)).thenReturn(true);
        service.deleteEntry(42, 12, MONDAY, 3);
        verify(repository).deleteEntry(12, MONDAY, 3);
    }

    @Test
    void companyFeedbackMayOmitGradeWhileFacultyRequiresItsOwnGradeAndUsesItsIdentity() {
        for (Role role : List.of(Role.COMPANY, Role.FACULTY)) {
            when(repository.practice(role, 8, 12, true)).thenReturn(Optional.of(PRACTICE));
            Integer grade = role == Role.COMPANY ? null : 9;
            String feedback = role == Role.COMPANY ? "Good progress" : "";
            var valid = new EvaluationRequest(feedback, grade, 0);
            var saved = new Evaluation(feedback, grade, 1, Instant.EPOCH);
            when(repository.insertEvaluation(role, 8, 12, valid)).thenReturn(Optional.of(saved));
            assertThat(service.saveEvaluation(role, 8, 12, new EvaluationRequest(" " + feedback + " ", grade, 0))).isEqualTo(saved);
            var changed = new EvaluationRequest("Updated", 8, 1);
            when(repository.updateEvaluation(role, 8, 12, changed)).thenReturn(Optional.of(new Evaluation("Updated", 8, 2, Instant.EPOCH)));
            assertThat(service.saveEvaluation(role, 8, 12, changed).revision()).isEqualTo(2);
        }
        assertStatus(() -> service.saveEvaluation(Role.FACULTY, 8, 12, new EvaluationRequest("", null, 0)), 400);
        assertStatus(() -> service.saveEvaluation(Role.COMPANY, 8, 12, new EvaluationRequest("", 9, 0)), 400);
    }

    @Test
    void evaluationOwnershipAndRevisionConflictsProtectBothEvaluatorRecords() {
        var request = new EvaluationRequest("Review", 9, 0);
        assertStatus(() -> service.saveEvaluation(Role.COMPANY, 8, 12, request), 404);
        when(repository.practice(Role.COMPANY, 8, 12, true)).thenReturn(Optional.of(PRACTICE));
        assertStatus(() -> service.saveEvaluation(Role.COMPANY, 8, 12, request), 409);
        assertStatus(() -> service.saveEvaluation(Role.COMPANY, 8, 12, new EvaluationRequest("Review", 9, 1)), 409);
        assertStatus(() -> service.saveEvaluation(Role.STUDENT, 42, 12, request), 403);
    }

    @Test
    void badPagesDatesTextGradesAndRevisionsAreRejectedBeforeDatabaseAccess() {
        assertStatus(() -> service.practices(Role.STUDENT, 42, -1, null, null), 400);
        assertStatus(() -> service.practices(Role.STUDENT, 42, 0, 51, null), 400);
        assertStatus(() -> service.practices(Role.STUDENT, 42, 0, 0, null), 400);
        for (String query : List.of("x".repeat(101), "bad\nquery", "bad\uD800", "bad\u0000query"))
            assertStatus(() -> service.practices(Role.STUDENT, 42, 0, 10, query), 400);
        for (String activities : List.of("", " ", "x".repeat(5001), "bad\u0000text", "bad\uD800"))
            assertStatus(() -> service.saveEntry(42, 12, MONDAY, new EntryRequest(activities, 0)), 400);
        assertStatus(() -> service.saveEntry(42, 12, MONDAY.plusDays(1), new EntryRequest("Work", 0)), 400);
        assertStatus(() -> service.saveEntry(42, 12, null, new EntryRequest("Work", 0)), 400);
        assertStatus(() -> service.saveEntry(42, 12, MONDAY, null), 400);
        assertStatus(() -> service.saveEntry(42, 12, MONDAY, new EntryRequest("Work", null)), 400);
        assertStatus(() -> service.saveEntry(42, 0, MONDAY, new EntryRequest("Work", 0)), 400);
        assertStatus(() -> service.deleteEntry(42, 12, MONDAY, 0), 400);
        assertStatus(() -> service.saveEvaluation(Role.FACULTY, 9, 12, new EvaluationRequest("", 0, 0)), 400);
        assertStatus(() -> service.saveEvaluation(Role.FACULTY, 9, 12, new EvaluationRequest("", 11, 0)), 400);
        assertStatus(() -> service.saveEvaluation(Role.COMPANY, 8, 12, new EvaluationRequest("x".repeat(5001), null, 0)), 400);
        assertStatus(() -> service.saveEvaluation(Role.COMPANY, 8, 12, new EvaluationRequest("Review", null, -1)), 400);
        verifyNoInteractions(repository);
    }

    @Test
    void configurableFacultyRangeIsReturnedAndEnforcedWithoutHardcodedDatabaseRules() {
        var bounded = new TrackingService(repository, 5, 20, 80, 2000, 3000, 5, 10);
        assertStatus(() -> bounded.saveEvaluation(Role.FACULTY, 9, 12, new EvaluationRequest("", 4, 0)), 400);
        when(repository.practice(Role.FACULTY, 9, 12, false)).thenReturn(Optional.of(PRACTICE));
        when(repository.evaluation(any(), eq(12L))).thenReturn(Evaluation.empty());
        assertThat(bounded.detail(Role.FACULTY, 9, 12).gradeMin()).isEqualTo(5);
        assertThatThrownBy(() -> new TrackingService(repository, 10, 5, 100, 5000, 5000, 1, 10)).isInstanceOf(IllegalArgumentException.class);
    }

    private static Entry entry(int revision) { return new Entry(30, MONDAY, "SQL tasks", revision, Instant.EPOCH); }
    private static void assertStatus(Runnable action, int status) {
        assertThatThrownBy(action::run).isInstanceOf(TrackingException.class)
                .extracting(error -> ((TrackingException) error).status().value()).isEqualTo(status);
    }
}

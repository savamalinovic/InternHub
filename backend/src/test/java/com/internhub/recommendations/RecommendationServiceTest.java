package com.internhub.recommendations;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import static com.internhub.recommendations.AiScorer.*;
import static com.internhub.recommendations.RecommendationModels.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class RecommendationServiceTest {
    private RecommendationSnapshots snapshots;
    private AiScorer scorer;
    private RecommendationService service;
    private List<InternshipInput> catalog;
    private List<Score> scores;

    @BeforeEach void prepare() {
        snapshots = mock(RecommendationSnapshots.class);
        scorer = mock(AiScorer.class);
        when(scorer.configured()).thenReturn(true);
        service = new RecommendationService(snapshots, scorer, 3, 5, 5, 100);
        catalog = List.of(offer(1, true), offer(2, true), offer(3, true), offer(4, true),
                offer(5, true), offer(6, true), offer(7, false), offer(8, false));
        scores = catalog.stream().map(item -> new Score(item.id(), new BigDecimal("0.90").add(BigDecimal.valueOf(item.id(), 2)), "Reason " + item.id())).toList();
    }

    @Test void ranksOnlyAvailableAdsCapsFiveThenSearchesAndPaginatesThatRanking() {
        when(snapshots.load(42)).thenReturn(source(true, 1, true));
        var first = service.current(42, 0, 3, "");
        assertThat(first.items()).extracting(Card::internshipId).containsExactly(6L, 5L, 4L);
        assertThat(first.totalElements()).isEqualTo(5);
        assertThat(first.totalPages()).isEqualTo(2);
        assertThat(service.current(42, 1, 3, null).items()).extracting(Card::internshipId).containsExactly(3L, 2L);
        assertThat(service.current(42, 0, 3, "offer 1").items()).isEmpty();
        assertThat(service.current(42, Integer.MAX_VALUE, 5, "").items()).isEmpty();
        verify(scorer, never()).score(any(), any());
    }

    @Test void currentCacheAvoidsExternalCallsAndIncludesOnlyOwnApplicationIdentity() {
        Snapshot base = source(true, 1, true);
        var cached = new Snapshot(base.accountId(), base.studentId(), base.cvRevision(), base.cvText(), base.catalog(),
                base.fingerprint(), base.cached(), true, Map.of(6L, new Application(100, "REJECTED")));
        when(snapshots.load(42)).thenReturn(cached);
        when(scorer.configured()).thenReturn(false);
        var result = service.generate(42);
        assertThat(result.status()).isEqualTo(Status.READY);
        assertThat(result.items().getFirst().applicationId()).isEqualTo(100);
        assertThat(result.items().getFirst().applicationStatus()).isEqualTo("REJECTED");
        verify(scorer, never()).score(any(), any());
        verify(snapshots, never()).persistIfCurrent(any(), any());
    }

    @Test void distinctStatesNeverProduceInventedScoresOrCallAnUnneededProvider() {
        when(snapshots.load(42)).thenReturn(source(false, 0, false));
        assertThat(service.current(42, 0, null, null).status()).isEqualTo(Status.CV_REQUIRED);
        assertCode(() -> service.generate(42), "CV_REQUIRED", 409);
        when(snapshots.load(42)).thenReturn(source(false, 1, false));
        assertThat(service.current(42, 0, null, null).status()).isEqualTo(Status.MISSING);
        when(snapshots.load(42)).thenReturn(source(false, 1, true));
        assertThat(service.current(42, 0, null, null).status()).isEqualTo(Status.STALE);
        when(scorer.configured()).thenReturn(false);
        assertThat(service.current(42, 0, null, null).status()).isEqualTo(Status.NOT_CONFIGURED);
        assertCode(() -> service.generate(42), "AI_NOT_CONFIGURED", 503);
        catalog = List.of(offer(8, false));
        when(snapshots.load(42)).thenReturn(source(false, 1, false));
        assertThat(service.generate(42).status()).isEqualTo(Status.EMPTY);
        verify(scorer, never()).score(any(), any());
    }

    @Test void generationSendsEveryCatalogStatusAndPersistsTheCompleteValidatedVector() {
        Snapshot original = source(false, 1, false);
        when(snapshots.load(42)).thenReturn(original, source(true, 1, true));
        when(scorer.score(original.cvText(), catalog)).thenReturn(scores);
        assertThat(service.generate(42).status()).isEqualTo(Status.READY);
        verify(scorer).score("Whole CV text", catalog);
        verify(snapshots).persistIfCurrent(eq(original), argThat(items -> items.size() == 8
                && items.stream().anyMatch(item -> item.internshipId() == 8)));
    }

    @Test void providerFailureLeavesCacheUntouchedAndReleasesTheGenerationGuard() {
        AtomicReference<Snapshot> state = new AtomicReference<>(source(false, 1, false));
        when(snapshots.load(42)).thenAnswer(invocation -> state.get());
        when(scorer.score(any(), any())).thenThrow(new RecommendationException(HttpStatus.TOO_MANY_REQUESTS,
                "AI_RATE_LIMITED", "Try later", 60)).thenReturn(scores);
        doAnswer(invocation -> { state.set(source(true, 1, true)); return null; }).when(snapshots).persistIfCurrent(any(), any());
        assertCode(() -> service.generate(42), "AI_RATE_LIMITED", 429);
        verify(snapshots, never()).persistIfCurrent(any(), any());
        assertThat(service.generate(42).status()).isEqualTo(Status.READY);
    }

    @Test void incompleteDuplicateForeignOrOutOfRangeScoresCannotCreateAPartialRun() {
        Snapshot original = source(false, 1, false);
        when(snapshots.load(42)).thenReturn(original);
        List<List<Score>> invalid = new ArrayList<>();
        invalid.add(scores.subList(0, 7));
        List<Score> duplicate = new ArrayList<>(scores); duplicate.set(7, scores.getFirst()); invalid.add(duplicate);
        for (Score bad : List.of(new Score(999, BigDecimal.ONE, "Unknown"),
                new Score(8, new BigDecimal("1.000001"), "Too high"), new Score(8, new BigDecimal("-0.1"), "Negative"),
                new Score(8, null, "Missing score"), new Score(8, BigDecimal.ONE, " "))) {
            List<Score> items = new ArrayList<>(scores); items.set(7, bad); invalid.add(items);
        }
        for (List<Score> items : invalid) {
            when(scorer.score(any(), any())).thenReturn(items);
            assertCode(() -> service.generate(42), "AI_INVALID_RESPONSE", 502);
        }
        verify(snapshots, never()).persistIfCurrent(any(), any());
    }

    @Test void sourceChangesAfterScoringReturnConflictWithoutReturningOldRecommendations() {
        Snapshot original = source(false, 1, false);
        when(snapshots.load(42)).thenReturn(original);
        when(scorer.score(any(), any())).thenReturn(scores);
        doThrow(new RecommendationException(HttpStatus.CONFLICT, "SOURCE_CHANGED", "Try again"))
                .when(snapshots).persistIfCurrent(any(), any());
        assertCode(() -> service.generate(42), "SOURCE_CHANGED", 409);
    }

    @Test void sameStudentConcurrentGenerationIsRejectedWhileOtherRequestCompletes() throws Exception {
        var entered = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        AtomicReference<Snapshot> state = new AtomicReference<>(source(false, 1, false));
        when(snapshots.load(42)).thenAnswer(invocation -> state.get());
        when(scorer.score(any(), any())).thenAnswer(invocation -> {
            entered.countDown();
            if (!release.await(10, TimeUnit.SECONDS)) throw new IllegalStateException("Test release timed out");
            return scores;
        });
        doAnswer(invocation -> { state.set(source(true, 1, true)); return null; }).when(snapshots).persistIfCurrent(any(), any());
        var pending = CompletableFuture.supplyAsync(() -> service.generate(42));
        try {
            assertThat(entered.await(10, TimeUnit.SECONDS)).isTrue();
            assertCode(() -> service.generate(42), "GENERATION_IN_PROGRESS", 409);
        } finally { release.countDown(); }
        assertThat(pending.get(10, TimeUnit.SECONDS).status()).isEqualTo(Status.READY);
        verify(scorer, times(1)).score(any(), any());
    }

    @Test void invalidQueriesFailBeforeAnyPrivateDataIsRead() {
        for (Runnable invalid : List.<Runnable>of(
                () -> service.current(42, -1, 3, ""),
                () -> service.current(42, 0, 0, ""),
                () -> service.current(42, 0, 6, ""),
                () -> service.current(42, 0, 3, "x".repeat(101)),
                () -> service.current(42, 0, 3, "bad\u0000"),
                () -> service.current(42, 0, 3, "bad\uD800")))
            assertCode(invalid, "INVALID_REQUEST", 400);
        verifyNoInteractions(snapshots);
    }

    @Test void scoresUsePersistedPrecisionAndStableIdentifierTies() {
        catalog = List.of(offer(1, true), offer(2, true));
        scores = List.of(new Score(2, new BigDecimal("0.900001"), " B "), new Score(1, new BigDecimal("0.900002"), " A "));
        when(snapshots.load(42)).thenReturn(source(true, 1, true));
        var cards = service.current(42, 0, null, null).items();
        assertThat(cards).extracting(Card::internshipId).containsExactly(1L, 2L);
        assertThat(cards.getFirst().score()).isEqualByComparingTo("0.90000");
        assertThat(cards.getFirst().explanation()).isEqualTo("A");
    }

    private Snapshot source(boolean cached, int revision, boolean history) {
        return new Snapshot(42, 7, revision, "Whole CV text", catalog, "fingerprint",
                cached ? Optional.of(new Run(12, Instant.EPOCH, scores)) : Optional.empty(), history, Map.of());
    }
    private static InternshipInput offer(long id, boolean available) {
        return new InternshipInput(id, "Company", "Offer " + id, "Full description " + id, "Requirements",
                LocalDate.of(2090, 1, 1), LocalDate.of(2090, 6, 1), available ? "PUBLISHED" : "DRAFT", available, 1, List.of("Java"));
    }
    private static void assertCode(Runnable action, String code, int status) {
        assertThatThrownBy(action::run).isInstanceOf(RecommendationException.class).satisfies(error -> {
            var failure = (RecommendationException) error;
            assertThat(failure.code()).isEqualTo(code);
            assertThat(failure.status().value()).isEqualTo(status);
        });
    }
}

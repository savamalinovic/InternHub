package com.internhub.recommendations;

import com.internhub.cv.CvModels.*;
import com.internhub.cv.CvRepository;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import static com.internhub.recommendations.AiScorer.*;
import static com.internhub.recommendations.RecommendationModels.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class RecommendationSnapshotsTest {
    private static final LocalDate TODAY = LocalDate.of(2026, 11, 23);
    private CvRepository cvs;
    private RecommendationRepository repository;
    private AiScorer scorer;
    private RecommendationSnapshots snapshots;
    private InternshipInput offer;

    @BeforeEach void prepare() {
        cvs = mock(CvRepository.class);
        repository = mock(RecommendationRepository.class);
        scorer = mock(AiScorer.class);
        when(scorer.provider()).thenReturn("fake");
        when(scorer.model()).thenReturn("test-model");
        when(cvs.studentForAccount(eq(42L), anyBoolean())).thenReturn(Optional.of(7L));
        when(cvs.read(7)).thenReturn(Optional.of(cv(1)));
        offer = offer(true, 1, "Whole description");
        when(repository.catalog(TODAY, 1000)).thenReturn(List.of(offer));
        snapshots = new RecommendationSnapshots(cvs, repository, scorer,
                Clock.fixed(Instant.parse("2026-11-23T12:00:00Z"), ZoneId.of("Europe/Sarajevo")), 1000, "1");
    }

    @Test void fullRelevantCvTextIncludesEverySectionWithoutExplicitIdentityOrContactFields() {
        String text = RecommendationCvText.from(cv(1));
        assertThat(text).contains("Summary", "EDUCATION", "TRAINING", "University", "Course", "Developer", "Intern",
                "Web systems", "Backend tasks", "English", "Distributed systems", "long description ".repeat(2500));
        assertThat(text).doesNotContain("PRIVATE_INDEX", "PRIVATE_FIRST", "PRIVATE_LAST", "PRIVATE_EMAIL", "PRIVATE_PHONE", "PRIVATE_ADDRESS");
        Snapshot loaded = snapshots.load(42);
        assertThat(loaded.studentId()).isEqualTo(7);
        verify(repository).catalog(TODAY, 1000);
        verify(repository).cached(eq(7L), eq(1), anyString(), eq("fake"), eq("test-model"));
    }

    @Test void catalogChangesAvailabilityAndModelOrPromptVersionChangeTheCacheKey() {
        String original = snapshots.load(42).fingerprint();
        when(repository.catalog(TODAY, 1000)).thenReturn(List.of(offer(false, 1, "Whole description")));
        assertThat(snapshots.load(42).fingerprint()).isNotEqualTo(original);
        when(repository.catalog(TODAY, 1000)).thenReturn(List.of(offer(true, 2, "Updated description")));
        assertThat(snapshots.load(42).fingerprint()).isNotEqualTo(original);
        when(repository.catalog(TODAY, 1000)).thenReturn(List.of(offer));
        when(scorer.model()).thenReturn("other-model");
        assertThat(snapshots.load(42).fingerprint()).isNotEqualTo(original);
        when(scorer.model()).thenReturn("test-model");
        var newerPrompt = new RecommendationSnapshots(cvs, repository, scorer, Clock.fixed(Instant.parse("2026-11-23T12:00:00Z"),
                ZoneId.of("Europe/Sarajevo")), 1000, "2");
        assertThat(newerPrompt.load(42).fingerprint()).isNotEqualTo(original);
    }

    @Test void changedCvOrCatalogAfterInferenceCannotPersistThePreviousScoreVector() {
        Snapshot source = snapshots.load(42);
        var scores = List.of(new Score(20, new BigDecimal("0.9"), "Fit"));
        when(cvs.read(7)).thenReturn(Optional.of(cv(2)));
        assertThatThrownBy(() -> snapshots.persistIfCurrent(source, scores)).isInstanceOf(RecommendationException.class)
                .extracting(error -> ((RecommendationException) error).code()).isEqualTo("SOURCE_CHANGED");
        when(cvs.read(7)).thenReturn(Optional.of(cv(1)));
        when(repository.catalog(TODAY, 1000)).thenReturn(List.of(offer(false, 2, "Changed")));
        assertThatThrownBy(() -> snapshots.persistIfCurrent(source, scores)).isInstanceOf(RecommendationException.class);
        verify(repository, never()).insert(anyLong(), anyInt(), anyString(), anyString(), anyString(), any());
    }

    @Test void currentSourceCommitsCompleteScoresButAnExistingConcurrentCacheIsReused() {
        Snapshot source = snapshots.load(42);
        var scores = List.of(new Score(20, new BigDecimal("0.9"), "Fit"));
        snapshots.persistIfCurrent(source, scores);
        verify(repository).insert(7, 1, source.fingerprint(), "fake", "test-model", scores);
        when(repository.cached(7, 1, source.fingerprint(), "fake", "test-model")).thenReturn(Optional.of(new Run(100, Instant.EPOCH, scores)));
        snapshots.persistIfCurrent(source, scores);
        verify(repository, times(1)).insert(anyLong(), anyInt(), anyString(), anyString(), anyString(), any());
        verify(cvs, times(2)).studentForAccount(42, true);
    }

    @Test void excessiveCatalogIsRejectedRatherThanSilentlySamplingAndMissingStudentsArePrivate() {
        var small = new RecommendationSnapshots(cvs, repository, scorer,
                Clock.fixed(Instant.parse("2026-11-23T12:00:00Z"), ZoneId.of("Europe/Sarajevo")), 1, "1");
        when(repository.catalog(TODAY, 1)).thenReturn(List.of(offer, offer(false, 2, "Other")));
        assertThatThrownBy(() -> small.load(42)).isInstanceOf(RecommendationException.class)
                .extracting(error -> ((RecommendationException) error).status().value()).isEqualTo(413);
        when(cvs.studentForAccount(43, false)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> snapshots.load(43)).isInstanceOf(RecommendationException.class)
                .extracting(error -> ((RecommendationException) error).status().value()).isEqualTo(404);
        verify(scorer, never()).score(any(), any());
    }

    private static InternshipInput offer(boolean available, int revision, String description) {
        return new InternshipInput(20, "Company", "Internship", description, "Requirements", TODAY, TODAY.plusMonths(2),
                available ? "PUBLISHED" : "CLOSED", available, revision, List.of("Java"));
    }
    private static Cv cv(int revision) {
        return new Cv(7, "PRIVATE_INDEX", "PRIVATE_FIRST", "PRIVATE_LAST", "PRIVATE_EMAIL", "PRIVATE_PHONE", "PRIVATE_ADDRESS",
                "Summary", revision, true,
                List.of(new Education("EDUCATION", "University", "Degree", "Web systems", TODAY, null),
                        new Education("TRAINING", "Course", "Certificate", "long description ".repeat(2500), TODAY, null)),
                List.of(new Experience("WORK", "Organization", "Developer", "Backend tasks", TODAY, null),
                        new Experience("INTERNSHIP", "Organization", "Intern", "Practice tasks", TODAY, null)),
                List.of(new Skill("English", "B2"), new Skill("Java", "Backend")), List.of("Distributed systems"));
    }
}

package com.internhub.cv;

import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import static com.internhub.cv.CvModels.*;
import static org.assertj.core.api.Assertions.*;

class CvValidationTest {
    @Test
    void normalizesOptionalTextAndDeduplicatesTrimmedSkillNamesExactly() {
        var valid = validate(request(" Ada ", List.of(new Skill(" Java ", null), new Skill("Java", "ignored duplicate"), new Skill("java", "Different case")), List.of(), List.of()));
        assertThat(valid.firstName()).isEqualTo("Ada");
        assertThat(valid.summary()).isEmpty();
        assertThat(valid.skills()).containsExactly(new Skill("Java", ""), new Skill("java", "Different case"));
    }
    @Test
    void acceptsOngoingTrainingAndInternshipWithMultilineDescriptions() {
        var education = new Education("TRAINING", "Academy", "Certificate", "Line one\nLine two", LocalDate.of(2024, 1, 1), null);
        var experience = new Experience("INTERNSHIP", "Company", "Developer", null, LocalDate.of(2025, 2, 1), null);
        var valid = validate(request("Ada", List.of(), List.of(education), List.of(experience)));
        assertThat(valid.education()).containsExactly(education);
        assertThat(valid.experience().getFirst().description()).isEmpty();
    }
    @Test
    void rejectsUnpairedSurrogatesControlsAndNewlinesInSingleLineFieldsBeforeTrimming() {
        for (String name : List.of("Ada\u0000", "Ada\n", "Ada\u007f", "Ada\ud800"))
            assertThatThrownBy(() -> validate(request(name, List.of(), List.of(), List.of()))).isInstanceOf(CvException.class);
    }
    @Test
    void rejectsUnknownTypesOutOfRangeAndReversedDates() {
        for (var item : List.of(
                new Education("OTHER", "A", "B", "", LocalDate.of(2024, 1, 1), null),
                new Education("EDUCATION", "A", "B", "", LocalDate.of(0, 1, 1), null),
                new Education("EDUCATION", "A", "B", "", LocalDate.of(2024, 1, 1), LocalDate.of(2023, 1, 1))))
            assertThatThrownBy(() -> validate(request("Ada", List.of(), List.of(item), List.of()))).isInstanceOf(CvException.class);
    }
    @Test
    void enforcesArrayAndFieldLimits() {
        assertThatThrownBy(() -> validate(request("A".repeat(101), List.of(), List.of(), List.of()))).isInstanceOf(CvException.class);
        assertThatThrownBy(() -> validate(request("Ada", java.util.Collections.nCopies(51, new Skill("Java", "")), List.of(), List.of()))).isInstanceOf(CvException.class);
        assertThatThrownBy(() -> validate(new WriteRequest("Ada", "Lovelace", "ada@example.com", "", "", "", -1, List.of(), List.of(), List.of(), List.of()))).isInstanceOf(CvException.class);
    }
    private WriteRequest validate(WriteRequest request) { return CvValidation.validate(request, 20, 20, 50, 20); }
    private WriteRequest request(String first, List<Skill> skills, List<Education> education, List<Experience> experience) {
        return new WriteRequest(first, "Lovelace", "ada@example.com", null, null, null, 0, education, experience, skills, List.of("Music", "Mathematics"));
    }
}

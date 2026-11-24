package com.internhub.recommendations;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public interface AiScorer {
    record InternshipInput(long id, String companyName, String title, String description, String requirements,
            LocalDate startDate, LocalDate endDate, String status, boolean available, int revision, List<String> technologies) {}
    record Score(long internshipId, BigDecimal score, String explanation) {}
    List<Score> score(String cvText, List<InternshipInput> internships);
    boolean configured();
    String provider();
    String model();
}

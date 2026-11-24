package com.internhub.recommendations;

import com.internhub.cv.CvModels.Cv;

final class RecommendationCvText {
    private RecommendationCvText() {}
    static String from(Cv cv) {
        StringBuilder text = new StringBuilder("STUDENT PROFILE\nSummary:\n").append(cv.summary()).append('\n');
        text.append("\nEDUCATION AND TRAINING\n");
        for (var item : cv.education()) text.append(item.type()).append(" | ").append(item.institution()).append(" | ")
                .append(item.qualification()).append(" | ").append(item.startDate()).append(" to ")
                .append(item.endDate() == null ? "ongoing" : item.endDate()).append('\n').append(item.description()).append('\n');
        text.append("\nWORK AND INTERNSHIP EXPERIENCE\n");
        for (var item : cv.experience()) text.append(item.type()).append(" | ").append(item.organization()).append(" | ")
                .append(item.position()).append(" | ").append(item.startDate()).append(" to ")
                .append(item.endDate() == null ? "ongoing" : item.endDate()).append('\n').append(item.description()).append('\n');
        text.append("\nSKILLS\n");
        for (var item : cv.skills()) text.append(item.name()).append(": ").append(item.description()).append('\n');
        text.append("\nINTERESTS\n");
        for (String interest : cv.interests()) text.append(interest).append('\n');
        return text.toString();
    }
}

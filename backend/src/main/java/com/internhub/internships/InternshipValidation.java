package com.internhub.internships;

import java.util.LinkedHashSet;
import java.util.List;
import static com.internhub.internships.InternshipModels.*;

final class InternshipValidation {
    private InternshipValidation() {}

    static WriteRequest validate(WriteRequest request, boolean updating, int maxTechnologies) {
        if (request == null) throw InternshipException.invalid("Internship details are required");
        String title = text(request.title(), "Title", 200, true);
        String description = text(request.description(), "Description", 10000, true);
        String requirements = text(request.requirements(), "Requirements", 10000, false);
        if (request.startDate() == null || request.endDate() == null || request.endDate().isBefore(request.startDate()))
            throw InternshipException.invalid("Start and end dates are required and end date must not precede start date");
        if (request.startDate().getYear() < 1 || request.startDate().getYear() > 9999
                || request.endDate().getYear() < 1 || request.endDate().getYear() > 9999)
            throw InternshipException.invalid("Dates must use years between 0001 and 9999");
        if (request.status() == null) throw InternshipException.invalid("Status is required");
        if (updating && (request.revision() == null || request.revision() < 1))
            throw InternshipException.invalid("A positive revision is required");
        if (request.technologies() == null || request.technologies().isEmpty() || request.technologies().size() > maxTechnologies)
            throw InternshipException.invalid("Provide between 1 and " + maxTechnologies + " technologies");
        var names = new LinkedHashSet<String>();
        for (String name : request.technologies()) names.add(text(name, "Technology", 100, true));
        return new WriteRequest(title, description, requirements, request.startDate(), request.endDate(),
                request.status(), List.copyOf(names), request.revision());
    }

    private static String text(String value, String field, int maxLength, boolean required) {
        if (value == null) {
            if (required) throw InternshipException.invalid(field + " is required");
            return "";
        }
        // Validate before trimming so forbidden controls cannot disappear during normalization.
        validXml(value);
        value = value.strip();
        if (required && value.isBlank()) throw InternshipException.invalid(field + " is required");
        if (value.codePointCount(0, value.length()) > maxLength)
            throw InternshipException.invalid(field + " must contain at most " + maxLength + " characters");
        return value;
    }

    static void validXml(String text) {
        for (int offset = 0; offset < text.length();) {
            int codePoint = text.codePointAt(offset);
            if (!(codePoint == 9 || codePoint == 10 || codePoint == 13
                    || codePoint >= 0x20 && codePoint <= 0xD7FF
                    || codePoint >= 0xE000 && codePoint <= 0xFFFD
                    || codePoint >= 0x10000 && codePoint <= 0x10FFFF))
                throw InternshipException.invalid("Text contains unsupported characters");
            offset += Character.charCount(codePoint);
        }
    }
}

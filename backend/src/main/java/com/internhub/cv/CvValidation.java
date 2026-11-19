package com.internhub.cv;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Set;
import static com.internhub.cv.CvModels.*;

final class CvValidation {
    private CvValidation() {}
    static WriteRequest validate(WriteRequest request, int maxEducation, int maxExperience, int maxSkills, int maxInterests) {
        if (request == null || request.revision() == null || request.revision() < 0 || request.revision() == Integer.MAX_VALUE)
            throw CvException.invalid("A nonnegative supported CV revision is required");
        String firstName = text(request.firstName(), "First name", 100, true, false);
        String lastName = text(request.lastName(), "Last name", 100, true, false);
        String email = text(request.email(), "Email", 254, true, false);
        if (!email.matches("[^\\s@]+@[^\\s@]+\\.[^\\s@]+")) throw CvException.invalid("A valid email is required");
        var education = new ArrayList<Education>();
        for (var item : bounded(request.education(), "Education", maxEducation)) {
            if (item == null) throw CvException.invalid("Education item is required");
            type(item.type(), Set.of("EDUCATION", "TRAINING")); dates(item.startDate(), item.endDate());
            education.add(new Education(item.type(), text(item.institution(), "Institution", 200, true, false),
                    text(item.qualification(), "Qualification", 200, true, false), text(item.description(), "Education description", 3000, false, true), item.startDate(), item.endDate()));
        }
        var experience = new ArrayList<Experience>();
        for (var item : bounded(request.experience(), "Experience", maxExperience)) {
            if (item == null) throw CvException.invalid("Experience item is required");
            type(item.type(), Set.of("WORK", "INTERNSHIP")); dates(item.startDate(), item.endDate());
            experience.add(new Experience(item.type(), text(item.organization(), "Organization", 200, true, false),
                    text(item.position(), "Position", 200, true, false), text(item.description(), "Experience description", 3000, false, true), item.startDate(), item.endDate()));
        }
        var skills = new LinkedHashMap<String, Skill>();
        for (var item : bounded(request.skills(), "Skills", maxSkills)) {
            if (item == null) throw CvException.invalid("Skill is required");
            String name = text(item.name(), "Skill name", 100, true, false);
            skills.putIfAbsent(name, new Skill(name, text(item.description(), "Skill description", 300, false, true)));
        }
        var interests = new ArrayList<String>();
        for (String interest : bounded(request.interests(), "Interests", maxInterests))
            interests.add(text(interest, "Interest", 300, true, false));
        return new WriteRequest(firstName, lastName, email, text(request.phone(), "Phone", 50, false, false),
                text(request.address(), "Address", 300, false, false), text(request.summary(), "Summary", 5000, false, true),
                request.revision(), List.copyOf(education), List.copyOf(experience), List.copyOf(skills.values()), List.copyOf(interests));
    }
    private static <T> List<T> bounded(List<T> items, String field, int maximum) {
        if (items == null || items.size() > maximum) throw CvException.invalid(field + " must be an array of at most " + maximum + " items");
        return items;
    }
    private static void type(String value, Set<String> allowed) {
        if (value == null || !allowed.contains(value)) throw CvException.invalid("Unsupported CV section type");
    }
    private static void dates(LocalDate start, LocalDate end) {
        if (start == null || start.getYear() < 1 || start.getYear() > 9999
                || end != null && (end.getYear() < 1 || end.getYear() > 9999 || end.isBefore(start)))
            throw CvException.invalid("A start date is required; dates must use years 0001 to 9999 and end on or after the start date");
    }
    private static String text(String value, String field, int maximum, boolean required, boolean multiline) {
        if (value == null) { if (required) throw CvException.invalid(field + " is required"); return ""; }
        for (int offset = 0; offset < value.length();) {
            int point = value.codePointAt(offset);
            if (point >= 0xD800 && point <= 0xDFFF || Character.isISOControl(point) && !(multiline && (point == 9 || point == 10 || point == 13))
                    || point == 0xFFFE || point == 0xFFFF)
                throw CvException.invalid(field + " contains unsupported characters");
            offset += Character.charCount(point);
        }
        value = value.strip();
        if (required && value.isBlank()) throw CvException.invalid(field + " is required");
        if (value.codePointCount(0, value.length()) > maximum) throw CvException.invalid(field + " is too long");
        return value;
    }
}

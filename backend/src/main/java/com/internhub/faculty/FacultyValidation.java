package com.internhub.faculty;

import java.nio.charset.StandardCharsets;
import java.util.regex.Pattern;
import static com.internhub.faculty.FacultyModels.*;

final class FacultyValidation {
    private static final Pattern USERNAME = Pattern.compile("[A-Za-z0-9._-]{1,100}");
    private static final Pattern EMAIL = Pattern.compile("[A-Za-z0-9.!#$%&'*+/=?^_`{|}~-]+@(?:[A-Za-z0-9](?:[A-Za-z0-9-]{0,61}[A-Za-z0-9])?\\.)+[A-Za-z]{2,63}");
    private FacultyValidation() {}

    static void student(CreateStudent request) {
        if (request == null) throw FacultyException.invalid("Student details are required");
        credentials(request.username(), request.password());
        student(new UpdateStudent(request.indexNumber(), request.firstName(), request.lastName(), request.email()));
    }

    static void student(UpdateStudent request) {
        if (request == null) throw FacultyException.invalid("Student details are required");
        text(request.indexNumber(), "Index number", 40, true, false);
        text(request.firstName(), "First name", 100, true, false);
        text(request.lastName(), "Last name", 100, true, false);
        email(request.email());
    }

    static void company(CreateCompany request) {
        if (request == null) throw FacultyException.invalid("Company details are required");
        credentials(request.username(), request.password());
        text(request.name(), "Company name", 200, true, false);
        email(request.email());
        text(request.description(), "Description", 10000, false, true);
        text(request.address(), "Address", 300, false, false);
    }

    private static void credentials(String username, String password) {
        if (username == null || !USERNAME.matcher(username).matches())
            throw FacultyException.invalid("Username must contain 1 to 100 letters, digits, dots, underscores or hyphens");
        if (password == null || password.length() < 8 || password.length() > 128
                || !StandardCharsets.UTF_8.newEncoder().canEncode(password)
                || password.getBytes(StandardCharsets.UTF_8).length > 72 || password.indexOf('\0') >= 0)
            throw FacultyException.invalid("Password must contain at least 8 characters and at most 72 UTF-8 bytes");
    }

    private static void email(String email) {
        text(email, "Email", 254, true, false);
        int at = email.indexOf('@');
        if (!EMAIL.matcher(email).matches() || at > 64 || email.startsWith(".")
                || email.contains("..") || email.charAt(at - 1) == '.')
            throw FacultyException.invalid("Email must be a valid email address");
    }

    private static void text(String value, String label, int maximum, boolean required, boolean multiline) {
        if (value == null && !required) return;
        if (value == null || (required && value.isBlank()) || value.length() > maximum
                || !StandardCharsets.UTF_8.newEncoder().canEncode(value)
                || value.chars().anyMatch(c -> Character.isISOControl(c) && !(multiline && (c == '\r' || c == '\n' || c == '\t'))))
            throw FacultyException.invalid(label + " is required and must contain at most " + maximum + " valid characters");
    }
}

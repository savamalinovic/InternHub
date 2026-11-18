package com.internhub.faculty;

import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;
import static com.internhub.faculty.FacultyModels.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class FacultyServiceTest {
    private FacultyRepository repository;
    private PasswordEncoder passwords;
    private FacultyService service;
    private final Student student = new Student(10, 20, "student.one", "2026/1", "First", "Last", "one@example.com", true);

    @BeforeEach
    void setUp() {
        repository = mock(FacultyRepository.class);
        passwords = mock(PasswordEncoder.class);
        service = new FacultyService(repository, passwords, new StudentCsvReader(1048576, 100), 10, 50);
    }

    @Test
    void invalidCsvDoesNotHashOrAccessTheDatabase() {
        var result = service.importStudents(StudentCsvReaderTest.file(StudentCsvReaderTest.HEADER
                + "one,password-123,2026/1,First,Last,one@example.com\r\n"
                + "two,short,2026/2,First,Last,two@example.com\r\n"));
        assertThat(result.imported()).isZero();
        assertThat(result.errors()).hasSize(1);
        verifyNoInteractions(repository, passwords);
    }

    @Test
    void allDuplicateChecksPrecedeHashingAndWrites() {
        when(repository.existingStudents(anyCollection(), anyCollection(), anyCollection()))
                .thenReturn(new FacultyRepository.Existing(Set.of("existing"), Set.of(), Set.of()));
        var result = service.importStudents(StudentCsvReaderTest.file(StudentCsvReaderTest.HEADER
                + "one,password-123,2026/1,First,Last,one@example.com\r\n"
                + "one,password-456,2026/2,First,Last,two@example.com\r\n"
                + "existing,password-789,2026/3,First,Last,three@example.com\r\n"));
        assertThat(result.imported()).isZero();
        assertThat(result.errors()).extracting(ImportError::row).containsExactly(3L, 4L);
        verifyNoInteractions(passwords);
        verify(repository, never()).createAccount(anyString(), anyString(), anyString(), anyBoolean());
    }

    @Test
    void validImportCreatesAllProfilesAfterTheSingleBatchPrecheck() {
        when(repository.existingStudents(anyCollection(), anyCollection(), anyCollection()))
                .thenReturn(new FacultyRepository.Existing(Set.of(), Set.of(), Set.of()));
        when(passwords.encode(anyString())).thenReturn("hashed");
        when(repository.createAccount(anyString(), anyString(), eq("STUDENT"), eq(true))).thenReturn(20L, 21L);
        var result = service.importStudents(StudentCsvReaderTest.file(StudentCsvReaderTest.HEADER
                + "one,password-123,2026/1,First,Last,one@example.com\r\n"
                + "two,password-456,2026/2,First,Last,two@example.com\r\n"));
        assertThat(result).isEqualTo(new ImportResult(2, java.util.List.of()));
        var order = inOrder(repository, passwords);
        order.verify(repository).existingStudents(anyCollection(), anyCollection(), anyCollection());
        order.verify(passwords).encode("password-123");
        order.verify(repository).createAccount("one", "hashed", "STUDENT", true);
        order.verify(repository).createStudent(eq(20L), any(CreateStudent.class));
        order.verify(passwords).encode("password-456");
        order.verify(repository).createAccount("two", "hashed", "STUDENT", true);
        order.verify(repository).createStudent(eq(21L), any(CreateStudent.class));
    }

    @Test
    void retainedHistoryPreventsDeletionAndMissingStudentsReturn404() {
        when(repository.student(10)).thenReturn(Optional.of(student));
        when(repository.hasHistory(10)).thenReturn(true);
        assertThatThrownBy(() -> service.deleteStudent(10)).isInstanceOf(FacultyException.class)
                .extracting(exception -> ((FacultyException) exception).status().value()).isEqualTo(409);
        verify(repository, never()).deleteStudent(any());
        when(repository.student(11)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.deleteStudent(11)).isInstanceOf(FacultyException.class)
                .extracting(exception -> ((FacultyException) exception).status().value()).isEqualTo(404);
    }

    @Test
    void pageAndUtf8PasswordLimitsAreEnforcedBeforeDatabaseAccess() {
        assertThatThrownBy(() -> service.students(-1, 10)).isInstanceOf(FacultyException.class);
        assertThatThrownBy(() -> service.companies(0, 51)).isInstanceOf(FacultyException.class);
        assertThatThrownBy(() -> service.createStudent(new CreateStudent("valid", "é".repeat(37), "1", "First", "Last", "one@example.com")))
                .isInstanceOf(FacultyException.class).hasMessageContaining("UTF-8");
        verifyNoInteractions(repository, passwords);
    }

    @Test
    void companyCreationDefaultsActiveAndCredentialRequestsStayRedacted() {
        var request = new CreateCompany("company.one", "secret-pass", "Company", "company@example.com", null, null, null);
        when(passwords.encode("secret-pass")).thenReturn("hashed");
        when(repository.createAccount("company.one", "hashed", "COMPANY", true)).thenReturn(30L);
        when(repository.createCompany(30L, request)).thenReturn(40L);
        when(repository.company(40)).thenReturn(Optional.of(new Company(40, 30, "company.one", "Company", "company@example.com", "", "", true)));
        assertThat(service.createCompany(request).active()).isTrue();
        assertThat(request.toString()).doesNotContain("secret-pass", "company.one");
        assertThat(new CreateStudent("one", "secret-pass", "1", "First", "Last", "one@example.com").toString())
                .doesNotContain("secret-pass", "one@example.com");
    }
}

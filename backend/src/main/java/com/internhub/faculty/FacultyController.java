package com.internhub.faculty;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import static com.internhub.faculty.FacultyModels.*;

@RestController
@RequestMapping("/api/faculty")
public class FacultyController {
    private final FacultyService service;
    public FacultyController(FacultyService service) { this.service = service; }

    @GetMapping("/companies")
    public Page<Company> companies(@RequestParam(name = "page", defaultValue = "0") int page, @RequestParam(name = "size", required = false) Integer size) {
        return service.companies(page, size);
    }
    @PostMapping("/companies")
    @ResponseStatus(HttpStatus.CREATED)
    public Company createCompany(@RequestBody CreateCompany request) { return service.createCompany(request); }
    @PatchMapping("/companies/{id}/status")
    public Company companyStatus(@PathVariable("id") long id, @RequestBody CompanyStatus request) { return service.companyStatus(id, request); }
    @GetMapping("/students")
    public Page<Student> students(@RequestParam(name = "page", defaultValue = "0") int page, @RequestParam(name = "size", required = false) Integer size) {
        return service.students(page, size);
    }
    @GetMapping("/students/{id}")
    public Student student(@PathVariable("id") long id) { return service.student(id); }
    @PostMapping("/students")
    @ResponseStatus(HttpStatus.CREATED)
    public Student createStudent(@RequestBody CreateStudent request) { return service.createStudent(request); }
    @PutMapping("/students/{id}")
    public Student updateStudent(@PathVariable("id") long id, @RequestBody UpdateStudent request) { return service.updateStudent(id, request); }
    @DeleteMapping("/students/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteStudent(@PathVariable("id") long id) { service.deleteStudent(id); }
    @PostMapping(value = "/students/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ImportResult> importStudents(@RequestPart("file") MultipartFile file) {
        var result = service.importStudents(file);
        return ResponseEntity.status(result.errors().isEmpty() ? HttpStatus.OK : HttpStatus.BAD_REQUEST).body(result);
    }
}

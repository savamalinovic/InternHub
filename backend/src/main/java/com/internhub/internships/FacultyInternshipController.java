package com.internhub.internships;

import org.springframework.web.bind.annotation.*;
import static com.internhub.internships.InternshipModels.*;

@RestController
@RequestMapping("/api/faculty/internships")
public class FacultyInternshipController {
    private final InternshipService service;
    public FacultyInternshipController(InternshipService service) { this.service = service; }
    @GetMapping
    public Page list(@RequestParam(name = "page", defaultValue = "0") int page,
            @RequestParam(name = "size", required = false) Integer size) { return service.facultyList(page, size); }
    @GetMapping("/{id}")
    public Internship detail(@PathVariable("id") long id) { return service.detail(id); }
}

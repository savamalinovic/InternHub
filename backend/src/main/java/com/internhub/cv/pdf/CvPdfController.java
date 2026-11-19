package com.internhub.cv.pdf;

import com.internhub.auth.AccountPrincipal;
import com.internhub.cv.CvException;
import com.internhub.cv.CvModels.Cv;
import com.internhub.cv.CvModels.Photo;
import com.internhub.cv.CvService;
import java.io.IOException;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class CvPdfController {
    private final CvService service;
    private final CvPdfRenderer renderer;

    public CvPdfController(CvService service, CvPdfRenderer renderer) {
        this.service = service;
        this.renderer = renderer;
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    @GetMapping("/api/student/cv.pdf")
    public ResponseEntity<byte[]> student(@AuthenticationPrincipal AccountPrincipal principal) throws IOException {
        Cv cv = service.own(principal.id());
        requireSaved(cv);
        return download(cv, cv.hasPhoto() ? service.ownPhoto(principal.id()) : null);
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    @GetMapping("/api/company/applications/{applicationId}/cv.pdf")
    public ResponseEntity<byte[]> company(@AuthenticationPrincipal AccountPrincipal principal,
            @PathVariable("applicationId") long applicationId) throws IOException {
        Cv cv = service.forApplication(principal.id(), applicationId);
        requireSaved(cv);
        return download(cv, cv.hasPhoto() ? service.photoForApplication(principal.id(), applicationId) : null);
    }

    private static void requireSaved(Cv cv) {
        if (cv.revision() <= 0) throw CvException.missing();
    }

    private ResponseEntity<byte[]> download(Cv cv, Photo photo) throws IOException {
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename("cv-" + cv.studentId() + ".pdf").build().toString())
                .cacheControl(CacheControl.noStore())
                .body(renderer.render(cv, photo));
    }
}

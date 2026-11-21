package com.internhub.company;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.*;
import java.io.IOException;
import java.util.Map;
import java.util.Properties;
import java.io.InputStream;

@WebServlet(urlPatterns = {"/candidates", "/candidates/cv", "/candidates/photo", "/candidates/pdf"})
public class CandidateServlet extends HttpServlet {
    private static final ObjectMapper MAPPER = new ObjectMapper();
    private int pageSize;
    @Override public void init() throws ServletException {
        Properties properties = new Properties();
        try (InputStream in = getClass().getClassLoader().getResourceAsStream("application.properties")) {
            if (in == null) throw new IOException("Missing configuration");
            properties.load(in);
            pageSize = Integer.parseInt(properties.getProperty("cv.candidates.page-size", "10").trim());
            if (pageSize < 1 || pageSize > 50) throw new IllegalArgumentException("Invalid candidate page size");
        } catch (IOException | IllegalArgumentException ex) { throw new ServletException("Invalid candidate configuration", ex); }
    }
    private Long number(String value, boolean allowZero) {
        try { long n = Long.parseLong(value); return n >= (allowZero ? 0 : 1) ? n : null; }
        catch (RuntimeException ex) { return null; }
    }
    @Override protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException, ServletException {
        String path = req.getServletPath(); boolean listing = path.equals("/candidates");
        Long id = number(req.getParameter(listing ? "internshipId" : "applicationId"), false);
        Long page = req.getParameter("page") == null ? 0L : number(req.getParameter("page"), true);
        if (id == null || page == null || page > Integer.MAX_VALUE) { resp.sendError(400); return; }
        BackendAuthClient client = (BackendAuthClient) req.getSession(false).getAttribute(PortalSecurity.CLIENT);
        try {
            String api = listing ? "/api/company/internships/" + id + "/candidates?page=" + page + "&size=" + pageSize : "/api/company/applications/" + id + "/cv";
            if (path.equals("/candidates/photo") || path.equals("/candidates/pdf")) {
                boolean photo = path.endsWith("photo");
                var result = client.getBinary(api + (photo ? "/photo" : ".pdf"));
                if (!status(req, resp, result.status())) return;
                String type = result.contentType().split(";", 2)[0].trim().toLowerCase(java.util.Locale.ROOT);
                if (photo && !type.equals("image/jpeg") && !type.equals("image/png")) { resp.sendError(503); return; }
                resp.setContentType(photo ? type : "application/pdf");
                if (!photo) resp.setHeader("Content-Disposition", "attachment; filename=\"cv.pdf\"");
                resp.setContentLength(result.body().length); resp.getOutputStream().write(result.body()); return;
            }
            var result = client.get(api);
            if (!status(req, resp, result.status())) return;
            if (result.body() == null) { resp.sendError(503); return; }
            req.setAttribute(listing ? "listing" : "cv", MAPPER.convertValue(result.body(), Map.class));
            req.setAttribute(listing ? "internshipId" : "applicationId", id);
            req.getRequestDispatcher("/WEB-INF/views/" + (listing ? "candidates" : "candidate-cv") + ".jsp").forward(req, resp);
        } catch (IOException ex) { resp.sendError(503, "The portal is temporarily unavailable. Please try again."); }
    }
    private boolean status(HttpServletRequest req, HttpServletResponse resp, int status) throws IOException {
        if (status == 200) return true;
        if (status == 401) { req.getSession().invalidate(); resp.sendRedirect(req.getContextPath() + "/login"); }
        else if (status == 404 || status == 403) resp.sendError(status);
        else resp.sendError(503, "The portal is temporarily unavailable. Please try again.");
        return false;
    }
}

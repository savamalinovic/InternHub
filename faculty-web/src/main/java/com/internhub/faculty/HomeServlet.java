package com.internhub.faculty;

import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.*;
import java.io.IOException;

@WebServlet(urlPatterns = {"", "/home"})
public class HomeServlet extends HttpServlet {
    @Override protected void doGet(HttpServletRequest request, HttpServletResponse response) throws ServletException, IOException {
        java.util.Properties properties = new java.util.Properties();
        try (var stream = getClass().getClassLoader().getResourceAsStream("application.properties")) {
            if (stream == null) throw new IOException("Missing configuration");
            properties.load(stream);
        }
        String base = properties.getProperty("backend.public-base-url", "http://localhost:8080").trim().replaceAll("/+$", "");
        java.net.URI uri;
        try { uri = java.net.URI.create(base); if (!("http".equals(uri.getScheme()) || "https".equals(uri.getScheme())) || uri.getHost() == null) throw new IllegalArgumentException(); }
        catch (IllegalArgumentException ex) { throw new ServletException("Invalid public backend URL", ex); }
        request.setAttribute("rssUrl", base + "/rss/internships.xml");
        request.getRequestDispatcher("/WEB-INF/views/home.jsp").forward(request, response);
    }
}

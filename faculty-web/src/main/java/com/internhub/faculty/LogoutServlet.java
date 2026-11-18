package com.internhub.faculty;

import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.*;
import java.io.IOException;

@WebServlet("/logout")
public class LogoutServlet extends HttpServlet {
    @Override protected void doPost(HttpServletRequest request, HttpServletResponse response) throws IOException {
        HttpSession session = request.getSession(false);
        if (!PortalSecurity.valid(session, request.getParameter("csrf"))) { response.sendError(403); return; }
        BackendAuthClient client = (BackendAuthClient) session.getAttribute(PortalSecurity.CLIENT);
        try { client.logout(); }
        catch (IOException ex) { session.invalidate(); response.sendError(503, "Sign out could not be completed. Please try again later."); return; }
        session.invalidate();
        response.sendRedirect(request.getContextPath() + "/login");
    }
}

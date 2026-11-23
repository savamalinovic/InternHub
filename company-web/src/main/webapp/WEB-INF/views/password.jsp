<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<!doctype html>
<html lang="en"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width, initial-scale=1"><title>Change password | InternHub</title><link rel="stylesheet" href="<c:url value='/assets/styles.css'/>"><script defer src="<c:url value='/assets/password.js'/>"></script></head>
<body><%@ include file="header.jspf" %><main class="tracking-workspace">
  <h1>Change password</h1>
  <p>After changing your password, sign in again. Other open company sessions will also require a new sign-in.</p>
  <section class="tracking-section tracking-form-section">
    <c:if test="${not empty error}"><p role="alert"><c:out value="${error}"/></p></c:if>
    <form id="password-form" class="evaluation-form" method="post" action="<c:url value='/password'/>">
      <input type="hidden" name="csrf" value="<c:out value='${csrf}'/>">
      <label for="currentPassword">Current password</label>
      <input id="currentPassword" name="currentPassword" type="password" maxlength="128" required autocomplete="current-password">
      <label for="newPassword">New password</label>
      <input id="newPassword" name="newPassword" type="password" maxlength="128" required autocomplete="new-password" aria-describedby="password-help">
      <label for="confirmPassword">Confirm new password</label>
      <input id="confirmPassword" name="confirmPassword" type="password" maxlength="128" required autocomplete="new-password">
      <p id="password-help" class="hint">Passwords support up to 72 UTF-8 bytes. Accented letters and other non-ASCII characters may use more than one byte.</p>
      <button type="submit">Change password</button>
    </form>
  </section>
</main></body></html>

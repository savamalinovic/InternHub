<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<!doctype html><html lang="en"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width, initial-scale=1"><title>Sign in | InternHub</title><link rel="stylesheet" href="<c:url value='/assets/styles.css'/>"></head>
<body><header class="site-header"><div class="header-inner"><span class="brand"><span class="brand-mark">I</span> InternHub</span><span class="portal-label">Company portal</span></div></header>
<main><section class="card"><h1>Sign in to the Company portal</h1><c:if test="${param.passwordChanged eq '1'}"><p class="notice" role="status">Password changed. Sign in with your new password.</p></c:if><c:if test="${not empty error}"><p role="alert"><c:out value="${error}"/></p></c:if>
<form method="post" action="<c:url value='/login'/>"><input type="hidden" name="csrf" value="<c:out value='${csrf}'/>">
<p><label for="username">Username</label><br><input id="username" name="username" value="<c:out value='${username}'/>" maxlength="100" required autocomplete="username"></p>
<p><label for="password">Password</label><br><input id="password" name="password" type="password" maxlength="72" required autocomplete="current-password"></p><button type="submit">Sign in</button></form></section></main></body></html>

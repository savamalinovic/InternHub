<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<!doctype html><html lang="en"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width, initial-scale=1"><title>Faculty portal | InternHub</title><link rel="stylesheet" href="<c:url value='/assets/styles.css'/>"></head>
<body><header class="site-header"><div class="header-inner"><span class="brand"><span class="brand-mark">I</span> InternHub</span><span class="portal-label">Faculty portal</span></div></header>
<main><section class="intro"><p class="eyebrow">InternHub / Faculty</p><h1>Welcome, <c:out value="${username}"/>.</h1><p class="lead">Signed in as <c:out value="${role}"/>.</p>
<form method="post" action="<c:url value='/logout'/>"><input type="hidden" name="csrf" value="<c:out value='${csrf}'/>"><button type="submit">Sign out</button></form></section></main></body></html>

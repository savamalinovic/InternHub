<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<!doctype html><html lang="en"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width, initial-scale=1"><title>Company portal | InternHub</title><link rel="stylesheet" href="<c:url value='/assets/styles.css'/>"></head>
<body><%@ include file="header.jspf" %><main><section class="intro"><p class="eyebrow">InternHub / Company</p><h1>Welcome, <c:out value="${username}"/>.</h1><p class="lead">Signed in as <c:out value="${role}"/>.</p><p><a href="<c:url value='/internships'/>">Manage internships</a> · <a href="<c:url value='/practices'/>">Review practice diaries</a> · <a href="<c:url value='/password'/>">Change password</a></p>
<form method="post" action="<c:url value='/logout'/>"><input type="hidden" name="csrf" value="<c:out value='${csrf}'/>"><button type="submit">Sign out</button></form></section></main></body></html>

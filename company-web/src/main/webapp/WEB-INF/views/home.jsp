<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<!doctype html>
<html lang="en">
<head>
  <meta charset="utf-8">
  <meta name="viewport" content="width=device-width, initial-scale=1">
  <title>Company portal | InternHub</title>
  <link rel="stylesheet" href="<c:url value='/assets/styles.css'/>">
</head>
<body>
  <header class="site-header"><div class="header-inner"><a class="brand" href="<c:url value='/'/>"><span class="brand-mark">I</span> InternHub</a><span class="portal-label">Company portal</span></div></header>
  <main>
    <section class="intro"><p class="eyebrow">InternHub / Company</p><h1>Welcome to your<br><span>company portal.</span></h1><p class="lead">A shared starting point for connecting with student talent.</p></section>
    <div class="grid">
      <section class="card overview"><p class="eyebrow">Getting started</p><h2>A foundation for what comes next</h2><p>Internship opportunities and application management will be introduced in a future milestone.</p><span class="badge">Foundation milestone</span></section>
      <section class="card status"><p class="eyebrow">System status</p><h2>Platform connectivity</h2><p>Live status reported by the backend.</p><dl><div><dt>Backend</dt><dd><c:out value="${backendStatus.backend}" /></dd></div><div><dt>Database</dt><dd><c:out value="${backendStatus.database}" /></dd></div></dl></section>
    </div>
  </main>
  <footer><span>InternHub</span><span>Company portal</span></footer>
</body>
</html>

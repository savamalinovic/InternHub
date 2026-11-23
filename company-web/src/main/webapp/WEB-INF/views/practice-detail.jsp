<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<!doctype html>
<html lang="en"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width, initial-scale=1"><title>Practice diary | InternHub</title><link rel="stylesheet" href="<c:url value='/assets/styles.css'/>"></head>
<body><%@ include file="header.jspf" %><main class="tracking-workspace">
  <p><a href="<c:url value='/practices'/>">Back to practices</a></p>
  <h1><c:out value="${detail.practice.title}"/></h1>
  <p class="tracking-student"><c:out value="${detail.practice.studentFirstName}"/> <c:out value="${detail.practice.studentLastName}"/> · <c:out value="${detail.practice.indexNumber}"/></p>
  <p><c:out value="${detail.practice.companyName}"/> · <c:out value="${detail.practice.startDate}"/> – <c:out value="${detail.practice.endDate}"/></p>
  <c:if test="${saved}"><p class="notice" role="status">Evaluation saved.</p></c:if>

  <section class="tracking-section" aria-labelledby="diary-heading">
    <h2 id="diary-heading">Weekly diary</h2>
    <c:choose><c:when test="${empty entries.items}"><p>No diary entries on this page.</p></c:when><c:otherwise>
      <div class="diary-entries"><c:forEach items="${entries.items}" var="entry">
        <article class="diary-entry"><h3>Week starting <c:out value="${entry.weekStart}"/></h3><p class="preserve"><c:out value="${entry.activities}"/></p><p class="hint">Last updated: <c:out value="${entry.updatedAt}"/></p></article>
      </c:forEach></div>
    </c:otherwise></c:choose>
    <nav class="pagination" aria-label="Diary pages">
      <c:if test="${entries.page gt 0}"><c:url var="previous" value="/practices/view"><c:param name="id" value="${applicationId}"/><c:param name="entriesPage" value="${entries.page - 1}"/></c:url><a href="<c:out value='${previous}'/>">Previous entries</a></c:if>
      <span>Page <c:out value="${entries.page + 1}"/> of <c:out value="${entries.totalPages gt 0 ? entries.totalPages : 1}"/></span>
      <c:if test="${entries.page + 1 lt entries.totalPages}"><c:url var="next" value="/practices/view"><c:param name="id" value="${applicationId}"/><c:param name="entriesPage" value="${entries.page + 1}"/></c:url><a href="<c:out value='${next}'/>">Next entries</a></c:if>
    </nav>
  </section>

  <div class="tracking-evaluations">
    <section class="tracking-section" aria-labelledby="company-evaluation-heading">
      <h2 id="company-evaluation-heading">Company evaluation</h2>
      <c:choose><c:when test="${detail.companyEvaluation.revision eq 0}"><p>No company evaluation recorded.</p></c:when><c:otherwise>
        <p class="preserve"><c:out value="${detail.companyEvaluation.feedback}"/></p>
        <p>Grade: <c:choose><c:when test="${not empty detail.companyEvaluation.grade}"><strong><c:out value="${detail.companyEvaluation.grade}"/></strong></c:when><c:otherwise>Not provided</c:otherwise></c:choose></p>
        <p class="hint">Last updated: <c:out value="${detail.companyEvaluation.updatedAt}"/></p>
      </c:otherwise></c:choose>
    </section>
    <section class="tracking-section" aria-labelledby="faculty-evaluation-heading">
      <h2 id="faculty-evaluation-heading">Faculty evaluation</h2>
      <c:choose><c:when test="${detail.facultyEvaluation.revision eq 0}"><p>No faculty evaluation recorded.</p></c:when><c:otherwise>
        <c:if test="${not empty detail.facultyEvaluation.feedback}"><p class="preserve"><c:out value="${detail.facultyEvaluation.feedback}"/></p></c:if>
        <p>Grade: <strong><c:out value="${detail.facultyEvaluation.grade}"/></strong></p>
        <p class="hint">Last updated: <c:out value="${detail.facultyEvaluation.updatedAt}"/></p>
      </c:otherwise></c:choose>
    </section>
  </div>

  <section class="tracking-section tracking-form-section" aria-labelledby="evaluation-form-heading">
    <h2 id="evaluation-form-heading"><c:choose><c:when test="${facultyMode}">Record faculty evaluation</c:when><c:otherwise>Record company evaluation</c:otherwise></c:choose></h2>
    <c:if test="${not empty error}"><p role="alert"><c:out value="${error}"/></p></c:if>
    <c:if test="${stale}"><c:url var="reload" value="/practices/view"><c:param name="id" value="${applicationId}"/><c:param name="entriesPage" value="${entriesPage}"/></c:url><p><a href="<c:out value='${reload}'/>">Reload the latest evaluation</a></p></c:if>
    <form class="evaluation-form" method="post" action="<c:url value='/practices/evaluation'/>">
      <input type="hidden" name="csrf" value="<c:out value='${csrf}'/>">
      <input type="hidden" name="id" value="<c:out value='${applicationId}'/>">
      <input type="hidden" name="entriesPage" value="<c:out value='${entriesPage}'/>">
      <input type="hidden" name="revision" value="<c:out value='${form.revision}'/>">
      <label for="feedback">Feedback<c:if test="${facultyMode}"> (optional)</c:if></label>
      <textarea id="feedback" name="feedback" maxlength="5000" rows="7" aria-describedby="feedback-help" <c:if test="${not facultyMode}">required</c:if>><c:out value="${form.feedback}"/></textarea>
      <p id="feedback-help" class="hint">Up to 5,000 characters.</p>
      <label for="grade">Grade<c:if test="${not facultyMode}"> (optional)</c:if></label>
      <input id="grade" name="grade" type="number" step="1" min="<c:out value='${detail.gradeMin}'/>" max="<c:out value='${detail.gradeMax}'/>" value="<c:out value='${form.grade}'/>" aria-describedby="grade-help" <c:if test="${facultyMode}">required</c:if>>
      <p id="grade-help" class="hint">Whole numbers from <c:out value="${detail.gradeMin}"/> to <c:out value="${detail.gradeMax}"/>.</p>
      <button type="submit" <c:if test="${stale}">disabled</c:if>>Save evaluation</button>
    </form>
  </section>
</main></body></html>

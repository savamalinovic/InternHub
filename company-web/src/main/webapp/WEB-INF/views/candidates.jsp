<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<!doctype html>
<html lang="en">
<head>
  <meta charset="utf-8">
  <meta name="viewport" content="width=device-width, initial-scale=1">
  <title>Applicant CVs | InternHub</title>
  <link rel="stylesheet" href="<c:url value='/assets/styles.css'/>">
</head>
<body>
<%@ include file="header.jspf" %>
<main>
  <c:url var="back" value="/internships/view"><c:param name="id" value="${internshipId}"/></c:url>
  <p><a href="<c:out value='${back}'/>">Back to internship</a></p>
  <h1>Applicant CVs</h1>
  <p class="hint">Review each applicant's CV before deciding. Accepted and rejected decisions are final.</p>
  <c:if test="${not empty decisionMessage}">
    <c:choose>
      <c:when test="${decisionConflict}"><p role="alert"><c:out value="${decisionMessage}"/></p></c:when>
      <c:otherwise><p class="notice" role="status"><c:out value="${decisionMessage}"/></p></c:otherwise>
    </c:choose>
  </c:if>
  <c:choose>
    <c:when test="${empty listing.items}"><p>No applicants on this page.</p></c:when>
    <c:otherwise>
      <div class="table-scroll" tabindex="0" role="region" aria-label="Applicants and decisions">
        <table class="candidate-table">
          <thead><tr><th scope="col">Applicant</th><th scope="col">Status</th><th scope="col">CV</th><th scope="col">Decision</th></tr></thead>
          <tbody>
          <c:forEach items="${listing.items}" var="item">
            <tr>
              <td class="candidate-name"><c:out value="${item.firstName}"/> <c:out value="${item.lastName}"/></td>
              <td><c:out value="${item.status}"/></td>
              <td>
                <c:choose>
                  <c:when test="${item.hasCv}">
                    <c:url var="cvUrl" value="/candidates/cv"><c:param name="applicationId" value="${item.applicationId}"/></c:url>
                    <a href="<c:out value='${cvUrl}'/>">View CV</a>
                  </c:when>
                  <c:otherwise>Not available</c:otherwise>
                </c:choose>
              </td>
              <td>
                <c:choose>
                  <c:when test="${item.status eq 'PENDING'}">
                    <form class="candidate-decision" method="post" action="<c:url value='/candidates/decision'/>">
                      <input type="hidden" name="csrf" value="<c:out value='${csrf}'/>">
                      <input type="hidden" name="applicationId" value="<c:out value='${item.applicationId}'/>">
                      <input type="hidden" name="internshipId" value="<c:out value='${internshipId}'/>">
                      <input type="hidden" name="page" value="<c:out value='${listing.page}'/>">
                      <button type="submit" name="status" value="ACCEPTED" aria-label="Accept <c:out value='${item.firstName}'/> <c:out value='${item.lastName}'/>">Accept</button>
                      <button class="secondary" type="submit" name="status" value="REJECTED" aria-label="Reject <c:out value='${item.firstName}'/> <c:out value='${item.lastName}'/>">Reject</button>
                    </form>
                  </c:when>
                  <c:otherwise><span class="hint">Decision recorded</span></c:otherwise>
                </c:choose>
              </td>
            </tr>
          </c:forEach>
          </tbody>
        </table>
      </div>
    </c:otherwise>
  </c:choose>
  <nav class="pagination" aria-label="Applicant pages">
    <c:if test="${listing.page gt 0}">
      <c:url var="previous" value="/candidates"><c:param name="internshipId" value="${internshipId}"/><c:param name="page" value="${listing.page - 1}"/></c:url>
      <a href="<c:out value='${previous}'/>">Previous</a>
    </c:if>
    <span>Page <c:out value="${listing.page + 1}"/> of <c:out value="${listing.totalPages gt 0 ? listing.totalPages : 1}"/></span>
    <c:if test="${listing.page + 1 lt listing.totalPages}">
      <c:url var="next" value="/candidates"><c:param name="internshipId" value="${internshipId}"/><c:param name="page" value="${listing.page + 1}"/></c:url>
      <a href="<c:out value='${next}'/>">Next</a>
    </c:if>
  </nav>
</main>
</body>
</html>

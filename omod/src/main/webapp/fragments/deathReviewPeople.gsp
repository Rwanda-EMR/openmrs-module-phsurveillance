<%
    // Name lists for the death review committee widget (death-review.js): EMR users and people
    // without an EMR account who took part in earlier reviews.
    ui.includeJavascript("phsurveillance", "death-review.js")
    def attr = { value -> value == null ? '' : ui.escapeAttribute(value.toString()) }
%>
<datalist id="drProviders">
    <% (config.providers ?: []).each { p -> %><option value="${ attr(p.name + (p.identifier ? ' (' + p.identifier + ')' : '')) }" data-id="${ p.providerId }"></option><% } %>
</datalist>
<datalist id="drGuests">
    <% (config.externals ?: []).each { g -> %><option value="${ attr(g.name + (g.designation ? ' - ' + g.designation : '') + (g.institution ? ', ' + g.institution : '')) }" data-id="${ g.personId }" data-name="${ attr(g.name) }" data-designation="${ attr(g.designation) }" data-institution="${ attr(g.institution) }" data-phone="${ attr(g.phone) }"></option><% } %>
</datalist>

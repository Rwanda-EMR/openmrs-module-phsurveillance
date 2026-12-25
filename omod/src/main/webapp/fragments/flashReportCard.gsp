<%
    // One ward flash report as a collapsible card: summary line, values table, copy button.
    def r = config.report
    def d = config.detail
    def open = config.open ?: false
    def h = { value -> value == null ? '' : ui.escapeHtml(value.toString()) }
    def by = r.changedBy ?: r.creator
    def complete = d.filled == d.total
%>
<details class="ph-flash-card" data-search="${ ui.escapeAttribute(((r.location?.name ?: '') + ' ' + d.label).toLowerCase()) }" ${ open ? 'open="open"' : '' }>
    <summary>
        <span class="ph-flash-card-title"><strong>${ h(r.location?.name) }</strong> <span class="ph-chip">${ h(d.label) }</span></span>
        <span class="ph-flash-card-meta">${ r.shift == 'NIGHT' ? 'Night' : 'Day' } &middot; <span class="${ complete ? 'ph-flash-ok' : 'ph-flash-warn' }">${ d.filled }/${ d.total } filled</span> &middot; ${ new java.text.SimpleDateFormat('dd MMM HH:mm').format(d.savedAt) } ${ h(by?.personName?.fullName) }${ config.showHandover ? (r.batchUuid ? ' &middot; handover submitted' : ' &middot; <span class="ph-flash-warn">handover not yet submitted</span>') : '' }</span>
        <button type="button" class="ph-btn-secondary ph-flash-copy" onclick="event.preventDefault(); copyFlashText(this.closest('details').querySelector('textarea').value, this)">Copy</button>
        <a class="ph-flash-card-download" href="/${ ui.contextPath() }/module/phsurveillance/flashReportPdf.form?date=${ new java.text.SimpleDateFormat('yyyy-MM-dd').format(r.reportDate) }&amp;reportId=${ r.id }" download onclick="event.stopPropagation()" title="This ward's flash report only, as PDF">&#8595; PDF</a>
    </summary>
    <table class="ph-table ph-compact-table ph-flash-values">
        <tbody>
        <% d.rows.each { row -> %>
            <tr><th scope="row">${ h(row[0]) }</th><td class="${ row[1] == '__' ? 'ph-flash-empty' : '' }">${ h(row[1]) }</td></tr>
        <% } %>
        </tbody>
    </table>
    <textarea class="ph-flash-hidden-text" readonly="readonly" aria-hidden="true" tabindex="-1">${ h(d.text) }</textarea>
</details>

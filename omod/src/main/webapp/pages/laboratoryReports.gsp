<%
    ui.decorateWith("appui", "standardEmrPage")
    ui.includeCss("patienthandover", "patienthandover.css")
    def h = { value -> value == null ? '' : ui.escapeHtml(value.toString()) }
    def attr = { value -> value == null ? '' : ui.escapeAttribute(value.toString()) }
    def base = [report: report, from: from, to: to]
    if (wardId) base.wardId = wardId
    def link = { changes -> ui.pageLink('patienthandover', 'laboratoryReports', base + changes) }
    def groups = catalog.groupBy { it[1] }
    def isNum = { c -> c != null && c.toString().isNumber() }
        def query = "?report=" + ui.urlEncode(report) + "&from=" + ui.urlEncode(from) + "&to=" + ui.urlEncode(to) + (wardId ? "&wardId=" + wardId : "")
    def exportBase = "/" + ui.contextPath() + "/module/patienthandover/labReport"
%>
<script type="text/javascript">
    var breadcrumbs = [
        { icon: "icon-home", link: '/' + OPENMRS_CONTEXT_PATH + '/index.htm' },
        { label: "Laboratory Reports" }
    ];
</script>

<div class="ph-page">
    ${ ui.includeFragment("patienthandover", "handoverNavigation", [ activeTab: "laboratoryReports" ]) }
    <h2>Laboratory Reports</h2>

    <% if (hospital == null) { %>
        <div class="ph-alert ph-alert-error">Select a login location first.</div>
    <% } else { %>
    <div class="ph-lab-layout">
        <nav class="ph-card ph-lab-catalog" aria-label="Reports">
            <% groups.each { group, entries -> %>
                <details class="ph-lab-group" ${ entries.any { it[0] == report } ? 'open="open"' : '' }>
                    <summary>${ h(group) }</summary>
                    <ul>
                        <% entries.each { e -> %>
                            <li class="${ e[0] == report ? 'active' : '' }"><a href="${ link([report: e[0]]) }" ${ e[0] == report ? 'aria-current="page"' : '' }>${ h(e[2]) }</a></li>
                        <% } %>
                    </ul>
                </details>
            <% } %>
        </nav>

        <section class="ph-lab-main">
            <form method="get" class="ph-lab-filters">
                <input type="hidden" name="report" value="${ attr(report) }"/>
                <span class="ph-lab-periods">
                    <a class="${ period == 'today' ? 'is-active' : '' }" href="${ link([period: 'today']) }">Today</a>
                    <a class="${ period == 'week' ? 'is-active' : '' }" href="${ link([period: 'week']) }">This week</a>
                    <a class="${ period == 'month' ? 'is-active' : '' }" href="${ link([period: 'month']) }">This month</a>
                </span>
                <label class="ph-field"><span>From</span><input type="date" name="from" value="${ attr(from) }"/></label>
                <label class="ph-field"><span>To</span><input type="date" name="to" value="${ attr(to) }"/></label>
                <label class="ph-field"><span>Ward / service</span>
                    <select name="wardId">
                        <option value="">Whole hospital</option>
                        <% wards.each { w -> %><option value="${ w.locationId }" ${ wardId == w.locationId ? 'selected="selected"' : '' }>${ h(w.name) }</option><% } %>
                    </select>
                </label>
                <button type="submit" class="ph-lab-apply">Show report</button>
                <% if (canExport && table != null && !table.rows.isEmpty()) { %><span class="ph-lab-exports"><a class="ph-lab-action" href="${ exportBase }Csv.form${ query }" download>&#8595; CSV</a><a class="ph-lab-action" href="${ exportBase }Pdf.form${ query }" download>&#8595; PDF</a></span><% } %>
            </form>
            <% if (rangeNote) { %><div class="ph-alert ph-alert-warning">${ h(rangeNote) }</div><% } %>

            <section class="ph-card">
                <div class="ph-section-header">
                    <div>
                        <h3 class="ph-section-title">${ h(table.title) }</h3>
                        <span class="ph-hint">${ h(table.description) }</span>
                    </div>
                    <span class="ph-lab-meta"><span class="ph-chip">${ h(from) }${ from != to ? ' &ndash; ' + h(to) : '' }</span> <span class="ph-chip ph-chip-muted">${ table.rows.size() + table.hiddenRows } row${ table.rows.size() + table.hiddenRows == 1 ? '' : 's' }</span></span>
                </div>
                <% if (table.note) { %><p class="ph-lab-note">${ h(table.note) }</p><% } %>
                <% if (targetMessage) { %><div class="ph-alert ph-alert-success">${ h(targetMessage) }</div><% } %>
                <% if (targetError) { %><div class="ph-alert ph-alert-error">${ h(targetError) }</div><% } %>
                <% if (tatTests) { %>
                    <form method="post" action="${ ui.pageLink('patienthandover', 'labTatTargets') }" class="ph-tat-report-targets">
                        <input type="hidden" name="returnQuery" value="${ attr(query.substring(1)) }"/>
                        <div class="ph-tat-report-head">
                            <h4>Target per test</h4>
                            <span class="ph-hint">Each test has its own target, in minutes or hours. Leave a box blank to use the default (${ h(defaultTarget) })<% if (!canManage) { %>; changing targets needs the <em>Patient Handover: Manage</em> privilege<% } %>. <a href="${ ui.pageLink('patienthandover', 'labTatTargets') }">All tests and the default</a></span>
                        </div>
                        <div class="ph-table-scroll">
                            <table class="ph-table ph-compact-table ph-lab-table ph-tat-table">
                                <thead><tr><th>Test</th><th>Samples with lab code</th><th>Avg order &rarr; received</th><th>Avg TAT</th><th>Median TAT</th><th>% within target</th><th>Target TAT</th></tr></thead>
                                <tbody>
                                <% tatTests.each { t -> %>
                                    <tr>
                                        <td>${ h(t.name) }</td>
                                        <td class="ph-num">${ t.samples }</td>
                                        <td class="ph-num">${ t.averageWait }</td>
                                        <td class="ph-num">${ t.averageTat }</td>
                                        <td class="ph-num">${ t.medianTat }</td>
                                        <td class="ph-num">${ t.withinPercent }</td>
                                        <td><span class="ph-tat-inline"><input type="number" class="ph-tat-num" name="target_${ t.conceptId }" value="${ t.ownTarget ? attr(t.targetValue) : '' }" placeholder="${ attr(defaultTarget) }" min="0.01" step="any" aria-label="Target for ${ attr(t.name) }" ${ canManage ? '' : 'disabled="disabled"' }/><select class="ph-tat-unit" name="unit_${ t.conceptId }" ${ canManage ? '' : 'disabled="disabled"' }><option value="min" ${ t.ownTarget && t.targetUnit == 'min' ? 'selected="selected"' : '' }>min</option><option value="h" ${ t.ownTarget && t.targetUnit == 'min' ? '' : 'selected="selected"' }>h</option></select></span></td>
                                    </tr>
                                <% } %>
                                </tbody>
                            </table>
                        </div>
                        <% if (canManage) { %><button type="submit" class="ph-lab-apply">Save targets</button><% } %>
                    </form>
                    <h4 class="ph-tat-samples-title">Samples: ordered, received and result times</h4>
                <% } %>
                <% if (table.rows.isEmpty()) { %>
                    <p>Nothing to show for this period.</p>
                <% } else { %>
                    <div class="ph-table-scroll">
                        <table class="ph-table ph-compact-table ph-lab-table">
                            <thead><tr><% table.columns.each { c -> %><th>${ h(c) }</th><% } %></tr></thead>
                            <tbody>
                            <% table.rows.each { row -> %><tr><% row.each { cell -> %><td class="${ isNum(cell) ? 'ph-num' : '' }">${ h(cell) }</td><% } %></tr><% } %>
                            </tbody>
                            <% if (table.total) { %><tfoot><tr><% table.total.each { cell -> %><th class="${ isNum(cell) ? 'ph-num' : '' }">${ h(cell) }</th><% } %></tr></tfoot><% } %>
                        </table>
                    </div>
                    <% if (table.hiddenRows > 0) { %><p class="ph-hint">${ table.hiddenRows } more row(s) not shown. Narrow the period or ward, or download the CSV for all rows.</p><% } %>
                <% } %>
            </section>
        </section>
    </div>
    <% } %>
</div>

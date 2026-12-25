<%
    ui.decorateWith("appui", "standardEmrPage")
    ui.includeCss("phsurveillance", "phsurveillance.css")
    ui.includeJavascript("phsurveillance", "flash-report.js")
    def h = { value -> value == null ? '' : ui.escapeHtml(value.toString()) }
    def attr = { value -> value == null ? '' : ui.escapeAttribute(value.toString()) }
    def hospital = scope == 'HOSPITAL'
    def exportQuery = "?date=" + ui.urlEncode(date) + "&shift=" + ui.urlEncode(shift) + "&scope=" + (hospital ? 'HOSPITAL' : 'WARD')
    def exportBase = "/" + ui.contextPath() + "/module/phsurveillance/flashReport"
%>
<script type="text/javascript">
    var breadcrumbs = [
        { icon: "icon-home", link: '/' + OPENMRS_CONTEXT_PATH + '/index.htm' },
        { label: "Daily Flash Report" }
    ];
</script>

<div class="ph-page">
    ${ ui.includeFragment("phsurveillance", "handoverNavigation", [ activeTab: "flash" ]) }
    <h2>Daily Hospital Flash Report</h2>
    <p class="ph-location-card">${ hospital ? 'Whole hospital' : 'Ward: <strong>' + h(currentLocation?.name ?: '-') + '</strong> (and its sub-locations)' }</p>

    <form method="get" class="ph-filter-bar ph-report-filters">
        <label>Date <input type="date" name="date" value="${ attr(date) }"/></label>
        <label>Shift
            <select name="shift">
                <option value="LATEST" ${ shift == 'LATEST' ? 'selected="selected"' : '' }>Latest of each ward</option>
                <option value="DAY" ${ shift == 'DAY' ? 'selected="selected"' : '' }>Day</option>
                <option value="NIGHT" ${ shift == 'NIGHT' ? 'selected="selected"' : '' }>Night</option>
            </select>
        </label>
        <% if (canSeeHospital) { %>
        <label>Show
            <select name="scope">
                <option value="WARD" ${ !hospital ? 'selected="selected"' : '' }>My ward</option>
                <option value="HOSPITAL" ${ hospital ? 'selected="selected"' : '' }>Whole hospital</option>
            </select>
        </label>
        <% } %>
        <button type="submit">Show report</button>
    </form>

    <section class="ph-card">
        <div class="ph-section-header">
            <h3 class="ph-section-title">Reports <span class="ph-chip">${ reports.size() } ward${ reports.size() == 1 ? '' : 's' }</span></h3>
            <div class="ph-table-toolbar">
                <% if (reports.size() > 3) { %>
                    <input type="search" placeholder="Filter wards" oninput="filterFlashCards(this.value)" aria-label="Filter wards"/>
                    <button type="button" class="ph-btn-ghost" onclick="toggleAllFlashCards(true)">Expand all</button>
                    <button type="button" class="ph-btn-ghost" onclick="toggleAllFlashCards(false)">Collapse all</button>
                <% } %>
                <% if (!reports.isEmpty()) { %>
                    <span class="ph-flash-downloads">
                        <a class="ph-btn-secondary" href="${ exportBase }Pdf.form${ exportQuery }" download title="The flash report only, as PDF">&#8595; PDF</a>
                        <a class="ph-btn-secondary" href="${ exportBase }Csv.form${ exportQuery }" download title="The flash report only, for Excel">&#8595; Excel (CSV)</a>
                    </span>
                    <button type="button" class="ph-btn-primary" onclick="copyFlashText(document.getElementById('flashReportText').value, this)">${ hospital ? 'Copy whole hospital report' : 'Copy report' }</button>
                <% } %>
            </div>
        </div>

        <% if (reports.isEmpty()) { %>
            <p>No flash report saved for this date${ hospital ? '' : ' at this ward' } yet. Wards fill it from <em>Make Patient Handover</em> with <em>Fill flash report</em>.</p>
        <% } else { %>
            <div class="ph-flash-cards">
            <% reports.each { r -> %>
                ${ ui.includeFragment("phsurveillance", "flashReportCard", [report: r, detail: details[r.id], open: false, showHandover: true]) }
            <% } %>
            </div>
        <% } %>

        <% if (!missing.isEmpty()) { %>
            <p class="ph-hint"><strong>Not submitted:</strong> ${ h(missing.join(', ')) }</p>
        <% } %>

        <details class="ph-flash-preview">
            <summary>Preview the text that will be copied</summary>
            <textarea id="flashReportText" class="ph-flash-text" readonly="readonly">${ h(reportText) }</textarea>
        </details>
    </section>
</div>

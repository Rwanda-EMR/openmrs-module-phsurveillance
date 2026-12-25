<%
    ui.decorateWith("appui", "standardEmrPage")
    ui.includeCss("phsurveillance", "phsurveillance.css")
    ui.includeJavascript("phsurveillance", "lab-dashboard.js")
    def h = { value -> value == null ? '' : ui.escapeHtml(value.toString()) }
    def attr = { value -> value == null ? '' : ui.escapeAttribute(value.toString()) }
    def base = [from: from, to: to]
    if (wardId) base.wardId = wardId
    def link = { changes -> ui.pageLink('phsurveillance', 'laboratoryDashboard', base + changes) }
    def reportLink = { code -> ui.pageLink('phsurveillance', 'laboratoryReports', [report: code, from: from, to: to] + (wardId ? [wardId: wardId] : [:])) }
    def tableView = { title, headers, rows ->
        def out = new StringBuilder('<details class="ph-viz-table"><summary>Show as table</summary><table class="ph-table ph-compact-table"><thead><tr>')
        headers.each { out << '<th>' << h(it) << '</th>' }
        out << '</tr></thead><tbody>'
        rows.each { r -> out << '<tr>'; r.each { c -> out << '<td>' << h(c instanceof Double ? String.format(java.util.Locale.ENGLISH, '%.1f', c) : c) << '</td>' }; out << '</tr>' }
        out << '</tbody></table></details>'
        out.toString()
    }
%>
<script type="text/javascript">
    var breadcrumbs = [
        { icon: "icon-home", link: '/' + OPENMRS_CONTEXT_PATH + '/index.htm' },
        { label: "Laboratory Data" }
    ];
</script>

<div class="ph-page ph-lab-dash">
    ${ ui.includeFragment("phsurveillance", "handoverNavigation", [ activeTab: "laboratoryDashboard", section: "labData" ]) }
    <div class="ph-lab-dash-head">
        <h2>Laboratory Dashboard</h2>
        <span class="ph-hint">${ h(wardName) } &middot; ${ h(from) }${ from != to ? ' to ' + h(to) : '' }</span>
    </div>

    <% if (hospital == null) { %>
        <div class="ph-alert ph-alert-error">Select a login location first.</div>
    <% } else { %>
    <form method="get" class="ph-lab-filters">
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
        <button type="submit" class="ph-lab-apply">Show</button>
        <span class="ph-lab-exports"><a class="ph-lab-action" href="${ reportLink('volumeTest') }">Detailed reports &rarr;</a></span>
    </form>
    <% if (rangeNote) { %><div class="ph-alert ph-alert-warning">${ h(rangeNote) }</div><% } %>

    <section class="ph-kpis" aria-label="Summary">
        <a class="ph-kpi" href="${ reportLink('volumeTest') }"><span class="ph-kpi-label">Tests requested</span><span class="ph-kpi-value">${ d.requested }</span><span class="ph-kpi-sub">${ d.cancelled } cancelled</span></a>
        <a class="ph-kpi" href="${ reportLink('answered') }"><span class="ph-kpi-label">Tests answered</span><span class="ph-kpi-value">${ d.answered }</span><span class="ph-kpi-sub">${ d.answeredRate }% of active requests</span></a>
        <a class="ph-kpi ${ d.pendingLate > 0 ? 'is-warn' : '' }" href="${ reportLink('unanswered') }"><span class="ph-kpi-label">Pending (unanswered)</span><span class="ph-kpi-value">${ d.pending }</span><span class="ph-kpi-sub">${ d.pendingLate > 0 ? '&#9888; ' + d.pendingLate + ' past their test&#39;s target' : 'none past their target' }${ d.pendingNotReceived > 0 ? ' &middot; ' + d.pendingNotReceived + ' sample' + (d.pendingNotReceived == 1 ? '' : 's') + ' not received' : '' }</span></a>
        <a class="ph-kpi" href="${ reportLink('tat') }"><span class="ph-kpi-label">Average TAT</span><span class="ph-kpi-value">${ d.averageTat }</span><span class="ph-kpi-sub">median ${ d.medianTat } &middot; ${ d.withinTarget }% within target</span></a>
        <a class="ph-kpi" href="${ reportLink('positive') }"><span class="ph-kpi-label">Positive results</span><span class="ph-kpi-value">${ d.positive }</span><span class="ph-kpi-sub">positivity ${ d.positivityRate }%</span></a>
        <a class="ph-kpi" href="${ reportLink('negative') }"><span class="ph-kpi-label">Negative results</span><span class="ph-kpi-value">${ d.negative }</span><span class="ph-kpi-sub">of ${ d.positive + d.negative } positive/negative tests</span></a>
        <a class="ph-kpi" href="${ reportLink('positive') }"><span class="ph-kpi-label">Malaria tested / positive</span><span class="ph-kpi-value">${ d.malariaTested } <small>/</small> ${ d.malariaPositive }</span><span class="ph-kpi-sub">positivity ${ d.malariaPositivity }% &middot; RDT + thick/thin smear</span></a>
        <div class="ph-kpi ${ d.critical > 0 ? 'is-critical' : '' }"><span class="ph-kpi-label">Critical values reported</span><span class="ph-kpi-value">${ d.critical }</span><span class="ph-kpi-sub">${ d.critical > 0 ? '&#9888; beyond critical limits' : 'beyond critical limits' }</span></div>
        <a class="ph-kpi" href="${ reportLink('abnormal') }"><span class="ph-kpi-label">Abnormal results</span><span class="ph-kpi-value">${ d.abnormal }</span><span class="ph-kpi-sub">outside normal range</span></a>
    </section>

    <details class="ph-kpi-missing">
        <summary>Not recorded yet: rejected samples, tests not done (stock-out), blood units available, transfusions done</summary>
        <p>These numbers are not stored anywhere in the system today, so they cannot be counted. They need a small entry step in the laboratory workflow (sample rejection, "not done: stock-out") and blood bank stock / transfusion records.</p>
    </details>

    <div class="ph-viz-grid">
        <section class="ph-card ph-viz-card ph-viz-wide">
            <h3 class="ph-viz-title">Tests per day</h3>
            <p class="ph-viz-legend"><span class="ph-viz-key" style="--key:#2a78d6"></span>Requested <span class="ph-viz-key" style="--key:#eb6834"></span>Answered</p>
            <div id="chartTrend" class="ph-viz" data-label="Tests requested and answered per day"></div>
            ${ tableView('Tests per day', ['Day', 'Requested', 'Answered'], d.daily) }
        </section>

        <section class="ph-card ph-viz-card">
            <h3 class="ph-viz-title">Status of requests</h3>
            <p class="ph-viz-legend"><span class="ph-viz-key" style="--key:#2a78d6"></span>Answered ${ d.answered } <span class="ph-viz-key" style="--key:#eb6834"></span>Pending ${ d.pending } <span class="ph-viz-key" style="--key:#1baf7a"></span>Cancelled ${ d.cancelled }</p>
            <div id="chartStatus" class="ph-viz" data-label="Answered, pending and cancelled requests"></div>
            <h3 class="ph-viz-title ph-viz-sub">Pending tests against their target TAT</h3>
            <p class="ph-hint">Each pending test is compared with its own test&#39;s target, counted from the lab code.</p>
            <div id="chartAge" class="ph-viz" data-label="Pending tests against their target TAT"></div>
            ${ tableView('Pending against target', ['Status', 'Pending tests'], [['Sample not received', d.pendingAge[0]], ['In the lab, within target', d.pendingAge[1]], ['Past target', d.pendingAge[2]], ['Past twice the target', d.pendingAge[3]]]) }
        </section>

        <section class="ph-card ph-viz-card">
            <h3 class="ph-viz-title">Most requested tests</h3>
            <div id="chartTests" class="ph-viz" data-label="Most requested tests"></div>
            ${ tableView('Most requested tests', ['Test', 'Requested', 'Answered', 'Pending'], d.topTests) }
        </section>

        <section class="ph-card ph-viz-card">
            <h3 class="ph-viz-title">Tests by ward / service</h3>
            <div id="chartWard" class="ph-viz" data-label="Tests by ward"></div>
            ${ tableView('Tests by ward', ['Ward / service', 'Tests'], d.byWard) }
        </section>

        <section class="ph-card ph-viz-card">
            <h3 class="ph-viz-title">Tests by lab department</h3>
            <div id="chartDepartment" class="ph-viz" data-label="Tests by lab department"></div>
            ${ tableView('Tests by lab department', ['Department', 'Tests'], d.byDepartment) }
        </section>

        <section class="ph-card ph-viz-card">
            <h3 class="ph-viz-title">Results within target TAT</h3>
            <p class="ph-hint">Most requested tests; TAT from lab code to result, each test against its own target (${ d.targetHours } if none set). <a href="${ ui.pageLink('phsurveillance', 'labTatTargets') }">Set targets</a></p>
            <div id="chartTat" class="ph-meters"></div>
            ${ tableView('TAT', ['Test', 'Answered', 'Average TAT', 'Target', '% within target'], d.tatByTestView) }
        </section>

        <section class="ph-card ph-viz-card">
            <h3 class="ph-viz-title">Requests by hour of day</h3>
            <div id="chartHourly" class="ph-viz" data-label="Requests by hour of day"></div>
            ${ tableView('Requests by hour', ['Hour', 'Requests'], (0..23).collect { [String.format('%02d:00', it), d.hourly[it]] }) }
        </section>
    </div>
    <script type="text/javascript">phLabDashboard(${ chartJson });</script>
    <% } %>
</div>

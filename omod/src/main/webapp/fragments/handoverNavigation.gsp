<%
    // Module navigation as a collapsible sidebar on the left. Hidden by default (slim rail); the
    // Menu button opens it and choosing a link closes it again. On small screens it is a drawer.
    def activeTab = config.activeTab ?: "dashboard"
    // Laboratory Data (its own Home app) has its own menu: dashboard, reports and TAT only.
    def labData = config.section == 'labData'
    // Laboratory Data has few links: shown as a bar above the page, no side menu.
    def labLinks = [
            [tab: 'laboratoryDashboard', page: 'laboratoryDashboard', label: 'Dashboard'],
            [tab: 'laboratoryReports', page: 'laboratoryReports', label: 'Laboratory Reports'],
            [tab: 'laboratoryPatient', page: 'laboratoryReports', params: [report: 'patientOrders'], label: 'Patient lab report'],
            [tab: 'laboratoryAnswers', page: 'laboratoryReports', params: [report: 'testAnswers'], label: 'Answers by test'],
            [tab: 'laboratoryTat', page: 'laboratoryReports', params: [report: 'tat'], label: 'Laboratory TAT'],
            [tab: 'labTatTargets', page: 'labTatTargets', label: 'TAT Targets']]
    // Death Review (its own Home app) has its own bar too: Under 5 or Maternal.
    def deathReview = config.section == 'deathReview'
    def deathType = config.reviewType == 'MATERNAL' ? 'MATERNAL' : 'CHILD'
    def deathLinks = [
            [tab: 'todo', page: 'deathReviews', params: [tab: 'todo', type: deathType], label: 'Deaths to review'],
            [tab: 'open', page: 'deathReviews', params: [tab: 'open', type: deathType], label: 'In progress'],
            [tab: 'mine', page: 'deathReviews', params: [tab: 'mine', type: deathType], label: 'Awaiting my signature'],
            [tab: 'done', page: 'deathReviews', params: [tab: 'done', type: deathType], label: 'Completed']]
    if (deathReview) labData = false
    def groups = (labData || deathReview) ? [] : [
        [key: 'patient', title: 'Patient handover', links: [
            [tab: 'dashboard', page: 'handoverDashboard', label: ui.message('phsurveillance.dashboard.title')],
            [tab: 'make', page: 'locationHandover', label: ui.message('phsurveillance.make.title')],
            [tab: 'saved', page: 'savedHandovers', label: ui.message('phsurveillance.saved.title')],
            [tab: 'flash', page: 'flashReport', label: 'Daily Flash Report'],
            [tab: 'audit', page: 'handoverReport', label: ui.message('phsurveillance.audit.title')]]],
        [key: 'pharmacy', title: 'Pharmacy', links: [
            [tab: 'pharmacy', page: 'pharmacyHandover', label: 'Pharmacy Handover'],
            [tab: 'pharmacyReport', page: 'pharmacyHandoverReport', label: 'Saved Pharmacy Handovers']]],
        [key: 'trolley', title: 'Emergency trolley', links: [
            [tab: 'trolley', page: 'emergencyTrolley', label: 'Make Emergency Trolley Handover'],
            [tab: 'trolleyItems', page: 'emergencyTrolleyItems', label: 'Emergency Trolley Items'],
            [tab: 'trolleyReport', page: 'emergencyTrolleyReport', label: 'Trolley Report']]],
        [key: 'equipment', title: 'Equipment', links: [
            [tab: 'equipment', page: 'equipmentHandover', label: 'Equipment Handover'],
            [tab: 'equipmentItems', page: 'equipmentItems', label: 'Equipment Items'],
            [tab: 'equipmentReport', page: 'equipmentHandoverReport', label: 'Equipment Report']]],
        [key: 'laboratory', title: 'Laboratory', links: [
            [tab: 'laboratory', page: 'laboratoryHandover', label: 'Laboratory Handover'],
            [tab: 'laboratoryReport', page: 'laboratoryHandoverReport', label: 'Laboratory Handover Report']]]
    ]
    // Administration: module administrators, plus Form Workspaces for users who may manage them.
    def adminLinks = []
    if (!labData && org.openmrs.api.context.Context.hasPrivilege('PH Surveillance: Administer')) {
        adminLinks << [tab: 'admin', page: 'handoverAdmin', label: 'Handover Administration']
        adminLinks << [tab: 'flashTemplates', page: 'flashTemplates', label: 'Flash Report Templates']
    }
    if (!labData && org.openmrs.api.context.Context.hasPrivilege('PH Surveillance: Manage Form Workspaces'))
        adminLinks << [tab: 'formWorkspaces', page: 'formWorkspaces', label: 'Form Workspaces']
    if (adminLinks)
        groups << [key: 'admin', title: 'Administration', links: adminLinks]
    def activeLabel = groups.collectMany { it.links }.find { it.tab == activeTab }?.label ?: 'Menu'
%>
<% if (deathReview) { %>
<nav class="ph-labnav ph-drnav ph-drnav-${ deathType == 'MATERNAL' ? 'maternal' : 'child' }" aria-label="${ deathType == 'MATERNAL' ? 'Maternal Death Review' : 'Under 5 Death Review' }">
    <span class="ph-labnav-title">${ deathType == 'MATERNAL' ? '&#129328; Maternal Death Review <small>MPCDSR</small>' : '&#128118; Under 5 Death Review <small>MPCDSR</small>' }</span>
    <% deathLinks.each { l -> %><a href="${ ui.pageLink('phsurveillance', l.page, (l.params ?: [:]) + (config.period ?: [:])) }" class="${ l.tab == activeTab ? 'is-active' : '' }" ${ l.tab == activeTab ? 'aria-current="page"' : '' }>${ ui.escapeHtml(l.label) }<% if (config.counts) { def n = config.counts[deathLinks.indexOf(l)]; if (n) { %> <span class="ph-drnav-count${ l.tab == 'mine' ? ' is-mine' : '' }">${ n }</span><% } } %></a><% } %>
    <a class="ph-drnav-other" href="${ ui.pageLink('phsurveillance', 'deathReviews', [type: deathType == 'MATERNAL' ? 'CHILD' : 'MATERNAL']) }" title="Open the other death reviews">${ deathType == 'MATERNAL' ? 'Under 5 reviews &rarr;' : 'Maternal reviews &rarr;' }</a>
</nav>
<% } else if (labData) { %>
<nav class="ph-labnav" aria-label="Laboratory Data">
    <span class="ph-labnav-title">&#128300; Laboratory Data</span>
    <% labLinks.each { l -> %><a href="${ ui.pageLink('phsurveillance', l.page, l.params ?: [:]) }" class="${ l.tab == activeTab ? 'is-active' : '' }" ${ l.tab == activeTab ? 'aria-current="page"' : '' }>${ ui.escapeHtml(l.label) }</a><% } %>
</nav>
<% } else { %>
<aside id="phSideNav" class="ph-navigation ph-sidenav" aria-label="Handover menu">
    <div class="ph-sidenav-head">
        <button type="button" class="ph-sidenav-toggle" onclick="phToggleSideNav()" aria-controls="phSideNavBody" aria-expanded="true" title="Show or hide the menu">
            <span class="ph-sidenav-burger" aria-hidden="true"><span></span><span></span><span></span></span>
            <span class="ph-sidenav-head-label">Menu</span>
        </button>
    </div>
    <nav id="phSideNavBody" class="ph-sidenav-body">
        <% groups.each { g ->
            def hasActive = g.links.any { it.tab == activeTab }
        %>
            <details class="ph-sidenav-group" data-group="${ g.key }" ${ hasActive ? 'open="open"' : '' }>
                <summary>${ ui.escapeHtml(g.title) }</summary>
                <ul>
                    <% g.links.each { l -> %>
                        <li class="${ l.tab == activeTab ? 'active' : '' }"><a href="${ ui.pageLink('phsurveillance', l.page, l.params ?: [:]) }" ${ l.tab == activeTab ? 'aria-current="page"' : '' }>${ ui.escapeHtml(l.label) }</a></li>
                    <% } %>
                </ul>
            </details>
        <% } %>
    </nav>
</aside>
<div id="phSideNavBackdrop" class="ph-sidenav-backdrop" onclick="phToggleSideNav(false)"></div>
<button type="button" class="ph-sidenav-mobile-open" onclick="phToggleSideNav(true)">&#9776; ${ ui.escapeHtml(activeLabel) }</button>
<script type="text/javascript">
(function () {
    var KEY = 'phsurveillanceSideNav';
    var body = document.body;
    var nav = document.getElementById('phSideNav');
    function apply(open) {
        body.classList.add('ph-has-sidenav');
        body.classList.toggle('ph-sidenav-open', open);
        nav.querySelector('.ph-sidenav-toggle').setAttribute('aria-expanded', open ? 'true' : 'false');
    }
    window.phToggleSideNav = function (open) {
        if (open === undefined) open = !body.classList.contains('ph-sidenav-open');
        apply(open);
    };
    // Choosing a page closes the menu.
    var links = nav.querySelectorAll('a');
    for (var l = 0; l < links.length; l++) links[l].addEventListener('click', function () { apply(false); });
    // Escape or a click outside closes it too.
    document.addEventListener('keydown', function (e) { if (e.key === 'Escape') apply(false); });
    document.addEventListener('click', function (e) {
        if (body.classList.contains('ph-sidenav-open') && !nav.contains(e.target)
                && !(e.target.closest && e.target.closest('.ph-sidenav-mobile-open'))) apply(false);
    });
    // Keep the panel below the EMR header while it is on screen.
    function place() {
        var header = document.querySelector('header');
        var top = header ? Math.max(8, header.getBoundingClientRect().bottom + 8) : 8;
        nav.style.top = top + 'px';
    }
    // Remember which groups were opened by hand.
    var groups = nav.querySelectorAll('.ph-sidenav-group');
    var openGroups = null;
    try { openGroups = JSON.parse(localStorage.getItem(KEY + 'Groups') || 'null'); } catch (e) {}
    for (var i = 0; i < groups.length; i++) {
        if (openGroups && openGroups.indexOf(groups[i].getAttribute('data-group')) >= 0) groups[i].open = true;
        groups[i].addEventListener('toggle', function () {
            var keys = [];
            for (var j = 0; j < groups.length; j++) if (groups[j].open) keys.push(groups[j].getAttribute('data-group'));
            try { localStorage.setItem(KEY + 'Groups', JSON.stringify(keys)); } catch (e) {}
        });
    }
    apply(false);
    place();
    window.addEventListener('scroll', place, { passive: true });
    window.addEventListener('resize', place);
})();
</script>
<% } %>

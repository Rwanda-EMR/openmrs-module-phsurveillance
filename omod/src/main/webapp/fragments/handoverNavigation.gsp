<%
    // Module navigation as a collapsible sidebar on the left. Hidden by default (slim rail); the
    // Menu button opens it and choosing a link closes it again. On small screens it is a drawer.
    def activeTab = config.activeTab ?: "dashboard"
    def groups = [
        [key: 'patient', title: 'Patient handover', links: [
            [tab: 'dashboard', page: 'handoverDashboard', label: ui.message('patienthandover.dashboard.title')],
            [tab: 'make', page: 'locationHandover', label: ui.message('patienthandover.make.title')],
            [tab: 'saved', page: 'savedHandovers', label: ui.message('patienthandover.saved.title')],
            [tab: 'flash', page: 'flashReport', label: 'Daily Flash Report'],
            [tab: 'audit', page: 'handoverReport', label: ui.message('patienthandover.audit.title')]]],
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
            [tab: 'laboratoryReport', page: 'laboratoryHandoverReport', label: 'Laboratory Handover Report'],
            [tab: 'laboratoryDashboard', page: 'laboratoryDashboard', label: 'Laboratory Dashboard'],
            [tab: 'laboratoryReports', page: 'laboratoryReports', label: 'Laboratory Reports'],
            [tab: 'labTatTargets', page: 'labTatTargets', label: 'Lab TAT Targets']]]
    ]
    // Administration is only shown to module administrators.
    if (org.openmrs.api.context.Context.hasPrivilege('Patient Handover: Administer')) {
        groups << [key: 'admin', title: 'Administration', links: [
            [tab: 'admin', page: 'handoverAdmin', label: 'Handover Administration']]]
    }
    def activeLabel = groups.collectMany { it.links }.find { it.tab == activeTab }?.label ?: 'Menu'
%>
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
                        <li class="${ l.tab == activeTab ? 'active' : '' }"><a href="${ ui.pageLink('patienthandover', l.page) }" ${ l.tab == activeTab ? 'aria-current="page"' : '' }>${ ui.escapeHtml(l.label) }</a></li>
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
    var KEY = 'patienthandoverSideNav';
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

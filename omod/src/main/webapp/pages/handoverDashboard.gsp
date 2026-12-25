<%
    ui.decorateWith("appui", "standardEmrPage")
    ui.includeCss("phsurveillance", "phsurveillance.css")
    def esc = { v -> ui.escapeHtml(v == null ? '' : v.toString()) }
    def fmt = { d -> d == null ? '-' : new java.text.SimpleDateFormat('dd MMM yyyy, HH:mm', java.util.Locale.ENGLISH).format(d) }
    def ageText = { h -> h == null ? '-' : (h >= 24 ? ((long) (h / 24)) + ' d ' + ((long) (h % 24)) + ' h' : h + ' h') }
    def currentLocation = sessionContext.sessionLocation
    def userName = org.openmrs.api.context.Context.getAuthenticatedUser()?.personName?.givenName
    def hour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
    def greeting = hour < 12 ? 'Good morning' : (hour < 18 ? 'Good afternoon' : 'Good evening')
    def completedDraftStorageKey = session.getAttribute("completedDraftStorageKey", String.class)
    if (completedDraftStorageKey != null) session.setAttribute("completedDraftStorageKey", null)
    def dashboardMessage = session.getAttribute("dashboardMessage", String.class)
    if (dashboardMessage != null) session.setAttribute("dashboardMessage", null)
    def sessionError = session.getAttribute("dashboardError", String.class)
    if (sessionError != null) session.setAttribute("dashboardError", null)
    def filtered = (fromDate || toDate || careSetting != 'ALL' || shift != 'ALL' || status != 'PENDING' || assignedToMe)
    def statusLink = { s, extra = [:] -> ui.pageLink('phsurveillance', 'handoverDashboard', [status: s, careSetting: careSetting, shift: shift, fromDate: fromDate ?: '', toDate: toDate ?: ''] + extra) }
%>
<script type="text/javascript">
    var breadcrumbs = [
        { icon: "icon-home", link: '/' + OPENMRS_CONTEXT_PATH + '/index.htm' },
        { label: "${ ui.message("phsurveillance.dashboard.title") }" }
    ];
</script>
<% if (completedDraftStorageKey != null) { %>
<script type="text/javascript">
    try { window.localStorage.removeItem('${ completedDraftStorageKey }'); } catch (e) {}
    try { window.sessionStorage.removeItem('${ completedDraftStorageKey }'); } catch (e) {}
    try { window.sessionStorage.removeItem('${ completedDraftStorageKey }_picker'); } catch (e) {}
</script>
<% } %>

<div class="ph-page ph-home">
    ${ ui.includeFragment("phsurveillance", "handoverNavigation", [ activeTab: "dashboard" ]) }

    <div class="ph-hero">
        <div class="ph-hero-text">
            <p class="ph-hero-kicker">${ greeting }${ userName ? ', ' + esc(userName) : '' }</p>
            <h1>Patient handover</h1>
            <p class="ph-hero-sub">
                <% if (currentLocation != null) { %><span class="ph-chip ph-chip-light">${ esc(currentLocation.name) }</span><% } %>
                <span class="ph-chip ph-chip-light">Overdue after ${ overdueHours } h</span>
            </p>
        </div>
        <div class="ph-hero-actions">
            <a class="ph-hero-btn is-primary" href="${ ui.pageLink('phsurveillance', 'locationHandover') }">+ Make a handover</a>
            <a class="ph-hero-btn" href="${ ui.pageLink('phsurveillance', 'savedHandovers') }">Saved handovers</a>
            <a class="ph-hero-btn" href="${ ui.pageLink('phsurveillance', 'flashReport') }">Flash report</a>
        </div>
    </div>

    <% if (dashboardMessage != null) { %><div class="ph-alert ph-alert-success">${ dashboardMessage }</div><% } %>
    <% if (sessionError != null) { %><div class="ph-alert ph-alert-error">${ sessionError }</div><% } %>

    <% if (currentLocation == null) { %>
        <div class="ph-empty-state">
            <div class="ph-empty-icon">&#128205;</div>
            <h3>Choose your location</h3>
            <p>Select the ward or service you are working in (top right of the EMR) to see its handovers.</p>
        </div>
    <% } else { %>

    <% if (myIncomingBatchCount > 0) { %>
        <a class="ph-incoming is-waiting" href="${ ui.pageLink('phsurveillance', 'handoverDashboard', [assignedToMe: true, status: 'PENDING']) }">
            <span class="ph-incoming-count">${ myIncomingBatchCount }</span>
            <span class="ph-incoming-text"><strong>handover${ myIncomingBatchCount == 1 ? ' is' : 's are' } waiting for your signature</strong><small>Open them, check the patients and sign.</small></span>
            <span class="ph-incoming-go">Open &rarr;</span>
        </a>
    <% } else { %>
        <div class="ph-incoming is-clear"><span class="ph-incoming-count">&#10003;</span><span class="ph-incoming-text"><strong>Nothing is waiting for you</strong><small>No incoming handover needs your signature.</small></span></div>
    <% } %>

    <div class="ph-kpis">
        <a class="ph-kpi" href="${ statusLink('PENDING') }"><span class="ph-kpi-icon">&#128339;</span><span class="ph-kpi-value">${ pendingBatchCount }</span><span class="ph-kpi-label">Pending handovers</span></a>
        <a class="ph-kpi ${ overdueBatchCount > 0 ? 'is-warn' : '' }" href="${ statusLink('OVERDUE') }"><span class="ph-kpi-icon">&#9888;</span><span class="ph-kpi-value">${ overdueBatchCount }</span><span class="ph-kpi-label">Overdue handovers</span></a>
        <div class="ph-kpi"><span class="ph-kpi-icon">&#129657;</span><span class="ph-kpi-value">${ pendingPatientCount }</span><span class="ph-kpi-label">Patients awaiting receipt</span></div>
        <div class="ph-kpi ${ criticalPatientCount > 0 ? 'is-danger' : '' }"><span class="ph-kpi-icon">&#10071;</span><span class="ph-kpi-value">${ criticalPatientCount }</span><span class="ph-kpi-label">Critical patients pending</span></div>
        <div class="ph-kpi ${ overdueTaskCount > 0 ? 'is-warn' : '' }"><span class="ph-kpi-icon">&#9745;</span><span class="ph-kpi-value">${ overdueTaskCount }</span><span class="ph-kpi-label">Overdue tasks</span></div>
    </div>

    <section class="ph-card">
        <div class="ph-card-head">
            <div>
                <h3>Handovers</h3>
                <nav class="ph-tabs" aria-label="Status">
                    <% [['PENDING', 'Pending'], ['OVERDUE', 'Overdue'], ['RECEIVED', 'Received'], ['CANCELLED', 'Cancelled'], ['ALL', 'All']].each { s -> %>
                    <a href="${ statusLink(s[0], assignedToMe ? [assignedToMe: true] : [:]) }" class="${ status == s[0] ? 'is-active' : '' }">${ s[1] }</a>
                    <% } %>
                </nav>
            </div>
            <details class="ph-filter-pop">
                <summary>&#9881; Filters${ filtered ? ' <span class="ph-dot"></span>' : '' }</summary>
                <form method="get" class="ph-filter-grid" action="${ ui.pageLink('phsurveillance', 'handoverDashboard') }">
                    <label>From<input type="date" name="fromDate" value="${ esc(fromDate) }"/></label>
                    <label>To<input type="date" name="toDate" value="${ esc(toDate) }"/></label>
                    <label>Care setting<select name="careSetting">
                        <% ['ALL', 'IPD', 'OPD'].each { v -> %><option value="${ v }" ${ careSetting == v ? 'selected' : '' }>${ v == 'ALL' ? 'All' : v }</option><% } %>
                    </select></label>
                    <label>Shift<select name="shift">
                        <% ['ALL', 'DAY', 'NIGHT'].each { v -> %><option value="${ v }" ${ shift == v ? 'selected' : '' }>${ v == 'ALL' ? 'All' : v.toLowerCase().capitalize() }</option><% } %>
                    </select></label>
                    <label>Status<select name="status">
                        <% ['PENDING', 'OVERDUE', 'RECEIVED', 'CANCELLED', 'ALL'].each { v -> %><option value="${ v }" ${ status == v ? 'selected' : '' }>${ v.toLowerCase().capitalize() }</option><% } %>
                    </select></label>
                    <label class="ph-check"><input type="checkbox" name="assignedToMe" value="true" ${ assignedToMe ? 'checked' : '' }/> Only handovers waiting for me</label>
                    <div class="ph-filter-actions">
                        <a class="ph-btn-ghost" href="${ ui.pageLink('phsurveillance', 'handoverDashboard') }">Reset</a>
                        <button type="submit" class="ph-btn-primary">Apply</button>
                    </div>
                </form>
            </details>
        </div>

        <% if (batches == null || batches.isEmpty()) { %>
            <div class="ph-empty-state is-inline">
                <div class="ph-empty-icon">&#128237;</div>
                <h3>No handovers here</h3>
                <p>No handovers match these filters${ assignedToMe ? ' for you' : '' }.</p>
            </div>
        <% } else { %>
        <div class="ph-table-scroll">
            <table class="ph-table ph-home-table">
                <thead>
                    <tr>
                        <th>Handover</th>
                        <th>Age</th>
                        <th>Patients</th>
                        <th>Team</th>
                        <th>Status</th>
                        <th></th>
                    </tr>
                </thead>
                <tbody>
                <% def signImgs = org.openmrs.api.context.Context.getService(org.openmrs.util.OpenmrsClassLoader.getInstance().loadClass('org.openmrs.module.phsurveillance.api.PatienthandoverService')).getHandoverSignImagesFor('PATIENT', batches.keySet())
                   batches.each { batchEntry ->
                    def firstHandover = batchEntry.value[0]
                    def team = teamsByBatch[batchEntry.key] ?: []
                    def senders = team.findAll { it.role == 'OUTGOING' && !it.voided }
                    def receivers = team.findAll { it.role == 'RECEIVING' && !it.voided }
                    def members = senders + receivers
                    def signedCount = members.count { it.signed }
                    def pct = members ? (int) (signedCount * 100 / members.size()) : 0
                    def batchCritical = batchEntry.value.count { it.priority == 'CRITICAL' }
                    def overdue = overdueByBatch[batchEntry.key]
                    def stateKey = firstHandover.cancelled ? 'cancelled' : (firstHandover.acknowledged ? 'received' : (overdue ? 'overdue' : 'pending'))
                    def stateLabel = [cancelled: 'Cancelled', received: 'Received', overdue: 'Overdue', pending: 'Pending'][stateKey]
                    def link = ui.pageLink('phsurveillance', 'batchHandover', [batchKey: batchEntry.key])
                %>
                    <tr class="ph-home-row ${ overdue ? 'ph-row-overdue' : '' }" onclick="if(!event.target.closest('a,button,summary,details'))location.href='${ link }'">
                        <td>
                            <a class="ph-ref" href="${ link }">${ esc(firstHandover.transactionReference) }</a>
                            <div class="ph-sub">${ fmt(firstHandover.dateCreated) }</div>
                            <div class="ph-tags"><span class="ph-tag">${ esc(firstHandover.careSetting) }</span><span class="ph-tag ${ firstHandover.shift == 'NIGHT' ? 'is-night' : 'is-day' }">${ firstHandover.shift == 'NIGHT' ? '&#127769;' : '&#9728;' } ${ esc(firstHandover.shift) }</span><% if (firstHandover.destinationLocation != null && firstHandover.destinationLocation != firstHandover.location) { %><span class="ph-tag">&rarr; ${ esc(firstHandover.destinationLocation.name) }</span><% } %></div>
                        </td>
                        <td class="ph-nowrap">${ ageText(batchAgeHours[batchEntry.key]) }</td>
                        <td>
                            <strong class="ph-big">${ batchEntry.value.size() }</strong>
                            <% if (batchCritical > 0) { %><span class="ph-pill is-danger">${ batchCritical } critical</span><% } %>
                        </td>
                        <td class="ph-home-team">
                            <% if (members) { %>
                                <div class="ph-meter" title="${ signedCount } of ${ members.size() } signed"><span style="width:${ pct }%"></span></div>
                                <div class="ph-sub">Senders ${ senders.count { it.signed } }/${ senders.size() } &middot; Receivers ${ receivers.count { it.signed } }/${ receivers.size() }</div>
                                ${ ui.includeFragment("phsurveillance", "signatureStrip", [images: signImgs[batchEntry.key], compact: true]) }
                                <details class="ph-members-details"><summary>Who</summary><div class="ph-team-popover">
                                    <button type="button" class="ph-team-popover-close" onclick="this.closest('details').removeAttribute('open')">Close</button>
                                    <section><h4>Sending team</h4><% senders.each { x -> %><div class="ph-member-status ${ x.signed ? 'is-signed' : 'is-pending' }"><span>${ esc(x.person?.personName?.fullName) }</span><small>${ x.signed ? 'Signed ' + fmt(x.dateSigned) : 'Waiting' }</small></div><% } %></section>
                                    <section><h4>Receiving team</h4><% receivers.each { x -> %><div class="ph-member-status ${ x.signed ? 'is-signed' : 'is-pending' }"><span>${ esc(x.person?.personName?.fullName) }</span><small>${ x.signed ? 'Signed ' + fmt(x.dateSigned) : 'Waiting' }</small></div><% } %></section>
                                </div></details>
                            <% } else { %>
                                <span class="ph-sub">${ esc(firstHandover.creator?.person?.personName?.fullName ?: '-') } &rarr; ${ esc(firstHandover.receivingProvider?.name ?: 'Unassigned') }</span>
                            <% } %>
                        </td>
                        <td>
                            <span class="ph-pill is-${ stateKey }">${ stateLabel }</span>
                            <% if (stateKey == 'received') { %><div class="ph-sub">${ fmt(firstHandover.dateAcknowledged) }</div><% } else if (stateKey == 'cancelled') { %><div class="ph-sub">${ fmt(firstHandover.dateCancelled) }</div><% } %>
                        </td>
                        <td class="ph-nowrap"><a class="ph-open-btn" href="${ link }">Open &rarr;</a></td>
                    </tr>
                <% } %>
                </tbody>
            </table>
        </div>
        <% } %>
        ${ ui.includeFragment("phsurveillance", "pagination", [
            pageName: "handoverDashboard",
            currentPage: binding.hasVariable('batchCurrentPage') ? batchCurrentPage : 1,
            totalPages: binding.hasVariable('batchTotalPages') ? batchTotalPages : 1,
            totalItems: binding.hasVariable('batchTotalItems') ? batchTotalItems : 0,
            parameters: [careSetting: careSetting, shift: shift, status: status, assignedToMe: assignedToMe, fromDate: fromDate, toDate: toDate]
        ]) }
    </section>
    <% } %>
</div>

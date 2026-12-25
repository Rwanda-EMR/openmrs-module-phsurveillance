<%
    ui.decorateWith("appui", "standardEmrPage")
    ui.includeCss("phsurveillance", "phsurveillance.css")
    def h = { value -> value == null ? '' : ui.escapeHtml(value.toString()) }
    def attr = { value -> value == null ? '' : ui.escapeAttribute(value.toString()) }
    def fmt = { d -> d == null ? '-' : new java.text.SimpleDateFormat('dd/MM/yyyy HH:mm').format(d) }
    def tabLink = { t, extra = [:] -> ui.pageLink('phsurveillance', 'handoverAdmin', [tab: t] + extra) }
    def tabs = [overview: 'Overview', records: 'Records', settings: 'Settings', drafts: 'Drafts', audit: 'Audit log']
    def statusClass = [PENDING: 'is-pending', RECEIVED: 'is-received', CANCELLED: 'is-cancelled', SAVED: 'is-saved', ATTACHED: 'is-received']
    def query = { m -> m.findAll { k, v -> v != null && v.toString() != '' }.collect { k, v -> k + '=' + ui.urlEncode(v.toString()) }.join('&') }
%>
<script type="text/javascript">
    var breadcrumbs = [
        { icon: "icon-home", link: '/' + OPENMRS_CONTEXT_PATH + '/index.htm' },
        { label: "Handover Administration" }
    ];
</script>

<div class="ph-page ph-admin-page">
    ${ ui.includeFragment("phsurveillance", "handoverNavigation", [ activeTab: "admin" ]) }

    <div class="ph-admin-header">
        <h2>Handover Administration</h2>
        <p class="ph-hint">Only users with the <em>PH Surveillance: Administer</em> privilege see this page. Every change made here is written to the audit log. Privileges are given to roles in <a href="/${ ui.contextPath() }/admin/users/role.list">OpenMRS roles</a>.</p>
    </div>

    <nav class="ph-admin-tabs" aria-label="Administration sections">
        <% tabs.each { key, label -> %><a href="${ tabLink(key) }" class="${ tab == key ? 'is-active' : '' }" ${ tab == key ? 'aria-current="page"' : '' }>${ label }</a><% } %>
    </nav>

    <% if (message) { %><div class="ph-alert ph-alert-success ph-dismissible">${ h(message) }<button type="button" onclick="this.parentNode.remove()" aria-label="Dismiss">&times;</button></div><% } %>
    <% if (error) { %><div class="ph-alert ph-alert-error ph-dismissible">${ h(error) }<button type="button" onclick="this.parentNode.remove()" aria-label="Dismiss">&times;</button></div><% } %>

    <% if (tab == 'overview') { %>
        <section class="ph-admin-grid">
            <% counts.each { type, c -> %>
                <a class="ph-admin-count" href="${ tabLink('records', [type: type]) }">
                    <span class="ph-admin-count-label">${ h(typeLabels[type]) }</span>
                    <span class="ph-admin-count-value">${ c[0] }</span>
                    <span class="ph-admin-count-sub">${ type == 'FLASH' ? '' : c[1] + ' pending &middot; ' }${ c[2] } voided</span>
                </a>
            <% } %>
        </section>

        <section class="ph-admin-card">
            <h3>Configuration check</h3>
            <ul class="ph-admin-checks">
                <% checks.each { c -> %>
                    <li class="is-${ c[0] }">
                        <span class="ph-admin-check-icon" aria-hidden="true">${ c[0] == 'ok' ? '&#10003;' : c[0] == 'warn' ? '!' : '&#10005;' }</span>
                        <div>
                            <strong>${ h(c[1]) }</strong>
                            <span>${ h(c[2]) }</span>
                            <% if (c[3]) { %><a href="${ c[3] == 'labTatTargets' ? ui.pageLink('phsurveillance', 'labTatTargets') : c[3] == 'roles' ? '/' + ui.contextPath() + '/admin/users/role.list' : tabLink(c[3]) }">Fix &rarr;</a><% } %>
                        </div>
                    </li>
                <% } %>
            </ul>
        </section>

        <section class="ph-admin-card">
            <h3>Other administration pages</h3>
            <div class="ph-admin-links">
                <a href="${ ui.pageLink('phsurveillance', 'flashTemplates') }"><strong>Flash Report Templates</strong><span>Terms, services and units (sub-services) of the daily flash report</span></a>
                <a href="${ ui.pageLink('phsurveillance', 'labTatTargets') }"><strong>Lab TAT Targets</strong><span>Target turnaround time per test</span></a>
                <a href="${ ui.pageLink('phsurveillance', 'emergencyTrolleyItems') }"><strong>Emergency Trolley Items</strong><span>Trolley types and their item lists (per location)</span></a>
                <a href="${ ui.pageLink('phsurveillance', 'equipmentItems') }"><strong>Equipment Items</strong><span>Equipment list of the current location</span></a>
                <a href="/${ ui.contextPath() }/admin/users/role.list"><strong>OpenMRS roles</strong><span>Give module privileges to roles</span></a>
                <a href="/${ ui.contextPath() }/admin/maintenance/settings.list?show=Patienthandover"><strong>OpenMRS settings</strong><span>All Patienthandover global properties</span></a>
            </div>
        </section>
    <% } %>

    <% if (tab == 'records') { %>
        <form method="get" class="ph-admin-filters">
            <input type="hidden" name="tab" value="records"/>
            <label><span>Type</span><select name="type"><% typeLabels.each { k, v -> %><option value="${ k }" ${ q.type == k ? 'selected="selected"' : '' }>${ h(v) }</option><% } %></select></label>
            <label><span>From</span><input type="date" name="from" value="${ attr(filters.from) }"/></label>
            <label><span>To</span><input type="date" name="to" value="${ attr(filters.to) }"/></label>
            <label><span>Location</span><select name="locationId"><option value="">All locations</option><% locations.each { l -> %><option value="${ l.locationId }" ${ q.locationId == l.locationId ? 'selected="selected"' : '' }>${ h(l.name) }</option><% } %></select></label>
            <% if (q.type != 'FLASH') { %><label><span>Status</span><select name="status"><option value="">Any</option><% ['PENDING', 'RECEIVED', 'CANCELLED'].each { s -> %><option value="${ s }" ${ q.status == s ? 'selected="selected"' : '' }>${ s.toLowerCase().capitalize() }</option><% } %></select></label><% } %>
            <label><span>Show</span><select name="voided"><option value="active" ${ q.voided == 'active' ? 'selected="selected"' : '' }>Active</option><option value="voided" ${ q.voided == 'voided' ? 'selected="selected"' : '' }>Voided</option><option value="all" ${ q.voided == 'all' ? 'selected="selected"' : '' }>All</option></select></label>
            <label><span>Reference</span><input type="search" name="ref" value="${ attr(filters.ref) }" placeholder="e.g. HX-1A2B3C4D" class="ph-admin-ref"/></label>
            <button type="submit" class="ph-admin-btn">Show</button>
        </form>

        <% if (viewing) { %>
            <section class="ph-admin-card ph-admin-view">
                <h3>${ h(viewing.title) }<% if (viewing.voided) { %> <span class="ph-admin-status is-cancelled">VOIDED</span><% } %></h3>
                <% if (viewing.voided && viewing.voidReason) { %><p class="ph-hint">Voided because: ${ h(viewing.voidReason) }</p><% } %>
                <table class="ph-table ph-admin-meta"><tbody>
                    <% viewing.meta.each { m -> %><tr><th>${ h(m[0]) }</th><td>${ h(m[1]) }</td></tr><% } %>
                </tbody></table>
                <% viewing.sections.each { s -> %>
                    <h4>${ h(s.title) } <span class="ph-hint">(${ s.rows.size() })</span></h4>
                    <% if (s.rows.isEmpty()) { %><p class="ph-hint">None.</p><% } else { %>
                    <div class="ph-table-wrap"><table class="ph-table">
                        <thead><tr><% s.headers.each { hd -> %><th>${ h(hd) }</th><% } %></tr></thead>
                        <tbody><% s.rows.each { row -> %><tr><% row.each { c -> %><td>${ h(c ?: '') }</td><% } %></tr><% } %></tbody>
                    </table></div>
                    <% } %>
                <% } %>
                <div class="ph-admin-actions">
                    <% if (viewing.batchKey) { %><a class="ph-admin-btn ph-admin-btn-light" href="${ ui.pageLink('phsurveillance', 'batchHandover', [batchKey: viewing.batchKey]) }">Open the attached patient handover</a><% } %>
                    <a class="ph-admin-btn ph-admin-btn-light" href="${ tabLink('records', filters) }">Close</a>
                </div>
            </section>
        <% } %>
        <% if (editing) { %>
            <form method="post" class="ph-admin-card ph-admin-edit">
                <input type="hidden" name="tab" value="records"/><input type="hidden" name="action" value="update"/>
                <input type="hidden" name="type" value="${ attr(editing.type) }"/><input type="hidden" name="key" value="${ attr(editing.key) }"/>
                <input type="hidden" name="returnQuery" value="${ attr(query(filters)) }"/>
                <h3>Edit ${ h(editing.reference) } <span class="ph-admin-status ${ statusClass[editing.status] ?: '' }">${ h(editing.status) }</span></h3>
                <p class="ph-hint">${ h(typeLabels[editing.type]) } &middot; ${ h(editing.location) } &middot; ${ fmt(editing.date) }${ editing.type == 'PATIENT' ? ' &middot; changes apply to all ' + editing.items + ' patient(s) of the batch' : '' }. Leave a field on "keep" to leave it unchanged.</p>
                <div class="ph-admin-edit-fields">
                    <label><span>Shift</span><select name="shift"><option value="">Keep (${ h(editing.shift) })</option><option value="DAY">DAY</option><option value="NIGHT">NIGHT</option></select></label>
                    <% if (editing.hasReceiver) { %><label><span>Receiving provider</span><select name="receiverId"><option value="">Keep (${ h(editing.receiver ?: 'none') })</option><% providers.each { p -> %><option value="${ p.providerId }">${ h(p.name ?: p.person?.personName?.fullName ?: p.identifier) }</option><% } %></select></label><% } %>
                    <% if (editing.hasStatus) { %><label><span>Status</span><select name="status"><option value="">Keep (${ h(editing.status) })</option><option value="PENDING">Pending (reopen)</option><option value="RECEIVED">Received</option><option value="CANCELLED">Cancelled</option></select></label><% } %>
                    <label class="ph-admin-grow"><span>Reason (required)</span><input type="text" name="reason" maxlength="500" required placeholder="Why is this changed?"/></label>
                </div>
                <div class="ph-admin-actions"><button type="submit" class="ph-admin-btn">Save changes</button><a class="ph-admin-btn ph-admin-btn-light" href="${ tabLink('records', filters) }">Cancel</a></div>
            </form>
        <% } %>

        <section class="ph-admin-card">
            <div class="ph-admin-list-head"><h3>${ h(typeLabels[q.type]) }</h3><span class="ph-hint">${ recTotal } record${ recTotal == 1 ? '' : 's' }${ recPages > 1 ? ' &middot; page ' + recPage + ' of ' + recPages : '' }</span></div>
            <% if (records.isEmpty()) { %>
                <p class="ph-hint">Nothing matches these filters.</p>
            <% } else { %>
            <div class="ph-table-scroll">
                <table class="ph-admin-table">
                    <thead><tr><th>Reference</th><th>Date</th><th>Location</th><th>Shift</th><th>${ q.type == 'FLASH' ? 'Service' : 'Detail' }</th><th>Status</th><th class="ph-num">${ q.type == 'PATIENT' ? 'Patients' : q.type == 'FLASH' ? 'Values' : 'Items' }</th><th>Created by</th><th>Receiver</th><th>Actions</th></tr></thead>
                    <tbody>
                    <% records.each { r -> def rq = query(filters) %>
                        <tr class="${ r.voided ? 'is-voided' : '' }">
                            <td><strong>${ h(r.reference) }</strong><% if (r.voided) { %><small class="ph-admin-voided">Voided ${ fmt(r.dateVoided) } by ${ h(r.voidedBy) }: ${ h(r.voidReason) }</small><% } %></td>
                            <td>${ fmt(r.date) }</td>
                            <td>${ h(r.location) }</td>
                            <td>${ h(r.shift) }</td>
                            <td>${ h(r.detail ?: '-') }</td>
                            <td><span class="ph-admin-status ${ statusClass[r.status] ?: '' }">${ h(r.status) }</span></td>
                            <td class="ph-num">${ r.items }</td>
                            <td>${ h(r.createdBy) }</td>
                            <td>${ h(r.receiver ?: '-') }</td>
                            <td>
                                <div class="ph-admin-row-actions">
                                    <% if (r.type == 'PATIENT') { %><a href="${ ui.pageLink('phsurveillance', 'batchHandover', [batchKey: r.key]) }">View / edit</a><% } else { %><a href="${ tabLink('records', filters + [view: r.key]) }">View</a><% } %><% if (r.type != 'FLASH') { %> <a href="/${ ui.contextPath() }/module/phsurveillance/handoverPdf.form?type=${ r.type }&amp;key=${ r.key }">PDF</a><% } %>
                                    <% if (!r.voided) { %>
                                        <a href="${ tabLink('records', filters + [edit: r.key]) }">Edit</a>
                                        <details class="ph-admin-pop"><summary>Void</summary>
                                            <form method="post"><input type="hidden" name="tab" value="records"/><input type="hidden" name="action" value="void"/><input type="hidden" name="type" value="${ r.type }"/><input type="hidden" name="key" value="${ attr(r.key) }"/><input type="hidden" name="returnQuery" value="${ attr(rq) }"/>
                                                <p>Void <strong>${ h(r.reference) }</strong>? It disappears from all pages and reports, and can be restored later.</p>
                                                <input type="text" name="reason" required maxlength="255" placeholder="Reason (required)"/>
                                                <button type="submit" class="ph-admin-btn ph-admin-btn-danger">Void</button>
                                            </form>
                                        </details>
                                    <% } else { %>
                                        <form method="post" class="ph-admin-inline"><input type="hidden" name="tab" value="records"/><input type="hidden" name="action" value="restore"/><input type="hidden" name="type" value="${ r.type }"/><input type="hidden" name="key" value="${ attr(r.key) }"/><input type="hidden" name="returnQuery" value="${ attr(rq) }"/><button type="submit" class="ph-admin-link">Restore</button></form>
                                        <details class="ph-admin-pop"><summary class="is-danger">Delete permanently</summary>
                                            <form method="post"><input type="hidden" name="tab" value="records"/><input type="hidden" name="action" value="purge"/><input type="hidden" name="type" value="${ r.type }"/><input type="hidden" name="key" value="${ attr(r.key) }"/><input type="hidden" name="returnQuery" value="${ attr(rq) }"/>
                                                <p><strong>This cannot be undone.</strong> The record, its ${ q.type == 'PATIENT' ? 'patients, SBAR, tasks' : 'items' } and team are deleted from the database. Type <strong>${ h(r.reference) }</strong> to confirm.</p>
                                                <input type="text" name="confirm" required autocomplete="off" placeholder="${ attr(r.reference) }"/>
                                                <button type="submit" class="ph-admin-btn ph-admin-btn-danger">Delete permanently</button>
                                            </form>
                                        </details>
                                    <% } %>
                                </div>
                            </td>
                        </tr>
                    <% } %>
                    </tbody>
                </table>
            </div>
            <% if (recPages > 1) { %>
                <nav class="ph-pagination">
                    <% if (recPage > 1) { %><a class="ph-page-link" href="${ tabLink('records', filters + [page: recPage - 1]) }">&laquo; Previous</a><% } %>
                    <% (Math.max(1, recPage - 2)..Math.min(recPages, recPage + 2)).each { n -> %><% if (n == recPage) { %><strong class="ph-page-current">${ n }</strong><% } else { %><a class="ph-page-link" href="${ tabLink('records', filters + [page: n]) }">${ n }</a><% } %><% } %>
                    <% if (recPage < recPages) { %><a class="ph-page-link" href="${ tabLink('records', filters + [page: recPage + 1]) }">Next &raquo;</a><% } %>
                </nav>
            <% } %>
            <% } %>
        </section>
        <p class="ph-hint">View opens any record from any login location, voided ones included. On a patient handover, administrators can correct the SBAR, status, receiver and team even after it was received or cancelled; every change needs a reason and is audited. Void hides a record everywhere and keeps it restorable. Only voided records can be deleted permanently. Item catalogues are managed on Emergency Trolley Items and Equipment Items.</p>
    <% } %>

    <% if (tab == 'settings') {
        def PHONE = 'phsurveillance.deathReview.signingBaseUrl'
        def grouped = settings.groupBy { it.group }
        def order = ['Signing on phones (QR codes)'] + grouped.keySet().findAll { it != 'Signing on phones (QR codes)' }
        def slug = { g -> 'set-' + g.toLowerCase().replaceAll('[^a-z0-9]+', '-') }
    %>
        <form method="post" class="ph-settings">
            <input type="hidden" name="tab" value="settings"/><input type="hidden" name="action" value="saveSettings"/>
            <% if (!canManageSettings) { %><div class="ph-alert ph-alert-warning">Changing settings needs the <em>Manage Global Properties</em> privilege. You can view them.</div><% } %>
            <div class="ph-settings-layout">
                <nav class="ph-settings-nav" aria-label="Setting groups">
                    <% order.each { g -> if (grouped[g]) { %><a href="#${ slug(g) }">${ h(g) }<span>${ grouped[g].size() }</span></a><% } } %>
                </nav>
                <div class="ph-settings-body">
                <% order.each { group -> def rows = grouped[group]; if (rows) { %>
                    <section class="ph-settings-group${ group.startsWith('Signing on phones') ? ' is-featured' : '' }" id="${ slug(group) }">
                        <h3>${ group.startsWith('Signing on phones') ? '&#128241; ' : '' }${ h(group) }</h3>
                        <% rows.each { s -> %>
                        <div class="ph-setting-row${ s.kind == 'long' ? ' is-wide' : '' }">
                            <div class="ph-setting-text">
                                <label for="gp_${ attr(s.name) }">${ h(s.label) }</label>
                                <p>${ h(s.help) }${ s.exists ? '' : ' (not created yet: saving creates it)' }</p>
                                <code title="Global property">${ h(s.name) }</code>
                            </div>
                            <div class="ph-setting-field">
                            <% if (s.kind == 'bool') { %>
                                <label class="ph-switch"><input type="checkbox" id="gp_${ attr(s.name) }" name="gp_${ attr(s.name) }" value="true" ${ s.value == 'true' ? 'checked="checked"' : '' } ${ canManageSettings ? '' : 'disabled="disabled"' }/><span></span> On</label>
                            <% } else if (s.kind == 'long') { %>
                                <textarea id="gp_${ attr(s.name) }" name="gp_${ attr(s.name) }" rows="3" ${ canManageSettings ? '' : 'disabled="disabled"' }>${ h(s.value) }</textarea>
                            <% } else if (s.kind == 'int') { %>
                                <input type="number" id="gp_${ attr(s.name) }" name="gp_${ attr(s.name) }" value="${ attr(s.value) }" min="0" step="1" class="is-short" ${ canManageSettings ? '' : 'disabled="disabled"' }/>
                            <% } else { %>
                                <input type="text" id="gp_${ attr(s.name) }" name="gp_${ attr(s.name) }" value="${ attr(s.value) }" ${ s.name == PHONE ? 'placeholder="e.g. 41.186.12.34:8443 or emr.hospital.rw"' : '' } ${ canManageSettings ? '' : 'disabled="disabled"' }/>
                            <% } %>
                            <% if (s.name == PHONE) {
                                def reachNow = s.value ? s.reach : null
                                def secure = s.value?.toLowerCase()?.startsWith('https://') %>
                                <div class="ph-admin-reach">
                                    <% if (!s.value) { %><span class="ph-pill is-overdue">Not set: QR codes work only on the hospital Wi-Fi</span>
                                    <% } else if (reachNow == 'public') { %><span class="ph-pill is-received">Phones on any network</span> <span class="ph-pill ${ secure ? 'is-received' : 'is-danger' }">${ secure ? '&#128274; Encrypted (HTTPS)' : 'Not encrypted (http)' }</span>
                                    <% } else if (reachNow == 'private') { %><span class="ph-pill is-overdue">Private address: hospital Wi-Fi only</span>
                                    <% } else { %><span class="ph-pill is-danger">localhost: phones cannot open it</span><% } %>
                                    <% if (s.value) { %><a href="${ attr(s.value) }/login.htm" target="_blank" rel="noopener">Test &#8599;</a><% } %>
                                </div>
                            <% } %>
                            </div>
                        </div>
                        <% } %>
                    </section>
                <% } } %>
                </div>
            </div>
            <% if (canManageSettings) { %><div class="ph-settings-save"><span>Changes are written to the audit log.</span><button type="submit" class="ph-admin-btn">Save settings</button></div><% } %>
        </form>
    <% } %>

    <% if (tab == 'drafts') { %>
        <section class="ph-admin-card">
            <div class="ph-admin-list-head">
                <h3>Unsent Make Handover drafts</h3>
                <form method="post" class="ph-admin-inline" onsubmit="return confirm('Remove all drafts unchanged for more than ${ draftMaxHours } hours?')"><input type="hidden" name="tab" value="drafts"/><input type="hidden" name="action" value="purgeDrafts"/><button type="submit" class="ph-admin-btn ph-admin-btn-light">Remove drafts older than ${ draftMaxHours } h</button></form>
            </div>
            <p class="ph-hint">A draft keeps a nurse's unsent worklist and SBAR text while they move between pages. Removing one only discards that unsent work.</p>
            <% if (drafts.isEmpty()) { %><p class="ph-hint">No drafts.</p><% } else { %>
            <div class="ph-table-scroll">
                <table class="ph-admin-table">
                    <thead><tr><th>User</th><th>Location</th><th>Care setting</th><th>Started</th><th>Last change</th><th class="ph-num">Size</th><th></th></tr></thead>
                    <tbody>
                    <% drafts.each { d -> %>
                        <tr>
                            <td>${ h(d.user) }</td>
                            <td>${ h(d.location) }</td>
                            <td>${ h(d.careSetting) }</td>
                            <td>${ fmt(d.dateCreated) }</td>
                            <td>${ fmt(d.dateChanged) }</td>
                            <td class="ph-num">${ d.sizeKb } KB</td>
                            <td><form method="post" class="ph-admin-inline" onsubmit="return confirm('Remove this draft?')"><input type="hidden" name="tab" value="drafts"/><input type="hidden" name="action" value="deleteDraft"/><input type="hidden" name="uuid" value="${ attr(d.uuid) }"/><button type="submit" class="ph-admin-link is-danger">Remove</button></form></td>
                        </tr>
                    <% } %>
                    </tbody>
                </table>
            </div>
            <% } %>
        </section>
    <% } %>

    <% if (tab == 'audit') { %>
        <form method="get" class="ph-admin-filters">
            <input type="hidden" name="tab" value="audit"/>
            <label><span>Event</span><select name="eventType"><option value="">All events</option><% eventTypes.each { t -> %><option value="${ attr(t) }" ${ eventType == t ? 'selected="selected"' : '' }>${ h(t) }</option><% } %></select></label>
            <label><span>From</span><input type="date" name="from" value="${ attr(from) }"/></label>
            <label><span>To</span><input type="date" name="to" value="${ attr(to) }"/></label>
            <button type="submit" class="ph-admin-btn">Show</button>
        </form>
        <section class="ph-admin-card">
            <div class="ph-admin-list-head"><h3>Audit log</h3><span class="ph-hint">${ auditTotal } event${ auditTotal == 1 ? '' : 's' }${ auditPages > 1 ? ' &middot; page ' + auditPage + ' of ' + auditPages : '' }</span></div>
            <% if (events.isEmpty()) { %><p class="ph-hint">No events.</p><% } else { %>
            <div class="ph-table-scroll">
                <table class="ph-admin-table">
                    <thead><tr><th>When</th><th>Event</th><th>User</th><th>Location</th><th>Record</th><th>Result</th><th>Details</th></tr></thead>
                    <tbody>
                    <% events.each { e -> %>
                        <tr>
                            <td>${ fmt(e.eventDate) }</td>
                            <td><code>${ h(e.eventType) }</code></td>
                            <td>${ h(e.user) }</td>
                            <td>${ h(e.location) }</td>
                            <td><small>${ h(e.record) }</small></td>
                            <td>${ e.successful ? 'OK' : '<span class="ph-admin-status is-cancelled">Failed</span>' }</td>
                            <td>${ h(e.details) }</td>
                        </tr>
                    <% } %>
                    </tbody>
                </table>
            </div>
            <% if (auditPages > 1) { def af = [eventType: eventType, from: from, to: to] %>
                <nav class="ph-pagination">
                    <% if (auditPage > 1) { %><a class="ph-page-link" href="${ tabLink('audit', af + [page: auditPage - 1]) }">&laquo; Previous</a><% } %>
                    <strong class="ph-page-current">${ auditPage }</strong>
                    <% if (auditPage < auditPages) { %><a class="ph-page-link" href="${ tabLink('audit', af + [page: auditPage + 1]) }">Next &raquo;</a><% } %>
                </nav>
            <% } %>
            <% } %>
        </section>
    <% } %>
</div>

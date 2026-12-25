<%
    ui.decorateWith("appui", "standardEmrPage")
    ui.includeCss("phsurveillance", "phsurveillance.css")
    def h = { value -> value == null ? '' : ui.escapeHtml(value.toString()) }
    def attr = { value -> value == null ? '' : ui.escapeAttribute(value.toString()) }
    def fmtDay = { d -> d == null ? '-' : new java.text.SimpleDateFormat('dd MMM yyyy', java.util.Locale.ENGLISH).format(d) }
    def fmtTime = { d -> d == null ? '-' : new java.text.SimpleDateFormat('dd MMM yyyy HH:mm', java.util.Locale.ENGLISH).format(d) }
    def name = { p -> p?.personName?.fullName ?: '-' }
    def ident = { p -> p?.patientIdentifier?.identifier ?: '-' }
    def period = [from: from, to: to, type: type]
    def who = maternal ? 'woman' : 'child'
    def Who = maternal ? 'Woman' : 'Child'
    def stageClass = [FORM: 'is-form', SIGNING: 'is-signing', CHAIR: 'is-chair', CLOSED: 'is-done']
    def titles = [todo: 'Deaths to review', open: 'Reviews in progress', mine: 'Awaiting my signature', done: 'Completed reviews']
    def hints = [todo: maternal ? 'Maternal deaths notified, and women aged 10 to 54 recorded dead (check whether the death is maternal: during pregnancy or within 42 days after it). Notify within 24 hours, then start the review and choose the committee.'
                        : 'Children who died aged ' + minAgeDays + ' days to under 5 years and have no review yet. Start the review and choose the committee.',
                 open: 'Reviews started and not yet closed by the chair.',
                 mine: 'Reviews where you are on the committee and have not signed. Open the review, read the form, then sign.',
                 done: 'Reviews signed by the chair. They can no longer be changed; download the signed PDF.']
%>
<script type="text/javascript">
    var breadcrumbs = [
        { icon: "icon-home", link: '/' + OPENMRS_CONTEXT_PATH + '/index.htm' },
        { label: "${ ui.escapeJs(title) }" }
    ];
</script>

<div class="ph-page ph-dr ph-dr-${ maternal ? 'maternal' : 'child' }">
    ${ ui.includeFragment("phsurveillance", "handoverNavigation", [ activeTab: tab, section: "deathReview", reviewType: type, counts: counts as List, period: [from: from, to: to] ]) }

    <% if (message) { %><div class="ph-alert ph-alert-success">${ h(message) }</div><% } %>
    <% if (error) { %><div class="ph-alert ph-alert-error">${ h(error) }</div><% } %>
    <% if (existingUuid) { %>
        <div class="ph-alert ph-alert-warning">This ${ who } already has a death review.
            <a class="ph-dr-link" href="${ ui.pageLink('phsurveillance', 'deathReview', [uuid: existingUuid]) }">Open the review</a></div>
    <% } %>

    <div class="ph-dr-head">
        <div>
            <h2>${ h(title) } &middot; ${ h(titles[tab]) }</h2>
            <p class="ph-hint">${ h(hints[tab]) } Review within ${ reviewDays } days of the death; enter it by the 5th of the following month.</p>
        </div>
        <% if (tab != 'mine') { %>
        <form method="get" class="ph-dr-period">
            <input type="hidden" name="tab" value="${ attr(tab) }"/>
            <input type="hidden" name="type" value="${ attr(type) }"/>
            <label><span>Died from</span><input type="date" name="from" value="${ attr(from) }"/></label>
            <label><span>to</span><input type="date" name="to" value="${ attr(to) }"/></label>
            <button type="submit">Show</button>
        </form>
        <% } %>
    </div>

    <details class="ph-dr-card ph-dr-find" ${ query ? 'open' : '' }>
        <summary><strong>Find another ${ who }</strong> <span class="ph-hint">${ maternal ? 'a woman whose death is not recorded in the EMR yet (to notify it or review it)' : 'a child under 5 whose death is not recorded in the EMR yet' }</span></summary>
        <form method="get" class="ph-dr-period" action="${ ui.pageLink('phsurveillance', 'deathReviews') }">
            <input type="hidden" name="tab" value="todo"/>
            <input type="hidden" name="type" value="${ attr(type) }"/>
            <input type="hidden" name="from" value="${ attr(from) }"/>
            <input type="hidden" name="to" value="${ attr(to) }"/>
            <label><span>Name or identifier</span><input type="search" name="q" value="${ attr(query) }" minlength="2" required placeholder="At least 2 letters"/></label>
            <button type="submit">Search</button>
        </form>
        <% if (query) { %>
            <% if (found.isEmpty()) { %><p class="ph-hint">No patient found for "${ h(query) }".</p><% } else { %>
            <table class="ph-table ph-compact-table">
                <thead><tr><th>${ Who }</th><th>Sex</th><th>Birth date</th><th>Recorded death</th><th></th></tr></thead>
                <tbody>
                <% found.each { p -> %>
                    <tr><td><a class="ph-dr-patient" href="${ ui.pageLink('coreapps', 'clinicianfacing/patient', [patientId: p.uuid]) }" title="Open the patient dashboard"><strong>${ h(name(p)) }</strong></a> <span class="ph-hint">${ h(ident(p)) }</span></td>
                        <td>${ h(p.gender) }</td><td>${ fmtDay(p.birthdate) }</td>
                        <td>${ p.dead ? fmtDay(p.deathDate) : '-' }</td>
                        <td class="ph-dr-cell-action">
                            <% if (maternal) { %><a class="ph-dr-link" href="${ ui.pageLink('phsurveillance', 'maternalDeathNotification', [patientId: p.uuid]) }">Notify</a> &middot; <% } %>
                            <a class="ph-dr-link" href="${ ui.pageLink('phsurveillance', 'deathReviews', [tab: 'todo', start: p.patientId, q: query] + period) }#drStartTitle">Start review</a></td></tr>
                <% } %>
                </tbody>
            </table>
            <% } %>
        <% } %>
    </details>

    <% if (starting) { %>
    <section class="ph-dr-card ph-dr-start" aria-labelledby="drStartTitle">
        <h3 id="drStartTitle">Start the review of <a class="ph-dr-patient" href="${ ui.pageLink('coreapps', 'clinicianfacing/patient', [patientId: starting.patient.uuid]) }" title="Open the patient dashboard">${ h(name(starting.patient)) }</a></h3>
        <dl class="ph-dr-facts">
            <div><dt>Identifier</dt><dd>${ h(ident(starting.patient)) }</dd></div>
            <% if (starting.deathDate) { %>
            <div><dt>Age at death</dt><dd>${ h(starting.ageText) }</dd></div>
            <div><dt>Date of death</dt><dd>${ fmtTime(starting.deathDate) }</dd></div>
            <% } else { %>
            <div><dt>Birth date</dt><dd>${ fmtDay(starting.patient.birthdate) }</dd></div>
            <% } %>
            <% if (starting.ward) { %><div><dt>Ward / service</dt><dd>${ h(starting.ward) }</dd></div><% } %>
            <% if (starting.reviewDue) { %><div><dt>Review due</dt><dd class="${ starting.overdue ? 'is-late' : '' }">${ fmtDay(starting.reviewDue) }</dd></div><% } %>
        </dl>
        <form method="post" action="${ ui.pageLink('phsurveillance', 'deathReviews') }" class="ph-dr-form" onsubmit="return drm.check(this, {needMembers: true})">
            <input type="hidden" name="patientId" value="${ starting.patient.patientId }"/>
            <input type="hidden" name="type" value="${ attr(type) }"/>
            <% if (!starting.deathDate) { %>
            <div class="ph-alert ph-alert-warning">The death of this ${ who } is not recorded in the EMR. Enter the date and time of death; it is used for the review only (the patient record is not changed).</div>
            <div class="ph-dr-row">
                <label class="ph-dr-field"><span>Date and time of death <em>*</em></span>
                    <input type="datetime-local" name="deathDate" max="${ today }T23:59" required/>
                </label>
            </div>
            <% } %>
            <div class="ph-dr-row">
                <label class="ph-dr-field"><span>${ maternal ? 'Date of the review (committee meeting)' : 'Date of audit (committee meeting)' }</span>
                    <input type="datetime-local" name="meetingDate"/>
                </label>
            </div>
            <fieldset class="ph-dr-members">
                <legend>Chair of the committee <em>*</em></legend>
                <div id="drChair"></div>
            </fieldset>
            <fieldset class="ph-dr-members">
                <legend>Committee members <em>*</em></legend>
                <p class="ph-hint">${ maternal ? 'Everyone who takes part in the MPCDSR review: maternity and theatre staff, doctors, midwives, quality officer, the district or health centre staff, the community health worker...' : 'Everyone who takes part in the review: paediatric team, nurses, midwives, quality officer...' }
                    Anyone can be on the committee: <strong>EMR users</strong> sign with their own login; <strong>people without an EMR account</strong> sign with a one-time link that you copy and send them (SMS, WhatsApp, e-mail), so record their phone number.</p>
                <div id="drMembers"></div>
                <button type="button" class="ph-btn-secondary" onclick="drm.add('drMembers', 'm')">+ EMR user</button>
                <button type="button" class="ph-btn-secondary" onclick="drm.add('drMembers', 'm', {kind: 'guest'})">+ Someone without an EMR account</button>
            </fieldset>
            <div class="ph-dr-preview">
                <strong>Next: the ${ h(formTitle) }</strong> <span class="ph-hint">(${ formSections.size() } sections, ${ formQuestions } questions; details from the EMR${ maternal ? ' and the notification' : '' } are filled in for you)</span>
                <ol><% formSections.each { t -> %><li>${ h(t) }</li><% } %></ol>
            </div>
            <div class="ph-dr-actions">
                <a href="${ ui.pageLink('phsurveillance', 'deathReviews', [tab: 'todo'] + period) }">Cancel</a>
                <button type="submit" class="ph-btn-primary">Start review and open the form &rarr;</button>
            </div>
        </form>
    </section>
    <% } %>

    <% if (rows.isEmpty()) { %>
        <div class="ph-dr-empty">
            <% if (tab == 'todo') { %>No ${ maternal ? 'maternal' : 'child' } death without a review between ${ h(from) } and ${ h(to) }.
            <% } else if (tab == 'mine') { %>Nothing to sign. Reviews appear here when you are on a committee and have not signed yet.
            <% } else { %>Nothing to show between ${ h(from) } and ${ h(to) }.<% } %>
        </div>
    <% } else { %>
    <div class="ph-table-scroll">
        <table class="ph-table ph-dr-table">
            <thead><tr>
                <th>${ Who }</th><th>Sex</th><th>Age at death</th><th>Date of death</th><th>Ward / service</th>
                <th>${ tab == 'done' ? 'Completed' : 'Deadlines' }</th><th>Status</th><th></th>
            </tr></thead>
            <tbody>
            <% rows.each { d -> %>
                <tr class="${ d.overdue ? 'is-late' : '' }">
                    <td><a class="ph-dr-patient" href="${ ui.pageLink('coreapps', 'clinicianfacing/patient', [patientId: d.patient.uuid]) }" title="Open the patient dashboard"><strong>${ h(name(d.patient)) }</strong></a><br/><span class="ph-hint">${ h(ident(d.patient)) }</span>
                        <% if (d.notified) { %><br/><span class="ph-chip ph-chip-muted" title="Death notification">Notified ${ fmtDay(d.notified) }</span><% } %>
                        <% if (maternal && d.notification && !d.notification.notified) { %><br/><span class="ph-chip ph-chip-warn" title="Maternal death notification">Notification not sent</span><% } %>
                        <% if (maternal && d.candidate) { %><br/><span class="ph-chip ph-chip-muted" title="Woman of reproductive age recorded dead: check whether the death is maternal">To check</span><% } %>
</td>
                    <td>${ h(d.patient.gender) }</td>
                    <td>${ h(d.ageText) }</td>
                    <td>${ fmtTime(d.deathDate) }</td>
                    <td>${ h(d.ward) }</td>
                    <td>
                        <% if (d.review?.closed) { %>${ fmtDay(d.review.dateClosed) }
                        <% } else { %>
                            <span class="${ d.review == null && d.overdue ? 'ph-dr-late' : '' }">Review by ${ fmtDay(d.reviewDue) }</span><br/>
                            <span class="${ d.review != null && d.overdue ? 'ph-dr-late' : 'ph-hint' }">Enter by ${ fmtDay(d.entryDeadline) }</span>
                            <% if (d.overdue) { %><br/><span class="ph-dr-badge is-late">&#9888; Overdue</span><% } %>
                        <% } %>
                    </td>
                    <td>
                        <span class="ph-dr-stage ${ stageClass[d.stage] ?: 'is-new' }">${ h(d.stageLabel) }</span>
                        <% if (d.review) { %><br/><span class="ph-hint">Form ${ d.answered } of ${ d.shown } &middot; ${ d.signed } of ${ d.members } signed</span><% } %>
                    </td>
                    <td class="ph-dr-cell-action">
                        <% if (maternal) { %>
                            <a class="ph-dr-link" href="${ ui.pageLink('phsurveillance', 'maternalDeathNotification', [patientId: d.patient.uuid]) }">${ d.notification?.notified ? 'Notification' : (d.notification ? 'Finish notification' : 'Notify') }</a><br/>
                        <% } %>
                        <% if (d.review) { %>
                            <a class="${ tab == 'mine' ? 'ph-btn-primary' : 'ph-dr-link' }" href="${ ui.pageLink('phsurveillance', 'deathReview', [uuid: d.review.uuid]) }">${ tab == 'mine' ? 'Review and sign' : 'Open' }</a>
                        <% } else { %>
                            <a class="ph-btn-primary" href="${ ui.pageLink('phsurveillance', 'deathReviews', [tab: 'todo', start: d.patient.patientId] + period) }#drStartTitle">Start review</a>
                        <% } %>
                    </td>
                </tr>
            <% } %>
            </tbody>
        </table>
    </div>
    <% } %>
</div>

${ ui.includeFragment("phsurveillance", "deathReviewPeople", [providers: providers, externals: externals]) }
<script type="text/javascript">
    if (document.getElementById('drChair')) {
        drm.add('drChair', 'c', {single: true, focus: false});
        drm.add('drMembers', 'm', {focus: false});
        document.querySelector('#drChair input[type=text]').focus();
    }
</script>

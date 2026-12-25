<%
    ui.decorateWith("appui", "standardEmrPage")
    ui.includeCss("phsurveillance", "phsurveillance.css")
    def h = { value -> value == null ? '' : ui.escapeHtml(value.toString()) }
    def attr = { value -> value == null ? '' : ui.escapeAttribute(value.toString()) }
    def fmtDay = { d -> d == null ? '-' : new java.text.SimpleDateFormat('dd MMM yyyy', java.util.Locale.ENGLISH).format(d) }
    def fmtTime = { d -> d == null ? '-' : new java.text.SimpleDateFormat('dd MMM yyyy HH:mm', java.util.Locale.ENGLISH).format(d) }
    def isoTime = { d -> d == null ? '' : new java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm").format(d) }
    def name = { p -> p?.personName?.fullName ?: '-' }
    def initials = { p -> (p?.personName?.fullName ?: '?').split(/\s+/).findAll { it }.take(2).collect { it[0].toUpperCase() }.join('') }
%>
<script type="text/javascript">
    var breadcrumbs = [
        { icon: "icon-home", link: '/' + OPENMRS_CONTEXT_PATH + '/index.htm' },
        { label: "${ ui.escapeJs(title ?: 'Death Review') }", link: '${ ui.pageLink("phsurveillance", "deathReviews", [type: type ?: "CHILD"]) }' },
        { label: "${ review ? ui.escapeJs(name(review.patient)) : 'Review' }" }
    ];
</script>

<div class="ph-page ph-dr ph-drv ph-dr-${ binding.hasVariable("maternal") && maternal ? "maternal" : "child" }">
    ${ ui.includeFragment("phsurveillance", "handoverNavigation", [ activeTab: review?.closed ? 'done' : (mine && !mine.signed ? 'mine' : 'open'), section: "deathReview", reviewType: type ]) }

    <% if (message) { %><div class="ph-alert ph-alert-success">${ h(message) }</div><% } %>
    <% if (error) { %><div class="ph-alert ph-alert-error">${ h(error) }</div><% } %>

    <% if (review == null) { %>
        <div class="ph-alert ph-alert-error">This review was not found.</div>
    <% } else {
        def formUrl = ui.pageLink('phsurveillance', 'deathReviewForm', [uuid: review.uuid])
        def postUrl = ui.pageLink('phsurveillance', 'deathReview')
        def pdfUrl = '/' + ui.contextPath() + '/module/phsurveillance/deathReviewPdf.form?uuid=' + review.uuid
        def allMembers = (chair ? [chair] : []) + members
        def signedCount = allMembers.count { it.signed }
        def stageClass = [FORM: 'is-form', SIGNING: 'is-signing', CHAIR: 'is-chair', CLOSED: 'is-done'][stage]
        def late = !review.closed && now.after(entryDeadline)
        def open = !review.closed && !review.voided
        def pct = progress[1] ? Math.round(progress[0] * 100 / progress[1]) as int : 0
        def who = maternal ? 'woman' : 'child'
        def hidden = { action, extra = '' -> """<input type="hidden" name="uuid" value="${ attr(review.uuid) }"/><input type="hidden" name="action" value="${ action }"/>${ extra }""" }
        def waiting = allMembers.findAll { !it.signed && (mine == null || it.id != mine.id) && !noAccount.contains(it.id) }
        // One committee seat: who, state, signature, and the buttons to sign or send the signing link.
        def seat = { m, role ->
            def sig = signatures[m.id]
            def isMe = mine?.id == m.id
            def d = details[m.id]
            def outside = external.contains(m.id)
            def noAcc = noAccount.contains(m.id)
            def out = new StringBuilder()
            out << """<li class="ph-drv-seat${ m.signed ? ' is-signed' : '' }${ role == 'Chair' ? ' is-chair' : '' }${ isMe ? ' is-me' : '' }">"""
            out << """<span class="ph-drv-avatar" aria-hidden="true">${ m.signed ? '&#10003;' : h(initials(m.person)) }</span>"""
            out << """<div class="ph-drv-who"><strong>${ h(name(m.person)) }</strong>${ isMe ? ' <em>(you)</em>' : '' }<span class="ph-drv-role">${ role }</span>"""
            out << (outside ? """ <span class="ph-drv-guest" title="Not an EMR user: signs with the link sent to them">no EMR account</span>""" : "")
            def line = [d?.designation, d?.institution].findAll { it }.join(' · ')
            if (line || d?.phone) out << """<span class="ph-drv-meta">${ h(line) }${ line && d?.phone ? ' · ' : '' }${ d?.phone ? '&#128222; ' + h(d.phone) : '' }</span>"""
            out << """</div><div class="ph-drv-state">"""
            if (m.signed) {
                out << """<span class="ph-drv-pill is-ok">Signed ${ fmtTime(m.dateSigned) }</span>"""
                out << """<span class="ph-drv-how">${ sig?.device ? (outside ? '&#9997; by hand, with a link' : '&#9997; by hand') : '&#128274; EMR login' }</span>"""
                if (sig?.device && sig.signatureImage) out << """<img class="ph-drv-sigimg" src="${ attr(sig.signatureImage) }" alt="Signature of ${ attr(name(m.person)) }" title="Typed name: ${ attr(sig.signedName) }"/>"""
                if (changedSince.contains(m.id)) out << """<span class="ph-drv-pill is-late">before the last change</span>"""
            } else if (noAcc) {
                out << """<span class="ph-drv-pill is-late" title="This seat is a person record with no EMR login. Remove it and add the person again: from the list of EMR users, or as not an EMR user.">No EMR account linked: remove and add again</span>"""
            } else {
                out << """<span class="ph-drv-pill ${ role == 'Chair' ? 'is-chair' : 'is-wait' }">${ role == 'Chair' ? 'Signs last' : 'Not signed' }</span>"""
            }
            out << """</div>"""
            if (!m.signed && open && !noAcc && (canLink || isMe)) {
                def dis = formComplete ? '' : ' disabled title="You can sign when the form is complete"'
                out << """<div class="ph-drv-actions">"""
                if (isMe) {
                    out << """<form method="post" action="${ postUrl }">${ hidden('signHere', '<input type="hidden" name="memberId" value="' + m.id + '"/>') }"""
                    out << """<button type="submit" class="ph-drv-btn"${ dis }>&#9997; Draw my signature</button></form>"""
                }
                if (!isMe || !outside) {
                    out << """<form method="post" action="${ postUrl }">${ hidden('link', '<input type="hidden" name="memberId" value="' + m.id + '"/>') }"""
                    out << """<button type="submit" class="ph-drv-btn ${ isMe ? 'is-ghost' : '' }">&#128279; ${ isMe ? 'QR for my phone' : 'Copy link / QR' }</button></form>"""
                }
                out << """</div>"""
            }
            out << """</li>"""
            return out.toString()
        }
    %>
    <% if (review.voided) { %><div class="ph-alert ph-alert-error">This review was voided: ${ h(review.voidReason) }</div><% } %>

    <!-- The deceased -->
    <section class="ph-drv-hero">
        <div class="ph-drv-hero-main">
            <span class="ph-dr-stage ${ stageClass }">${ h(stageLabel) }</span>
            <span class="ph-drv-kind">${ h(title) }</span>
            <h2><a class="ph-drv-patient" href="${ ui.pageLink('coreapps', 'clinicianfacing/patient', [patientId: patient.uuid]) }" title="Open the patient dashboard">${ h(name(patient)) }</a></h2>
            <div class="ph-drv-chips">
                <span><b>ID</b> ${ h(identifier) }</span>
                <span><b>Sex</b> ${ h(patient.gender) }</span>
                <span><b>Age at death</b> ${ h(ageText) }</span>
                <span><b>Died</b> ${ fmtTime(review.deathDate) }</span>
                <span><b>Ward</b> ${ h(ward) }</span>
                <span><b>${ maternal ? 'Date of review' : 'Date of audit' }</b> ${ fmtTime(review.meetingDate) }</span>
            </div>
        </div>
        <div class="ph-drv-hero-side">
            <a class="ph-drv-btn is-light" href="${ ui.pageLink('coreapps', 'clinicianfacing/patient', [patientId: patient.uuid]) }">&#128100; Patient dashboard</a>
            <a class="ph-drv-btn is-light" href="${ pdfUrl }" download>&#8595; PDF${ review.closed ? ' (signed)' : '' }</a>
            <% if (maternal) { %><a class="ph-drv-btn is-light" href="${ ui.pageLink('phsurveillance', 'maternalDeathNotification', [patientId: patient.uuid]) }">&#128231; Notification</a><% } %>
            <span class="${ !review.closed && now.after(reviewDue) ? 'ph-drv-late' : '' }">Review by <strong>${ fmtDay(reviewDue) }</strong></span>
            <span class="${ late ? 'ph-drv-late' : '' }">Enter by <strong>${ fmtDay(entryDeadline) }</strong>${ late ? ' &#9888;' : '' }</span>
        </div>
    </section>

    <!-- Steps -->
    <ol class="ph-drv-steps" aria-label="Progress">
        <li class="is-done"><span>1</span><div>Review started<small>${ fmtDay(review.dateCreated) }</small></div></li>
        <li class="${ formComplete ? 'is-done' : 'is-current' }"><span>2</span><div>Fill the form<small>${ formComplete ? 'complete' : pct + '% answered' }</small></div></li>
        <li class="${ stage == 'CHAIR' || stage == 'CLOSED' ? 'is-done' : (stage == 'SIGNING' ? 'is-current' : '') }"><span>3</span><div>Members sign<small>${ members.count { it.signed } } of ${ members.size() }</small></div></li>
        <li class="${ stage == 'CLOSED' ? 'is-done' : (stage == 'CHAIR' ? 'is-current' : '') }"><span>4</span><div>Chair signs<small>${ review.closed ? fmtDay(review.dateClosed) : 'closes the review' }</small></div></li>
    </ol>

    <% if (links) { %>
    <section class="ph-drv-card ph-drv-share" id="link">
        <div class="ph-drv-head">
            <span class="ph-drv-num">&#128279;</span>
            <div class="ph-drv-title">
                <h3>${ links.size() == 1 ? 'Signing link for ' + h(links[0].name) : 'Signing links for ' + links.size() + ' people' }</h3>
                <p class="ph-hint">Copy each link and send it <strong>only to that person</strong> (SMS, WhatsApp, e-mail). Each link works <strong>once</strong>, until
                    ${ fmtTime(links[0].expires) }; making a new link cancels the earlier one. Shown only now: refresh the page and it is gone.</p>
            </div>
            <% if (links.size() > 1) { %>
                <textarea id="drAllLinks" class="ph-drv-sharetext" hidden readonly>${ h(linksText) }</textarea>
                <button type="button" class="ph-drv-btn is-primary" data-copy="drAllLinks">Copy all messages</button>
            <% } %>
        </div>
        <div class="ph-drv-body">
            <% if (linksReach == 'local') { %>
            <div class="ph-alert ph-alert-warning">These links start with <strong>localhost</strong>: they only open on this computer. An administrator sets
                <em>Smart-device signing address</em> in <em>Handover administration &rarr; Settings</em> to the address others use to reach this EMR
                (for example the public address), then make new links.</div>
            <% } else if (linksReach == 'private') { %>
            <p class="ph-drv-netnote">&#128246; This server has a <strong>private network address</strong>: the links open only on the hospital network (Wi-Fi), not on
                mobile data${ linksConfigured ? '' : '. To send links to people outside, an administrator sets the public address in Handover administration &rarr; Settings' }.</p>
            <% } %>
            <ul class="ph-drv-links">
            <% links.eachWithIndex { l, i -> def sms = l.phone ? 'sms:' + l.phone.replaceAll('[^+0-9]', '') + '?body=' + java.net.URLEncoder.encode(l.message, 'UTF-8').replace('+', '%20') : null %>
                <li>
                    <% if (l.qr) { %><figure class="ph-drv-qrbox"><img id="drQr${ i }" src="${ attr(l.qr) }" alt="QR code of the signing link of ${ attr(l.name) }" width="150" height="150"/>
                        <figcaption><a href="${ attr(l.qr) }" download="signing-qr-${ attr(l.name.replaceAll('[^A-Za-z0-9]+', '-')) }.png">&#8595; Save QR</a> &middot; <button type="button" class="ph-dr-link" data-copy-img="drQr${ i }">Copy QR</button></figcaption></figure><% } %>
                    <div class="ph-drv-linkbody">
                        <strong>${ h(l.name) }</strong> <span class="ph-drv-role">${ l.chair ? 'Chair' : 'Member' }</span>
                        ${ l.external ? '<span class="ph-drv-guest">no EMR account: types their name and signs</span>' : '<span class="ph-hint">EMR user: enters their own password</span>' }
                        ${ l.phone ? '<span class="ph-drv-meta">&#128222; ' + h(l.phone) + '</span>' : '' }
                        <input type="text" id="drLink${ i }" class="ph-drv-url" value="${ attr(l.url) }" readonly onclick="this.select()"/>
                        <textarea id="drMsg${ i }" hidden readonly>${ h(l.message) }</textarea>
                        <div class="ph-drv-row">
                            <button type="button" class="ph-drv-btn is-primary" data-copy="drLink${ i }">&#128203; Copy link</button>
                            <button type="button" class="ph-drv-btn" data-copy="drMsg${ i }">Copy message</button>
                            <a class="ph-drv-btn is-ghost" href="${ attr(l.whatsapp) }" target="_blank" rel="noopener">WhatsApp</a>
                            <% if (sms) { %><a class="ph-drv-btn is-ghost" href="${ attr(sms) }">SMS</a><% } %>
                            <button type="button" class="ph-drv-btn is-ghost" data-share="drMsg${ i }" hidden>Share&hellip;</button>
                        </div>
                    </div>
                </li>
            <% } %>
            </ul>
        </div>
    </section>
    <% } %>

    <!-- 1. The form -->
    <section class="ph-drv-card">
        <div class="ph-drv-head">
            <span class="ph-drv-num ${ formComplete ? 'is-done' : '' }">${ formComplete ? '&#10003;' : '1' }</span>
            <div class="ph-drv-title">
                <h3>${ h(formTitle) }</h3>
                <p class="ph-hint">${ formStarted ? 'Last saved ' + fmtTime(formChanged) + ' by ' + h(name(review.formSavedBy?.person)) : 'Not started. The ' + who + '\'s details are filled from the EMR' + (maternal ? ' and the death notification.' : '.') }</p>
            </div>
            <div class="ph-drv-ring" style="--pct:${ pct }"><span>${ pct }%</span></div>
        </div>
        <div class="ph-drv-body">
            <% if (open) { %>
                <a class="ph-drv-btn is-primary is-big" href="${ formUrl }">${ !formStarted ? '&#9998; Fill the form' : (formComplete ? '&#9998; Edit the form' : '&#9998; Continue the form') }</a>
            <% } %>
            <% if (formStarted && missing) { %>
                <div class="ph-drv-missing">
                    <strong>${ missing.size() } required question${ missing.size() == 1 ? '' : 's' } left before signing</strong>
                    <div class="ph-drv-tags">
                        <% missing.each { q -> %><a href="${ formUrl }#q-${ q.key }">${ q.number ? 'Q' + q.number + ' &middot; ' : '' }${ h(q.label) }</a><% } %>
                    </div>
                </div>
            <% } else if (formComplete) { %>
                <p class="ph-drv-okline">&#10003; Every required question is answered (${ progress[0] } of ${ progress[1] } questions). The committee can sign.</p>
            <% } %>
            <% if (changedSince) { %>
                <div class="ph-alert ph-alert-warning">The form was changed after ${ changedSince.size() } signature${ changedSince.size() == 1 ? '' : 's' }; check the change with ${ changedSince.size() == 1 ? 'that person' : 'them' }.</div>
            <% } %>
            <% if (formStarted && maternal) { %>
            <dl class="ph-drv-conclusion">
                <div class="is-wide"><dt>Cause of death</dt><dd class="ph-dr-pre">${ facts.cause ? h(facts.cause) : '<span class="ph-hint">Not recorded yet</span>' }</dd></div>
                <div><dt>ICD-MM classification</dt><dd>${ facts.icdmm ? h(facts.icdmm) : '<span class="ph-hint">Not recorded yet</span>' }</dd></div>
                <div><dt>The woman was</dt><dd>${ facts.womanWas ? h(facts.womanWas) : '<span class="ph-hint">-</span>' }</dd></div>
                <div class="is-wide"><dt>Delays (modifiable factors)</dt><dd>
                    <% if (facts.delays) { %><ul><% facts.delays.each { f -> %><li>${ h(f) }</li><% } %></ul>
                    <% } else { %><span class="ph-hint">None recorded</span><% } %></dd></div>
                <div class="is-wide"><dt>Response plan</dt><dd>
                    <% if (facts.plan) { %>
                    <table class="ph-table ph-compact-table"><thead><tr><% facts.planColumns.each { c -> %><th>${ h(c.endsWith('|date') ? c.substring(0, c.length() - 5) : c) }</th><% } %></tr></thead>
                        <tbody><% facts.plan.each { r -> %><tr><% r.each { v -> %><td>${ h(v) }</td><% } %></tr><% } %></tbody></table>
                    <% } else { %><span class="ph-hint">Not recorded yet</span><% } %></dd></div>
            </dl>
            <% } else if (formStarted) { %>
            <dl class="ph-drv-conclusion">
                <div><dt>Final diagnosis</dt><dd>${ facts.diagnosis ? h(facts.diagnosis) : '<span class="ph-hint">Not recorded yet</span>' }</dd></div>
                <div><dt>Contributing factors</dt><dd>
                    <% if (facts.factors) { %><ul><% facts.factors.each { f -> %><li>${ h(f) }</li><% } %></ul>
                    <% } else { %><span class="ph-hint">${ facts.factorsPresent == 'No' ? 'None' : 'Not recorded yet' }</span><% } %></dd></div>
                <div class="is-wide"><dt>Recommendations and key actions</dt><dd class="ph-dr-pre">${ facts.recommendations ? h(facts.recommendations) : '<span class="ph-hint">Not recorded yet</span>' }</dd></div>
            </dl>
            <% } %>
        </div>
    </section>

    <!-- 2. Signatures -->
    <section class="ph-drv-card" id="team">
        <div class="ph-drv-head">
            <span class="ph-drv-num ${ review.closed ? 'is-done' : '' }">${ review.closed ? '&#10003;' : '2' }</span>
            <div class="ph-drv-title">
                <h3>${ maternal ? 'Attendance and signatures' : 'Committee signatures' }</h3>
                <p class="ph-hint">Anyone can be on the committee. <strong>EMR users</strong> sign only as themselves: logged in to their own account, or on a phone with
                    their link and their own password. <strong>People without an EMR account</strong> sign with the one-time link sent to them: they type their name
                    and draw their signature. Members sign in any order; the chair signs last, which closes the review.</p>
            </div>
            <span class="ph-drv-count">${ signedCount }<small>/${ allMembers.size() } signed</small></span>
        </div>
        <div class="ph-drv-body">
            <% if (open && !formComplete) { %>
                <div class="ph-drv-gate">&#128274; Signing opens when every required question of the form is answered.
                    ${ formStarted ? missing.size() + ' left.' : 'Fill the form first.' }</div>
            <% } %>

            <% if (mine && !mine.signed && open && formComplete) { %>
            <div class="ph-drv-mine" id="sign">
                <form method="post" action="${ postUrl }" onsubmit="return confirm('Sign this review as ${ attr(ui.escapeJs(name(mine.person))) }?')">
                    ${ hidden('sign') }
                    <h4>${ mine.role == 'CHAIR' ? 'Your signature as chair' : 'Your signature' }</h4>
                    <blockquote>${ h(mine.role == 'CHAIR' ? chairStatement : signStatement) }</blockquote>
                    <% if (signBlocked && !(mine.role == 'CHAIR' && unsignedMembers)) { %>
                        <p class="ph-hint">${ h(signBlocked) }</p>
                    <% } else { %>
                        <% if (mine.role == 'CHAIR' && unsignedMembers) { %>
                            <div class="ph-alert ph-alert-warning">Not signed yet: ${ h(unsignedMembers.collect { name(it.person) }.join(', ')) }. Wait for them, or write why they did not sign.</div>
                            <label class="ph-dr-field ph-dr-wide"><span>Why they did not sign <em>*</em></span>
                                <textarea name="closeNote" rows="2" maxlength="2000" required placeholder="e.g. the district supervisor could not attend"></textarea></label>
                        <% } %>
                        <div class="ph-drv-row">
                            <button type="submit" class="ph-drv-btn is-primary is-big">&#128274; ${ mine.role == 'CHAIR' ? 'Sign and close the review' : 'Sign' }</button>
                            <span class="ph-hint">or <em>Draw my signature</em> on your row below, to add a handwritten signature.</span>
                        </div>
                    <% } %>
                </form>
            </div>
            <% } %>

            <% if (open && canLink && waiting) { %>
            <form method="post" action="${ postUrl }" class="ph-drv-allinks">
                ${ hidden('links') }
                <button type="submit" class="ph-drv-btn is-primary">&#128279; Signing links for everyone still to sign (${ waiting.size() })</button>
                <span class="ph-hint">One link and QR code per person, to copy and send. Valid ${ linkHours } hours.${ formComplete ? '' : ' They can open it now; signing opens when the form is complete.' }</span>
            </form>
            <% } %>

            <ul class="ph-drv-seats">
                <% if (chair) { %>${ seat(chair, 'Chair') }<% } %>
                <% members.each { m -> %>${ seat(m, 'Member') }<% } %>
            </ul>
            <% if (!members) { %><p class="ph-hint">No members yet: add the people who attend the review below.</p><% } %>
            <% if (review.closeNote) { %><p class="ph-dr-note"><strong>Chair's note:</strong> ${ h(review.closeNote) }</p><% } %>
            <% if (facts.otherParticipants) { %>
                <p class="ph-dr-note"><strong>Other people present</strong> <span class="ph-hint">(do not sign)</span>:<br/><span class="ph-dr-pre">${ h(facts.otherParticipants) }</span></p>
            <% } %>

            <% if (open) { %>
            <div class="ph-drv-add">
                <form method="post" action="${ postUrl }" onsubmit="return drm.check(this)">
                    ${ hidden('addMembers') }
                    <div id="drAddNow"></div>
                    <div class="ph-drv-row">
                        <button type="button" class="ph-drv-btn is-ghost" onclick="drm.add('drAddNow', 'm'); document.getElementById('drAddSave').hidden = false;">+ EMR user</button>
                        <button type="button" class="ph-drv-btn is-ghost" onclick="drm.add('drAddNow', 'm', {kind: 'guest'}); document.getElementById('drAddSave').hidden = false;">+ Someone without an EMR account</button>
                        <button type="submit" class="ph-drv-btn is-primary" id="drAddSave" hidden>Save participants</button>
                    </div>
                </form>
                <% if (canAddSelf) { %>
                <form method="post" action="${ postUrl }">
                    ${ hidden('addSelf') }
                    <button type="submit" class="ph-drv-btn is-ghost">+ Add me to the committee</button>
                </form>
                <% } %>
            </div>
            <% } %>

            <% if (canManage) { %>
            <details class="ph-dr-manage">
                <summary>Designation, institution and phone of the participants</summary>
                <form method="post" action="${ postUrl }">
                    ${ hidden('details') }
                    <table class="ph-table ph-compact-table ph-drv-details">
                        <thead><tr><th>Name</th><th>Designation</th><th>Institution / dept</th><th>Phone</th></tr></thead>
                        <tbody>
                        <% allMembers.each { m -> def d = details[m.id] %>
                            <tr><td>${ h(name(m.person)) }${ m == chair ? ' <span class="ph-drv-role">Chair</span>' : '' }${ external.contains(m.id) ? ' <span class="ph-drv-guest">no EMR account</span>' : '' }</td>
                                <td><input type="text" name="d${ m.id }Designation" value="${ attr(d?.designation) }" maxlength="120"/></td>
                                <td><input type="text" name="d${ m.id }Institution" value="${ attr(d?.institution) }" maxlength="160"/></td>
                                <td><input type="tel" name="d${ m.id }Phone" value="${ attr(d?.phone) }" maxlength="40" pattern="[+0-9 ()./-]{6,40}"/></td></tr>
                        <% } %>
                        </tbody>
                    </table>
                    <p class="ph-hint">The phone of someone without an EMR account is checked when they sign (they enter its last 3 digits).</p>
                    <button type="submit" class="ph-drv-btn is-primary">Save details</button>
                </form>
            </details>
            <details class="ph-dr-manage">
                <summary>Change the chair, remove someone, or set the date of the ${ maternal ? 'review' : 'audit' }</summary>
                <form method="post" action="${ postUrl }" onsubmit="return drm.check(this, {allowEmpty: true})">
                    ${ hidden('team') }
                    <label class="ph-dr-field"><span>${ maternal ? 'Date of review' : 'Date of audit' }</span><input type="datetime-local" name="meetingDate" value="${ attr(isoTime(review.meetingDate)) }"/></label>
                    <% if (chair && !chair.signed) { def promotable = members.findAll { !it.signed && !noAccount.contains(it.id) } %>
                    <fieldset class="ph-drv-chairpick"><legend>Change the chair (optional)</legend>
                        <% if (promotable) { %>
                        <label class="ph-dr-field"><span>Make a member the chair</span>
                            <select name="chairMemberId" onchange="document.getElementById('drNewChairBox').hidden = !!this.value">
                                <option value="">-- keep ${ h(name(chair.person)) } --</option>
                                <% promotable.each { m -> %><option value="${ m.id }">${ h(name(m.person)) }</option><% } %>
                            </select>
                        </label>
                        <label class="ph-dr-check"><input type="checkbox" name="keepOldChair" value="1" checked/> Keep ${ h(name(chair.person)) } on the committee as a member</label>
                        <% } %>
                        <div id="drNewChairBox">
                            <p class="ph-hint">${ promotable ? 'or someone not on the committee:' : 'New chair:' }</p>
                            <div id="drNewChair"></div>
                            <button type="button" class="ph-drv-btn is-ghost" onclick="if (!document.querySelector('#drNewChair .ph-drm-row')) drm.add('drNewChair', 'c', {single: true}); this.hidden = true;">Choose a new chair</button>
                        </div>
                    </fieldset>
                    <% } %>
                    <% def removable = members.findAll { !it.signed } %>
                    <% if (removable) { %>
                    <fieldset><legend>Remove members who have not signed</legend>
                        <% removable.each { m -> %><label class="ph-dr-check"><input type="checkbox" name="removeMemberIds" value="${ m.id }"/> ${ h(name(m.person)) }</label><% } %>
                    </fieldset>
                    <% } %>
                    <p class="ph-hint">Signed participants always stay. Every change is written to the audit log.</p>
                    <button type="submit" class="ph-drv-btn is-primary">Save</button>
                </form>
            </details>
            <% } %>
        </div>
    </section>

    <% if (answered) { %>
    <details class="ph-drv-card ph-dr-answers">
        <summary><h3>All answers of the form</h3><span class="ph-hint">${ progress[0] } questions answered</span></summary>
        <% answered.each { sec -> %>
            <h4 class="ph-dr-answers-sec">${ h(sec.title) }</h4>
            <table class="ph-table ph-compact-table">
                <tbody>
                <% def grid = null; sec.rows.each { r -> if (r[0] && r[0] != grid) { %>
                    <tr class="ph-dr-group"><th colspan="2">${ h(r[0]) }</th></tr>
                <% } ; grid = r[0] %>
                    <tr><td class="ph-dr-q${ r[0] ? ' ph-dr-indent' : '' }">${ h(r[1]) }</td><td class="ph-dr-pre">${ h(r[2]) }</td></tr>
                <% } %>
                </tbody>
            </table>
        <% } %>
    </details>
    <% } %>

    <% if (canVoid) { %>
    <details class="ph-drv-card ph-dr-danger">
        <summary>Void this review (administrators)</summary>
        <form method="post" action="${ postUrl }" onsubmit="return confirm('Void this review? The ${ who } will be listed again under Deaths to review.')">
            ${ hidden('void') }
            <label class="ph-dr-field ph-dr-wide"><span>Reason <em>*</em></span><input type="text" name="reason" maxlength="255" required/></label>
            <p class="ph-hint">The voided review, its answers and signatures stay in the database and the audit log.</p>
            <button type="submit" class="ph-btn-danger">Void the review</button>
        </form>
    </details>
    <% } %>

    ${ ui.includeFragment("phsurveillance", "deathReviewPeople", [providers: providers, externals: externals]) }
    <% } %>
</div>

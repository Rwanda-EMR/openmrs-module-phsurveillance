<%
    ui.decorateWith("appui", "standardEmrPage")
    ui.includeCss("phsurveillance", "phsurveillance.css")
    ui.includeJavascript("phsurveillance", "death-review.js")
    def h = { value -> value == null ? '' : ui.escapeHtml(value.toString()) }
    def attr = { value -> value == null ? '' : ui.escapeAttribute(value.toString()) }
    def fmtTime = { d -> d == null ? '-' : new java.text.SimpleDateFormat('dd MMM yyyy HH:mm', java.util.Locale.ENGLISH).format(d) }
    def name = { p -> p?.personName?.fullName ?: '-' }
    def field = { q -> 'a_' + q.key }
    def show = { q -> q.showKey ? " data-show-key=\"${ attr(q.showKey) }\" data-show-value=\"${ attr(q.showValue) }\"" : '' }
    def req = { q -> q.required ? ' <em title="Required">*</em>' : '' }
    def missingKeys = missing.collect { it.key } as Set
    def sent = notification?.notified
    def voided = notification?.voided
    def editable = patient && !sent && !isMan
%>
<script type="text/javascript">
    var breadcrumbs = [
        { icon: "icon-home", link: '/' + OPENMRS_CONTEXT_PATH + '/index.htm' },
        <% if (patient) { %>{ label: "${ ui.escapeJs(name(patient)) }", link: '${ ui.pageLink("coreapps", "clinicianfacing/patient", [patientId: patient.uuid]) }' },<% } %>
        { label: "Maternal death notification" }
    ];
</script>

<div class="ph-page ph-dr ph-drf ph-mdn ph-dr-maternal">
    ${ ui.includeFragment("phsurveillance", "handoverNavigation", [ activeTab: 'todo', section: "deathReview", reviewType: 'MATERNAL' ]) }

    <% if (message) { %><div class="ph-alert ph-alert-success">${ h(message) }</div><% } %>
    <% if (error) { %><div class="ph-alert ph-alert-error">${ h(error) }</div><% } %>

    <% if (!patient) { %>
        <div class="ph-alert ph-alert-error">Open this page from the patient's dashboard (General Actions), or from Death Review &rarr; Maternal &rarr; Deaths to review.</div>
    <% } else { %>

    <section class="ph-drv-hero ph-drf-hero">
        <div class="ph-drv-hero-main">
            <span class="ph-dr-stage ${ sent ? 'is-done' : 'is-form' }">${ voided ? 'Voided' : (sent ? 'Notified ' + fmtTime(notification.dateNotified) : (notification ? 'Draft' : 'Not notified')) }</span>
            <h2>Maternal death notification &middot; <a class="ph-drv-patient" href="${ ui.pageLink('coreapps', 'clinicianfacing/patient', [patientId: patient.uuid]) }" title="Open the patient dashboard">${ h(name(patient)) }</a></h2>
            <div class="ph-drv-chips">
                <span><b>ID</b> ${ h(identifier) }</span>
                <span><b>Sex</b> ${ h(patient.gender) }</span>
                <span><b>Form</b> MPCDSR Annex 3, within 24 hours</span>
                <span><b>Sent to</b> ${ h(emailTo) }${ emailCc ? ' (copy ' + h(emailCc) + ')' : '' }</span>
            </div>
        </div>
        <div class="ph-drv-hero-side">
            <a class="ph-drv-btn is-light" href="${ ui.pageLink('coreapps', 'clinicianfacing/patient', [patientId: patient.uuid]) }">&#128100; Patient dashboard</a>
            <% if (pdfUrl) { %><a class="ph-drv-btn is-light" href="/${ ui.contextPath() }${ pdfUrl }" download>&#8595; PDF</a><% } %>
            <% if (review) { %><a class="ph-drv-btn is-light" href="${ ui.pageLink('phsurveillance', 'deathReview', [uuid: review.uuid]) }">Maternal death review</a>
            <% } else if (sent) { %><a class="ph-drv-btn is-light" href="${ ui.pageLink('phsurveillance', 'deathReviews', [type: 'MATERNAL', tab: 'todo', start: patient.patientId]) }#drStartTitle">Start the review</a><% } %>
        </div>
    </section>

    <% if (isMan) { %><div class="ph-alert ph-alert-error">This patient is recorded as a man: a maternal death notification is for women.</div><% } %>
    <% if (voided) { %><div class="ph-alert ph-alert-error">This notification was voided: ${ h(notification.voidReason) }</div><% } %>
    <% if (!patient.dead && !sent) { %><div class="ph-alert ph-alert-warning">The death is not recorded on the patient's record in the EMR. Enter the date and time of death below; record the death on the patient too (Mark patient deceased).</div><% } %>
    <% if (editable && !mailReady) { %><div class="ph-alert ph-alert-warning">The EMR has no e-mail server set (setting <code>mail.smtp_host</code>), so the e-mail cannot leave. You can still sign: then download the PDF and send it.</div><% } %>

    <% if (sent) { %>
    <section class="ph-drv-card">
        <div class="ph-drv-head">
            <span class="ph-drv-num is-done">&#10003;</span>
            <div class="ph-drv-title"><h3>Notified</h3>
                <p class="ph-hint">Signed by ${ h(name(notification.notifiedBy?.person)) } on ${ fmtTime(notification.dateNotified) }. A sent notification no longer changes.</p></div>
        </div>
        <div class="ph-drv-body">
            <% if (notification.emailSent && !notification.emailError) { %>
                <p class="ph-drv-okline">&#9993; E-mailed to ${ h(notification.emailTo) } on ${ fmtTime(notification.emailSent) }.</p>
            <% } else if (notification.emailError) { %>
                <div class="ph-alert ph-alert-error">The e-mail to ${ h(notification.emailTo) } failed: ${ h(notification.emailError) }</div>
            <% } %>
            <% if (!voided) { %>
            <form method="post" class="ph-drv-row">
                <input type="hidden" name="patientId" value="${ attr(patient.uuid) }"/>
                <input type="hidden" name="action" value="resend"/>
                <button type="submit" class="ph-drv-btn">&#9993; Send the e-mail again</button>
                <span class="ph-hint">to ${ h(emailTo) }</span>
            </form>
            <% } %>
            <% if (notification.signatureImage) { %><p><img class="ph-drv-sigimg" src="${ attr(notification.signatureImage) }" alt="Signature"/></p><% } %>
        </div>
    </section>
    <% } %>

    <div class="ph-mdn-doc">
        <div><small>Republic of Rwanda &middot; Ministry of Health &middot; MPCDSR Annex 3</small>
            <h3>Notification and identification form for a maternal death in a health facility</h3></div>
        <span class="ph-mdn-deadline">&#9201; Within 24 hours of the death</span>
    </div>

    <form method="post" id="drfForm" class="ph-mdn-form" autocomplete="off" novalidate>
        <input type="hidden" name="patientId" value="${ attr(patient.uuid) }"/>
        <input type="hidden" name="action" id="mdnAction" value="save"/>
        <input type="hidden" name="signature" id="mdnSignature"/>
        <nav class="ph-mdn-steps" aria-label="Sections of the notification">
            <% form.sections.eachWithIndex { s, si -> %><button type="button" data-step="${ si }" class="${ si == 0 ? 'is-on' : '' }"><span>${ si + 1 }</span>${ h(s.title) }<i class="ph-mdn-stepmark"></i></button><% } %>
            <% if (editable) { %><button type="button" data-step="${ form.sections.size() }"><span>${ form.sections.size() + 1 }</span>Sign and send</button><% } %>
        </nav>
        <div class="ph-mdn-fields${ editable ? '' : ' is-locked' }">
        <% form.sections.eachWithIndex { s, si -> %>
            <section class="ph-dr-card ph-drf-section ph-mdn-step" data-step-panel="${ si }" data-sec="${ s.code }" ${ si == 0 ? '' : 'hidden' }>
                <div class="ph-drf-sechead">
                    <span class="ph-drf-letter">${ s.code }</span>
                    <div><h3>${ h(s.title) }</h3></div>
                </div>
                <% if (s.intro) { %><p class="ph-hint ph-drf-intro">${ h(s.intro) }</p><% } %>
                <% s.questions.each { q -> %>
                <div class="ph-drf-q${ missingKeys.contains(q.key) ? ' is-missing' : '' }${ q.type == 'textarea' || (q.type == 'choice' && q.options.size() > 3) ? ' is-wide' : '' }${ q.prefilled && values[q.key] ? ' is-prefilled' : '' }" id="q-${ attr(q.key) }" data-key="${ attr(q.key) }"${ show(q) }>
                    <label class="ph-drf-label" for="${ field(q) }">${ q.number ? '<span class="ph-mdn-num">' + h(q.number) + '</span>' : '' }${ h(q.label) }${ req(q) }</label>
                    <div class="ph-drf-input">
                    <% if (q.type == 'choice') { %>
                        <div class="ph-drf-pills" role="radiogroup" aria-label="${ attr(q.label) }">
                            <% q.options.each { o -> %><label class="ph-drf-pill"><input type="radio" name="${ field(q) }" value="${ attr(o) }" ${ values[q.key] == o ? 'checked' : '' } ${ q.required ? 'data-required' : '' }/><span>${ h(o) }</span></label><% } %>
                        </div>
                    <% } else if (q.type == 'textarea') { %>
                        <textarea class="ph-drf-wL" name="${ field(q) }" id="${ field(q) }" rows="3" maxlength="4000" ${ q.required ? 'data-required' : '' }>${ h(values[q.key]) }</textarea>
                    <% } else if (q.type == 'date') { %>
                        <input class="ph-drf-wS" type="date" name="${ field(q) }" id="${ field(q) }" value="${ attr(values[q.key]) }" max="${ today }" ${ q.required ? 'data-required' : '' }/>
                    <% } else if (q.type == 'time') { %>
                        <input class="ph-drf-wS" type="time" name="${ field(q) }" id="${ field(q) }" value="${ attr(values[q.key]) }" ${ q.required ? 'data-required' : '' }/>
                    <% } else if (q.type == 'number') { %>
                        <input class="ph-drf-wS" type="number" name="${ field(q) }" id="${ field(q) }" value="${ attr(values[q.key]) }" min="0" max="${ q.max as long }" step="1" inputmode="numeric" ${ q.required ? 'data-required' : '' }/>
                    <% } else { %>
                        <input class="ph-drf-w${ q.width }" type="${ q.key == 'surveillance_phone' ? 'tel' : 'text' }" name="${ field(q) }" id="${ field(q) }" value="${ attr(values[q.key]) }" maxlength="255" ${ q.required ? 'data-required' : '' }/>
                    <% } %>
                    <% if (q.hint) { %><small class="ph-hint">${ h(q.hint) }</small><% } %>
                    <% if (q.prefilled && editable) { %><small class="ph-hint ph-drf-emr">From the EMR, check it</small><% } %>
                    </div>
                </div>
                <% } %>
                <div class="ph-mdn-stepnav">
                    <% if (si > 0) { %><button type="button" class="ph-drv-btn is-ghost" data-step="${ si - 1 }">&larr; ${ h(form.sections[si - 1].title) }</button><% } else { %><span></span><% } %>
                    <% if (si < form.sections.size() - 1) { %><button type="button" class="ph-drv-btn is-primary" data-step="${ si + 1 }">Next: ${ h(form.sections[si + 1].title) } &rarr;</button>
                    <% } else if (editable) { %><button type="button" class="ph-drv-btn is-primary" data-step="${ si + 1 }">Next: sign and send &rarr;</button><% } %>
                </div>
            </section>
        <% } %>
        </div>

        <% if (editable) { %>
        <section class="ph-drv-card ph-mdn-sign ph-mdn-step" data-step-panel="${ form.sections.size() }" hidden>
            <div class="ph-drv-head">
                <span class="ph-drv-num">&#9997;</span>
                <div class="ph-drv-title"><h3>Sign and send</h3>
                    <p class="ph-hint">You sign as <strong>${ h(name(org.openmrs.api.context.Context.authenticatedUser?.person)) }</strong>. The date and time of notification are recorded,
                        and the form is e-mailed as a PDF to <strong>${ h(emailTo) }</strong>. After sending it can no longer change.</p></div>
            </div>
            <div class="ph-drv-body">
                <div class="ph-drf-check" id="drfCheck" hidden><strong>Still required:</strong> <div class="ph-drv-tags" id="drfCheckList"></div></div>
                <div class="ph-mdn-padhead"><span>Your signature <em>*</em></span><button type="button" class="ph-dr-link" id="mdnClear">Clear</button></div>
                <canvas id="mdnPad" class="ph-mdn-pad" aria-label="Signature box"></canvas>
                <div class="ph-drv-row">
                    <button type="submit" class="ph-drv-btn is-ghost" data-action="save">&#128190; Save draft</button>
                    <button type="submit" class="ph-drv-btn is-primary is-big" data-action="send" id="mdnSend">&#9993; Sign and send the notification</button>
                </div>
            </div>
        </section>
        <div class="ph-mdn-bar">
            <span id="mdnCount" class="ph-hint"></span>
            <button type="submit" class="ph-drv-btn is-ghost" data-action="save">&#128190; Save draft</button>
            <button type="button" class="ph-drv-btn is-primary" data-step="${ form.sections.size() }">&#9997; Sign and send &rarr;</button>
        </div>
        <% } %>
    </form>

    <% if (canVoid) { %>
    <details class="ph-drv-card ph-dr-danger">
        <summary>Void this notification (administrators)</summary>
        <form method="post" onsubmit="return confirm('Void this notification?')">
            <input type="hidden" name="patientId" value="${ attr(patient.uuid) }"/>
            <input type="hidden" name="action" value="void"/>
            <label class="ph-dr-field ph-dr-wide"><span>Reason <em>*</em></span><input type="text" name="reason" maxlength="255" required/></label>
            <button type="submit" class="ph-btn-danger">Void</button>
        </form>
    </details>
    <% } %>
    <% } %>
</div>

<script type="text/javascript">
(function () {
    var form = document.getElementById('drfForm');
    if (!form) return;
    function value(key) {
        var els = form.elements['a_' + key];
        if (!els) return '';
        if (els.length !== undefined && els.tagName === undefined) {
            for (var i = 0; i < els.length; i++) if (els[i].checked) return els[i].value;
            return '';
        }
        return (els.value || '').trim();
    }
    function missing() {
        var out = [], qs = form.querySelectorAll('.ph-drf-q[data-key]');
        for (var i = 0; i < qs.length; i++)
            if (!qs[i].hidden && qs[i].querySelector('[data-required]') && value(qs[i].getAttribute('data-key')) === '') out.push(qs[i]);
        return out;
    }
    function showMissing() {
        var list = document.getElementById('drfCheckList');
        if (!list) return;
        var m = missing();
        list.innerHTML = '';
        m.forEach(function (q) {
            var a = document.createElement('a');
            a.href = '#' + q.id;
            a.onclick = function (ev) { ev.preventDefault(); step(q.closest('[data-step-panel]').getAttribute('data-step-panel')); setTimeout(function () { q.scrollIntoView({ behavior: 'smooth', block: 'center' }); }, 50); };
            a.textContent = q.querySelector('.ph-drf-label').textContent.split('*').join('').trim();
            list.appendChild(a);
        });
        document.getElementById('drfCheck').hidden = !m.length;
        var count = document.getElementById('mdnCount');
        if (count) count.textContent = m.length ? m.length + ' required answer' + (m.length === 1 ? '' : 's') + ' missing' : 'All required answers given: sign below';
    }
    // One section at a time.
    var page = document.querySelector('.ph-mdn');
    // A sent notification is read-only: lock its answers, not the Back / Next buttons.
    var locked = page.querySelectorAll('.ph-mdn-fields.is-locked input, .ph-mdn-fields.is-locked select, .ph-mdn-fields.is-locked textarea, .ph-mdn-fields.is-locked .ph-drf-input button');
    for (var lk = 0; lk < locked.length; lk++) locked[lk].disabled = true;
    function step(n) {
        var panels = page.querySelectorAll('[data-step-panel]');
        for (var i = 0; i < panels.length; i++) panels[i].hidden = panels[i].getAttribute('data-step-panel') !== String(n);
        var tabs = page.querySelectorAll('.ph-mdn-steps [data-step]');
        for (var t = 0; t < tabs.length; t++) tabs[t].classList.toggle('is-on', tabs[t].getAttribute('data-step') === String(n));
        page.querySelector('.ph-mdn-steps').scrollIntoView({ behavior: 'smooth', block: 'start' });
        if (window.mdnResize) window.mdnResize();
    }
    window.mdnStep = step;
    page.addEventListener('click', function (e) {
        var b = e.target.closest && e.target.closest('[data-step]');
        if (b) { e.preventDefault(); step(b.getAttribute('data-step')); }
    });
    function marks() {
        var panels = page.querySelectorAll('.ph-mdn-fields [data-step-panel]');
        for (var i = 0; i < panels.length; i++) {
            var n = 0, qs = panels[i].querySelectorAll('.ph-drf-q[data-key]');
            for (var j = 0; j < qs.length; j++) if (qs[j].querySelector('[data-required]') && value(qs[j].getAttribute('data-key')) === '') n++;
            var tab = page.querySelector('.ph-mdn-steps [data-step="' + panels[i].getAttribute('data-step-panel') + '"] .ph-mdn-stepmark');
            if (tab) { tab.textContent = n ? n + ' to fill' : '✓'; tab.classList.toggle('is-ok', !n); }
        }
    }
    form.addEventListener('change', marks);
    form.addEventListener('input', marks);
    marks();
    form.addEventListener('change', showMissing);
    form.addEventListener('input', showMissing);

    // Signature pad.
    var pad = document.getElementById('mdnPad'), drawn = false;
    if (pad) {
        var ctx = pad.getContext('2d'), down = false;
        function size() {
            var r = pad.getBoundingClientRect(), ratio = window.devicePixelRatio || 1;
            pad.width = r.width * ratio; pad.height = r.height * ratio;
            ctx.setTransform(ratio, 0, 0, ratio, 0, 0);
            ctx.lineWidth = 2.2; ctx.lineCap = 'round'; ctx.lineJoin = 'round'; ctx.strokeStyle = '#0b2e4f';
            drawn = false;
        }
        function at(e) { var r = pad.getBoundingClientRect(); return { x: e.clientX - r.left, y: e.clientY - r.top }; }
        pad.addEventListener('pointerdown', function (e) { down = true; pad.setPointerCapture(e.pointerId); var p = at(e); ctx.beginPath(); ctx.moveTo(p.x, p.y); e.preventDefault(); });
        pad.addEventListener('pointermove', function (e) { if (!down) return; var p = at(e); ctx.lineTo(p.x, p.y); ctx.stroke(); drawn = true; e.preventDefault(); });
        pad.addEventListener('pointerup', function () { down = false; });
        pad.addEventListener('pointercancel', function () { down = false; });
        document.getElementById('mdnClear').addEventListener('click', function () { ctx.clearRect(0, 0, pad.width, pad.height); drawn = false; });
        size();
        window.mdnResize = function () { if (!drawn) size(); };
        window.addEventListener('resize', window.mdnResize);
    }

    var action = 'save';
    form.addEventListener('click', function (e) {
        var b = e.target.closest && e.target.closest('[data-action]');
        if (b) action = b.getAttribute('data-action');
    });
    form.addEventListener('submit', function (e) {
        document.getElementById('mdnAction').value = action;
        if (action !== 'send') return;
        var m = missing();
        if (m.length) { e.preventDefault(); showMissing(); step(m[0].closest('[data-step-panel]').getAttribute('data-step-panel')); alert('Answer every required question before signing.'); return; }
        if (!drawn) { e.preventDefault(); pad.scrollIntoView({ behavior: 'smooth', block: 'center' }); alert('Draw your signature in the box.'); return; }
        if (!confirm('Sign the notification and e-mail it to ${ ui.escapeJs(emailTo ?: '') }? It can no longer be changed after.')) { e.preventDefault(); return; }
        document.getElementById('mdnSignature').value = pad.toDataURL('image/png');
    });
    showMissing();
})();
</script>

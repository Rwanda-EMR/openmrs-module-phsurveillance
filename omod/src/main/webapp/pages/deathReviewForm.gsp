<%
    ui.decorateWith("appui", "standardEmrPage")
    ui.includeCss("phsurveillance", "phsurveillance.css")
    def h = { value -> value == null ? '' : ui.escapeHtml(value.toString()) }
    def attr = { value -> value == null ? '' : ui.escapeAttribute(value.toString()) }
    def name = { p -> p?.personName?.fullName ?: '-' }
    def missingKeys = missing.collect { it.key } as Set
    def field = { q -> 'a_' + q.key }
    def show = { q -> q.showKey ? " data-show-key=\"${ attr(q.showKey) }\" data-show-value=\"${ attr(q.showValue) }\"" : '' }
    def req = { q -> q.required ? ' <em title="Required before signing">*</em>' : '' }
    def ticked = { q -> (multiValues[q.key] ?: []) as Set }
    def tableRows = { q -> rowValues[q.key] ?: [] }
    def colTitle = { c -> c.endsWith('|date') ? c.substring(0, c.length() - 5) : c }
    def colDate = { c -> c.endsWith('|date') }
%>
<script type="text/javascript">
    var breadcrumbs = [
        { icon: "icon-home", link: '/' + OPENMRS_CONTEXT_PATH + '/index.htm' },
        { label: "${ ui.escapeJs(title) }", link: '${ ui.pageLink("phsurveillance", "deathReviews", [type: type]) }' },
        { label: "${ ui.escapeJs(name(patient)) }", link: '${ ui.pageLink("phsurveillance", "deathReview", [uuid: review.uuid]) }' },
        { label: "${ ui.escapeJs(formTitle) }" }
    ];
</script>

<div class="ph-page ph-dr ph-drf ph-drf-${ type == 'MATERNAL' ? 'maternal' : 'child' }" id="drfPage">
    ${ ui.includeFragment("phsurveillance", "handoverNavigation", [ activeTab: 'open', section: "deathReview", reviewType: type ]) }

    <% if (message) { %><div class="ph-alert ph-alert-success">${ h(message) }</div><% } %>
    <% if (error) { %><div class="ph-alert ph-alert-error">${ h(error) }</div><% } %>

    <section class="ph-drv-hero ph-drf-hero">
        <div class="ph-drv-hero-main">
            <span class="ph-dr-stage is-form">${ h(formTitle) }</span>
            <h2><a class="ph-drv-patient" href="${ ui.pageLink('coreapps', 'clinicianfacing/patient', [patientId: patient.uuid]) }" title="Open the patient dashboard">${ h(name(patient)) }</a></h2>
            <div class="ph-drv-chips">
                <span><b>ID</b> ${ h(identifier) }</span>
                <span><b>Age at death</b> ${ h(ageText) }</span>
                <span><b>Sections</b> ${ form.sections.size() }</span>
                <span><b>*</b> required before signing</span>
            </div>
            <div class="ph-drf-view" role="group" aria-label="How to show the form">
                <button type="button" data-view="one" class="is-on">&#128209; By section</button><button type="button" data-view="all">&#128196; Whole form</button>
            </div>
        </div>
        <div class="ph-drf-progress" aria-live="polite">
            <strong id="drfPct">0%</strong>
            <div class="ph-drf-bar"><span id="drfBar" style="width:0%"></span></div>
            <span id="drfProgress"></span>
        </div>
    </section>

    <form method="post" action="${ ui.pageLink('phsurveillance', 'deathReviewForm') }" id="drfForm" class="ph-drf-layout" autocomplete="off" novalidate>
        <input type="hidden" name="uuid" value="${ attr(review.uuid) }"/>
        <input type="hidden" name="next" id="drfNext" value=""/>
        <input type="hidden" name="sec" id="drfSec" value="${ attr(startSec ?: '') }"/>

        <div class="ph-drf-cols">
        <nav class="ph-drf-nav" aria-label="Sections">
            <% form.sections.each { s -> %>
                <a href="#sec-${ s.code }" data-sec="${ s.code }"><span class="ph-drf-dot">${ s.code }</span><span class="ph-drf-navtext">${ h(s.title) }<i class="ph-drf-mark"></i></span></a>
            <% } %>
        </nav>

        <div class="ph-drf-body">
        <% form.sections.each { s -> %>
            <section class="ph-dr-card ph-drf-section" id="sec-${ s.code }" data-sec="${ s.code }">
                <div class="ph-drf-sechead">
                    <span class="ph-drf-letter">${ s.code }</span>
                    <div><small>Section ${ form.sections.indexOf(s) + 1 } of ${ form.sections.size() }</small><h3>${ h(s.title) }</h3></div>
                </div>
                <% if (s.intro) { %><p class="ph-hint ph-drf-intro">${ h(s.intro) }</p><% } %>
                <%
                    def i = 0
                    def qs = s.questions
                    while (i < qs.size()) {
                        def q = qs[i]
                        if (q.grid) {
                            def rows = []
                            while (i < qs.size() && qs[i].grid == q.grid) { rows << qs[i]; i++ }
                            def first = rows[0]
                %>
                <div class="ph-drf-q ph-drf-grid"${ show(first) }>
                    <div class="ph-drf-label">${ h(q.grid) }</div>
                    <table class="ph-table ph-compact-table">
                        <thead><tr><th>${ form.maternal ? 'Intervention' : 'Sign / reason' }</th><% first.options.each { o -> %><th class="ph-drf-opt">${ h(o) }</th><% } %><th class="ph-drf-opt"></th></tr></thead>
                        <tbody>
                        <% rows.each { r -> %>
                            <tr class="ph-drf-row" id="q-${ attr(r.key) }" data-key="${ attr(r.key) }">
                                <td>${ h(r.getTitle()) }</td>
                                <% r.options.each { o -> %>
                                    <td class="ph-drf-opt"><input type="radio" name="${ field(r) }" value="${ attr(o) }" aria-label="${ attr(r.label + ': ' + o) }" ${ values[r.key] == o ? 'checked' : '' }/></td>
                                <% } %>
                                <td class="ph-drf-opt"><button type="button" class="ph-drf-clear" title="Clear the answer" data-clear="${ field(r) }">&times;</button></td>
                            </tr>
                        <% } %>
                        </tbody>
                    </table>
                    <% if (rows.size() > 3) { %><button type="button" class="ph-drf-allno" data-grid-no>Answer "No" to the rest</button><% } %>
                </div>
                <%
                            continue
                        }
                        i++
                %>
                <div class="ph-drf-q${ missingKeys.contains(q.key) ? ' is-missing' : '' }" id="q-${ attr(q.key) }" data-key="${ attr(q.key) }"${ show(q) }>
                    <label class="ph-drf-label" for="${ field(q) }">${ h(q.getTitle()) }${ req(q) }</label>
                    <div class="ph-drf-input">
                    <% if (q.type == 'choice') { %>
                        <div class="ph-drf-pills" role="radiogroup" aria-label="${ attr(q.label) }">
                            <% q.options.each { o -> %>
                                <label class="ph-drf-pill"><input type="radio" name="${ field(q) }" value="${ attr(o) }" ${ values[q.key] == o ? 'checked' : '' } ${ q.required ? 'data-required' : '' }/><span>${ h(o) }</span></label>
                            <% } %>
                            <% if (!q.required) { %><button type="button" class="ph-drf-clear" title="Clear the answer" data-clear="${ field(q) }">&times;</button><% } %>
                        </div>
                    <% } else if (q.type == 'select') { %>
                        <select class="ph-drf-w${ q.width }" name="${ field(q) }" id="${ field(q) }" ${ q.required ? 'data-required' : '' }>
                            <option value="">-- choose --</option>
                            <% q.options.each { o -> %><option value="${ attr(o) }" ${ values[q.key] == o ? 'selected' : '' }>${ h(o) }</option><% } %>
                        </select>
                    <% } else if (q.type == 'textarea') { %>
                        <textarea class="ph-drf-wL" name="${ field(q) }" id="${ field(q) }" rows="${ q.key == 'recommendations' ? 5 : 3 }" maxlength="4000" ${ q.required ? 'data-required' : '' }>${ h(values[q.key]) }</textarea>
                    <% } else if (q.type == 'date') { %>
                        <input class="ph-drf-wS" type="date" name="${ field(q) }" id="${ field(q) }" value="${ attr(values[q.key]) }" max="${ today }" ${ q.required ? 'data-required' : '' }/>
                    <% } else if (q.type == 'number') { %>
                        <input class="ph-drf-wS" type="number" name="${ field(q) }" id="${ field(q) }" value="${ attr(values[q.key]) }" min="${ q.min == (long) q.min ? (long) q.min : q.min }" max="${ q.max == (long) q.max ? (long) q.max : q.max }" step="${ q.decimal ? '0.1' : '1' }" inputmode="${ q.decimal ? 'decimal' : 'numeric' }" ${ q.required ? 'data-required' : '' }/>
                    <% } else if (q.type == 'time') { %>
                        <input class="ph-drf-wS" type="time" name="${ field(q) }" id="${ field(q) }" value="${ attr(values[q.key]) }" ${ q.required ? 'data-required' : '' }/>
                    <% } else if (q.type == 'multi') { def on = ticked(q) %>
                        <div class="ph-drf-pills ph-drf-multi" role="group" aria-label="${ attr(q.label) }" ${ q.required ? 'data-required' : '' }>
                            <% q.options.each { o -> %>
                                <label class="ph-drf-pill"><input type="checkbox" name="${ field(q) }" value="${ attr(o) }" ${ on.contains(o) ? 'checked' : '' } ${ o == 'None' ? 'data-none' : '' }/><span>${ h(o) }</span></label>
                            <% } %>
                        </div>
                    <% } else if (q.type == 'rows') { def rs = tableRows(q) %>
                        <div class="ph-table-scroll">
                        <table class="ph-table ph-compact-table ph-drf-rows" data-rows="${ attr(q.key) }">
                            <thead><tr><th>#</th><% q.columns.each { c -> %><th>${ h(colTitle(c)) }</th><% } %></tr></thead>
                            <tbody>
                            <% (0..<q.maxRows).each { r -> def row = r < rs.size() ? rs[r] : [] %>
                                <tr ${ r > 0 && r >= rs.size() ? 'hidden data-spare' : '' }><td>${ r + 1 }</td>
                                <% q.columns.eachWithIndex { c, ci -> def v = ci < row.size() ? row[ci] : '' %>
                                    <td><% if (colDate(c)) { %><input type="date" name="${ field(q) }_r${ r }_c${ ci }" value="${ attr(v) }"/><% } else { %><textarea name="${ field(q) }_r${ r }_c${ ci }" rows="2" maxlength="500">${ h(v) }</textarea><% } %></td>
                                <% } %></tr>
                            <% } %>
                            </tbody>
                        </table>
                        </div>
                        <button type="button" class="ph-drv-btn is-ghost" data-add-row>+ Add a row</button>
                    <% } else { %>
                        <input class="ph-drf-w${ q.width }" type="text" name="${ field(q) }" id="${ field(q) }" value="${ attr(values[q.key]) }" maxlength="255" ${ q.required ? 'data-required' : '' }/>
                    <% } %>
                    <% if (q.hint) { %><small class="ph-hint">${ h(q.hint) }</small><% } %>
                    <% if (q.prefilled) { %><small class="ph-hint ph-drf-emr">From the EMR, check it</small><% } %>
                    </div>
                </div>
                <% } %>
                <% if (s.team) { %>
                <div class="ph-drf-q">
                    <label class="ph-drf-label" for="meetingDate">${ form.maternal ? 'Date of the review (committee meeting)' : 'Date of audit (committee meeting)' }</label>
                    <div class="ph-drf-input"><input class="ph-drf-wM" type="datetime-local" name="meetingDate" id="meetingDate" value="${ attr(meetingDate) }"/></div>
                </div>
                <div class="ph-drf-q ph-drf-team">
                    <div class="ph-drf-label">Participants who sign</div>
                    <div class="ph-drf-input">
                        <ul class="ph-drf-people">
                            <% ([chair] + members).findAll { it }.each { m -> def d = details[m.id] %><li><span class="ph-dr-role">${ m == chair ? 'Chair' : 'Member' }</span> ${ h(name(m.person)) }<% if (d?.designation || d?.institution) { %> <span class="ph-hint">${ h([d.designation, d.institution].findAll { it }.join(', ')) }</span><% } %>${ d?.external ? ' <span class="ph-drv-guest">no EMR account</span>' : '' }${ m.signed ? ' <span class="ph-drf-signed">&#10003; signed</span>' : '' }</li><% } %>
                        </ul>
                        <div id="drfAdd"></div>
                        <button type="button" class="ph-drv-btn is-ghost" onclick="drm.add('drfAdd', 'm')">+ EMR user</button>
                        <button type="button" class="ph-drv-btn is-ghost" onclick="drm.add('drfAdd', 'm', {kind: 'guest'})">+ Someone without an EMR account</button>
                        <small class="ph-hint">Anyone who attended can be added. EMR users sign with their own account; people without an EMR account
                            sign with a one-time link (copied on the review page and sent to them), so give their phone number.
                            To change the chair or remove someone, use the review page.</small>
                    </div>
                </div>
                <% } %>
                <% def idx = form.sections.indexOf(s) %>
                <div class="ph-drf-stepnav">
                    <% if (idx > 0) { %><button type="button" class="ph-drv-btn is-ghost" data-go="${ form.sections[idx - 1].code }">&larr; ${ h(form.sections[idx - 1].title) }</button><% } else { %><span></span><% } %>
                    <% if (idx < form.sections.size() - 1) { %>
                        <button type="button" class="ph-drv-btn is-primary" data-go="${ form.sections[idx + 1].code }">Next: ${ h(form.sections[idx + 1].title) } &rarr;</button>
                    <% } else { %>
                        <button type="submit" class="ph-drv-btn is-primary is-big" data-next="review">&#10003; Save and go to signatures</button>
                    <% } %>
                </div>
            </section>
        <% } %>
            <div class="ph-drf-check" id="drfCheck" hidden>
                <strong>Still required before the committee can sign:</strong>
                <div class="ph-drv-tags" id="drfCheckList"></div>
            </div>
        </div>
        </div>

        ${ ui.includeFragment("phsurveillance", "deathReviewPeople", [providers: providers, externals: externals]) }

        <div class="ph-drf-footer">
            <span class="ph-hint" id="drfDirty"></span>
            <a class="ph-dr-link" href="${ ui.pageLink('phsurveillance', 'deathReview', [uuid: review.uuid]) }">Back without saving</a>
            <button type="submit" class="ph-drv-btn is-ghost" data-next="stay">&#128190; Save draft</button>
            <button type="submit" class="ph-drv-btn is-primary" data-next="review">Save and return to the review</button>
        </div>
    </form>
</div>

<script type="text/javascript">
(function () {
    var form = document.getElementById('drfForm');
    var dirty = false;

    function value(key) {
        var table = form.querySelector('[data-rows="' + key + '"]');
        if (table) {
            var cells = table.querySelectorAll('input, textarea');
            for (var c = 0; c < cells.length; c++) if (!cells[c].disabled && cells[c].value.trim()) return 'x';
            return '';
        }
        var els = form.elements['a_' + key];
        if (!els) return '';
        if (els.length !== undefined && els.tagName === undefined) {
            var picked = [];
            for (var i = 0; i < els.length; i++) if (els[i].checked && !els[i].disabled) picked.push(els[i].value);
            return picked.join('; ');
        }
        if (els.type === 'radio' || els.type === 'checkbox') return els.checked && !els.disabled ? els.value : '';
        return els.disabled ? '' : (els.value || '').trim();
    }

    // "!X": shown unless the answer is X. A tick-all parent matches when X is one of the ticked options.
    function matches(answer, expected) {
        var negated = expected.charAt(0) === '!', want = negated ? expected.substring(1) : expected;
        var has = answer === want || (answer !== '' && answer.split('; ').indexOf(want) >= 0);
        return negated !== has;
    }

    function blocks() { return form.querySelectorAll('[data-show-key]'); }

    function isShown(el) {
        while (el && el !== form) {
            if (el.hidden) return false;
            el = el.parentNode;
        }
        return true;
    }

    // A question shows when its parent question shows and has the expected answer.
    function refresh() {
        for (var pass = 0; pass < 4; pass++) {
            var all = blocks();
            for (var i = 0; i < all.length; i++) {
                var b = all[i], key = b.getAttribute('data-show-key');
                var parent = form.querySelector('[data-key="' + key + '"]');
                var parentShown = !parent || isShown(parent);
                var show = parentShown && matches(value(key), b.getAttribute('data-show-value'));
                b.hidden = !show;
                var inputs = b.querySelectorAll('input, select, textarea');
                for (var j = 0; j < inputs.length; j++) inputs[j].disabled = !show;
            }
        }
        progress();
    }

    function progress() {
        var shown = 0, answered = 0, sections = {};
        var qs = form.querySelectorAll('.ph-drf-q[data-key], .ph-drf-row[data-key]');
        for (var i = 0; i < qs.length; i++) {
            var q = qs[i];
            if (!isShown(q)) continue;
            var key = q.getAttribute('data-key');
            var sec = q.closest('[data-sec]').getAttribute('data-sec');
            sections[sec] = sections[sec] || { missing: 0 };
            shown++;
            var has = value(key) !== '';
            if (has) answered++;
            var required = q.querySelector('[data-required]');
            var missing = required && !has;
            q.classList.toggle('is-missing', !!missing && q.classList.contains('was-missing'));
            if (missing) sections[sec].missing++;
        }
        var pct = shown ? Math.round(answered * 100 / shown) : 0;
        document.getElementById('drfBar').style.width = pct + '%';
        document.getElementById('drfPct').textContent = pct + '%';
        var list = document.getElementById('drfCheckList'), missingQs = [];
        for (var x = 0; x < qs.length; x++) {
            var qq = qs[x];
            if (isShown(qq) && qq.querySelector('[data-required]') && value(qq.getAttribute('data-key')) === '') missingQs.push(qq);
        }
        list.innerHTML = '';
        missingQs.forEach(function (qq) {
            var a = document.createElement('a');
            a.href = '#' + qq.id;
            var lab = qq.querySelector('.ph-drf-label');
            a.textContent = (lab ? lab.textContent : qq.getAttribute('data-key')).split('*').join('').trim();
            list.appendChild(a);
        });
        document.getElementById('drfCheck').hidden = !missingQs.length;
        var totalMissing = 0;
        var links = document.querySelectorAll('.ph-drf-nav a');
        for (var k = 0; k < links.length; k++) {
            var m = sections[links[k].getAttribute('data-sec')];
            var count = m ? m.missing : 0;
            totalMissing += count;
            links[k].querySelector('.ph-drf-mark').textContent = count ? count + ' required' : '✓';
            links[k].classList.toggle('is-ok', !count);
        }
        document.getElementById('drfProgress').textContent = answered + ' of ' + shown + ' questions answered'
            + (totalMissing ? ' · ' + totalMissing + ' required still to answer' : ' · all required questions answered');
    }

    var initiallyMissing = form.querySelectorAll('.ph-drf-q.is-missing');
    for (var m = 0; m < initiallyMissing.length; m++) initiallyMissing[m].classList.add('was-missing');

    form.addEventListener('change', function () { dirty = true; document.getElementById('drfDirty').textContent = 'Unsaved changes'; refresh(); });
    form.addEventListener('input', function () { dirty = true; document.getElementById('drfDirty').textContent = 'Unsaved changes'; progress(); });

    form.addEventListener('click', function (e) {
        var t = e.target;
        if (t.hasAttribute('data-add-row')) {
            var spare = t.parentNode.querySelector('tr[data-spare][hidden]');
            if (spare) { spare.hidden = false; var f = spare.querySelector('textarea, input'); if (f) f.focus(); }
            if (!t.parentNode.querySelector('tr[data-spare][hidden]')) t.hidden = true;
        } else if (t.hasAttribute('data-clear')) {
            var radios = form.querySelectorAll('input[name="' + t.getAttribute('data-clear') + '"]');
            for (var i = 0; i < radios.length; i++) radios[i].checked = false;
            dirty = true;
            refresh();
        } else if (t.hasAttribute('data-grid-no')) {
            var rows = t.parentNode.querySelectorAll('.ph-drf-row');
            for (var r = 0; r < rows.length; r++) {
                var checked = rows[r].querySelector('input:checked');
                var no = rows[r].querySelector('input[value="No"]');
                if (!checked && no) no.checked = true;
            }
            dirty = true;
            refresh();
        } else if (t.hasAttribute('data-go')) {
            go(t.getAttribute('data-go'), true);
        } else if (t.closest && t.closest('.ph-drf-nav a, .ph-drf-check a')) {
            e.preventDefault();
            jump(t.closest('a').getAttribute('href').substring(1));
        } else if (t.hasAttribute('data-next')) {
            document.getElementById('drfNext').value = t.getAttribute('data-next');
        }
    });

    // "None" cannot be ticked with another option.
    form.addEventListener('change', function (e) {
        var t = e.target;
        if (t.type !== 'checkbox' || !t.checked || !t.closest('.ph-drf-multi')) return;
        var boxes = t.closest('.ph-drf-multi').querySelectorAll('input[type=checkbox]');
        for (var i = 0; i < boxes.length; i++)
            if (boxes[i] !== t && (t.hasAttribute('data-none') || boxes[i].hasAttribute('data-none'))) boxes[i].checked = false;
    }, true);

    // The period of the day (question 111) follows the time of death.
    var tod = form.elements['a_time_of_death'];
    if (tod && form.elements['a_death_time_slot']) tod.addEventListener('change', function () {
        var parts = tod.value.split(':');
        if (parts.length < 2 || isNaN(parseInt(parts[0], 10)) || isNaN(parseInt(parts[1], 10))) return;
        var x = parseInt(parts[0], 10) * 60 + parseInt(parts[1], 10), slot = x < 480 ? 'Midnight to 08:00' : x < 720 ? '08:00 to 12:00' : x < 840 ? '12:00 to 14:00 (break time)'
            : x < 1020 ? '14:00 to 17:00' : x < 1140 ? '17:00 to 19:00' : '19:00 to midnight';
        var el = form.elements['a_death_time_slot'];
        if (el.tagName === 'SELECT') el.value = slot;
        else for (var i = 0; i < el.length; i++) el[i].checked = el[i].value === slot;
        refresh();
    });

    form.addEventListener('submit', function (e) {
        if (document.getElementById('drfAdd').querySelector('.ph-drm-row') && !drm.check(form, {allowEmpty: true})) { e.preventDefault(); return; }
        dirty = false;
    });
    window.addEventListener('beforeunload', function (e) {
        if (dirty) { e.preventDefault(); e.returnValue = ''; }
    });

    // The whole form on one page (default), or one section at a time.
    var secs = document.querySelectorAll('.ph-drf-section'), page = document.getElementById('drfPage');
    var VIEW_KEY = 'phsurveillanceDeathFormView2';
    function isAll() { return page.classList.contains('is-all'); }
    function setView(view, keep) {
        page.classList.toggle('is-all', view === 'all');
        var buttons = page.querySelectorAll('[data-view]');
        for (var b = 0; b < buttons.length; b++) buttons[b].classList.toggle('is-on', buttons[b].getAttribute('data-view') === view);
        try { localStorage.setItem(VIEW_KEY, view); } catch (e) {}
        if (!keep) go(document.getElementById('drfSec').value || secs[0].getAttribute('data-sec'), true);
    }
    page.addEventListener('click', function (e) {
        var v = e.target.closest && e.target.closest('[data-view]');
        if (v) setView(v.getAttribute('data-view'));
    });
    function markNav(code) {
        var links = document.querySelectorAll('.ph-drf-nav a');
        for (var i = 0; i < links.length; i++) links[i].classList.toggle('is-active', links[i].getAttribute('data-sec') === code);
        document.getElementById('drfSec').value = code;
    }
    // In the whole form, the side menu follows the section on screen.
    if ('IntersectionObserver' in window) {
        var spy = new IntersectionObserver(function (entries) {
            if (!isAll()) return;
            entries.forEach(function (en) { if (en.isIntersecting) markNav(en.target.getAttribute('data-sec')); });
        }, { rootMargin: '-20% 0px -70% 0px' });
        for (var o = 0; o < secs.length; o++) spy.observe(secs[o]);
    }
    function go(code, toTop) {
        if (isAll()) {
            var target = null;
            for (var a = 0; a < secs.length; a++) { secs[a].classList.add('is-current'); if (secs[a].getAttribute('data-sec') === code) target = secs[a]; }
            markNav(code);
            if (toTop && target) target.scrollIntoView({ behavior: 'smooth', block: 'start' });
            return;
        }
        var found = false;
        for (var s = 0; s < secs.length; s++) {
            var on = secs[s].getAttribute('data-sec') === code;
            secs[s].classList.toggle('is-current', on);
            found = found || on;
        }
        if (!found) return go(secs[0].getAttribute('data-sec'), toTop);
        var links = document.querySelectorAll('.ph-drf-nav a');
        for (var i = 0; i < links.length; i++) links[i].classList.toggle('is-active', links[i].getAttribute('data-sec') === code);
        document.getElementById('drfSec').value = code;
        if (toTop) form.scrollIntoView({ behavior: 'smooth', block: 'start' });
    }
    function jump(id) {
        var el = document.getElementById(id);
        if (!el) return;
        if (el.classList.contains('ph-drf-section')) return go(el.getAttribute('data-sec'), true);
        go(el.closest('.ph-drf-section').getAttribute('data-sec'), false);
        el.scrollIntoView({ behavior: 'smooth', block: 'center' });
        el.classList.add('is-flash');
        setTimeout(function () { el.classList.remove('is-flash'); }, 1600);
        var input = el.querySelector('input:not([type=hidden]), select, textarea');
        if (input) input.focus({ preventScroll: true });
    }

    var savedView = null;
    try { savedView = localStorage.getItem(VIEW_KEY); } catch (e) {}
    setView(savedView === 'all' ? 'all' : 'one', true);
    refresh();
    var hash = location.hash.substring(1);
    if (hash.indexOf('q-') === 0) jump(hash);
    else if (hash.indexOf('sec-') === 0) go(hash.substring(4), false);
    else go(document.getElementById('drfSec').value || secs[0].getAttribute('data-sec'), false);
})();
</script>

<%
    ui.decorateWith("appui", "standardEmrPage")
    ui.includeCss("phsurveillance", "phsurveillance.css")
    ui.includeJavascript("phsurveillance", "flash-report.js")
    def h = { value -> value == null ? '' : ui.escapeHtml(value.toString()) }
    def attr = { value -> value == null ? '' : ui.escapeAttribute(value.toString()) }
    def pageUrl = { params -> ui.pageLink('phsurveillance', 'flashTemplates', params) }
    def tabs = [services: 'Services and units', wards: 'Wards', terms: 'Terms', share: 'Copy to another hospital']
    def termOf = { key -> config.term(key) }
    def onForm = selected ? selected.fields.collect { it.key } : []
%>
<script type="text/javascript">
    var breadcrumbs = [
        { icon: "icon-home", link: '/' + OPENMRS_CONTEXT_PATH + '/index.htm' },
        { label: "Handover Administration", link: '${ ui.pageLink("phsurveillance", "handoverAdmin") }' },
        { label: "Flash Report Templates" }
    ];
</script>

<div class="ph-page ph-admin-page">
    ${ ui.includeFragment("phsurveillance", "handoverNavigation", [ activeTab: "flashTemplates" ]) }

    <div class="ph-admin-header">
        <h2>Flash Report Templates</h2>
        <p class="ph-hint">The hospital keeps <strong>one list of terms</strong> (each count it collects). Each <strong>service</strong> and each of its <strong>units</strong> (e.g. Maternity &rarr; Post Partum C/S) picks the terms of its own form. Wards only choose their service or unit. Terms and services are retired, never deleted, so saved reports keep their meaning. Every change is written to the audit log.
        <% if (builtIn) { %><br/>In use now: the built-in templates (not changed yet).<% } %></p>
    </div>

    <nav class="ph-admin-tabs" aria-label="Template sections">
        <% tabs.each { key, label -> %><a href="${ pageUrl([tab: key]) }" class="${ tab == key ? 'is-active' : '' }" ${ tab == key ? 'aria-current="page"' : '' }>${ label }</a><% } %>
    </nav>

    <% if (message) { %><div class="ph-alert ph-alert-success ph-dismissible">${ h(message) }<button type="button" onclick="this.parentNode.remove()" aria-label="Dismiss">&times;</button></div><% } %>
    <% if (error) { %><div class="ph-alert ph-alert-error ph-dismissible">${ h(error) }<button type="button" onclick="this.parentNode.remove()" aria-label="Dismiss">&times;</button></div><% } %>

    <% if (facility == null) { %><div class="ph-alert ph-alert-error">Choose a login location first: the wards listed here are the locations under your facility.</div><% } %>
    <% if (tab == 'services') { %>
    <% if (unlinked) { %><div class="ph-alert ph-alert-warning">${ unlinked.size() } service(s) or unit(s) are not linked to a ward yet: ${ h(unlinked.join(', ')) }. Open each one, link its ward(s) and save, or retire it if the hospital does not have it.</div><% } %>
    <div class="ph-ft-layout">
        <nav class="ph-admin-card ph-ft-list" aria-label="Services">
            <h3>Services</h3>
            <ul>
            <% tops.each { s -> %>
                <li class="${ selected?.code == s.code ? 'active' : '' } ${ s.retired ? 'is-retired' : '' }">
                    <a href="${ pageUrl([service: s.code]) }">${ h(s.label) }</a>${ s.retired ? ' <span class="ph-chip ph-chip-muted">retired</span>' : (s.locations ? '' : ' <span class="ph-chip ph-ft-nolink">no ward</span>') }
                    <ul>
                        <% units[s.code].each { u -> %>
                            <li class="${ selected?.code == u.code ? 'active' : '' } ${ u.retired ? 'is-retired' : '' }"><a href="${ pageUrl([service: u.code]) }">${ h(u.label) }</a>${ u.retired ? ' <span class="ph-chip ph-chip-muted">retired</span>' : (u.locations ? '' : ' <span class="ph-chip ph-ft-nolink">no ward</span>') }</li>
                        <% } %>
                        <li class="ph-ft-add"><a href="${ pageUrl([service: 'new', parent: s.code]) }">+ Add a unit to ${ h(s.label) }</a></li>
                    </ul>
                </li>
            <% } %>
            </ul>
            <a class="ph-btn-secondary ph-ft-new" href="${ pageUrl([service: 'new']) }">+ New service</a>
        </nav>

        <% if (selected) { %>
        <form method="post" class="ph-admin-card ph-ft-editor" id="ftServiceForm" onsubmit="return ftBeforeSave()">
            <input type="hidden" name="action" value="saveService"/>
            <input type="hidden" name="tab" value="services"/>
            <input type="hidden" name="version" value="${ attr(version) }"/>
            <input type="hidden" name="code" value="${ attr(selected.code) }"/>
            <h3>${ creating ? (selected.parent ? 'New unit of ' + h(config.service(selected.parent).label) : 'New service') : h(selected.label) }
                <% if (!creating) { %><span class="ph-hint ph-ft-code">code ${ h(selected.code) }</span><% } %></h3>

            <div class="ph-ft-props">
                <label class="ph-field"><span>Name</span><input type="text" name="label" value="${ attr(selected.label) }" maxlength="80" required="required"/></label>
                <label class="ph-field"><span>Belongs to</span>
                    <select name="parent" ${ selectedHasUnits ? 'disabled="disabled"' : '' }>
                        <option value="">(none: it is a service)</option>
                        <% tops.each { s -> if (s.code != selected.code) { %><option value="${ attr(s.code) }" ${ selected.parent == s.code ? 'selected="selected"' : '' }>Unit of ${ h(s.label) }</option><% } } %>
                    </select>
                    <% if (selectedHasUnits) { %><input type="hidden" name="parent" value=""/><span class="ph-hint">It has units, so it stays a service.</span><% } %>
                </label>
                <label class="ph-field ph-ft-wide"><span>Words in ward names <em class="ph-hint">(comma separated; to suggest it to wards named like this)</em></span>
                    <input type="text" name="hints" value="${ attr(selected.hints.join(', ')) }"/></label>
                <div class="ph-ft-wide ph-ft-locations">
                    <span class="ph-ft-locations-label">Wards (locations) <em class="ph-hint">required: the wards that report as it</em></span>
                    <ul id="ftLocations" class="ph-ft-location-list">
                        <% linkedNames.each { uuid, name -> %>
                            <li data-uuid="${ attr(uuid) }"><span class="ph-chip">${ h(name) }</span><input type="hidden" name="location_uuid" value="${ attr(uuid) }"/><button type="button" class="ph-btn-ghost" onclick="ftRemoveLocation(this)" aria-label="Remove">&times;</button></li>
                        <% } %>
                    </ul>
                    <span class="ph-ft-add-row ph-ft-location-add">
                        <select id="ftLocationSelect" aria-label="Ward to link">
                            <option value="">-- choose a ward of ${ h(facility?.name ?: 'the facility') } --</option>
                            <% locationChoices.each { c -> def mine = selected.locations.contains(c[0]) %>
                                <option value="${ attr(c[0]) }" data-path="${ attr(c[1]) }" ${ mine ? 'disabled="disabled"' : '' }>${ h(c[1]) }${ c[2] && !mine ? ' (now: ' + h(c[2]) + ')' : '' }</option>
                            <% } %>
                        </select>
                        <button type="button" class="ph-btn-secondary" onclick="ftAddLocation()">Link ward</button>
                    </span>
                    <span class="ph-hint ph-ft-wide">The list shows the wards of ${ h(facility?.name ?: 'the facility of your login location') } (locations whose parent is the facility). The ward's flash report opens with this service already chosen (the nurse can still change it). Rooms under a linked ward follow it unless they are linked themselves. A ward marked "now: ..." is moved here when you save.</span>
                </div>
                <label class="ph-ft-check"><input type="checkbox" name="retired" value="true" ${ selected.retired ? 'checked="checked"' : '' }/> Retired: no longer offered to wards (reports already saved still show)</label>
            </div>

            <h4>Form fields <span class="ph-hint">in the order wards see them; reorder with &uarr; &darr;</span></h4>
            <table class="ph-table ph-compact-table ph-ft-fields">
                <thead><tr><th class="ph-ft-order"></th><th>Term</th><th>Type</th><th>Wording on this form <span class="ph-hint">(empty: the term's name)</span></th><th></th></tr></thead>
                <tbody id="ftFields">
                <% selected.fields.each { f -> def t = termOf(f.key) %>
                    <tr data-key="${ attr(f.key) }" class="${ t?.retired ? 'is-retired' : '' }">
                        <td class="ph-ft-order"><button type="button" onclick="ftMove(this, -1)" aria-label="Up">&uarr;</button><button type="button" onclick="ftMove(this, 1)" aria-label="Down">&darr;</button></td>
                        <td>${ h(t?.label ?: f.key) } <span class="ph-hint">${ h(f.key) }</span>${ t?.retired ? ' <span class="ph-chip ph-chip-muted">retired term, not shown</span>' : '' }<input type="hidden" name="field_key" value="${ attr(f.key) }"/></td>
                        <td>${ h(t?.type) }</td>
                        <td><input type="text" name="field_label" value="${ attr(f.label) }" placeholder="${ attr(t?.label) }" maxlength="80"/></td>
                        <td><button type="button" class="ph-btn-ghost" onclick="ftRemove(this)" aria-label="Remove">&times;</button></td>
                    </tr>
                <% } %>
                </tbody>
            </table>
            <p class="ph-hint" id="ftEmpty" style="${ selected.fields.isEmpty() ? '' : 'display:none' }">No fields yet: add terms below.</p>

            <div class="ph-ft-add-row">
                <label class="ph-field"><span>Add a term</span>
                    <select id="ftAddSelect">
                        <option value="">-- choose a term --</option>
                        <% sortedTerms.each { t -> if (!t.retired) { %><option value="${ attr(t.key) }" ${ onForm.contains(t.key) ? 'disabled="disabled"' : '' }>${ h(t.label) }</option><% } } %>
                    </select>
                </label>
                <button type="button" class="ph-btn-secondary" onclick="ftAdd()">Add</button>
                <span class="ph-ft-or">or a new term</span>
                <label class="ph-field"><span>New term name</span><input type="text" name="newTermLabel" maxlength="80" placeholder="e.g. Scheduled Cerclage"/></label>
                <label class="ph-field"><span>Type</span><select name="newTermType"><option value="number">Number</option><option value="text">Text</option></select></label>
            </div>
            <p class="ph-hint">A new term is added to the hospital's list and to this form when you save. Before creating one, check it is not already in the list under another name.</p>

            <div class="ph-ft-actions">
                <button type="submit" class="ph-btn-primary">Save</button>
                <% if (!creating) { %><a class="ph-btn-ghost" href="${ pageUrl([service: selected.code]) }">Cancel changes</a><% } %>
            </div>
        </form>
        <% } %>
    </div>

    <% } else if (tab == 'wards') { %>
    <form method="post" class="ph-admin-card" id="ftWardsForm">
        <input type="hidden" name="action" value="saveAssignments"/>
        <input type="hidden" name="tab" value="wards"/>
        <input type="hidden" name="version" value="${ attr(version) }"/>
        <div class="ph-section-header">
            <div>
                <h3>Which service each ward reports as</h3>
                <p class="ph-hint">Wards of ${ h(facility?.name ?: '-') }: the locations whose parent is the facility. Assign a ward to its service or unit: its new flash report opens with it already chosen. The nurse can still choose another one. A sub-location follows its nearest assigned parent unless it has its own. Without an assignment a ward gets the service of its last saved report, else a guess from its name.</p>
            </div>
            <span class="ph-table-toolbar">
                <input type="search" placeholder="Find a ward" oninput="ftFilterWards(this.value)" aria-label="Find a ward"/>
                <label class="ph-ft-check"><input type="checkbox" onchange="ftOnlyUnsure(this.checked)"/> Only wards with a guess or nothing</label>
            </span>
        </div>
        <div class="ph-table-scroll">
            <table class="ph-table ph-compact-table" id="ftWards">
                <thead><tr><th>Location</th><th>Assigned to</th><th>Uses now</th><th>Why</th></tr></thead>
                <tbody>
                <% wardRows.each { w -> %>
                    <tr data-unsure="${ w.guessed ? 'true' : 'false' }" class="${ w.assigned ? 'is-assigned' : '' }">
                        <td style="padding-left: ${ 8 + w.depth * 18 }px">${ w.depth > 0 ? '<span class="ph-hint">&#8627;</span> ' : '' }${ h(w.name) }</td>
                        <td>
                            <select name="assign_${ attr(w.uuid) }" aria-label="Service of ${ attr(w.name) }" onchange="ftChanged(this)">
                                <option value="">(not assigned)</option>
                                <% serviceChoices.each { c -> %><option value="${ attr(c[0]) }" ${ w.assigned == c[0] ? 'selected="selected"' : '' }>${ h(c[1]) }</option><% } %>
                            </select>
                        </td>
                        <td>${ h(w.uses) }</td>
                        <td class="ph-hint">${ h(w.how) }</td>
                    </tr>
                <% } %>
                </tbody>
            </table>
        </div>
        <div class="ph-ft-actions">
            <button type="submit" class="ph-btn-primary">Save assignments</button>
            <span class="ph-hint" id="ftWardsStatus"></span>
        </div>
    </form>

    <% } else if (tab == 'terms') { %>
    <form method="post" class="ph-admin-card">
        <input type="hidden" name="action" value="addTerm"/>
        <input type="hidden" name="tab" value="terms"/>
        <input type="hidden" name="version" value="${ attr(version) }"/>
        <h3>Add a term</h3>
        <div class="ph-ft-add-row">
            <label class="ph-field"><span>Name</span><input type="text" name="label" maxlength="80" required="required"/></label>
            <label class="ph-field"><span>Type</span><select name="type"><option value="number">Number</option><option value="text">Text</option></select></label>
            <button type="submit" class="ph-btn-primary">Add term</button>
        </div>
        <p class="ph-hint">The key is made from the name and never changes, so the name can be corrected later without losing saved values.</p>
    </form>

    <form method="post" class="ph-admin-card">
        <input type="hidden" name="action" value="saveTerms"/>
        <input type="hidden" name="tab" value="terms"/>
        <input type="hidden" name="version" value="${ attr(version) }"/>
        <div class="ph-section-header">
            <h3>All terms <span class="ph-chip">${ config.terms.size() }</span></h3>
            <input type="search" placeholder="Find a term" oninput="ftFilterTerms(this.value)" aria-label="Find a term"/>
        </div>
        <div class="ph-table-scroll">
            <table class="ph-table ph-compact-table" id="ftTerms">
                <thead><tr><th>Name</th><th>Key</th><th>Type</th><th>On the forms of</th><th>Retired</th></tr></thead>
                <tbody>
                <% sortedTerms.each { t -> %>
                    <tr class="${ t.retired ? 'is-retired' : '' }">
                        <td><input type="hidden" name="term_key" value="${ attr(t.key) }"/><input type="text" name="term_label" value="${ attr(t.label) }" maxlength="80" required="required"/></td>
                        <td class="ph-hint">${ h(t.key) }</td>
                        <td>${ h(t.type) }</td>
                        <td>${ usedBy[t.key] ? h(usedBy[t.key]) : '<span class="ph-hint">not used</span>' }</td>
                        <td><label><input type="checkbox" name="term_retired" value="${ attr(t.key) }" ${ t.retired ? 'checked="checked"' : '' }/> retired</label></td>
                    </tr>
                <% } %>
                </tbody>
            </table>
        </div>
        <p class="ph-hint">A retired term disappears from every form; values already saved still show on old reports.</p>
        <button type="submit" class="ph-btn-primary">Save terms</button>
    </form>

    <% } else { %>
    <section class="ph-admin-card">
        <h3>Templates of this hospital</h3>
        <p class="ph-hint">Copy this text to use the same templates on another hospital's server (paste it there under <em>Use templates from another hospital</em>).</p>
        <textarea id="ftJson" class="ph-ft-json" readonly="readonly">${ h(json) }</textarea>
        <button type="button" class="ph-btn-secondary" onclick="copyFlashText(document.getElementById('ftJson').value, this)">Copy</button>
    </section>

    <form method="post" class="ph-admin-card" onsubmit="return confirm('Replace the flash report templates of this hospital with the pasted ones?')">
        <input type="hidden" name="action" value="import"/>
        <input type="hidden" name="tab" value="share"/>
        <input type="hidden" name="version" value="${ attr(version) }"/>
        <h3>Use templates from another hospital</h3>
        <textarea name="json" class="ph-ft-json" placeholder="Paste the copied templates here"></textarea>
        <p class="ph-hint">Terms and services of this hospital missing from the pasted text are kept as retired, so saved reports still read correctly.</p>
        <button type="submit" class="ph-btn-primary">Replace templates</button>
    </form>

    <form method="post" class="ph-admin-card" onsubmit="return confirm('Go back to the built-in templates? Your own services, units and terms are kept as retired.')">
        <input type="hidden" name="action" value="restore"/>
        <input type="hidden" name="tab" value="share"/>
        <input type="hidden" name="version" value="${ attr(version) }"/>
        <h3>Built-in templates</h3>
        <p class="ph-hint">The templates delivered with the module (Maternity with its 12 units, Pediatrics, Internal Medicine, Surgery, Neonatology, Operating Theatre, Emergency / OPD).</p>
        <button type="submit" class="ph-btn-secondary" ${ builtIn ? 'disabled="disabled"' : '' }>Restore the built-in templates</button>
    </form>
    <% } %>
</div>

<script type="text/javascript">
    var FT_TERMS = ${ termsJson };

    function ftRows() { return document.querySelectorAll('#ftFields tr'); }

    function ftRefresh() {
        var empty = document.getElementById('ftEmpty');
        if (empty) empty.style.display = ftRows().length ? 'none' : '';
        var keys = {};
        var rows = ftRows();
        for (var i = 0; i < rows.length; i++) keys[rows[i].getAttribute('data-key')] = true;
        var select = document.getElementById('ftAddSelect');
        if (select) for (var j = 0; j < select.options.length; j++) if (select.options[j].value) select.options[j].disabled = !!keys[select.options[j].value];
    }

    function ftMove(button, step) {
        var row = button.closest('tr');
        var other = step < 0 ? row.previousElementSibling : row.nextElementSibling;
        if (!other) return;
        if (step < 0) row.parentNode.insertBefore(row, other); else row.parentNode.insertBefore(other, row);
        button.focus();
    }

    function ftRemove(button) { var row = button.closest('tr'); row.parentNode.removeChild(row); ftRefresh(); }

    function ftAdd() {
        var select = document.getElementById('ftAddSelect');
        var key = select.value;
        if (!key || !FT_TERMS[key]) return;
        var t = FT_TERMS[key];
        var row = document.createElement('tr');
        row.setAttribute('data-key', key);
        var order = document.createElement('td');
        order.className = 'ph-ft-order';
        order.innerHTML = '<button type="button" onclick="ftMove(this, -1)" aria-label="Up">&uarr;</button><button type="button" onclick="ftMove(this, 1)" aria-label="Down">&darr;</button>';
        var name = document.createElement('td');
        name.appendChild(document.createTextNode(t.label + ' '));
        var keySpan = document.createElement('span');
        keySpan.className = 'ph-hint';
        keySpan.textContent = key;
        name.appendChild(keySpan);
        var hidden = document.createElement('input');
        hidden.type = 'hidden'; hidden.name = 'field_key'; hidden.value = key;
        name.appendChild(hidden);
        var type = document.createElement('td');
        type.textContent = t.type;
        var wording = document.createElement('td');
        var input = document.createElement('input');
        input.type = 'text'; input.name = 'field_label'; input.maxLength = 80; input.placeholder = t.label;
        wording.appendChild(input);
        var remove = document.createElement('td');
        remove.innerHTML = '<button type="button" class="ph-btn-ghost" onclick="ftRemove(this)" aria-label="Remove">&times;</button>';
        row.appendChild(order); row.appendChild(name); row.appendChild(type); row.appendChild(wording); row.appendChild(remove);
        document.getElementById('ftFields').appendChild(row);
        select.value = '';
        ftRefresh();
    }

    function ftAddLocation() {
        var select = document.getElementById('ftLocationSelect');
        var option = select.options[select.selectedIndex];
        if (!option || !option.value) return;
        var li = document.createElement('li');
        li.setAttribute('data-uuid', option.value);
        var chip = document.createElement('span');
        chip.className = 'ph-chip';
        chip.textContent = option.getAttribute('data-path');
        var hidden = document.createElement('input');
        hidden.type = 'hidden'; hidden.name = 'location_uuid'; hidden.value = option.value;
        var remove = document.createElement('button');
        remove.type = 'button'; remove.className = 'ph-btn-ghost'; remove.setAttribute('aria-label', 'Remove');
        remove.innerHTML = '&times;';
        remove.onclick = function() { ftRemoveLocation(remove); };
        li.appendChild(chip); li.appendChild(hidden); li.appendChild(remove);
        document.getElementById('ftLocations').appendChild(li);
        option.disabled = true;
        select.value = '';
    }

    function ftRemoveLocation(button) {
        var li = button.closest('li');
        var uuid = li.getAttribute('data-uuid');
        var select = document.getElementById('ftLocationSelect');
        for (var i = 0; i < select.options.length; i++) if (select.options[i].value === uuid) select.options[i].disabled = false;
        li.parentNode.removeChild(li);
    }

    function ftBeforeSave() {
        var form = document.getElementById('ftServiceForm');
        if (!form.querySelector('input[name=location_uuid]') && !form.retired.checked) {
            alert('Link this service to at least one ward (location) before saving, or tick Retired.');
            return false;
        }
        if (!ftRows().length && !form.newTermLabel.value.trim())
            return confirm('This form has no fields. Save anyway?');
        return true;
    }

    function ftChanged(select) {
        select.closest('tr').classList.add('is-changed');
        var n = document.querySelectorAll('#ftWards tr.is-changed').length;
        var status = document.getElementById('ftWardsStatus');
        if (status) status.textContent = n + ' change(s) not saved yet';
    }

    function ftWardRows() { return document.querySelectorAll('#ftWards tbody tr'); }

    var ftWardQuery = '', ftUnsureOnly = false;

    function ftApplyWardFilter() {
        var rows = ftWardRows();
        for (var i = 0; i < rows.length; i++) {
            var show = (!ftWardQuery || rows[i].textContent.toLowerCase().indexOf(ftWardQuery) >= 0)
                && (!ftUnsureOnly || rows[i].getAttribute('data-unsure') === 'true');
            rows[i].style.display = show ? '' : 'none';
        }
    }

    function ftFilterWards(text) { ftWardQuery = (text || '').toLowerCase().trim(); ftApplyWardFilter(); }

    function ftOnlyUnsure(on) { ftUnsureOnly = on; ftApplyWardFilter(); }

    function ftFilterTerms(text) {
        var q = (text || '').toLowerCase().trim();
        var rows = document.querySelectorAll('#ftTerms tbody tr');
        for (var i = 0; i < rows.length; i++) {
            var label = rows[i].querySelector('input[name=term_label]').value + ' ' + rows[i].textContent;
            rows[i].style.display = !q || label.toLowerCase().indexOf(q) >= 0 ? '' : 'none';
        }
    }
</script>

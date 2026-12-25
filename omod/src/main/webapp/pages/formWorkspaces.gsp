<%
    ui.decorateWith("appui", "standardEmrPage")
    ui.includeJavascript("phsurveillance", "form-workspace-builder.js")
    def h = { value -> value == null ? '' : ui.escapeHtml(value.toString()) }
    def attr = { value -> value == null ? '' : ui.escapeAttribute(value.toString()) }
    def fmt = { d -> d == null ? '' : new java.text.SimpleDateFormat('dd MMM yyyy HH:mm', java.util.Locale.ENGLISH).format(d) }
%>
<script type="text/javascript">
    var breadcrumbs = [
        { icon: "icon-home", link: '/' + OPENMRS_CONTEXT_PATH + '/index.htm' },
        { label: "System Administration", link: '/' + OPENMRS_CONTEXT_PATH + '/coreapps/systemadministration/systemAdministration.page' },
        { label: "Form Workspaces", link: '${ ui.pageLink("phsurveillance", "formWorkspaces") }' }<% if (edit) { %>,
        { label: "${ ui.escapeJs(editing ? editing.name : 'New workspace') }" }<% } %>
    ];
</script>
<style>
    /* Own styles only: the module's page styles (phsurveillance.css) turn forms into flex rows. */
    .fwb { max-width: 1400px; margin: 0 auto; padding: 16px 20px 0; color: #1f2d3d; font-size: 14px; box-sizing: border-box; }
    .fwb *, .fwb *::before, .fwb *::after { box-sizing: border-box; }
    .fwb form { display: block; background: none; border: 0; padding: 0; margin: 0; }
    .fwb label { margin: 0; }
    .fwb input[type=text] { height: 36px; line-height: normal; margin: 0; background: #fff; font-size: 14px; }
    .fwb textarea { min-height: 36px; height: auto; resize: vertical; background: #fff; font-size: 14px; }
    .fwb select { height: 36px; background: #fff; font-size: 14px; }
    .fwb input[type=checkbox], .fwb input[type=radio] { width: auto; height: auto; margin: 2px 6px 0 0; flex: none; }
    .fwb button, .fwb a.button, .fwb label.button { display: inline-flex; align-items: center; gap: 4px; height: 34px; padding: 0 14px; border-radius: 6px;
        border: 1px solid #00796b; background: #fff; color: #00695c; font-weight: 600; font-size: 13px; cursor: pointer; text-decoration: none; white-space: nowrap; min-width: 0; margin: 0; box-shadow: none; }
    .fwb button:hover, .fwb a.button:hover, .fwb label.button:hover { background: #e0f2f1; }
    .fwb .button.confirm, .fwb button.confirm { background: #00796b; color: #fff; }
    .fwb .button.confirm:hover, .fwb button.confirm:hover { background: #00594f; }
    .fwb .button.cancel { border-color: #9aa5b1; color: #334e68; }
    .fwb .ph-alert { padding: 10px 12px; margin: 0 0 12px; border-radius: 6px; border: 1px solid; }
    .fwb .ph-alert-success { background: #e6f4ea; border-color: #76a985; color: #1e5631; }
    .fwb .ph-alert-error { background: #fdecea; border-color: #e0958c; color: #a3231a; }
    .fwb .fwb-layout { display: grid; grid-template-columns: 250px minmax(0, 1fr); gap: 18px; align-items: start; }
    .fwb .fwb-side { position: sticky; top: 10px; background: #fff; border: 1px solid #d5dee8; border-radius: 10px; padding: 12px; }
    .fwb .fwb-side h3 { margin: 0 0 8px; font-size: 1em; color: #00463f; display: flex; justify-content: space-between; align-items: center; }
    .fwb .fwb-side h3 a { font-size: .85em; font-weight: normal; }
    .fwb .fwb-side ul { list-style: none; margin: 0 0 10px; padding: 0; }
    .fwb .fwb-side li a { display: block; padding: 7px 10px; border-radius: 6px; color: #243b53; text-decoration: none; border-left: 3px solid transparent; }
    .fwb .fwb-side li a:hover { background: #f0f4f8; }
    .fwb .fwb-side li a.is-current { background: #e0f2f1; border-left-color: #00796b; font-weight: bold; color: #00463f; }
    .fwb .fwb-side li a.is-retired { color: #9aa5b1; text-decoration: line-through; }
    .fwb .fwb-side li small { display: block; color: #829ab1; font-size: .8em; }
    .fwb .fwb-side .button { width: 100%; justify-content: center; }
    .fwb h2 { margin: 6px 0 4px; color: #00463f; }
    .fwb .fwb-lead { color: #4a5b6c; margin: 0 0 14px; max-width: 900px; line-height: 1.45; }
    .fwb .fwb-head { display: flex; flex-wrap: wrap; gap: 10px; align-items: flex-end; justify-content: space-between; margin-bottom: 6px; }
    .fwb a.button, .fwb button, .fwb label.button { border-radius: 6px; }
    .fwb .fwb-cards { display: grid; grid-template-columns: repeat(auto-fill, minmax(330px, 1fr)); gap: 14px; margin: 12px 0; }
    .fwb .fwb-card { background: #fff; border: 1px solid #d5dee8; border-top: 4px solid #00897b; border-radius: 10px; padding: 14px 16px 12px; display: flex; flex-direction: column; gap: 8px; box-shadow: 0 1px 3px rgba(16,42,67,.06); }
    .fwb .fwb-card.is-visit { border-top-color: #3949ab; }
    .fwb .fwb-card.is-retired { opacity: .6; border-top-color: #9aa5b1; }
    .fwb .fwb-card h3 { margin: 0; font-size: 1.15em; color: #102a43; }
    .fwb .fwb-card p { margin: 0; color: #52606d; font-size: .92em; }
    .fwb .fwb-badges { display: flex; flex-wrap: wrap; gap: 6px; }
    .fwb .fwb-badge { font-size: .8em; padding: 2px 9px; border-radius: 12px; background: #eef2f6; color: #334e68; white-space: nowrap; }
    .fwb .fwb-badge.is-general { background: #e0f2f1; color: #00695c; }
    .fwb .fwb-badge.is-visit { background: #e8eaf6; color: #283593; }
    .fwb .fwb-badge.is-retired { background: #fdecea; color: #a61b1b; }
    .fwb .fwb-card-foot { display: flex; gap: 8px; align-items: center; margin-top: auto; padding-top: 6px; border-top: 1px solid #eef2f6; }
    .fwb .fwb-card-foot small { color: #829ab1; margin-left: auto; }
    .fwb .fwb-panel { background: #fff; border: 1px solid #d5dee8; border-radius: 10px; padding: 16px 18px; margin: 12px 0; box-shadow: 0 1px 3px rgba(16,42,67,.06); }
    .fwb .fwb-panel > h3 { margin: 0 0 10px; font-size: 1.05em; color: #00463f; }
    .fwb .fwb-grid { display: grid; grid-template-columns: 1fr 1fr; gap: 12px 18px; }
    .fwb .fwb-grid label.fwb-label, .fwb label.fwb-label { display: block; font-weight: bold; margin-bottom: 4px; }
    .fwb input[type=text], .fwb select, .fwb textarea { width: 100%; box-sizing: border-box; border: 1px solid #bcccdc; border-radius: 6px; padding: 6px 8px; }
    .fwb .fwb-help { display: block; font-weight: normal; color: #627d98; font-size: .88em; margin-top: 3px; }
    .fwb .fwb-place { display: grid; grid-template-columns: 1fr 1fr; gap: 10px; }
    .fwb .fwb-place label { display: flex; gap: 10px; align-items: flex-start; border: 2px solid #d9e2ec; border-radius: 8px; padding: 10px 12px; cursor: pointer; font-weight: normal; }
    .fwb .fwb-place label.is-on { border-color: #00897b; background: #f0faf8; }
    .fwb .fwb-place b { display: block; }
    .fwb label.fwb-check { display: flex; gap: 8px; align-items: flex-start; margin-top: 12px; font-weight: normal; cursor: pointer; }
    .fwb .fwb-kind.is-link { color: #8a4b00; }
    .fwb .fwb-entry.fwb-entry-link { border-left-color: #f59e0b; background: #fffdf5; }
    .fwb .fwb-locs { max-height: 260px; overflow: auto; border: 1px solid #d9e2ec; border-radius: 6px; padding: 6px 10px; background: #fbfcfd; }
    .fwb .fwb-locs label { font-weight: normal; display: flex; align-items: center; gap: 4px; margin: 2px 0; padding: 3px 4px; border-radius: 4px; white-space: normal; }
    .fwb .fwb-locs label:hover { background: #f0f4f8; }
    .fwb .fwb-locs label.fwb-loc-main { margin-top: 6px; }
    .fwb .fwb-entry { display: flex; gap: 12px; align-items: flex-start; background: #fbfcfd; border: 1px solid #d9e2ec; border-left: 4px solid #00897b; border-radius: 8px; padding: 10px 12px; margin: 8px 0; }
    .fwb .fwb-entry-menu { border-left-color: #3949ab; background: #f8f9ff; }
    .fwb .fwb-kind { flex: 0 0 120px; font-weight: bold; color: #00695c; padding-top: 18px; }
    .fwb .fwb-kind.is-menu { color: #283593; }
    .fwb .fwb-fields { flex: 1; display: flex; gap: 10px; flex-wrap: wrap; }
    .fwb .fwb-field { display: flex; flex-direction: column; gap: 2px; }
    .fwb .fwb-field small { color: #627d98; font-size: .8em; }
    .fwb .fwb-field-form { flex: 3 1 300px; }
    .fwb .fwb-field-text { flex: 2 1 180px; }
    .fwb .fwb-field.fwb-adv { flex: 1 1 130px; display: none; }
    .fwb.show-adv .fwb-field.fwb-adv { display: flex; }
    .fwb .fwb-menu-body { flex: 1; display: flex; flex-direction: column; gap: 6px; }
    .fwb .fwb-field-name { max-width: 420px; }
    .fwb .fwb-menu-forms { border-left: 2px dashed #c5cae9; padding-left: 12px; }
    .fwb .fwb-menu-form { display: flex; gap: 8px; align-items: flex-start; margin: 6px 0; }
    .fwb .fwb-bullet { color: #3949ab; padding-top: 18px; }
    .fwb .fwb-tools { display: flex; gap: 2px; padding-top: 16px; white-space: nowrap; }
    .fwb button.fwb-icon { height: 30px; padding: 0 9px; }
    .fwb button.fwb-remove { color: #a61b1b; }
    .fwb button.fwb-add-small { align-self: flex-start; height: 30px; font-size: 12px; }
    .fwb .fwb-form-info { font-size: .8em; color: #627d98; }
    .fwb .fwb-form-info.is-missing { color: #b3261e; font-weight: bold; }
    .fwb .fwb-places { display: flex; flex-wrap: wrap; align-items: center; gap: 6px; margin-top: 4px; }
    .fwb .fwb-places-text { font-size: .78em; color: #627d98; }
    .fwb .fwb-places-text.is-hidden { color: #1e7b45; font-weight: 600; }
    .fwb .fwb-places-text.is-missing { color: #b3261e; }
    .fwb .fwb-places-btn { font-size: .76em; padding: 2px 9px; min-width: 0; border-radius: 12px; line-height: 1.6; }
    .fwb .fwb-empty { color: #627d98; font-style: italic; padding: 8px 0; }
    .fwb .fwb-bar { display: flex; flex-wrap: wrap; gap: 8px; align-items: center; margin: 10px 0 0; }
    .fwb .fwb-actions { position: sticky; bottom: 0; z-index: 2; background: #f5f7fa; border-top: 1px solid #d9e2ec; padding: 10px 0; display: flex; gap: 8px; flex-wrap: wrap; align-items: center; }
    .fwb .fwb-warn { color: #8a5300; }
    .fwb details.fwb-advanced summary { cursor: pointer; color: #334e68; font-weight: bold; }
    @media (max-width: 900px) { .fwb .fwb-layout { grid-template-columns: 1fr; } .fwb .fwb-side { position: static; } }
    @media (max-width: 800px) { .fwb .fwb-grid, .fwb .fwb-place { grid-template-columns: 1fr; } .fwb .fwb-entry { flex-wrap: wrap; } }
</style>

<div class="fwb" id="fwb-root">
    <% if (message) { %><div class="ph-alert ph-alert-success">${ h(message) }</div><% } %>
    <% if (error) { %><div class="ph-alert ph-alert-error">${ h(error) }</div><% } %>
    <% if (generalFormsError) { %><div class="ph-alert ph-alert-error">General Actions and Forms could not be made: ${ h(generalFormsError) }</div><% } %>

<% if (!edit) { %>
    <div class="fwb-head">
        <div>
            <h2>Form Workspaces</h2>
            <p class="fwb-lead">A workspace puts a group of forms on one page for a patient, as buttons or drop-down buttons.
            <b>General Actions and Forms</b> is made for you from the links and forms of the dashboard's General Actions. Each workspace appears on the patient dashboard
            under <b>General Actions</b> or under <b>Current Visit Actions</b> (patient with an active visit, at the workspace's departments).</p>
        </div>
        <div class="fwb-bar">
            <a class="button confirm" href="${ ui.pageLink('phsurveillance', 'formWorkspaces', ['new': '1']) }">+ New workspace</a>
            <% if (canTransferForms) { %><a class="button" href="${ ui.pageLink('phsurveillance', 'formTransfer') }">&#8645; Import / export forms</a><% } %>
            <form method="post" id="fwb-import-form" style="display:inline">
                <input type="hidden" name="action" value="import"/>
                <textarea name="importText" id="fwb-import-text" style="display:none"></textarea>
                <label class="button" for="fwb-import-file" style="cursor:pointer">Import from a file&hellip;</label>
                <input type="file" id="fwb-import-file" accept=".json,application/json" style="display:none"/>
            </form>
        </div>
    </div>
    <% if (!rows) { %>
        <div class="fwb-panel fwb-empty">No workspace yet. Create one, or import a workspace exported on another server.</div>
    <% } else { %>
    <div class="fwb-cards">
        <% rows.each { r -> def w = r.workspace %>
        <div class="fwb-card ${ w.retired ? 'is-retired' : (r.generalActions ? '' : 'is-visit') }">
            <h3>${ h(w.name) }</h3>
            <% if (w.description) { %><p>${ h(w.description) }</p><% } %>
            <div class="fwb-badges">
                <% if (w.retired) { %><span class="fwb-badge is-retired">Retired</span><% } %>
                <span class="fwb-badge ${ r.generalActions ? 'is-general' : 'is-visit' }">${ r.generalActions ? 'General Actions' : 'Current Visit Actions' }</span>
                <span class="fwb-badge">${ r.buttons } form${ r.buttons == 1 ? '' : 's' }</span>
                <% if (r.menus) { %><span class="fwb-badge">${ r.menus } drop-down${ r.menus == 1 ? '' : 's' }</span><% } %>
                <span class="fwb-badge" title="${ attr(r.locations ? r.locations.join(', ') : '') }">${ r.locations ? h(r.locations.size() <= 2 ? r.locations.join(', ') : r.locations.size() + ' locations') : 'All locations' }</span>
                <% if (w.requiredPrivilege) { %><span class="fwb-badge">${ h(w.requiredPrivilege) }</span><% } %>
            </div>
            <div class="fwb-card-foot">
                <a class="button" href="${ ui.pageLink('phsurveillance', 'formWorkspaces', [uuid: w.uuid]) }">&#9998; Edit</a>
                <form method="post" style="display:inline" onsubmit="return confirm('${ w.retired ? 'Restore' : 'Retire' } this workspace?');">
                    <input type="hidden" name="action" value="${ w.retired ? 'restore' : 'retire' }"/>
                    <input type="hidden" name="workspaceUuid" value="${ attr(w.uuid) }"/>
                    <button type="submit">${ w.retired ? 'Restore' : 'Retire' }</button>
                </form>
                <small>${ fmt(w.dateChanged ?: w.dateCreated) }</small>
            </div>
        </div>
        <% } %>
    </div>
    <% } %>
<% } else { %>
  <div class="fwb-layout">
    <aside class="fwb-side">
        <h3>Workspaces <a href="${ ui.pageLink('phsurveillance', 'formWorkspaces') }">All</a></h3>
        <ul>
        <% rows.each { r -> def w = r.workspace %>
            <li><a class="${ editing?.uuid == w.uuid ? 'is-current' : '' }${ w.retired ? ' is-retired' : '' }" href="${ ui.pageLink('phsurveillance', 'formWorkspaces', [uuid: w.uuid]) }">${ h(w.name) }<small>${ r.generalActions ? 'General Actions' : 'Current Visit Actions' } &middot; ${ r.buttons } form${ r.buttons == 1 ? '' : 's' }</small></a></li>
        <% } %>
        </ul>
        <a class="button confirm" href="${ ui.pageLink('phsurveillance', 'formWorkspaces', ['new': '1']) }">+ New workspace</a>
        <% if (canTransferForms) { %><a class="button" style="margin-top:8px" href="${ ui.pageLink('phsurveillance', 'formTransfer') }">&#8645; Import / export forms</a><% } %>
    </aside>
    <div class="fwb-main">
    <h2>${ editing ? 'Edit workspace' : 'New workspace' }</h2>
    <form method="post" id="fwb-form">
        <input type="hidden" name="action" value="save"/>
        <input type="hidden" name="workspaceUuid" value="${ attr(editing?.uuid) }"/>
        <input type="hidden" name="definition" id="fwb-definition"/>
        <div class="fwb-panel">
            <h3>Workspace</h3>
            <div class="fwb-grid">
                <div>
                    <label class="fwb-label" for="fwb-name">Name *</label>
                    <input type="text" id="fwb-name" name="name" maxlength="255" required="required" value="${ attr(name) }" placeholder="e.g. Neonatal Forms"/>
                </div>
                <div>
                    <label class="fwb-label" for="fwb-description">Description</label>
                    <textarea id="fwb-description" name="description" rows="2" maxlength="1000">${ h(description) }</textarea>
                </div>
            </div>
        </div>
        <div class="fwb-panel">
            <h3>Where it appears on the patient dashboard</h3>
            <div class="fwb-place">
                <label><input type="radio" name="fwb-placement" id="fwb-place-general"/><span><b>General Actions</b><span class="fwb-help">Always shown, with or without a visit (like General Actions and Forms).</span></span></label>
                <label><input type="radio" name="fwb-placement" id="fwb-place-visit"/><span><b>Current Visit Actions</b><span class="fwb-help">Shown only when the patient has an active visit (e.g. Kinesitherapy forms).</span></span></label>
            </div>
            <label class="fwb-check"><input type="checkbox" id="fwb-all-links"/> <span><b>Show all General Actions links</b>
                <span class="fwb-help">Adds a <i>General Actions</i> drop-down with every link of the dashboard's General Actions
                (Billing, Lab Orders, Drug Prescription, ...), kept up to date with the configuration; each user sees only the links he may use.</span></span></label>
            <label class="fwb-label" style="margin-top:14px">Departments / wards <span class="fwb-help" style="display:inline">(locations of ${ hospital ? h(hospital.name) : 'this server' }; none ticked = everywhere; a location also covers the locations inside it)</span></label>
            <input type="text" id="fwb-loc-filter" placeholder="Filter locations&hellip;" style="max-width:280px;margin-bottom:6px"/>
            <div class="fwb-locs" id="fwb-locs">
                <% locations.each { l -> %><label style="padding-left:${ l.depth * 22 }px"${ l.depth == 0 ? ' class="fwb-loc-main"' : '' }><input type="checkbox" name="locationUuids" value="${ attr(l.uuid) }" ${ chosenLocations.contains(l.uuid) ? 'checked="checked"' : '' }/> ${ l.depth == 0 ? '<b>' + h(l.name) + '</b>' : h(l.name) }${ l.children ? ' <small>(' + l.children + ' inside)</small>' : '' }</label><% } %>
            </div>
        </div>
        <div class="fwb-panel">
            <h3>Buttons</h3>
            <span class="fwb-help" style="margin-top:-6px">A <b>button</b> opens one form. A <b>dashboard link</b> opens a link of the patient dashboard's
            General Actions or Current Visit Actions (Billing, Lab Orders, Transfer, ...). A <b>drop-down button</b> opens a list of forms and links
            (like Clinical Assessments). They are shown in this order, all inside the workspace.</span>
            <div id="fwb-sections"></div>
            <div class="fwb-bar">
                <button type="button" id="fwb-add-button">+ Add form button</button>
                <button type="button" id="fwb-add-link">+ Add dashboard link</button>
                <button type="button" id="fwb-add-menu">+ Add drop-down button</button>
            </div>
        </div>
        <div class="fwb-panel">
            <details class="fwb-advanced">
                <summary>Advanced (optional)</summary>
                <label class="fwb-label" for="fwb-privilege" style="margin-top:10px">Limit to users with a privilege</label>
                <select id="fwb-privilege" name="requiredPrivilege" style="max-width:520px">
                    <option value="">No limit (everyone with "PH Surveillance: Form Workspaces")</option>
                    <% privileges.each { p -> %><option value="${ attr(p) }" ${ p == requiredPrivilege ? 'selected="selected"' : '' }>${ h(p) }</option><% } %>
                </select>
                <span class="fwb-help">Only needed when the location is not enough, e.g. a workspace that only midwives may open.</span>
                <label style="font-weight:normal;display:block;margin-top:10px"><input type="checkbox" id="fwb-advanced-buttons"/> Show advanced button options (form header to hide, details position)</label>
            </details>
        </div>

        <div class="fwb-actions">
            <button type="submit" class="confirm">Save workspace</button>
            <a class="button cancel" href="${ ui.pageLink('phsurveillance', 'formWorkspaces') }">Back to the list</a>
            <% if (editing) { %><button type="button" id="fwb-export">Export to a file</button><% } %>
            <span id="fwb-status" class="fwb-warn"></span>
        </div>
    </form>
    <datalist id="fwb-form-list"></datalist>
    <script type="application/json" id="fwb-data-definition">${ definitionJson }</script>
    <script type="application/json" id="fwb-data-forms">${ formsJson }</script>
    <script type="application/json" id="fwb-data-links">${ linksJson }</script>
    <% if (exportJson) { %><script type="application/json" id="fwb-data-export" data-file-name="${ attr(exportName) }">${ exportJson }</script><% } %>
    </div>
  </div>
<% } %>
</div>

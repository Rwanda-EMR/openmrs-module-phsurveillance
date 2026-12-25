<%
    ui.decorateWith("appui", "standardEmrPage")
    ui.includeCss("phsurveillance", "formworkspace.css")
    def h = { value -> value == null ? '' : ui.escapeHtml(value.toString()) }
    def attr = { value -> value == null ? '' : ui.escapeAttribute(value.toString()) }
    def firstOpen = null
    sections.each { s -> if (!s.menu) s.items.each { it -> if (firstOpen == null && !it.missing && !it.link) firstOpen = it } }
    def pageUrl = ui.pageLink('phsurveillance', 'formWorkspace', workspace ? [workspace: workspace.uuid] : [:])
%>
<script type="text/javascript">
    var breadcrumbs = [
        { icon: "icon-home", link: '/' + OPENMRS_CONTEXT_PATH + '/index.htm' },
        <% if (patient) { %>{ label: "${ ui.escapeJs(patientName) }", link: '${ ui.pageLink("coreapps", "clinicianfacing/patient", [patientId: patient.uuid]) }' },<% } %>
        { label: "${ ui.escapeJs(workspace ? workspace.name : 'Form Workspaces') }" }
    ];
</script>
<style>
    .fw-note { margin: 8px 0; padding: 10px 14px; border-radius: 6px; background: #fff8e1; border: 1px solid #f0c36d; color: #5d4300; }
    .fw-note.is-error { background: #fdecea; border-color: #e0a19b; color: #7a1c12; }
    .fw-choose { list-style: none; padding: 0; margin: 12px 0; display: grid; grid-template-columns: repeat(auto-fill, minmax(260px, 1fr)); gap: 12px; }
    .fw-choose a { display: block; padding: 14px 16px; border: 1px solid #c9d3df; border-radius: 8px; background: #fff; text-decoration: none; color: #1f2d3d; }
    .fw-choose a:hover { border-color: #00463f; box-shadow: 0 2px 6px rgba(0,0,0,.08); }
    .fw-choose b { display: block; font-size: 1.1em; margin-bottom: 4px; color: #00463f; }
    .fw-choose small { color: #5a6b7d; }
    .fw-switch { display: flex; flex-wrap: wrap; gap: 6px 10px; align-items: center; margin: 4px 0 8px; font-size: .95em; }
    .fw-switch span { color: #5a6b7d; }
    .fw-switch b, .fw-switch a { padding: 3px 10px; border-radius: 14px; border: 1px solid #00463f; }
    .fw-switch b { background: #00463f; color: #fff; }
    .fw-switch a { color: #00463f; text-decoration: none; background: #fff; }
    .fw-switch a.fw-edit { margin-left: auto; border-style: dashed; }
</style>

<% if (error) { %><div class="fw-note is-error">${ h(error) }</div><% } %>

<% if (!patient) { %>
    <div class="fw-note is-error">Open Form Workspaces from the patient's dashboard (General Actions).</div>
<% } else if (!workspace) { %>
    <h2>Form Workspaces &middot; ${ h(patientName) }</h2>
    <% if (!available) { %>
        <div class="fw-note">No form workspace is available to you at this location.<% if (canManage) { %> <a href="${ ui.pageLink('phsurveillance', 'formWorkspaces') }">Create one in the builder</a>.<% } %></div>
    <% } else { %>
        <p>Choose the workspace to open for this patient.</p>
        <ul class="fw-choose">
        <% available.each { w -> %>
            <li><a href="${ ui.pageLink('phsurveillance', 'formWorkspace', [workspace: w.uuid, patientId: patient.uuid] + (visit ? [visitId: visit.uuid] : [:])) }"><b>${ h(w.name) }</b><small>${ h(w.description ?: '') }</small></a></li>
        <% } %>
        </ul>
    <% } %>
<% } else { %>
    <% if (!visit) { %><div class="fw-note">This patient has no active visit: forms saved here are not in a visit. Start a visit from the patient's dashboard first if the forms belong to an admission.</div><% } %>
    <% if (missingForms) { %><div class="fw-note">${ missingForms } button(s) of this workspace point to forms or links that are not on this server; they are crossed out.<% if (canManage) { %> <a href="${ ui.pageLink('phsurveillance', 'formWorkspaces', [uuid: workspace.uuid]) }">Change the workspace</a>.<% } %></div><% } %>
    <% if (!sections) { %><div class="fw-note">This workspace has no sections yet.<% if (canManage) { %> <a href="${ ui.pageLink('phsurveillance', 'formWorkspaces', [uuid: workspace.uuid]) }">Add sections and forms</a>.<% } %></div><% } %>

    <% if (others) { %><nav class="fw-switch" aria-label="Other form workspaces"><span>Workspaces:</span> <b>${ h(workspace.name) }</b><% others.each { w -> %> <a href="${ ui.pageLink('phsurveillance', 'formWorkspace', [workspace: w.uuid, patientId: patient.uuid] + (visit ? [visitId: visit.uuid] : [:])) }">${ h(w.name) }</a><% } %></nav><% } %>
    ${ ui.includeFragment("phsurveillance", "formWorkspaceShellTop", [patientId: patient.patientId, patientUuid: patient.uuid, identifier: identifier, workspaceName: workspace.name]) }
                <% sections.each { s -> if (s.menu) { def avail = s.items.findAll { !it.missing } %><details class="mf-assessment-menu" id="fw-menu-${ attr(s.key) }">
                    <summary class="mf-section-action">${ h(s.label) } <span aria-hidden="true">&#8964;</span></summary>
                    <div class="mf-assessment-options"><% s.items.each { it -> if (it.missing) { %>
                        <button class="mf-assessment-choice fw-missing" type="button" data-kind="missing" disabled="disabled" title="Not found on this server: ${ attr(it.formName) }">${ h(it.label) }</button><% } else if (it.link) { %>
                        <button class="mf-assessment-choice fw-link-action" type="button" data-kind="link" data-fw-url="${ attr(it.url) }" onclick="return fwOpenLink(this);">${ h(it.label) }</button><% } else { %>
                        <button class="mf-assessment-choice" type="button" data-kind="form" data-fw-menu="1" data-form-uuid="${ attr(it.formUuid) }" data-form-name="${ attr(it.formName) }"<% if (it.hideHeader) { %> data-fw-hide-header="${ attr(it.hideHeader) }"<% } %><% if (it.details) { %> data-fw-details="${ attr(it.details) }"<% } %> onclick="return mfOpen(this);">${ h(it.label) }</button><% } } %>
                    </div>
                </details>
                <% } else { s.items.each { it -> if (it.missing) { %><button class="mf-section-action fw-missing" type="button" data-kind="missing" disabled="disabled" title="Not found on this server: ${ attr(it.formName) }">${ h(it.label) }</button>
                <% } else if (it.link) { %><button class="mf-section-action fw-link-action" type="button" data-kind="link" data-fw-url="${ attr(it.url) }" onclick="return fwOpenLink(this);">${ h(it.label) }</button>
                <% } else { %><button class="mf-section-action${ it.is(firstOpen) ? ' is-active' : '' }" type="button" data-kind="form" data-form-uuid="${ attr(it.formUuid) }" data-form-name="${ attr(it.formName) }"<% if (it.hideHeader) { %> data-fw-hide-header="${ attr(it.hideHeader) }"<% } %><% if (it.details) { %> data-fw-details="${ attr(it.details) }"<% } %> onclick="return mfOpen(this);">${ h(it.label) }</button>
                <% } } } } %>
    ${ ui.includeFragment("phsurveillance", "formWorkspaceShellBottom") }

    <script type="text/javascript">
        window.FW_CONTEXT = {
            patientId: "${ ui.escapeJs(patient.patientId.toString()) }",
            patientUuid: "${ ui.escapeJs(patient.uuid) }",
            upid: "${ ui.escapeJs(identifier ?: '') }",
            visitId: "${ ui.escapeJs(visit ? visit.uuid : '') }",
            visitActive: ${ visit != null && visit.stopDatetime == null },
            visitLocation: "${ ui.escapeJs(visitLocation ?: '') }",
            visitTypes: ${ visitTypesJson ?: '[]' },
            formUuid: "",
            pageUrl: "${ ui.escapeJs(pageUrl) }"
        };
    </script>
    <script type="text/javascript" src="${ ui.resourceLink('phsurveillance', 'scripts/formworkspace-engine.js') }"></script>
<% } %>

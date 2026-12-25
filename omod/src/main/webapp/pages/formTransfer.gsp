<%
    ui.decorateWith("appui", "standardEmrPage")
    def h = { value -> value == null ? '' : ui.escapeHtml(value.toString()) }
    def attr = { value -> value == null ? '' : ui.escapeAttribute(value.toString()) }
    def fmt = { d -> d == null ? '' : new java.text.SimpleDateFormat('dd MMM yyyy HH:mm', java.util.Locale.ENGLISH).format(d) }
    def levelLabel = [block: 'Cannot install', decide: 'Choose', fix: 'Repair', warn: 'Check', info: 'Info']
    def issuesOf = { level -> plan ? plan.issues.findAll { it.level == level } : [] }
    def decisions = plan ? plan.issues.findAll { it.level == 'decide' }.sort { a, b -> (b.attention ? 1 : 0) <=> (a.attention ? 1 : 0) } : []
    def formDecisions = decisions.findAll { it.area == 'Forms' }
    def otherDecisions = decisions.findAll { it.area != 'Forms' }
%>
<script type="text/javascript">
    var breadcrumbs = [
        { icon: "icon-home", link: '/' + OPENMRS_CONTEXT_PATH + '/index.htm' },
        { label: "System Administration", link: '/' + OPENMRS_CONTEXT_PATH + '/coreapps/systemadministration/systemAdministration.page' },
        { label: "Form Workspaces", link: '${ ui.pageLink("phsurveillance", "formWorkspaces") }' },
        { label: "Import / export forms" }
    ];
</script>
<style>
    .ftx { --teal: #00796b; --teal-d: #00463f; --teal-l: #e0f2f1; --line: #d9e2ec; --ink: #1f2d3d; --muted: #6b7c93;
        max-width: 1280px; margin: 0 auto; padding: 18px 22px 0; color: var(--ink); font-size: 14px; box-sizing: border-box; }
    .ftx *, .ftx *::before, .ftx *::after { box-sizing: border-box; }
    .ftx form { display: block; background: none; border: 0; padding: 0; margin: 0; }
    .ftx label { margin: 0; }
    .ftx h3 { margin: 22px 0 10px; color: var(--teal-d); font-size: 1.05em; display: flex; align-items: center; gap: 8px; }
    .ftx h3 .n { background: #eef2f6; color: #334e68; border-radius: 10px; padding: 1px 9px; font-size: .8em; }
    .ftx code { background: #eef2f6; padding: 1px 5px; border-radius: 4px; font-size: .9em; }
    .ftx .hero { display: flex; justify-content: space-between; align-items: center; gap: 16px; flex-wrap: wrap;
        background: linear-gradient(135deg, #00695c, #00897b 60%, #26a69a); color: #fff; border-radius: 14px; padding: 18px 22px; box-shadow: 0 4px 14px rgba(0,77,64,.18); }
    .ftx .hero h2 { margin: 0; font-size: 1.45em; color: #fff; display: flex; align-items: center; gap: 10px; }
    .ftx .hero h2 .ic { width: 36px; height: 36px; border-radius: 10px; background: rgba(255,255,255,.18); display: inline-flex; align-items: center; justify-content: center; font-size: .9em; }
    .ftx .hero p { margin: 0; max-width: 820px; line-height: 1.5; color: #e0f2f1; }
    .ftx .hero a.button { background: rgba(255,255,255,.14); border-color: rgba(255,255,255,.55); color: #fff; }
    .ftx .hero a.button:hover { background: rgba(255,255,255,.26); }
    .ftx button, .ftx a.button, .ftx label.button { display: inline-flex; align-items: center; gap: 6px; height: 36px; padding: 0 16px; border-radius: 8px;
        border: 1px solid var(--teal); background: #fff; color: #00695c; font-weight: 600; font-size: 13px; cursor: pointer; text-decoration: none; white-space: nowrap; margin: 0; box-shadow: none; min-width: 0; transition: background .15s, box-shadow .15s; }
    .ftx button:hover, .ftx a.button:hover, .ftx label.button:hover { background: var(--teal-l); }
    .ftx button.confirm { background: var(--teal); color: #fff; box-shadow: 0 2px 6px rgba(0,121,107,.25); }
    .ftx button.confirm:hover { background: #00594f; }
    .ftx button:disabled { opacity: .45; cursor: not-allowed; box-shadow: none; }
    .ftx button.danger { border-color: #e0958c; color: #b71c1c; }
    .ftx button.danger:hover { background: #fdecea; }
    .ftx .tabs { display: inline-flex; gap: 4px; background: #eef2f6; padding: 4px; border-radius: 12px; margin: 18px 0 16px; }
    .ftx .tabs a { padding: 8px 18px; border-radius: 9px; color: #486581; text-decoration: none; font-weight: 600; display: inline-flex; gap: 8px; align-items: center; }
    .ftx .tabs a:hover { color: var(--teal-d); }
    .ftx .tabs a.is-on { background: #fff; color: var(--teal-d); box-shadow: 0 1px 4px rgba(16,42,67,.12); }
    .ftx .tabs .n { background: var(--teal-l); color: #00695c; border-radius: 10px; padding: 0 8px; font-size: .8em; }
    .ftx .ftx-alert { padding: 12px 14px; margin: 14px 0 0; border-radius: 10px; border: 1px solid; display: flex; gap: 10px; }
    .ftx .ftx-alert::before { font-weight: bold; font-size: 1.1em; }
    .ftx .alert-success { background: #e9f7ef; border-color: #9fd3b0; color: #1e5631; }
    .ftx .alert-success::before { content: "\\2713"; }
    .ftx .alert-error { background: #fdecea; border-color: #f0b3ab; color: #a3231a; }
    .ftx .alert-error::before { content: "!"; }
    .ftx .ftx-alert ul { margin: 6px 0 0 18px; padding: 0; }
    .ftx .ftx-card { background: #fff; border: 1px solid var(--line); border-radius: 12px; padding: 16px 18px; margin-bottom: 14px; box-shadow: 0 1px 3px rgba(16,42,67,.05); }
    .ftx .toolbar { display: flex; flex-wrap: wrap; gap: 12px; align-items: center; padding: 12px 14px; border-bottom: 1px solid var(--line); }
    .ftx .search { position: relative; flex: 1 1 320px; max-width: 420px; }
    .ftx .search input { width: 100%; height: 38px; border: 1px solid #bcccdc; border-radius: 8px; padding: 0 12px 0 34px; margin: 0; background: #fff; font-size: 14px; }
    .ftx .search::before { content: "\\2315"; position: absolute; left: 11px; top: 8px; color: #829ab1; font-size: 16px; }
    .ftx .toggle { display: inline-flex; align-items: center; gap: 6px; color: #486581; cursor: pointer; }
    .ftx .chip { display: inline-flex; align-items: center; gap: 4px; padding: 2px 10px; border-radius: 12px; font-size: .8em; font-weight: 600; background: #eef2f6; color: #334e68; white-space: nowrap; }
    .ftx .chip.flow { background: #ede7f6; color: #4527a0; }
    .ftx .chip.et { background: #e3f2fd; color: #1565c0; font-weight: normal; }
    .ftx .chip.retired { background: #fdecea; color: #a61b1b; }
    .ftx .chip.ok { background: #e9f7ef; color: #1e7b45; }
    .ftx .table-card { padding: 0; overflow: hidden; }
    .ftx .scroll { max-height: 560px; overflow: auto; }
    .ftx table { width: 100%; border-collapse: collapse; background: #fff; margin: 0; }
    .ftx th { text-align: left; background: #f6f8fa; color: #486581; font-size: .78em; text-transform: uppercase; letter-spacing: .04em; padding: 10px; border-bottom: 1px solid var(--line); position: sticky; top: 0; z-index: 1; }
    .ftx td { padding: 9px 10px; border: 0; border-bottom: 1px solid #eef2f6; vertical-align: middle; }
    .ftx th { border-left: 0; border-right: 0; border-top: 0; font-family: inherit; }
    .ftx .hero h2 { font-weight: 700 !important; }
    .ftx h3 { font-weight: 700; }
    .ftx table, .ftx tr { border: 0; }
    .ftx tbody tr { cursor: pointer; }
    .ftx tbody tr:hover td { background: #f8fbfb; }
    .ftx tr.is-retired td { color: #9aa5b1; }
    .ftx tr.is-picked td { background: #e8f5f3 !important; }
    .ftx td .name { font-weight: 600; color: #102a43; }
    .ftx td .desc { color: var(--muted); font-size: .86em; margin-top: 2px; }
    .ftx input[type=checkbox] { width: 16px; height: 16px; margin: 0; accent-color: var(--teal); cursor: pointer; }
    .ftx .muted { color: var(--muted); font-size: .88em; }
    .ftx .footbar { position: sticky; bottom: 0; z-index: 5; display: flex; gap: 12px; align-items: center; flex-wrap: wrap; justify-content: space-between;
        background: rgba(255,255,255,.96); backdrop-filter: blur(4px); border: 1px solid var(--line); border-radius: 12px; padding: 12px 16px; margin: 14px 0 16px; box-shadow: 0 -4px 16px rgba(16,42,67,.08); }
    .ftx .footbar .left { display: flex; gap: 10px; align-items: center; flex-wrap: wrap; }
    .ftx .steps { display: flex; gap: 0; margin: 4px 0 16px; counter-reset: step; flex-wrap: wrap; }
    .ftx .steps li { list-style: none; display: flex; align-items: center; gap: 8px; color: #829ab1; font-weight: 600; padding-right: 26px; position: relative; }
    .ftx .steps li::before { counter-increment: step; content: counter(step); width: 26px; height: 26px; border-radius: 50%; border: 2px solid #bcccdc; display: inline-flex; align-items: center; justify-content: center; font-size: .85em; background: #fff; }
    .ftx .steps li::after { content: ""; position: absolute; right: 6px; top: 50%; width: 14px; border-top: 2px solid #d9e2ec; }
    .ftx .steps li:last-child::after { display: none; }
    .ftx .steps li.done { color: #00695c; }
    .ftx .steps li.done::before { content: "\\2713"; background: var(--teal); border-color: var(--teal); color: #fff; }
    .ftx .steps li.on { color: var(--teal-d); }
    .ftx .steps li.on::before { border-color: var(--teal); color: var(--teal); box-shadow: 0 0 0 4px var(--teal-l); }
    .ftx .drop { display: flex; flex-direction: column; align-items: center; justify-content: center; gap: 8px; border: 2px dashed #9fb3c8; border-radius: 14px; padding: 34px 20px; background: #fbfdfd; text-align: center; cursor: pointer; transition: border-color .15s, background .15s; }
    .ftx .drop:hover, .ftx .drop.is-over { border-color: var(--teal); background: var(--teal-l); }
    .ftx .drop .big { font-size: 34px; color: var(--teal); line-height: 1; }
    .ftx .drop b { font-size: 1.05em; color: #102a43; }
    .ftx .drop input { display: none; }
    .ftx .drop .file { color: var(--teal-d); font-weight: 600; }
    .ftx .checks { display: grid; grid-template-columns: repeat(auto-fill, minmax(290px, 1fr)); gap: 12px; margin-top: 10px; }
    .ftx .check { border: 1px solid var(--line); border-radius: 10px; padding: 12px 14px; background: #fff; line-height: 1.45; }
    .ftx .check b.t { display: block; color: var(--teal-d); margin-bottom: 3px; }
    .ftx .check span { color: #52606d; font-size: .92em; }
    .ftx .summary { display: flex; justify-content: space-between; gap: 12px; flex-wrap: wrap; align-items: flex-start; }
    .ftx .summary .file { font-weight: 700; font-size: 1.05em; color: #102a43; }
    .ftx .tiles { display: grid; grid-template-columns: repeat(auto-fill, minmax(130px, 1fr)); gap: 10px; margin-top: 14px; }
    .ftx .tile { border-radius: 10px; padding: 10px 12px; background: #f6f8fa; border: 1px solid #edf1f5; }
    .ftx .tile .v { font-size: 1.5em; font-weight: 700; line-height: 1.1; }
    .ftx .tile .l { font-size: .8em; color: var(--muted); text-transform: uppercase; letter-spacing: .04em; }
    .ftx .tile.lv-block { background: #fdecea; } .ftx .tile.lv-block .v { color: #c62828; }
    .ftx .tile.lv-decide { background: #fff4e5; } .ftx .tile.lv-decide .v { color: #e65100; }
    .ftx .tile.lv-fix { background: #e8eaf6; } .ftx .tile.lv-fix .v { color: #283593; }
    .ftx .tile.lv-warn { background: #fff8e1; } .ftx .tile.lv-warn .v { color: #8d6e00; }
    .ftx .issue { border: 1px solid var(--line); border-left: 4px solid #9aa5b1; border-radius: 10px; padding: 12px 14px; margin: 0 0 10px; background: #fff; }
    .ftx .issue.lv-block { border-left-color: #c62828; background: #fffafa; }
    .ftx .issue.lv-decide { border-left-color: #ef6c00; }
    .ftx .issue.lv-fix { border-left-color: #3949ab; }
    .ftx .issue.lv-warn { border-left-color: #f9a825; }
    .ftx .issue.lv-info { border-left-color: #b0bec5; background: #fafbfc; }
    .ftx .issue.is-attention { box-shadow: 0 0 0 2px #ffcc80; }
    .ftx .issue .head { display: flex; align-items: center; gap: 8px; flex-wrap: wrap; }
    .ftx .issue .subj { font-weight: 700; color: #102a43; }
    .ftx .issue .area { font-size: .72em; text-transform: uppercase; letter-spacing: .05em; color: #627d98; background: #eef2f6; padding: 1px 7px; border-radius: 6px; }
    .ftx .issue .tag-need { font-size: .72em; font-weight: 700; color: #e65100; background: #fff4e5; padding: 1px 7px; border-radius: 6px; }
    .ftx .issue .msg { margin: 6px 0 0; line-height: 1.45; }
    .ftx .issue .sug { margin-top: 6px; color: #00695c; font-size: .92em; line-height: 1.45; }
    .ftx .issue .sug::before { content: "\\1F4A1  "; }
    .ftx .issue select { margin-top: 10px; height: 36px; max-width: 100%; min-width: 320px; border: 1px solid #bcccdc; border-radius: 8px; background: #fff; padding: 0 8px; font-size: 14px; }
    .ftx .issue .sub { margin: 10px 0 0; padding: 10px 12px; border-radius: 8px; background: #f8fafc; border: 1px solid #edf1f5; }
    .ftx .issue label.fixbox { display: inline-flex; align-items: center; gap: 8px; margin-top: 8px; font-weight: 600; color: #283593; cursor: pointer; }
    .ftx .issue.form-card { border-left-width: 5px; padding: 14px 16px; }
    .ftx .issue.form-card > .head .subj { font-size: 1.08em; }
    .ftx details { margin: 10px 0; }
    .ftx summary { cursor: pointer; color: #334e68; font-weight: 600; padding: 6px 0; }
    .ftx pre { white-space: pre-wrap; font-size: .8em; background: #f8fafc; border: 1px solid #e4e7eb; border-radius: 8px; padding: 10px; max-height: 320px; overflow: auto; }
    .ftx .ftx-status { display: inline-block !important; width: auto !important; height: auto !important; white-space: nowrap; word-break: normal; line-height: 1.5; float: none; position: static; font-weight: 700; font-size: .8em; padding: 2px 9px; border-radius: 10px; }
    .ftx .ftx-status.ok { background: #e9f7ef; color: #1e7b45; }
    .ftx .ftx-status.undone { background: #eef2f6; color: #627d98; }
    .ftx .empty { text-align: center; padding: 40px 20px; color: var(--muted); }
    .ftx .empty .big { font-size: 34px; color: #bcccdc; }
</style>

<div class="ftx">
    <div class="hero">
        <div>
            <h2><span class="ic">&#8645;</span> Import / export forms</h2>
        </div>
        <a class="button" href="${ ui.pageLink('phsurveillance', 'formWorkspaces') }">&#8592; Form Workspaces</a>
    </div>

    <% if (message) { %><div class="ftx-alert alert-success"><div>${ h(message) }
        <% if (notes) { %><ul><% notes.each { %><li>${ h(it) }</li><% } %></ul><% } %></div></div><% } %>
    <% if (error) { %><div class="ftx-alert alert-error"><div>${ h(error) }</div></div><% } %>
    <% if (!message && notes) { %><div class="ftx-alert alert-success"><div><ul><% notes.each { %><li>${ h(it) }</li><% } %></ul></div></div><% } %>

    <nav class="tabs">
        <a href="${ ui.pageLink('phsurveillance', 'formTransfer', [tab: 'export']) }" class="${ tab == 'export' ? 'is-on' : '' }">&#8679; Export <span class="n">${ forms.count { !it.retired } }</span></a>
        <a href="${ ui.pageLink('phsurveillance', 'formTransfer', [tab: 'import']) }" class="${ tab == 'import' ? 'is-on' : '' }">&#8681; Import<% if (plan) { %> <span class="n">checked</span><% } %></a>
        <a href="${ ui.pageLink('phsurveillance', 'formTransfer', [tab: 'history']) }" class="${ tab == 'history' ? 'is-on' : '' }">&#9201; History and undo<% if (history) { %> <span class="n">${ history.size() }</span><% } %></a>
    </nav>

<% if (tab == 'export') { %>
    <form method="post" id="ftx-export">
        <input type="hidden" name="action" value="export"/>
        <div class="ftx-card table-card">
            <div class="toolbar">
                <div class="search"><input type="search" id="ftx-search" placeholder="Search a form, an encounter type..." autocomplete="off"/></div>
                <label class="toggle"><input type="checkbox" id="ftx-flow"/> Flowsheets only</label>
                <label class="toggle"><input type="checkbox" id="ftx-retired"/> Show retired</label>
                <span class="muted" id="ftx-shown"></span>
            </div>
            <div class="scroll">
                <table>
                    <thead><tr><th style="width:40px"><input type="checkbox" id="ftx-all" title="Tick all shown"/></th><th>Form</th><th>Version</th><th>Encounter type</th><th>Last changed</th></tr></thead>
                    <tbody id="ftx-rows">
                    <% forms.each { f -> %>
                        <tr class="${ f.retired ? 'is-retired' : '' }" data-retired="${ f.retired }" data-flow="${ f.flowsheet }" data-text="${ attr(((f.name ?: '') + ' ' + (f.encounterType ?: '') + ' ' + (f.description ?: '')).toLowerCase()) }"<% if (f.retired) { %> style="display:none"<% } %>>
                            <td><input type="checkbox" name="formUuids" value="${ attr(f.uuid) }"/></td>
                            <td><span class="name">${ h(f.name) }</span>
                                <% if (f.flowsheet) { %> <span class="chip flow" title="The forms this flowsheet opens are exported with it">&#9776; Flowsheet + its forms</span><% } %>
                                <% if (f.published) { %> <span class="chip ok">Published</span><% } %>
                                <% if (f.retired) { %> <span class="chip retired">Retired</span><% } %>
                                <% if (f.description && f.description != f.name) { %><div class="desc">${ h(f.description) }</div><% } %></td>
                            <td>${ h(f.version) }</td>
                            <td><% if (f.encounterType) { %><span class="chip et">${ h(f.encounterType) }</span><% } %></td>
                            <td class="muted">${ h(fmt(f.changed)) }</td>
                        </tr>
                    <% } %>
                    </tbody>
                </table>
            </div>
        </div>
        <div class="footbar">
            <div class="left"><b id="ftx-picked">No form ticked</b>
                <span class="muted">A flowsheet brings its forms. The file (.forms.json) is downloaded: copy it to the other server and open <b>Import</b> there. Do not edit it.</span></div>
            <button type="submit" class="confirm" id="ftx-export-btn" disabled>&#8679; Export</button>
        </div>
    </form>
    <script type="text/javascript">
        (function () {
            var rows = Array.prototype.slice.call(document.querySelectorAll("#ftx-rows tr"));
            var search = document.getElementById("ftx-search"), retired = document.getElementById("ftx-retired"), flow = document.getElementById("ftx-flow");
            function visible(r) { return r.style.display !== "none"; }
            function refresh() {
                var n = 0, flows = 0, shown = 0;
                rows.forEach(function (r) {
                    var c = r.querySelector("input");
                    r.classList.toggle("is-picked", c.checked);
                    if (c.checked) { n++; if (r.getAttribute("data-flow") === "true") { flows++; } }
                    if (visible(r)) { shown++; }
                });
                document.getElementById("ftx-picked").textContent = n ? n + " form(s) ticked" + (flows ? " (" + flows + " flowsheet(s): their forms come too)" : "") : "No form ticked";
                document.getElementById("ftx-shown").textContent = shown + " of " + rows.length + " shown";
                var b = document.getElementById("ftx-export-btn");
                b.disabled = !n;
                b.textContent = n ? "\u21E7 Export " + n + " form(s)" : "\u21E7 Export";
            }
            function filter() {
                var q = search.value.trim().toLowerCase();
                rows.forEach(function (r) {
                    var show = (retired.checked || r.getAttribute("data-retired") !== "true") && (!flow.checked || r.getAttribute("data-flow") === "true")
                        && (!q || r.getAttribute("data-text").indexOf(q) >= 0);
                    r.style.display = show ? "" : "none";
                });
                refresh();
            }
            search.oninput = filter; retired.onchange = filter; flow.onchange = filter;
            document.getElementById("ftx-all").onchange = function () {
                var on = this.checked;
                rows.forEach(function (r) { if (visible(r)) { r.querySelector("input").checked = on; } });
                refresh();
            };
            rows.forEach(function (r) {
                var c = r.querySelector("input");
                c.onchange = refresh;
                r.onclick = function (e) { if (e.target !== c) { c.checked = !c.checked; refresh(); } };
            });
            refresh();
        })();
    </script>
<% } %>

<% if (tab == 'import') { %>
    <ol class="steps">
        <li class="${ plan ? 'done' : 'on' }">Choose the file</li>
        <li class="${ plan ? 'on' : '' }">Review the checks</li>
        <li class="">Test install</li>
        <li class="">Install</li>
    </ol>
<% } %>

<% if (tab == 'import' && !plan) { %>
    <form method="post" enctype="multipart/form-data" id="ftx-upload">
        <input type="hidden" name="action" value="analyse"/>
        <label class="drop" id="ftx-drop">
            <span class="big">&#128196;</span>
            <b>Drop the .forms.json file here, or click to choose it</b>
            <span class="muted">Checking changes nothing on this server.</span>
            <span class="file" id="ftx-filename"></span>
            <input type="file" name="packageFile" id="ftx-file" accept=".json,application/json" required/>
        </label>
        <div class="footbar"><span class="muted">The file made by <b>Export</b> on the other server.</span>
            <button type="submit" class="confirm" id="ftx-check" disabled>Check the file &#8594;</button></div>
    </form>
    <div class="ftx-card">
        <b>What is checked</b> <span class="muted">(from problems met when forms were moved between servers by hand)</span>
        <div class="checks">
            <div class="check"><b class="t">Complete, unchanged file</b><span>A checksum shows a damaged or edited file.</span></div>
            <div class="check"><b class="t">Tags and modules</b><span>Every tag must be given by a module running here (as after an upgrade that removed a tag).</span></div>
            <div class="check"><b class="t">Concepts</b><span>Found by uuid, mapping, then any name (synonyms, short names). A name used by a concept of another type: created renamed.</span></div>
            <div class="check"><b class="t">Repairs</b><span>Numeric concepts without numeric details (the form never saves), missing answers, retired concepts.</span></div>
            <div class="check"><b class="t">Metadata</b><span>Encounter types, locations, programs found by uuid or name; ids become uuids.</span></div>
            <div class="check"><b class="t">Forms already here</b><span>Replace (the current one is kept renamed, its own fields are added to the new one) or create as new.</span></div>
            <div class="check"><b class="t">Flowsheets</b><span>The forms a flowsheet opens are in the file and installed with it.</span></div>
            <div class="check"><b class="t">Configuration files</b><span>A form in <code>configuration/htmlforms</code> is updated there too, or the old one comes back at restart.</span></div>
            <div class="check"><b class="t">All or nothing</b><span>Each form is opened as a test before anything is kept. <b>Test install</b> keeps nothing.</span></div>
        </div>
    </div>
    <script type="text/javascript">
        (function () {
            var drop = document.getElementById("ftx-drop"), input = document.getElementById("ftx-file");
            function show() {
                var f = input.files && input.files[0];
                document.getElementById("ftx-filename").textContent = f ? f.name + " (" + Math.max(1, Math.round(f.size / 1024)) + " KB)" : "";
                document.getElementById("ftx-check").disabled = !f;
            }
            input.onchange = show;
            ["dragenter", "dragover"].forEach(function (ev) { drop.addEventListener(ev, function (e) { e.preventDefault(); drop.classList.add("is-over"); }); });
            ["dragleave", "drop"].forEach(function (ev) { drop.addEventListener(ev, function (e) { e.preventDefault(); drop.classList.remove("is-over"); }); });
            drop.addEventListener("drop", function (e) { if (e.dataTransfer && e.dataTransfer.files.length) { input.files = e.dataTransfer.files; show(); } });
        })();
    </script>
<% } %>

<% if (tab == 'import' && plan) {
       def src = plan.source %>
    <div class="ftx-card">
        <div class="summary">
            <div>
                <div class="file">&#128196; ${ h(plan.fileName) }</div>
                <% if (plan.package) { %>
                <div class="muted">From <b>${ h(src.server ?: 'another server') }</b> &middot; ${ h(plan.package.exportedAt) } &middot; by ${ h(plan.package.exportedBy) }
                    &middot; OpenMRS ${ h(src.openmrs) } &middot; HTML Form Entry ${ h(src.htmlformentry) }</div>
                <% } %>
            </div>
            <form method="post"><input type="hidden" name="action" value="cancel"/><button type="submit">Choose another file</button></form>
        </div>
        <div class="tiles">
            <div class="tile"><div class="v">${ plan.forms.size() }</div><div class="l">Forms</div></div>
            <div class="tile"><div class="v">${ plan.concepts.size() }</div><div class="l">Concepts</div></div>
            <% ['block', 'decide', 'fix', 'warn'].each { lv -> def n = plan.count(lv) %>
                <div class="tile lv-${ n ? lv : 'none' }"><div class="v">${ n }</div><div class="l">${ levelLabel[lv] }</div></div>
            <% } %>
        </div>
    </div>

    <form method="post" id="ftx-install">
        <% def blocks = issuesOf('block'); if (blocks) { %>
            <h3>&#9940; Cannot be installed <span class="n">${ blocks.size() }</span></h3>
            <% blocks.each { i -> %>
                <div class="issue lv-block"><div class="head"><span class="area">${ h(i.area) }</span><span class="subj">${ h(i.subject) }</span></div>
                    <div class="msg">${ h(i.message) }</div><% if (i.suggestion) { %><div class="sug">${ h(i.suggestion) }</div><% } %></div>
            <% } %>
        <% } %>

        <% if (formDecisions) { %>
            <h3>&#128203; Forms <span class="n">${ formDecisions.size() }</span></h3>
            <% formDecisions.each { i -> %>
                <div class="issue form-card lv-decide ${ i.attention ? 'is-attention' : '' }">
                    <div class="head"><span class="area">Form</span><span class="subj">${ h(i.subject) }</span><% if (i.attention) { %><span class="tag-need">Look at it</span><% } %></div>
                    <div class="msg">${ h(i.message) }</div><% if (i.suggestion) { %><div class="sug">${ h(i.suggestion) }</div><% } %>
                    <select name="${ attr(i.key) }"><% i.options.each { o -> %><option value="${ attr(o[0]) }"${ o[0] == i.defaultValue ? ' selected' : '' }>${ h(o[1]) }</option><% } %></select>
                    <% plan.issues.findAll { x -> x.area in ['Forms', 'Configuration'] && x.level != 'decide' && i.subject.startsWith(x.subject + ' ') }.each { x -> %>
                        <div class="sub"><div class="head"><span class="area">${ levelLabel[x.level] }</span></div>
                            <div class="msg">${ h(x.message) }</div><% if (x.suggestion) { %><div class="sug">${ h(x.suggestion) }</div><% } %>
                            <% if (x.level == 'fix') { %><label class="fixbox"><input type="checkbox" name="${ attr(x.key) }" value="on" checked/> Do it</label><% } %>
                        </div>
                    <% } %>
                </div>
            <% } %>
        <% } %>

        <% if (otherDecisions) { %>
            <h3>&#9989; To confirm <span class="n">${ otherDecisions.size() }</span></h3>
            <p class="muted" style="margin:-4px 0 10px">The suggested choice is selected. Those marked <b>Look at it</b> need your choice.</p>
            <% otherDecisions.each { i -> %>
                <div class="issue lv-decide ${ i.attention ? 'is-attention' : '' }"><div class="head"><span class="area">${ h(i.area) }</span><span class="subj">${ h(i.subject) }</span><% if (i.attention) { %><span class="tag-need">Look at it</span><% } %></div>
                    <div class="msg">${ h(i.message) }</div><% if (i.suggestion) { %><div class="sug">${ h(i.suggestion) }</div><% } %>
                    <select name="${ attr(i.key) }"><% i.options.each { o -> %><option value="${ attr(o[0]) }"${ o[0] == i.defaultValue ? ' selected' : '' }>${ h(o[1]) }</option><% } %></select>
                </div>
            <% } %>
        <% } %>

        <% def fixes = issuesOf('fix').findAll { !(it.area in ['Configuration', 'Forms']) } + issuesOf('fix').findAll { it.area in ['Configuration', 'Forms'] && !formDecisions.any { d -> d.subject.startsWith(it.subject + ' ') } }; if (fixes) { %>
            <h3>&#128295; Repairs of this server <span class="n">${ fixes.size() }</span></h3>
            <% fixes.each { i -> %>
                <div class="issue lv-fix"><div class="head"><span class="area">${ h(i.area) }</span><span class="subj">${ h(i.subject) }</span></div>
                    <div class="msg">${ h(i.message) }</div><% if (i.suggestion) { %><div class="sug">${ h(i.suggestion) }</div><% } %>
                    <label class="fixbox"><input type="checkbox" name="${ attr(i.key) }" value="on" checked/> Do it</label>
                </div>
            <% } %>
        <% } %>

        <% def warns = issuesOf('warn').findAll { w -> !(w.area in ['Forms', 'Configuration'] && formDecisions.any { d -> d.subject.startsWith(w.subject + ' ') }) }; if (warns) { %>
            <h3>&#9888; To check <span class="n">${ warns.size() }</span></h3>
            <% warns.each { i -> %>
                <div class="issue lv-warn"><div class="head"><span class="area">${ h(i.area) }</span><span class="subj">${ h(i.subject) }</span></div>
                    <div class="msg">${ h(i.message) }</div><% if (i.suggestion) { %><div class="sug">${ h(i.suggestion) }</div><% } %></div>
            <% } %>
        <% } %>

        <% def infos = issuesOf('info').findAll { x -> !(x.area == 'Forms' && formDecisions.any { d -> d.subject.startsWith(x.subject + ' ') }) }; if (infos) { %>
            <details><summary>&#8505; What else will be done (${ infos.size() })</summary>
                <% infos.each { i -> %><div class="issue lv-info"><div class="head"><span class="area">${ h(i.area) }</span><span class="subj">${ h(i.subject) }</span></div><div class="msg">${ h(i.message) }</div></div><% } %>
            </details>
        <% } %>

        <div class="footbar">
            <div class="left"><input type="hidden" name="action" id="ftx-action" value="install"/>
                <% if (plan.blocked) { %><b style="color:#a3231a">Solve the problems in red first.</b><% } else { %>
                <span class="muted">Start with <b>Test install</b>: it does everything and keeps nothing. Install can be undone from the History.</span><% } %></div>
            <div class="left">
                <button type="submit" onclick="document.getElementById('ftx-action').value='test'" ${ plan.blocked ? 'disabled' : '' }>&#129514; Test install</button>
                <button type="submit" class="confirm" onclick="document.getElementById('ftx-action').value='install'; return confirm('Install these forms with the choices shown? It can be undone from the History.');" ${ plan.blocked ? 'disabled' : '' }>Install &#8594;</button>
            </div>
        </div>
    </form>
<% } %>

<% if (tab == 'history') { %>
    <% if (!history) { %><div class="ftx-card empty"><div class="big">&#9201;</div>No form imported yet on this server.</div><% } else { %>
    <div class="ftx-card table-card">
    <table>
        <thead><tr><th>Date</th><th>File</th><th>From</th><th>By</th><th>Result</th><th></th></tr></thead>
        <tbody>
        <% history.each { r -> %>
            <tr style="cursor:default">
                <td class="muted" style="white-space:nowrap">${ h(fmt(r.dateCreated)) }</td>
                <td><span class="name">${ h(r.fileName) }</span></td>
                <td>${ h(r.source) }</td>
                <td>${ h(r.creator?.username) }</td>
                <td><% if (r.undone) { %><span class="ftx-status undone">Undone</span> <span class="muted">${ h(fmt(r.dateUndone)) } by ${ h(r.undoneBy?.username) }</span><% } else { %><span class="ftx-status ok">Installed</span><% } %>
                    <div style="margin-top:4px">${ h(r.summary) }</div>
                    <details><summary>Report</summary><pre>${ h(r.report) }</pre></details></td>
                <td><% if (!r.undone) { %>
                    <form method="post" onsubmit="return confirm('Undo this import? Replaced forms get their previous content back, forms it created are retired. Forms changed since are left as they are.');">
                        <input type="hidden" name="action" value="undo"/><input type="hidden" name="importUuid" value="${ attr(r.uuid) }"/>
                        <button type="submit" class="danger">&#8630; Undo</button></form>
                <% } %></td>
            </tr>
        <% } %>
        </tbody>
    </table>
    </div>
    <% } %>
<% } %>
<div style="height:16px"></div>
</div>

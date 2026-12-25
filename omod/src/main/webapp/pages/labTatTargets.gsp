<%
    ui.decorateWith("appui", "standardEmrPage")
    ui.includeCss("phsurveillance", "phsurveillance.css")
    def h = { value -> value == null ? '' : ui.escapeHtml(value.toString()) }
    def attr = { value -> value == null ? '' : ui.escapeAttribute(value.toString()) }
    def message = session.getAttribute("labTatTargetsMessage", String.class)
    def error = session.getAttribute("labTatTargetsError", String.class)
    if (message != null) session.setAttribute("labTatTargetsMessage", null)
    if (error != null) session.setAttribute("labTatTargetsError", null)
    def disabled = canManage ? '' : 'disabled="disabled"'
    def returnQuery = "show=" + show + "&page=" + tatCurrentPage + (q ? "&q=" + ui.urlEncode(q) : "")
    def unitSelect = { name, unit -> '<select name="' + name + '" class="ph-tat-unit" ' + disabled + '><option value="min"' + (unit == 'min' ? ' selected="selected"' : '') + '>min</option><option value="h"' + (unit != 'min' ? ' selected="selected"' : '') + '>h</option></select>' }
%>
<script type="text/javascript">
    var breadcrumbs = [
        { icon: "icon-home", link: '/' + OPENMRS_CONTEXT_PATH + '/index.htm' },
        { label: "Laboratory Data", link: '${ ui.pageLink("phsurveillance", "laboratoryData") }' },
        { label: "Lab TAT Targets" }
    ];
</script>

<div class="ph-page ph-tat-page">
    ${ ui.includeFragment("phsurveillance", "handoverNavigation", [ activeTab: "labTatTargets", section: "labData" ]) }

    <div class="ph-tat-header">
        <div>
            <h2>Lab TAT Targets</h2>
            <p class="ph-hint">Each test has its own target turnaround time, counted from when the lab technician generates the lab code (sample received) until the result is recorded.</p>
        </div>
        <div class="ph-tat-stats">
            <div class="ph-tat-stat"><span>${ testCount }</span><small>tests</small></div>
            <div class="ph-tat-stat"><span>${ ownTargets }</span><small>with own target</small></div>
            <div class="ph-tat-stat"><span>${ h(defaultText) }</span><small>default</small></div>
        </div>
    </div>

    <% if (message) { %><div class="ph-alert ph-alert-success ph-dismissible">${ h(message) }<button type="button" onclick="this.parentNode.remove()" aria-label="Dismiss">&times;</button></div><% } %>
    <% if (error) { %><div class="ph-alert ph-alert-error ph-dismissible">${ h(error) }<button type="button" onclick="this.parentNode.remove()" aria-label="Dismiss">&times;</button></div><% } %>
    <% if (!canManage) { %><div class="ph-alert ph-alert-warning">You can view the targets. Changing them needs the <em>PH Surveillance: Manage</em> privilege.</div><% } %>

    <div class="ph-tat-cards">
        <form method="post" class="ph-tat-card" onsubmit="return phTatCheck(this)">
            <input type="hidden" name="returnQuery" value="${ attr(returnQuery) }"/>
            <h3>Default target</h3>
            <p class="ph-hint">Used for every test without its own target.</p>
            <div class="ph-tat-inline">
                <input type="number" name="defaultValue" value="${ attr(defaultValue) }" min="0.01" step="any" required class="ph-tat-num" aria-label="Default target" ${ disabled }/>
                ${ unitSelect('defaultUnit', defaultUnit) }
                <% if (canManage) { %><button type="submit" class="ph-tat-btn">Save</button><% } %>
            </div>
        </form>
        <form method="post" class="ph-tat-card" onsubmit="return phTatCheck(this)">
            <input type="hidden" name="returnQuery" value="${ attr(returnQuery) }"/>
            <h3>Add a test</h3>
            <p class="ph-hint">For a test not in the list below. Use its name or concept ID.</p>
            <div class="ph-tat-inline">
                <input type="text" name="addTest" placeholder="Test name or ID" maxlength="200" class="ph-tat-name" aria-label="Test name or concept ID" ${ disabled }/>
                <input type="number" name="addValue" min="0.01" step="any" placeholder="Target" class="ph-tat-num" aria-label="Target" ${ disabled }/>
                ${ unitSelect('addUnit', 'h') }
                <% if (canManage) { %><button type="submit" class="ph-tat-btn">Add</button><% } %>
            </div>
        </form>
    </div>

    <section class="ph-tat-card ph-tat-list">
        <form method="get" class="ph-tat-toolbar">
            <input type="search" name="q" value="${ attr(q) }" placeholder="Search test name or ID" class="ph-tat-search" aria-label="Search tests"/>
            <select name="show" class="ph-tat-show" aria-label="Which tests">
                <option value="all" ${ show == 'all' ? 'selected="selected"' : '' }>All tests</option>
                <option value="own" ${ show == 'own' ? 'selected="selected"' : '' }>Only tests with their own target</option>
            </select>
            <button type="submit" class="ph-tat-btn ph-tat-btn-light">Search</button>
            <% if (q || show == 'own') { %><a class="ph-tat-clear-link" href="${ ui.pageLink('phsurveillance', 'labTatTargets') }">Clear</a><% } %>
            <span class="ph-tat-count">${ tatTotalItems } test${ tatTotalItems == 1 ? '' : 's' }<% if (tatTotalPages > 1) { %> &middot; page ${ tatCurrentPage } of ${ tatTotalPages }<% } %></span>
        </form>

        <% if (rows.isEmpty()) { %>
            <p class="ph-tat-empty">${ q || show == 'own' ? 'No test matches this search.' : 'No laboratory tests were ordered in the last 12 months. Add a test above.' }</p>
        <% } else { %>
        <form method="post" id="phTatTable" onsubmit="phTatDirty = false;">
            <input type="hidden" name="returnQuery" value="${ attr(returnQuery) }"/>
            <div class="ph-table-scroll">
                <table class="ph-tat-table">
                    <thead><tr><th>Test</th><th class="ph-num">Concept ID</th><th class="ph-num">Orders (12 months)</th><th>Target TAT</th></tr></thead>
                    <tbody>
                    <% rows.each { r -> %>
                        <tr>
                            <td>
                                <span class="ph-tat-test">${ h(r.name) }</span>
                                <% if (r.missing) { %><span class="ph-tat-badge is-warn">concept not found</span><% } %>
                                <span class="ph-tat-badge ${ r.own ? 'is-own' : '' }">${ r.own ? 'Own target' : 'Default' }</span>
                            </td>
                            <td class="ph-num">${ r.id }</td>
                            <td class="ph-num">${ r.orders }</td>
                            <td>
                                <div class="ph-tat-inline">
                                    <input type="number" name="target_${ r.id }" value="${ attr(r.value) }" min="0.01" step="any" placeholder="${ attr(defaultText) }" class="ph-tat-num" aria-label="Target for ${ attr(r.name) }" oninput="phTatDirty = true" ${ disabled }/>
                                    ${ unitSelect('unit_' + r.id, r.unit) }
                                    <% if (canManage && r.own) { %><button type="button" class="ph-tat-link" title="Remove this test's own target" onclick="phTatClear(this)">Use default</button><% } %>
                                </div>
                            </td>
                        </tr>
                    <% } %>
                    </tbody>
                </table>
            </div>
            <div class="ph-tat-footer">
                ${ ui.includeFragment("phsurveillance", "pagination", [pageName: "labTatTargets", currentPage: tatCurrentPage, totalPages: tatTotalPages, totalItems: tatTotalItems, itemLabel: "test", parameters: [q: q, show: show]]) }
                <% if (canManage) { %><button type="submit" class="ph-tat-btn">Save targets on this page</button><% } %>
            </div>
        </form>
        <% } %>
    </section>
</div>

<script type="text/javascript">
    var phTatDirty = false;
    window.addEventListener('beforeunload', function (e) {
        if (phTatDirty) { e.preventDefault(); e.returnValue = ''; }
    });
    function phTatClear(button) {
        var input = button.parentNode.querySelector('input');
        input.value = '';
        phTatDirty = true;
        input.focus();
    }
    function phTatCheck(form) {
        if (!form.addTest) return true;
        var test = form.addTest.value.trim(), value = form.addValue.value.trim();
        if (!test) { alert('Enter the name or concept ID of the test to add.'); form.addTest.focus(); return false; }
        if (!value) { alert('Enter the target for ' + test + '.'); form.addValue.focus(); return false; }
        return true;
    }
</script>

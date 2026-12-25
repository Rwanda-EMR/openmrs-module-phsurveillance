<% if (links || visitLinks) { %>
<% [[id: 'ph-fw-general', items: links], [id: 'ph-fw-visit', items: visitLinks]].each { t -> %>
<template id="${ t.id }"><% t.items.each { l -> %>
    <li class="float-left ph-fw-link">
        <a href="${ ui.pageLink('phsurveillance', 'formWorkspace', [workspace: l.uuid, patientId: patientUuid] + (l.params ? [visitId: l.params] : [:])) }" class="float-left">
            <div class="row"><div class="col-1 col-lg-2"><i class="icon-th-large"></i></div><div class="col-11 col-lg-10">${ ui.escapeHtml(l.name) }</div></div>
        </a>
    </li><% } %>
</template>
<% } %>
<script type="text/javascript">
    (function () {
        var generalTitle = "${ ui.escapeJs(ui.message('coreapps.clinicianfacing.overallActions')) }".trim();
        var visitTitle = "${ ui.escapeJs(ui.message('coreapps.clinicianfacing.activeVisitActions')) }".trim();
        function lists(title) {
            var heads = document.querySelectorAll(".action-section ul > h3");
            var out = [];
            for (var i = 0; i < heads.length; i++) {
                if (heads[i].textContent.trim() == title) {
                    out.push(heads[i].parentNode);
                }
            }
            return out;
        }
        function put(tplId, targets) {
            var tpl = document.getElementById(tplId);
            if (!tpl || !tpl.content.childElementCount) {
                return;
            }
            targets.forEach(function (list) {
                var head = list.querySelector("h3");
                list.insertBefore(tpl.content.cloneNode(true), head ? head.nextSibling : list.firstChild);
            });
        }
        function addLinks() {
            if (document.querySelector(".action-section .ph-fw-link")) {
                return;
            }
            var general = lists(generalTitle);
            var visit = lists(visitTitle);
            if (!general.length) {
                var any = document.querySelector(".action-section ul");
                general = any ? [any] : [];
            }
            put("ph-fw-general", general);
            put("ph-fw-visit", visit.length ? visit : general);
        }
        if (document.readyState == "loading") {
            document.addEventListener("DOMContentLoaded", addLinks);
        } else {
            addLinks();
        }
    })();
</script>
<% } %>

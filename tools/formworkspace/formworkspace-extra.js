        /* ---- PH Surveillance Form Workspaces additions (tools/formworkspace/formworkspace-extra.js) ---- */
        var fwEncounterCache = null;
        function fwContext() {
            return mfContextPath();
        }
        function fwResetMenus() {
            var summaries = document.querySelectorAll("#mf-form details.mf-assessment-menu > summary");
            var i;
            for (i = 0; i < summaries.length; i++) {
                summaries[i].className = "mf-section-action";
            }
            var extra = document.querySelectorAll("#mf-form .fw-extra-action.is-active");
            for (i = 0; i < extra.length; i++) {
                extra[i].className = extra[i].className.replace(/\bis-active\b/g, "").replace(/\s+/g, " ").replace(/^\s+|\s+$/g, "");
            }
        }
        function fwFormNote(show) {
            var note = document.querySelector("#mf-form .mf-workspace-heading p");
            if (note) {
                note.style.display = show ? "" : "none";
            }
        }
        function fwHidePanels() {
            fwFormNote(true);
            var panel = document.getElementById("fw-encounters");
            var page = document.getElementById("fw-page-frame");
            var detail = document.getElementById("fw-enc-detail");
            if (panel) {
                panel.style.display = "none";
            }
            if (detail) {
                detail.style.display = "none";
            }
            fwHideEncounterBar();
            fwClosePharmacyMenu();
            if (page) {
                page.className = "mf-form-frame fw-page-frame";
            }
        }
        /* Hides the open form so a page or the encounter list can take its place. */
        function fwClearActive(link) {
            var frames = document.querySelectorAll("#mf-form iframe.mf-form-frame");
            var tabs = document.querySelectorAll("#mf-form #mf-section-grid .is-active, #mf-form .header-service-option.is-active");
            var i;
            for (i = 0; i < frames.length; i++) {
                frames[i].className = frames[i].id == "fw-page-frame" ? "mf-form-frame fw-page-frame" : "mf-form-frame";
                if (frames[i].mfAuditLog) {
                    frames[i].mfAuditLog.className = "mf-audit-log";
                }
            }
            for (i = 0; i < tabs.length; i++) {
                tabs[i].className = tabs[i].className.replace(/\bis-active\b/g, "").replace(/\s+/g, " ").replace(/^\s+|\s+$/g, "");
            }
            fwResetMenus();
            fwFormNote(false);
            if (link && link.className.indexOf("is-active") == -1) {
                link.className += " is-active";
            }
            if (typeof mfUpdateFormDetailsControl == "function") {
                mfUpdateFormDetailsControl(null);
            }
            ["mf-missing", "mf-form-status", "mf-action-status"].forEach(function (id) {
                var node = document.getElementById(id);
                if (node) {
                    node.style.display = "none";
                }
            });
            var panel = document.getElementById("fw-encounters");
            if (panel) {
                panel.style.display = "none";
            }
            fwHideEncounterBar();
        }
        function fwSetTitle(text) {
            var title = document.getElementById("mf-active-form-title");
            if (title) {
                title.textContent = text;
            }
        }
        function fwHideChrome(frame) {
            var doc;
            var style;
            try {
                doc = frame.contentDocument;
                if (!doc || !doc.body || doc.getElementById("fw-page-chrome-hide")) {
                    return;
                }
                style = doc.createElement("style");
                style.id = "fw-page-chrome-hide";
                style.type = "text/css";
                style.appendChild(doc.createTextNode(
                    "#banner,#bannerInner,#bannerTable,#userBar,#navbar,#navigation,#navList,#htmlFormEntryBanner," +
                    "header,nav.navigation,.patient-header,.patient-summary,#patientHeader,#patient-header," +
                    "#patientInfo,#patient-info,#breadcrumbs,#header,#headerInner,#headerTable," +
                    "#headerContainer,.app-header,.page-header,.navbar,#bannerbar,#alertOuterBox,#alertBar,#popupTray," +
                    "#userLoggedInAs,#userLogout,#userHelp{display:none !important;}" +
                    "#content{padding-top:0 !important;}"));
                if (doc.getElementById("availableReportSection") && /reporting\/dashboard/.test(String(frame.contentWindow.location.pathname))) {
                    /* Report: only the reports this user can run */
                    style.appendChild(doc.createTextNode(
                        "body *{visibility:hidden !important;}" +
                        "#availableReportSection,#availableReportSection *{visibility:visible !important;}" +
                        "#availableReportSection{position:absolute !important;left:0;top:0;width:100% !important;padding:6px;box-sizing:border-box;}" +
                        "html,body{min-height:0 !important;}"));
                }
                (doc.head || doc.body).appendChild(style);
            } catch (e) {
                /* another site: shown as it is */
            }
        }
        /* Opens a page (lab, pharmacy, report, billing, an encounter) in the workspace instead of a new window. */
        function fwOpenInside(url, hideHeader, label, link) {
            var container = document.getElementById("mf-frame-container");
            var frame = document.getElementById("fw-page-frame");
            if (!container) {
                return window.open(url, "_blank");
            }
            fwClearActive(link || null);
            if (!frame) {
                frame = document.createElement("iframe");
                frame.id = "fw-page-frame";
                frame.setAttribute("title", "Page");
                frame.onload = function () {
                    var href = "";
                    if (frame.fwHideHeader) {
                        fwHideChrome(frame);
                    }
                    try {
                        href = String(frame.contentWindow.location.href);
                    } catch (err) {
                        href = "";
                    }
                    /* an edited form was saved: back to its filled view */
                    if (frame.fwEditing && /mode=VIEW/i.test(href)) {
                        var e = frame.fwEditing;
                        frame.fwEditing = null;
                        fwShowEncounterBar(e, "view");
                        fwSetTitle((e.form ? e.form.display : "Encounter") + " - " + fwFormatDate(e.encounterDatetime));
                    }
                };
                container.appendChild(frame);
            }
            frame.fwHideHeader = true;
            frame.className = "mf-form-frame fw-page-frame is-active";
            fwSetTitle(label || "");
            frame.src = url;
            if (container.scrollIntoView) {
                container.scrollIntoView({ block: "start", behavior: "smooth" });
            }
            return { closed: false, focus: function () {} };
        }
        function fwFormatDate(value) {
            var d = value ? new Date(value) : null;
            var months = ["Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"];
            if (!d || isNaN(d.getTime())) {
                return value || "";
            }
            return ("0" + d.getDate()).slice(-2) + " " + months[d.getMonth()] + " " + d.getFullYear() + " "
                + ("0" + d.getHours()).slice(-2) + ":" + ("0" + d.getMinutes()).slice(-2);
        }
        function fwLoadEncounters() {
            var patientUuid = mfPatientUuid();
            var all = [];
            var rep = "custom:(uuid,encounterDatetime,encounterType:(display),form:(uuid,display),location:(display),visit:(uuid),encounterProviders:(provider:(display)))";
            function page(start) {
                var url = fwContext() + "/ws/rest/v1/encounter?patient=" + encodeURIComponent(patientUuid)
                    + "&v=" + encodeURIComponent(rep) + "&limit=100&startIndex=" + start;
                return fetch(url, { credentials: "same-origin", headers: { "Accept": "application/json" } }).then(function (r) {
                    if (!r.ok) {
                        throw new Error("The encounters could not be loaded (" + r.status + ").");
                    }
                    return r.json();
                }).then(function (data) {
                    var results = data && data.results ? data.results : [];
                    var more = (data && data.links ? data.links : []).some(function (l) { return l.rel == "next"; });
                    all = all.concat(results);
                    return more && results.length && all.length < 2000 ? page(start + results.length) : all;
                });
            }
            return page(0).then(function (list) {
                list.sort(function (a, b) {
                    return String(b.encounterDatetime || "").localeCompare(String(a.encounterDatetime || ""));
                });
                return list;
            });
        }
        function fwIsLabTest(e) {
            var type = e.encounterType ? String(e.encounterType.display || "") : "";
            return !e.form && /^\s*lab(oratory)?\s*test/i.test(type);
        }
        /* A form's encounter opens filled in, read-only (HTML Form Entry view; its Edit button changes it). */
        function fwEncounterUrl(e) {
            if (fwIsLabTest(e)) {
                return mfLabResultsUrl(mfPatientUuid());
            }
            if (e.form && e.form.uuid) {
                return fwContext() + "/module/htmlformentry/htmlFormEntry.form?encounterId=" + encodeURIComponent(e.uuid)
                    + "&mode=VIEW";
            }
            return "";
        }
        function fwEscape(text) {
            return String(text == null ? "" : text).replace(/[&<>"]/g, function (c) {
                return {"&": "&amp;", "<": "&lt;", ">": "&gt;", "\"": "&quot;"}[c];
            });
        }
        function fwObsHtml(list) {
            return (list || []).map(function (o) {
                var members = o.groupMembers && o.groupMembers.length ? '<ul>' + fwObsHtml(o.groupMembers) + '</ul>' : "";
                var display = String(o.display || "");
                var cut = display.indexOf(": ");
                var html = cut > 0 ? "<b>" + fwEscape(display.substring(0, cut)) + ":</b> " + fwEscape(display.substring(cut + 2))
                    : "<b>" + fwEscape(display) + "</b>";
                return "<li>" + html + members + "</li>";
            }).join("");
        }
        /* An encounter without a form: its recorded values and orders, read from the server. */
        function fwShowEncounterDetail(e, title) {
            var container = document.getElementById("mf-frame-container");
            var panel = document.getElementById("fw-encounters");
            var detail = document.getElementById("fw-enc-detail");
            if (!detail) {
                detail = document.createElement("div");
                detail.id = "fw-enc-detail";
                container.appendChild(detail);
            }
            if (panel) {
                panel.style.display = "none";
            }
            fwSetTitle(title);
            detail.style.display = "block";
            detail.innerHTML = '<p>Loading...</p>';
            fetch(fwContext() + "/ws/rest/v1/encounter/" + encodeURIComponent(e.uuid)
                + "?v=custom:(uuid,encounterDatetime,encounterType:(display),location:(display),encounterProviders:(provider:(display)),"
                + "obs:(display,groupMembers:(display,groupMembers:(display))),orders:(display,dateActivated))",
                {credentials: "same-origin", headers: {"Accept": "application/json"}}).then(function (r) {
                if (!r.ok) {
                    throw new Error("The encounter could not be loaded (" + r.status + ").");
                }
                return r.json();
            }).then(function (enc) {
                var providers = (enc.encounterProviders || []).map(function (p) { return p.provider ? p.provider.display : ""; }).join(", ");
                var obs = (enc.obs || []).filter(function (o) { return o.display; });
                var html = '<div class="fw-enc-meta">' + fwEscape(fwFormatDate(enc.encounterDatetime))
                    + (enc.encounterType ? " &middot; " + fwEscape(enc.encounterType.display) : "")
                    + (enc.location ? " &middot; " + fwEscape(enc.location.display) : "")
                    + (providers ? " &middot; " + fwEscape(providers) : "") + "</div>";
                html += obs.length ? '<ul class="fw-enc-obs">' + fwObsHtml(obs) + "</ul>" : '<p class="fw-enc-none">No values recorded in this encounter.</p>';
                if (enc.orders && enc.orders.length) {
                    html += '<h4>Orders</h4><ul class="fw-enc-obs">' + enc.orders.map(function (o) {
                        return "<li>" + fwEscape(o.display) + "</li>";
                    }).join("") + "</ul>";
                }
                detail.querySelector("p").outerHTML = html;
            }).catch(function (error) {
                detail.querySelector("p").textContent = error && error.message ? error.message : "The encounter could not be loaded.";
            });
            return false;
        }
        /* A dashboard link (General Actions / Current Visit Actions) chosen in the workspace. */
        function fwOpenLink(button) {
            var url = button.getAttribute("data-fw-url");
            if (!url) {
                return false;
            }
            if (url.indexOf("#fw-visit-") === 0) {
                fwResetMenus();
                return fwVisitAction(url.substring(10));
            }
            return fwOpenInside(url, true, (button.textContent || "").replace(/\s+/g, " ").trim(), button) && false;
        }
        /* ---- Visits: Start Visit, Add Past Visit, End Visit (saved with the REST web service) ---- */
        function fwRestDate(d) {
            function p(n, l) {
                n = String(Math.abs(n));
                while (n.length < (l || 2)) {
                    n = "0" + n;
                }
                return n;
            }
            var off = -d.getTimezoneOffset();
            return d.getFullYear() + "-" + p(d.getMonth() + 1) + "-" + p(d.getDate()) + "T" + p(d.getHours()) + ":" + p(d.getMinutes())
                + ":" + p(d.getSeconds()) + ".000" + (off >= 0 ? "+" : "-") + p(Math.floor(Math.abs(off) / 60)) + p(Math.abs(off) % 60);
        }
        function fwRest(method, path, body) {
            return fetch(fwContext() + "/ws/rest/v1/" + path, {method: method, credentials: "same-origin",
                headers: {"Accept": "application/json", "Content-Type": "application/json"},
                body: body ? JSON.stringify(body) : undefined}).then(function (r) {
                return r.text().then(function (t) {
                    var data = null;
                    try {
                        data = t ? JSON.parse(t) : null;
                    } catch (e) {
                        data = null;
                    }
                    if (!r.ok) {
                        var err = data && data.error ? data.error : {};
                        var detail = err.globalErrors && err.globalErrors.length ? err.globalErrors[0].message
                            : (err.fieldErrors ? Object.keys(err.fieldErrors).map(function (k) {
                                return (err.fieldErrors[k][0] || {}).message || k;
                            }).join("; ") : "");
                        throw new Error(r.status == 401 || r.status == 403 ? "You are not allowed to do this."
                            : (detail || err.message || ("The server answered " + r.status + ".")));
                    }
                    return data;
                });
            });
        }
        function fwReload(visitUuid) {
            var params = new URLSearchParams(window.location.search);
            if (visitUuid) {
                params.set("visitId", visitUuid);
            } else {
                params["delete"]("visitId");
            }
            window.location.search = params.toString();
        }
        function fwCloseDialog() {
            var d = document.getElementById("fw-dialog");
            if (d) {
                d.parentNode.removeChild(d);
            }
            return false;
        }
        function fwDialog(title, bodyHtml, okText, onOk) {
            fwCloseDialog();
            var d = document.createElement("div");
            d.id = "fw-dialog";
            d.innerHTML = '<div class="fw-dialog-box" role="dialog" aria-modal="true"><h3></h3><div class="fw-dialog-body">' + bodyHtml
                + '</div><p class="fw-dialog-error"></p><div class="fw-dialog-buttons"><button type="button" class="fw-dialog-cancel">Cancel</button>'
                + '<button type="button" class="fw-dialog-ok"></button></div></div>';
            d.querySelector("h3").textContent = title;
            d.querySelector(".fw-dialog-ok").textContent = okText;
            d.querySelector(".fw-dialog-cancel").onclick = fwCloseDialog;
            d.onclick = function (e) {
                if (e.target === d) {
                    fwCloseDialog();
                }
            };
            d.querySelector(".fw-dialog-ok").onclick = function () {
                var ok = d.querySelector(".fw-dialog-ok");
                var error = d.querySelector(".fw-dialog-error");
                error.textContent = "";
                ok.disabled = true;
                ok.textContent = "Saving...";
                Promise.resolve().then(function () { return onOk(d); }).catch(function (e) {
                    error.textContent = e && e.message ? e.message : String(e);
                    ok.disabled = false;
                    ok.textContent = okText;
                });
            };
            document.body.appendChild(d);
            return d;
        }
        function fwVisitTypeSelect() {
            var types = (window.FW_CONTEXT && FW_CONTEXT.visitTypes) || [];
            return '<label>Visit type<select class="fw-visit-type">' + types.map(function (t) {
                return '<option value="' + fwEscape(t.uuid) + '">' + fwEscape(t.name) + '</option>';
            }).join("") + '</select></label>';
        }
        function fwLocalInput(d) {
            function p(n) { return (n < 10 ? "0" : "") + n; }
            return d.getFullYear() + "-" + p(d.getMonth() + 1) + "-" + p(d.getDate()) + "T" + p(d.getHours()) + ":" + p(d.getMinutes());
        }
        function fwVisitAction(kind) {
            var ctx = window.FW_CONTEXT || {};
            var patient = mfPatientUuid() || ctx.patientUuid;
            if (kind == "end") {
                if (!ctx.visitId) {
                    window.alert("This patient has no active visit.");
                    return false;
                }
                fwDialog("End Visit", "<p>End the patient's current visit now? Forms saved afterwards are no longer in this visit.</p>", "End Visit",
                    function () {
                        return fwRest("POST", "visit/" + encodeURIComponent(ctx.visitId), {stopDatetime: fwRestDate(new Date())}).then(function () {
                            fwReload("");
                        });
                    });
                return false;
            }
            if (kind == "start") {
                fwDialog("Start Visit", fwVisitTypeSelect() + "<p class=\"fw-dialog-note\">The visit starts now, at this hospital.</p>", "Start Visit",
                    function (d) {
                        return fwRest("POST", "visit", {patient: patient, visitType: d.querySelector(".fw-visit-type").value,
                            location: ctx.visitLocation || undefined, startDatetime: fwRestDate(new Date())}).then(function (v) {
                            fwReload(v && v.uuid);
                        });
                    });
                return false;
            }
            if (kind == "past") {
                var now = new Date();
                var start = new Date(now.getTime() - 24 * 3600 * 1000);
                start.setHours(8, 0, 0, 0);
                var stop = new Date(start.getTime());
                stop.setHours(17, 0, 0, 0);
                fwDialog("Add Past Visit", fwVisitTypeSelect()
                    + '<label>Start<input type="datetime-local" class="fw-visit-start" max="' + fwLocalInput(now) + '" value="' + fwLocalInput(start) + '"/></label>'
                    + '<label>End<input type="datetime-local" class="fw-visit-stop" max="' + fwLocalInput(now) + '" value="' + fwLocalInput(stop) + '"/></label>',
                    "Add Past Visit", function (d) {
                        var a = new Date(d.querySelector(".fw-visit-start").value);
                        var b = new Date(d.querySelector(".fw-visit-stop").value);
                        if (isNaN(a.getTime()) || isNaN(b.getTime())) {
                            throw new Error("Give the start and the end of the visit.");
                        }
                        if (b <= a) {
                            throw new Error("The end must be after the start.");
                        }
                        if (b > new Date()) {
                            throw new Error("A past visit cannot end in the future.");
                        }
                        return fwRest("POST", "visit", {patient: patient, visitType: d.querySelector(".fw-visit-type").value,
                            location: ctx.visitLocation || undefined, startDatetime: fwRestDate(a), stopDatetime: fwRestDate(b)}).then(function (v) {
                            fwReload(v && v.uuid);
                        });
                    });
                return false;
            }
            return false;
        }
        /* ---- Pharmacy: Drug Prescription or Consumables Order ---- */
        function fwClosePharmacyMenu() {
            var menu = document.getElementById("fw-pharmacy-menu");
            if (menu) {
                menu.hidden = true;
            }
        }
        function fwTogglePharmacy(event) {
            var menu = document.getElementById("fw-pharmacy-menu");
            if (event) {
                event.stopPropagation();
            }
            if (menu) {
                menu.hidden = !menu.hidden;
            }
            return false;
        }
        function fwOpenPharmacy(kind, event) {
            var uuid = mfPatientUuid();
            var button = document.querySelector("#mf-form .service-pharmacy");
            var page = kind == "consumable" ? "consumable" : "prescription";
            if (event) {
                event.stopPropagation();
            }
            fwClosePharmacyMenu();
            if (!uuid) {
                return false;
            }
            return fwOpenInside(fwContext() + "/rwandapharmacymanagement/" + page + "/enter.page?patientId=" + encodeURIComponent(uuid)
                + "&returnUrl=" + encodeURIComponent(window.location.pathname + window.location.search),
                true, kind == "consumable" ? "Consumables Order" : "Drug Prescription", button);
        }
        document.addEventListener("click", function (event) {
            if (!event.target.closest || !event.target.closest(".fw-pharmacy-wrap")) {
                fwClosePharmacyMenu();
            }
        });
        var fwEncPage = 1;
        var FW_ENC_PAGE_SIZE = 20;
        function fwRenderEncounters(panel, list) {
            var visitUuid = mfQuery("visitId");
            var search = panel.querySelector(".fw-enc-search");
            var onlyVisit = panel.querySelector(".fw-enc-visit");
            var body = panel.querySelector("tbody");
            var count = panel.querySelector(".fw-enc-count");
            var pager = panel.querySelector(".fw-enc-pager");
            var q = (search.value || "").toLowerCase();
            var rows = list.filter(function (e) {
                var name = e.form ? e.form.display : (e.encounterType ? e.encounterType.display : "");
                var providers = (e.encounterProviders || []).map(function (p) { return p.provider ? p.provider.display : ""; }).join(", ");
                var text = [name, e.encounterType ? e.encounterType.display : "", e.location ? e.location.display : "", providers].join(" ").toLowerCase();
                return !((q && text.indexOf(q) == -1) || (onlyVisit.checked && (!e.visit || e.visit.uuid != visitUuid)));
            });
            var pages = Math.max(1, Math.ceil(rows.length / FW_ENC_PAGE_SIZE));
            if (fwEncPage > pages) {
                fwEncPage = pages;
            }
            if (fwEncPage < 1) {
                fwEncPage = 1;
            }
            body.innerHTML = "";
            rows.slice((fwEncPage - 1) * FW_ENC_PAGE_SIZE, fwEncPage * FW_ENC_PAGE_SIZE).forEach(function (e) {
                var name = e.form ? e.form.display : (e.encounterType ? e.encounterType.display : "");
                var providers = (e.encounterProviders || []).map(function (p) { return p.provider ? p.provider.display : ""; }).join(", ");
                var tr = document.createElement("tr");
                [fwFormatDate(e.encounterDatetime), name || "-", e.encounterType ? e.encounterType.display : "",
                    e.location ? e.location.display : "", providers].forEach(function (v, i) {
                    var td = document.createElement("td");
                    td.textContent = v;
                    if (i == 1) {
                        td.className = "fw-enc-name";
                    }
                    tr.appendChild(td);
                });
                tr.title = fwIsLabTest(e) ? "Opens the lab results" : (e.form ? "Opens the filled form" : "Shows the recorded values");
                tr.onclick = function () {
                    return fwViewEncounter(e);
                };
                body.appendChild(tr);
            });
            count.textContent = rows.length == list.length ? list.length + " encounters" : rows.length + " of " + list.length + " encounters";
            pager.innerHTML = "";
            if (pages > 1) {
                var prev = document.createElement("button");
                var next = document.createElement("button");
                var info = document.createElement("span");
                prev.type = next.type = "button";
                prev.textContent = "\u2039 Previous";
                next.textContent = "Next \u203a";
                prev.disabled = fwEncPage <= 1;
                next.disabled = fwEncPage >= pages;
                info.textContent = "Page " + fwEncPage + " of " + pages + " (" + ((fwEncPage - 1) * FW_ENC_PAGE_SIZE + 1) + "-"
                    + Math.min(fwEncPage * FW_ENC_PAGE_SIZE, rows.length) + ")";
                prev.onclick = function () { fwEncPage--; fwRenderEncounters(panel, list); };
                next.onclick = function () { fwEncPage++; fwRenderEncounters(panel, list); };
                pager.appendChild(prev);
                pager.appendChild(info);
                pager.appendChild(next);
            }
        }
        /* ---- One encounter: Back / Edit / Delete bar above it ---- */
        function fwHideEncounterBar() {
            var bar = document.getElementById("fw-enc-toolbar");
            if (bar) {
                bar.style.display = "none";
            }
        }
        function fwEncountersLink() {
            return document.querySelector("#mf-form [data-fw-action='encounters']");
        }
        function fwBackToEncounters() {
            var frame = document.getElementById("fw-page-frame");
            var detail = document.getElementById("fw-enc-detail");
            if (frame) {
                frame.className = "mf-form-frame fw-page-frame";
            }
            if (detail) {
                detail.style.display = "none";
            }
            return fwOpenEncounters(fwEncountersLink());
        }
        function fwShowEncounterBar(e, mode) {
            var container = document.getElementById("mf-frame-container");
            var bar = document.getElementById("fw-enc-toolbar");
            var html;
            if (!container) {
                return;
            }
            if (!bar) {
                bar = document.createElement("div");
                bar.id = "fw-enc-toolbar";
                container.insertBefore(bar, container.firstChild);
            }
            html = '<button type="button" class="fw-enc-back">&larr; Back to encounters</button><span class="fw-enc-what"></span>';
            if (e.form && e.form.uuid && !fwIsLabTest(e)) {
                html += mode == "edit"
                    ? '<button type="button" class="fw-enc-view">Cancel editing</button>'
                    : '<button type="button" class="fw-enc-edit">&#9998; Edit</button>';
            }
            html += '<button type="button" class="fw-enc-delete">&#128465; Delete</button>';
            bar.innerHTML = html;
            bar.querySelector(".fw-enc-what").textContent = (e.form ? e.form.display : (e.encounterType ? e.encounterType.display : "Encounter"))
                + " \u00b7 " + fwFormatDate(e.encounterDatetime) + (mode == "edit" ? " \u00b7 editing" : "");
            bar.querySelector(".fw-enc-back").onclick = fwBackToEncounters;
            if (bar.querySelector(".fw-enc-edit")) {
                bar.querySelector(".fw-enc-edit").onclick = function () { return fwEditEncounter(e); };
            }
            if (bar.querySelector(".fw-enc-view")) {
                bar.querySelector(".fw-enc-view").onclick = function () { return fwViewEncounter(e); };
            }
            bar.querySelector(".fw-enc-delete").onclick = function () { return fwDeleteEncounter(e); };
            bar.style.display = "flex";
        }
        function fwViewEncounter(e) {
            var title = (e.form ? e.form.display : (e.encounterType ? e.encounterType.display : "Encounter")) + " - " + fwFormatDate(e.encounterDatetime);
            var frame = document.getElementById("fw-page-frame");
            if (frame) {
                frame.fwEditing = null;
            }
            if (!fwEncounterUrl(e)) {
                if (frame) {
                    frame.className = "mf-form-frame fw-page-frame";
                }
                fwShowEncounterDetail(e, title);
            } else {
                fwOpenInside(fwEncounterUrl(e), true, fwIsLabTest(e) ? "Lab Results" : title, fwEncountersLink());
            }
            fwShowEncounterBar(e, "view");
            return false;
        }
        function fwEditEncounter(e) {
            var view = fwEncounterUrl(e);
            fwOpenInside(fwContext() + "/module/htmlformentry/htmlFormEntry.form?encounterId=" + encodeURIComponent(e.uuid)
                + "&mode=EDIT&returnUrl=" + encodeURIComponent(view), true,
                "Edit: " + e.form.display + " - " + fwFormatDate(e.encounterDatetime), fwEncountersLink());
            fwEncounterCache = null;
            document.getElementById("fw-page-frame").fwEditing = e;
            fwShowEncounterBar(e, "edit");
            return false;
        }
        function fwDeleteEncounter(e) {
            var name = e.form ? e.form.display : (e.encounterType ? e.encounterType.display : "this encounter");
            var reason = window.prompt("Delete \"" + name + "\" of " + fwFormatDate(e.encounterDatetime)
                + "?\n\nIts data is kept but no longer shown (voided). Give the reason:", "");
            if (reason == null) {
                return false;
            }
            if (!reason.trim()) {
                window.alert("A reason is needed to delete an encounter.");
                return false;
            }
            fetch(fwContext() + "/ws/rest/v1/encounter/" + encodeURIComponent(e.uuid) + "?reason=" + encodeURIComponent(reason.trim()),
                {method: "DELETE", credentials: "same-origin", headers: {"Accept": "application/json"}}).then(function (r) {
                if (r.status == 403 || r.status == 401) {
                    throw new Error("You are not allowed to delete encounters (privilege Delete Encounters).");
                }
                if (!r.ok) {
                    return r.text().then(function (t) {
                        var m = /"message"\s*:\s*"([^"]+)"/.exec(t || "");
                        throw new Error(m ? m[1] : "The encounter could not be deleted (" + r.status + ").");
                    });
                }
                fwEncounterCache = null;
                fwBackToEncounters();
            }).catch(function (error) {
                window.alert(error && error.message ? error.message : "The encounter could not be deleted.");
            });
            return false;
        }
        /* Lists all the patient's encounters (latest first); each opens inside the workspace. */
        function fwOpenEncounters(link) {
            var container = document.getElementById("mf-frame-container");
            var panel = document.getElementById("fw-encounters");
            if (!container) {
                return false;
            }
            fwClearActive(link);
            fwSetTitle("Encounters");
            if (!panel) {
                panel = document.createElement("div");
                panel.id = "fw-encounters";
                panel.innerHTML = '<div class="fw-enc-bar"><input type="search" class="fw-enc-search" placeholder="Search form, type, location, provider"/>'
                    + '<label><input type="checkbox" class="fw-enc-visit"/> Only this visit</label>'
                    + '<button type="button" class="fw-enc-reload">Refresh</button><span class="fw-enc-count"></span></div>'
                    + '<table class="fw-enc-table"><thead><tr><th>Date</th><th>Form</th><th>Encounter type</th><th>Location</th><th>Provider</th></tr></thead><tbody></tbody></table>'
                    + '<div class="fw-enc-pager"></div>';
                container.appendChild(panel);
                panel.querySelector(".fw-enc-search").addEventListener("input", function () {
                    fwEncPage = 1;
                    if (fwEncounterCache) {
                        fwRenderEncounters(panel, fwEncounterCache);
                    }
                });
                panel.querySelector(".fw-enc-visit").addEventListener("change", function () {
                    fwEncPage = 1;
                    if (fwEncounterCache) {
                        fwRenderEncounters(panel, fwEncounterCache);
                    }
                });
                panel.querySelector(".fw-enc-reload").addEventListener("click", function () {
                    fwEncounterCache = null;
                    fwOpenEncounters(link);
                });
            }
            panel.style.display = "block";
            if (fwEncounterCache) {
                fwRenderEncounters(panel, fwEncounterCache);
                return false;
            }
            panel.querySelector(".fw-enc-count").textContent = "Loading encounters...";
            panel.querySelector("tbody").innerHTML = "";
            fwLoadEncounters().then(function (list) {
                fwEncounterCache = list;
                fwRenderEncounters(panel, list);
            }).catch(function (error) {
                panel.querySelector(".fw-enc-count").textContent = error && error.message ? error.message : "The encounters could not be loaded.";
            });
            return false;
        }

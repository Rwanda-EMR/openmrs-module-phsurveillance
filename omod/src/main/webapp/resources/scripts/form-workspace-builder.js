/*
 * Form Workspaces builder (PH Surveillance, System Administration): edits the buttons of a workspace (one form, or a
 * drop-down of forms)
 * and puts them, as JSON, in the hidden "definition" field when the form is saved. Also imports
 * (reads the chosen file into the import form) and exports (downloads the export JSON).
 */
(function () {
    "use strict";

    var forms = [];
    var links = [];
    var linksById = {};
    var byUuid = {};
    var byChoice = {};
    var state = {patientTab: "Patient detail", entries: []};

    function el(tag, props, children) {
        var e = document.createElement(tag);
        var k;
        for (k in (props || {})) {
            if (!props.hasOwnProperty(k)) {
                continue;
            }
            if (k === "text") {
                e.textContent = props[k];
            } else if (k === "class") {
                e.className = props[k];
            } else if (k.indexOf("on") === 0) {
                e.addEventListener(k.substring(2), props[k]);
            } else {
                e.setAttribute(k, props[k]);
            }
        }
        (children || []).forEach(function (c) {
            if (c) {
                e.appendChild(typeof c === "string" ? document.createTextNode(c) : c);
            }
        });
        return e;
    }

    function readJson(id, fallback) {
        var node = document.getElementById(id);
        if (!node) {
            return fallback;
        }
        try {
            return JSON.parse(node.textContent);
        } catch (e) {
            return fallback;
        }
    }

    function norm(s) {
        return String(s || "").toLowerCase().replace(/[^a-z0-9]+/g, "");
    }

    /** The text shown in the form chooser for a form (unique, so it maps back to one form). */
    function choiceText(f) {
        return f.name + (f.version ? " (v" + f.version + ")" : "") + (f.encounterType ? " - " + f.encounterType : "")
            + (f.published ? "" : " [not published]");
    }

    function findForm(item) {
        var f = item.formUuid ? byUuid[item.formUuid] : null;
        var i;
        if (f || !item.formName) {
            return f || null;
        }
        for (i = 0; i < forms.length; i++) {
            if (forms[i].name.toLowerCase() === String(item.formName).toLowerCase() && (!f || forms[i].published)) {
                f = forms[i];
            }
        }
        if (!f) {
            for (i = 0; i < forms.length; i++) {
                if (norm(forms[i].name) === norm(item.formName)) {
                    f = forms[i];
                    break;
                }
            }
        }
        return f;
    }

    function move(list, index, delta) {
        var to = index + delta;
        var x;
        if (to < 0 || to >= list.length) {
            return;
        }
        x = list[index];
        list[index] = list[to];
        list[to] = x;
        render();
    }

    function blankItem() {
        return {kind: "form", formUuid: "", formName: "", label: "", lcgSection: "", hideHeader: "", details: ""};
    }

    function blankLink() {
        return {kind: "link", extensionId: "", point: "", url: "", formUuid: "", formName: "", label: "", lcgSection: "", hideHeader: "", details: ""};
    }

    function copyItem(it) {
        return {kind: it.extensionId ? "link" : "form", extensionId: it.extensionId || "", point: it.point || "", url: it.url || "",
            formUuid: it.formUuid || "", formName: it.formName || "", label: it.label || "",
            lcgSection: it.lcgSection || "", hideHeader: it.hideHeader || "", details: it.details || ""};
    }

    var POINT_NAMES = {overall: "General Actions", visit: "Current Visit Actions"};

    /** Chooser of a dashboard link (General Actions / Current Visit Actions) and its button text. */
    function linkFields(item) {
        var select = el("select", {title: "A link of the patient dashboard"});
        var info = el("span", {"class": "fwb-form-info"});
        var labelInput;
        var known = linksById[item.extensionId];
        select.appendChild(el("option", {value: "", text: "Choose a dashboard link..."}));
        ["overall", "visit"].forEach(function (point) {
            var group = el("optgroup", {label: POINT_NAMES[point]});
            links.filter(function (l) { return l.point === point; }).forEach(function (l) {
                var o = el("option", {value: l.id, text: l.label});
                if (l.id === item.extensionId) {
                    o.selected = true;
                }
                group.appendChild(o);
            });
            if (group.childNodes.length) {
                select.appendChild(group);
            }
        });
        if (item.extensionId && !known) {
            var gone = el("option", {value: item.extensionId, text: (item.label || item.extensionId) + " (not on this server)"});
            gone.selected = true;
            select.appendChild(gone);
        }
        function showInfo() {
            var l = linksById[item.extensionId];
            info.className = "fwb-form-info" + (item.extensionId && !l ? " is-missing" : "");
            info.textContent = !item.extensionId ? "Choose a link"
                : !l ? "Not on this server: " + item.extensionId
                : POINT_NAMES[l.point] + (l.privilege ? " - needs " + l.privilege : "") + (l.require ? " - only when: " + l.require : "")
                    + (l.note ? " - " + l.note : "");
            if (l && l.note && l.note.indexOf("BROKEN") === 0) {
                info.className += " is-missing";
            }
        }
        select.addEventListener("change", function () {
            var l = linksById[select.value];
            if (item.label === (linksById[item.extensionId] || {}).label) {
                item.label = "";
                labelInput.value = "";
            }
            item.extensionId = select.value;
            item.point = l ? l.point : "";
            item.url = l ? l.url : "";
            labelInput.placeholder = l ? l.label : "Same as the link";
            showInfo();
        });
        labelInput = el("input", {type: "text", maxlength: "80", value: item.label && (!known || item.label !== known.label) ? item.label : "",
            placeholder: known ? known.label : "Same as the link", title: "Optional: leave empty to show the link's name",
            oninput: function () { item.label = labelInput.value; }});
        showInfo();
        return [
            el("div", {"class": "fwb-field fwb-field-form"}, [el("small", {text: "Dashboard link"}), select, info]),
            el("div", {"class": "fwb-field fwb-field-text"}, [el("small", {text: "Button text (optional)"}), labelInput])
        ];
    }

    function tools(list, index, removeText, onRemove) {
        return el("div", {"class": "fwb-tools"}, [
            el("button", {type: "button", "class": "fwb-icon", title: "Move up", text: "\u2191", onclick: function () { move(list, index, -1); }}),
            el("button", {type: "button", "class": "fwb-icon", title: "Move down", text: "\u2193", onclick: function () { move(list, index, 1); }}),
            el("button", {type: "button", "class": "fwb-icon fwb-remove", title: removeText, text: "\u2715", onclick: onRemove})
        ]);
    }

    /** Form chooser, button text and the advanced fields of one form. */
    /**
     * Where the form shows outside the workspaces (dashboard links) and a switch to hide it there,
     * so it opens only from workspaces. Uses XMLHttpRequest: CSRFGuard adds its token to it.
     */
    var placesCache = {};
    function visibilityRequest(method, form, shown, done) {
        var base = "/" + window.location.pathname.split("/")[1] + "/module/phsurveillance/formVisibility.form";
        var xhr = new XMLHttpRequest();
        var q = "formUuid=" + encodeURIComponent(form.uuid) + (method === "POST" ? "&shown=" + shown : "");
        xhr.open(method, method === "GET" ? base + "?" + q : base, true);
        if (method === "POST") {
            xhr.setRequestHeader("Content-Type", "application/x-www-form-urlencoded;charset=UTF-8");
        }
        xhr.onreadystatechange = function () {
            var r = null;
            if (xhr.readyState !== 4) {
                return;
            }
            try {
                r = JSON.parse(xhr.responseText);
            } catch (e) {
                r = {error: "No answer from the server (" + xhr.status + ")"};
            }
            done(r);
        };
        xhr.send(method === "POST" ? q : null);
    }
    function showPlaces(box, form) {
        while (box.firstChild) {
            box.removeChild(box.firstChild);
        }
        if (!form) {
            return;
        }
        function draw(r) {
            var shown, hidden, btn;
            while (box.firstChild) {
                box.removeChild(box.firstChild);
            }
            if (r.error) {
                box.appendChild(el("span", {"class": "fwb-places-text is-missing", text: r.error}));
                return;
            }
            placesCache[form.uuid] = r;
            shown = r.places.filter(function (p) { return p.shown; });
            hidden = r.places.filter(function (p) { return !p.shown; });
            if (!r.places.length) {
                box.appendChild(el("span", {"class": "fwb-places-text", text: "Not on any dashboard: it opens only from workspaces."}));
                return;
            }
            if (shown.length) {
                box.appendChild(el("span", {"class": "fwb-places-text", text: "Also on: " + shown.map(function (p) {
                    return p.label + " (" + p.place + ")";
                }).join(", ")}));
                btn = el("button", {type: "button", "class": "fwb-places-btn", text: "Hide from dashboards",
                    title: "The form opens only from workspaces. The dashboard links are switched off (Manage Apps), not deleted: they can be shown again."});
                btn.addEventListener("click", function () {
                    btn.disabled = true;
                    btn.textContent = "Hiding...";
                    visibilityRequest("POST", form, false, draw);
                });
                box.appendChild(btn);
            } else {
                box.appendChild(el("span", {"class": "fwb-places-text is-hidden", text: "Only in workspaces (hidden from: " + hidden.map(function (p) {
                    return p.label + " - " + p.place;
                }).join(", ") + ")"}));
                btn = el("button", {type: "button", "class": "fwb-places-btn", text: "Show on dashboards again"});
                btn.addEventListener("click", function () {
                    btn.disabled = true;
                    visibilityRequest("POST", form, true, draw);
                });
                box.appendChild(btn);
            }
        }
        if (placesCache[form.uuid]) {
            draw(placesCache[form.uuid]);
        } else {
            box.appendChild(el("span", {"class": "fwb-places-text", text: "Checking the dashboards..."}));
            visibilityRequest("GET", form, null, draw);
        }
    }

    function formFields(item, textPlaceholder) {
        if (item.kind === "link") {
            return linkFields(item);
        }
        var f = findForm(item);
        var info = el("span", {"class": "fwb-form-info" + (f ? "" : " is-missing")});
        var formInput = el("input", {type: "text", list: "fwb-form-list", placeholder: "Type to search this server's forms",
            value: f ? choiceText(f) : (item.formName || "")});
        var labelInput;
        var details = el("select", {title: "Where the form's details table (date, location, provider) is shown"});
        [["", "As in the form"], ["top", "Top"], ["bottom", "Bottom"]].forEach(function (d) {
            var o = el("option", {value: d[0], text: d[1]});
            if ((item.details || "") === d[0]) {
                o.selected = true;
            }
            details.appendChild(o);
        });
        var places = el("div", {"class": "fwb-places"});
        function showInfo() {
            var g = findForm(item);
            showPlaces(places, g);
            info.className = "fwb-form-info" + (g ? "" : " is-missing");
            info.textContent = g ? (g.encounterType ? "Encounter type: " + g.encounterType : "No encounter type")
                + (g.published ? "" : " - not published (still opens here)")
                : (item.formName ? "Not on this server: " + item.formName : "Choose a form");
        }
        formInput.addEventListener("change", function () {
            var g = byChoice[formInput.value];
            var i;
            if (!g) {
                for (i = 0; i < forms.length; i++) {
                    if (forms[i].name.toLowerCase() === formInput.value.trim().toLowerCase()) {
                        g = forms[i];
                    }
                }
            }
            if (g) {
                if (item.label === item.formName) {
                    item.label = "";
                    labelInput.value = "";
                }
                labelInput.placeholder = g.name;
                item.formUuid = g.uuid;
                item.formName = g.name;
                formInput.value = choiceText(g);
            } else {
                item.formUuid = "";
                item.formName = formInput.value.trim();
            }
            showInfo();
        });
        labelInput = el("input", {type: "text", maxlength: "80", value: item.label && item.label !== item.formName ? item.label : "",
            placeholder: item.formName || textPlaceholder, title: "Optional: leave empty to show the form name",
            oninput: function () { item.label = labelInput.value; }});
        var hide = el("input", {type: "text", maxlength: "120", value: item.hideHeader || "",
            placeholder: "optional", title: "Title of the form's own header to hide in the workspace (e.g. MIDWIFE ASSESSMENT)",
            oninput: function () { item.hideHeader = hide.value; }});
        details.addEventListener("change", function () { item.details = details.value; });
        showInfo();
        return [
            el("div", {"class": "fwb-field fwb-field-form"}, [el("small", {text: "Form"}), formInput, info, places]),
            el("div", {"class": "fwb-field fwb-field-text"}, [el("small", {text: "Button text (optional)"}), labelInput]),
            el("div", {"class": "fwb-field fwb-adv"}, [el("small", {text: "Hide form header"}), hide]),
            el("div", {"class": "fwb-field fwb-adv"}, [el("small", {text: "Details"}), details])
        ];
    }

    function formEntry(entry, index) {
        var isLink = entry.item.kind === "link";
        return el("div", {"class": "fwb-entry" + (isLink ? " fwb-entry-link" : "")}, [
            el("span", {"class": "fwb-kind" + (isLink ? " is-link" : ""), title: isLink ? "A button that opens a dashboard link" : "A button that opens one form",
                text: (index + 1) + (isLink ? ". Link" : ". Button")}),
            el("div", {"class": "fwb-fields"}, formFields(entry.item, "Same as the form name")),
            tools(state.entries, index, "Remove the button", function () {
                state.entries.splice(index, 1);
                render();
            })
        ]);
    }

    function menuEntry(entry, index) {
        var name = el("input", {type: "text", maxlength: "80", value: entry.label || "", placeholder: "Button name, e.g. Clinical Assessments",
            oninput: function () { entry.label = name.value; }});
        var rows = el("div", {"class": "fwb-menu-forms"});
        entry.items.forEach(function (it, i) {
            rows.appendChild(el("div", {"class": "fwb-menu-form"}, [
                el("span", {"class": "fwb-bullet", text: "\u2022"}),
                el("div", {"class": "fwb-fields"}, formFields(it, "Same as the form name")),
                tools(entry.items, i, "Remove the form from the drop-down", function () {
                    entry.items.splice(i, 1);
                    render();
                })
            ]));
        });
        if (!entry.items.length) {
            rows.appendChild(el("div", {"class": "fwb-empty", text: "No form in this drop-down yet."}));
        }
        return el("div", {"class": "fwb-entry fwb-entry-menu"}, [
            el("span", {"class": "fwb-kind is-menu", title: "A button that opens a list of forms", text: (index + 1) + ". Drop-down \u25BE"}),
            el("div", {"class": "fwb-menu-body"}, [
                el("div", {"class": "fwb-field fwb-field-name"}, [el("small", {text: "Button name *"}), name]),
                rows,
                el("div", {"class": "fwb-bar", style: "margin:0"}, [
                    el("button", {type: "button", "class": "fwb-add-small", text: "+ Add a form to this drop-down", onclick: function () {
                        entry.items.push(blankItem());
                        render();
                    }}),
                    el("button", {type: "button", "class": "fwb-add-small", text: "+ Add a dashboard link to this drop-down", onclick: function () {
                        entry.items.push(blankLink());
                        render();
                    }})
                ])
            ]),
            tools(state.entries, index, "Remove the drop-down and its forms", function () {
                if (!entry.items.length || confirm("Remove the drop-down \"" + (entry.label || "") + "\" and its forms?")) {
                    state.entries.splice(index, 1);
                    render();
                }
            })
        ]);
    }

    function render() {
        var box = document.getElementById("fwb-sections");
        box.innerHTML = "";
        if (!state.entries.length) {
            box.appendChild(el("div", {"class": "fwb-empty", text: "No button yet: add a form button or a drop-down button."}));
        }
        state.entries.forEach(function (e, i) {
            box.appendChild(e.type === "menu" ? menuEntry(e, i) : formEntry(e, i));
        });
    }

    function cleanItem(it) {
        if (it.kind === "link") {
            var l = linksById[it.extensionId];
            return {extensionId: it.extensionId, point: l ? l.point : it.point || "", url: l ? l.url : it.url || "",
                label: (it.label || "").trim() || (l ? l.label : it.extensionId), formUuid: "", formName: "",
                lcgSection: "", hideHeader: "", details: ""};
        }
        return {formUuid: it.formUuid || "", formName: it.formName || "", label: (it.label || "").trim() || it.formName || "",
            lcgSection: it.lcgSection || "", hideHeader: (it.hideHeader || "").trim(), details: it.details || ""};
    }

    function hasForm(it) {
        return it.kind === "link" ? !!it.extensionId : (it.formUuid || it.formName);
    }

    /** Buttons in a row make one "buttons" section, each drop-down a "menu" section. */
    function clean() {
        var sections = [];
        var run = null;
        state.entries.forEach(function (e) {
            if (e.type === "menu") {
                run = null;
                if (e.items.filter(hasForm).length) {
                    sections.push({label: (e.label || "").trim(), display: "menu", items: e.items.filter(hasForm).map(cleanItem)});
                }
            } else if (hasForm(e.item)) {
                if (!run) {
                    run = {label: "Forms", display: "buttons", items: []};
                    sections.push(run);
                }
                run.items.push(cleanItem(e.item));
            }
        });
        return {patientTab: state.patientTab || "Patient detail", generalActions: !!state.generalActions,
            allGeneralActionLinks: !!state.allGeneralActionLinks, sections: sections};
    }

    function download(name, text) {
        var blob = new Blob([text], {type: "application/json"});
        var a = document.createElement("a");
        a.href = URL.createObjectURL(blob);
        a.download = name || "workspace.json";
        document.body.appendChild(a);
        a.click();
        setTimeout(function () {
            URL.revokeObjectURL(a.href);
            a.parentNode.removeChild(a);
        }, 500);
    }

    function initImport() {
        var file = document.getElementById("fwb-import-file");
        if (!file) {
            return;
        }
        file.addEventListener("change", function () {
            var f = file.files && file.files[0];
            var reader;
            if (!f) {
                return;
            }
            reader = new FileReader();
            reader.onload = function () {
                document.getElementById("fwb-import-text").value = String(reader.result || "");
                document.getElementById("fwb-import-form").submit();
            };
            reader.readAsText(f);
        });
    }

    function initEditor() {
        var form = document.getElementById("fwb-form");
        var list = document.getElementById("fwb-form-list");
        var filter = document.getElementById("fwb-loc-filter");
        var exportNode = document.getElementById("fwb-data-export");
        var def;
        if (!form) {
            return;
        }
        forms = readJson("fwb-data-forms", []);
        links = readJson("fwb-data-links", []);
        links.forEach(function (l) {
            linksById[l.id] = l;
        });
        forms.forEach(function (f) {
            byUuid[f.uuid] = f;
            byChoice[choiceText(f)] = f;
            list.appendChild(el("option", {value: choiceText(f)}));
        });
        def = readJson("fwb-data-definition", {});
        state.patientTab = def.patientTab || "Patient detail";
        state.entries = [];
        (def.sections || []).forEach(function (sec) {
            if (sec.display === "menu") {
                state.entries.push({type: "menu", label: sec.label || "", items: (sec.items || []).map(copyItem)});
            } else {
                (sec.items || []).forEach(function (it) {
                    state.entries.push({type: "form", item: copyItem(it)});
                });
            }
        });
        document.getElementById("fwb-add-button").addEventListener("click", function () {
            state.entries.push({type: "form", item: blankItem()});
            render();
        });
        document.getElementById("fwb-add-link").addEventListener("click", function () {
            state.entries.push({type: "form", item: blankLink()});
            render();
        });
        var allLinks = document.getElementById("fwb-all-links");
        state.allGeneralActionLinks = !!def.allGeneralActionLinks;
        allLinks.checked = state.allGeneralActionLinks;
        allLinks.addEventListener("change", function () { state.allGeneralActionLinks = allLinks.checked; });
        document.getElementById("fwb-add-menu").addEventListener("click", function () {
            state.entries.push({type: "menu", label: "", items: [blankItem(), blankItem()]});
            render();
        });
        var adv = document.getElementById("fwb-advanced-buttons");
        var placeGeneral = document.getElementById("fwb-place-general");
        var placeVisit = document.getElementById("fwb-place-visit");
        state.generalActions = !!def.generalActions;
        placeGeneral.checked = state.generalActions;
        placeVisit.checked = !state.generalActions;
        function showPlace() {
            state.generalActions = placeGeneral.checked;
            placeGeneral.parentNode.className = placeGeneral.checked ? "is-on" : "";
            placeVisit.parentNode.className = placeVisit.checked ? "is-on" : "";
        }
        placeGeneral.addEventListener("change", showPlace);
        placeVisit.addEventListener("change", showPlace);
        showPlace();
        function showAdvanced() {
            document.getElementById("fwb-root").className = "fwb" + (adv.checked ? " show-adv" : "");
        }
        state.entries.forEach(function (e) {
            (e.type === "menu" ? e.items : [e.item]).forEach(function (it) {
                if (it.kind !== "link" && (it.hideHeader || it.details)) {
                    adv.checked = true;
                }
            });
        });
        adv.addEventListener("change", showAdvanced);
        showAdvanced();
        if (filter) {
            filter.addEventListener("input", function () {
                var q = filter.value.toLowerCase();
                Array.prototype.forEach.call(document.querySelectorAll("#fwb-locs label"), function (l) {
                    l.style.display = !q || l.textContent.toLowerCase().indexOf(q) !== -1 ? "" : "none";
                });
            });
        }
        if (exportNode && document.getElementById("fwb-export")) {
            document.getElementById("fwb-export").addEventListener("click", function () {
                download(exportNode.getAttribute("data-file-name"), JSON.stringify(JSON.parse(exportNode.textContent), null, 2));
            });
        }
        form.addEventListener("submit", function (e) {
            var d = clean();
            var problems = [];
            if (!d.sections.length) {
                problems.push("The workspace has no button yet.");
            }
            state.entries.forEach(function (e) {
                if (e.type === "menu" && !e.items.filter(hasForm).length) {
                    problems.push("The drop-down \"" + (e.label || "") + "\" has no form: it will not be saved.");
                }
            });
            d.sections.forEach(function (sec) {
                if (sec.display === "menu" && !sec.label) {
                    problems.push("A drop-down button has no name.");
                }
                sec.items.forEach(function (it) {
                    if (it.extensionId) {
                        if (!linksById[it.extensionId]) {
                            problems.push("\"" + it.label + "\": the dashboard link is not on this server.");
                        }
                    } else if (!it.formUuid) {
                        problems.push("\"" + (it.label || it.formName) + "\": the form is not on this server.");
                    }
                });
            });
            if (problems.length && !confirm(problems.join("\n") + "\n\nSave anyway? (Buttons without a form on this server are shown crossed out.)")) {
                e.preventDefault();
                return;
            }
            document.getElementById("fwb-definition").value = JSON.stringify(d);
        });
        render();
    }

    document.addEventListener("DOMContentLoaded", function () {
        initImport();
        initEditor();
    });
})();

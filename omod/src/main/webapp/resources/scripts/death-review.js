/*
 * Death review committee widget (child and maternal reviews).
 *
 * A row is one participant: an EMR user chosen from the list (#drProviders), or someone without an
 * EMR account (typed name, or an earlier outside participant from #drGuests). Every row sends the
 * same fields under its prefix (m = members, c = chair), once per row, so the server reads them by
 * position: <p>Kind (user | guest), <p>UserId, <p>PersonId, <p>Name, <p>Designation,
 * <p>Institution, <p>Phone.
 */
(function (window, document) {
    'use strict';

    function esc(s) {
        return String(s == null ? '' : s).replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;').replace(/"/g, '&quot;');
    }

    function option(listId, value) {
        var list = document.getElementById(listId);
        if (!list) return null;
        for (var i = 0; i < list.options.length; i++) if (list.options[i].value === value) return list.options[i];
        return null;
    }

    function field(row, name) {
        return row.querySelector('[data-f="' + name + '"]');
    }

    function setKind(row, kind) {
        row.setAttribute('data-kind', kind);
        field(row, 'Kind').value = kind;
        var name = field(row, 'NameText');
        name.setAttribute('list', kind === 'user' ? 'drProviders' : 'drGuests');
        name.placeholder = kind === 'user' ? 'Type a name and pick it from the list' : 'First and last name';
        var buttons = row.querySelectorAll('.ph-drm-kind button');
        for (var i = 0; i < buttons.length; i++) buttons[i].classList.toggle('is-on', buttons[i].getAttribute('data-kind') === kind);
        sync(name);
    }

    /* Reads the typed name: the chosen account (user), or an earlier outside participant (guest). */
    function sync(input) {
        var row = input.closest('.ph-drm-row');
        var kind = row.getAttribute('data-kind');
        var userId = field(row, 'UserId'), personId = field(row, 'PersonId'), name = field(row, 'Name');
        userId.value = '';
        personId.value = '';
        name.value = input.value.trim();
        input.setCustomValidity('');
        if (kind === 'user') {
            var o = option('drProviders', input.value);
            if (o) userId.value = o.getAttribute('data-id');
            else if (input.value) input.setCustomValidity('Choose an EMR user from the list, or switch to "Not an EMR user".');
        } else {
            var g = option('drGuests', input.value);
            if (g) {
                personId.value = g.getAttribute('data-id');
                name.value = g.getAttribute('data-name');
                ['Designation', 'Institution', 'Phone'].forEach(function (f) {
                    var el = field(row, f);
                    if (el && !el.value) el.value = g.getAttribute('data-' + f.toLowerCase()) || '';
                });
            } else if (input.value && !/^\S+(\s+\S+)+$/.test(input.value.trim())) {
                input.setCustomValidity('Write the first and last name.');
            }
        }
    }

    /**
     * Adds a participant row to the box. prefix: "m" (members) or "c" (chair). opts.kind: "user"
     * (default) or "guest"; opts.single: no remove button (the chair).
     */
    function addRow(boxId, prefix, opts) {
        opts = opts || {};
        var box = document.getElementById(boxId);
        if (!box) return null;
        var row = document.createElement('div');
        row.className = 'ph-drm-row';
        row.innerHTML =
            '<div class="ph-drm-kind" role="group" aria-label="EMR user or not">'
            + '<button type="button" data-kind="user">EMR user</button>'
            + '<button type="button" data-kind="guest">Not an EMR user</button></div>'
            + '<input type="hidden" data-f="Kind" name="' + prefix + 'Kind"/>'
            + '<input type="hidden" data-f="UserId" name="' + prefix + 'UserId"/>'
            + '<input type="hidden" data-f="PersonId" name="' + prefix + 'PersonId"/>'
            + '<input type="hidden" data-f="Name" name="' + prefix + 'Name"/>'
            + '<label class="ph-drm-name"><span>Name</span><input type="text" data-f="NameText" autocomplete="off" maxlength="150"/></label>'
            + '<label><span>Designation</span><input type="text" data-f="Designation" name="' + prefix + 'Designation" maxlength="120" placeholder="e.g. Midwife, Director"/></label>'
            + '<label><span>Institution / dept</span><input type="text" data-f="Institution" name="' + prefix + 'Institution" maxlength="160" placeholder="e.g. Maternity, DHU"/></label>'
            + '<label><span>Phone</span><input type="tel" data-f="Phone" name="' + prefix + 'Phone" maxlength="40" placeholder="07..."/></label>'
            + (opts.single ? '' : '<button type="button" class="ph-dr-remove" aria-label="Remove">&times;</button>');
        box.appendChild(row);
        var name = field(row, 'NameText');
        name.addEventListener('change', function () { sync(name); });
        name.addEventListener('input', function () { sync(name); });
        row.querySelector('.ph-drm-kind').addEventListener('click', function (e) {
            var k = e.target.getAttribute && e.target.getAttribute('data-kind');
            if (k) { setKind(row, k); name.focus(); }
        });
        var remove = row.querySelector('.ph-dr-remove');
        if (remove) remove.addEventListener('click', function () { row.parentNode.removeChild(row); });
        setKind(row, opts.kind || 'user');
        if (opts.focus !== false) name.focus();
        return row;
    }

    /* Before sending: every row complete, nobody twice. Returns false (and says why) otherwise. */
    function check(form, opts) {
        opts = opts || {};
        var rows = form.querySelectorAll('.ph-drm-row'), seen = {}, members = 0;
        for (var i = 0; i < rows.length; i++) {
            var row = rows[i], input = field(row, 'NameText');
            sync(input);
            var kind = row.getAttribute('data-kind');
            if (!input.value.trim()) {
                if (opts.allowEmpty) continue;
                alert('Fill the name of every participant, or remove the empty row.');
                input.focus();
                return false;
            }
            if (!input.checkValidity()) { input.reportValidity ? input.reportValidity() : alert(input.validationMessage); input.focus(); return false; }
            var phone = field(row, 'Phone');
            if (phone.value && !/^[+0-9 ()./-]{6,40}$/.test(phone.value)) { alert('The phone number is not valid: ' + phone.value); phone.focus(); return false; }
            var key = kind === 'user' ? 'u' + field(row, 'UserId').value : (field(row, 'PersonId').value ? 'p' + field(row, 'PersonId').value : 'n' + field(row, 'Name').value.toLowerCase());
            if (seen[key]) { alert('A person is listed twice: ' + input.value); input.focus(); return false; }
            seen[key] = true;
            if (field(row, 'Kind').name.charAt(0) === 'm') members++;
        }
        if (opts.needMembers && members === 0) { alert('Add at least one committee member besides the chair.'); return false; }
        return true;
    }

    window.drm = { add: addRow, check: check, sync: sync, esc: esc };
})(window, document);

/* Copy and share buttons: data-copy / data-share = id of the element whose text is copied. */
(function () {
    function text(id) { var el = document.getElementById(id); return el ? (el.value || el.textContent || el.getAttribute('href') || '') : ''; }
    function esc(s) { return s.replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;').replace(/"/g, '&quot;'); }
    function html(s) { return esc(s).replace(/(https?:\/\/[^\s<]+)/g, '<a href="$1">$1</a>').replace(/\n/g, '<br>'); }
    function flash(btn) { var t = btn.innerHTML; btn.classList.add('is-copied'); btn.innerHTML = '&#10003; Copied'; setTimeout(function () { btn.classList.remove('is-copied'); btn.innerHTML = t; }, 1600); }
    function fallback(value, btn) {
        var div = document.createElement('div'), sel = window.getSelection(), range = document.createRange(), ok = false;
        div.innerHTML = html(value); div.style.position = 'fixed'; div.style.left = '-9999px'; div.style.whiteSpace = 'pre-wrap';
        document.body.appendChild(div); range.selectNodeContents(div); sel.removeAllRanges(); sel.addRange(range);
        try { ok = document.execCommand('copy'); } catch (e) { }
        sel.removeAllRanges(); document.body.removeChild(div);
        if (ok) flash(btn); else window.prompt('Copy this:', value);
    }
    function copy(value, btn) {
        if (navigator.clipboard && window.isSecureContext && window.ClipboardItem) {
            var item = new ClipboardItem({ 'text/plain': new Blob([value], { type: 'text/plain' }), 'text/html': new Blob([html(value)], { type: 'text/html' }) });
            navigator.clipboard.write([item]).then(function () { flash(btn); }, function () { fallback(value, btn); });
        } else fallback(value, btn);
    }
    // Copy a QR code as a picture (to paste in WhatsApp, e-mail...); else download it.
    document.addEventListener('click', function (e) {
        var b = e.target.closest && e.target.closest('[data-copy-img]');
        if (!b) return;
        e.preventDefault();
        var img = document.getElementById(b.getAttribute('data-copy-img'));
        if (!img) return;
        function download() { var a = document.createElement('a'); a.href = img.src; a.download = 'signing-qr.png'; document.body.appendChild(a); a.click(); a.remove(); }
        if (navigator.clipboard && window.isSecureContext && window.ClipboardItem) {
            fetch(img.src).then(function (r) { return r.blob(); })
                .then(function (blob) { return navigator.clipboard.write([new ClipboardItem({ 'image/png': blob })]); })
                .then(function () { flash(b); }, download);
        } else download();
    });
    document.addEventListener('click', function (e) {
        var btn = e.target.closest && e.target.closest('[data-copy],[data-share]');
        if (!btn) return;
        e.preventDefault();
        if (btn.hasAttribute('data-share') && navigator.share) navigator.share({ text: text(btn.getAttribute('data-share')) }).catch(function () {});
        else copy(text(btn.getAttribute('data-copy') || btn.getAttribute('data-share')), btn);
    });
    document.addEventListener('DOMContentLoaded', function () {
        if (!navigator.share) return;
        var shares = document.querySelectorAll('[data-share]');
        for (var i = 0; i < shares.length; i++) shares[i].hidden = false;
    });
})();

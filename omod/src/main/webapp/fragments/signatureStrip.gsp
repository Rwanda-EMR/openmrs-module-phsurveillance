<%
    // Handwritten signatures of one handover as small thumbnails; a click shows one large.
    // config: images (person id -> PNG data URL; read by the page in one query for all rows),
    //         names (optional person id -> name), compact (optional: smaller thumbnails).
    def images = config.images ?: [:]
    def names = config.names ?: [:]
    def nameOf = { pid ->
        if (names[pid]) return names[pid]
        def p = org.openmrs.api.context.Context.getPersonService().getPerson(pid)
        return p?.personName?.fullName ?: ''
    }
%>
<% if (images) { %>
<span class="ph-sigstrip${ config.compact ? ' is-compact' : '' }">
    <% images.each { pid, img -> def n = nameOf(pid) %>
    <button type="button" class="ph-sigthumb" onclick="phSigZoom(this)" data-name="${ ui.escapeAttribute(n) }" title="Signature of ${ ui.escapeAttribute(n) }: click to enlarge">
        <img src="${ ui.escapeAttribute(img) }" alt="Signature of ${ ui.escapeAttribute(n) }"/><span>${ ui.escapeHtml(n) }</span>
    </button>
    <% } %>
</span>
<script type="text/javascript">
if (!window.phSigZoom) {
    window.phSigZoom = function (btn) {
        var d = document.getElementById('phSigZoom');
        if (!d) {
            d = document.createElement('dialog');
            d.id = 'phSigZoom';
            d.className = 'ph-sigzoom';
            d.innerHTML = '<div class="ph-sigzoom-head"><strong></strong><button type="button" aria-label="Close">&times;</button></div><img alt=""/>';
            document.body.appendChild(d);
            d.querySelector('button').onclick = function () { d.close(); };
            d.addEventListener('click', function (e) { if (e.target === d) d.close(); });
        }
        d.querySelector('strong').textContent = 'Signature of ' + (btn.getAttribute('data-name') || '');
        d.querySelector('img').src = btn.querySelector('img').src;
        if (d.showModal) d.showModal(); else d.setAttribute('open', 'open');
    };
}
</script>
<% } %>

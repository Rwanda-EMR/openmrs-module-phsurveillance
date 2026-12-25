<%
    // Handwritten / phone signature buttons for one member of a handover team.
    // config: type (PATIENT, PHARMACY, TROLLEY, EQUIPMENT, LABORATORY), key (handover key), personId,
    //         signed (boolean), open (boolean: the handover can still be signed; default true).
    def me = org.openmrs.api.context.Context.getAuthenticatedUser()?.person?.personId
    def self = me != null && config.personId != null && me == config.personId
    def open = config.open == null ? true : config.open
    def action = '/' + ui.contextPath() + '/module/phsurveillance/handoverSignLink.form'
    def hidden = { mode -> """<input type="hidden" name="type" value="${ ui.escapeAttribute(config.type) }"/><input type="hidden" name="key" value="${ ui.escapeAttribute(config.key) }"/><input type="hidden" name="personId" value="${ config.personId }"/><input type="hidden" name="mode" value="${ mode }"/>""" }
    // The team panel passes the signature images it read once (signImages); alone, read them here.
    def image = config.containsKey('signImages') ? config.signImages?.get(config.personId) : null
    if (config.signed && !config.containsKey('signImages')) {
        try {
            image = org.openmrs.api.context.Context.getService(org.openmrs.util.OpenmrsClassLoader.getInstance().loadClass('org.openmrs.module.phsurveillance.api.PatienthandoverService')).getHandoverSignImages(config.type, config.key)?.get(config.personId)
        } catch (Exception ignored) { }
    }
%>
<% if (config.signed && image) { %>${ ui.includeFragment("phsurveillance", "signatureStrip", [images: [(config.personId): image], names: config.name ? [(config.personId): config.name] : [:]]) }<% } %>
<% if (!config.signed && open && config.personId != null) { %>
<span class="ph-sign-options">
    <% if (self) { %>
    <form method="post" action="${ action }" class="ph-sign-form">${ hidden('draw') }<button type="submit" class="ph-sign-btn" title="Draw your signature on this screen instead">&#9997; Draw</button></form>
    <form method="post" action="${ action }" class="ph-sign-form">${ hidden('qr') }<button type="submit" class="ph-sign-btn is-ghost" title="Sign on your own phone: QR code and your own EMR password">&#128241; Phone</button></form>
    <% } else { %>
    <form method="post" action="${ action }" class="ph-sign-form">${ hidden('qr') }<button type="submit" class="ph-sign-btn is-ghost" title="Show a QR code: this person signs on their own phone with their own EMR password">&#128241; QR</button></form>
    <% } %>
</span>
<% } %>

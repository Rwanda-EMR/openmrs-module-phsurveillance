<%
    // The signing team of a handover: senders and receivers, who signed, and the ways to sign.
    // config: type, key, team (members with person, role, signed, dateSigned, voided), open (boolean),
    //         id (optional anchor id), note (optional text under the title).
    def fmt = { d -> d == null ? '' : new java.text.SimpleDateFormat('dd MMM yyyy HH:mm', java.util.Locale.ENGLISH).format(d) }
    def members = (config.team ?: []).findAll { !(it.hasProperty('voided') && it.voided) }
    def senders = members.findAll { it.role == 'OUTGOING' }
    def receivers = members.findAll { it.role == 'RECEIVING' }
    def me = org.openmrs.api.context.Context.getAuthenticatedUser()?.person?.personId
    def sendersDone = senders && senders.every { it.signed }
    def signImages = [:]
    if (members.any { it.signed }) {
        try {
            signImages = org.openmrs.api.context.Context.getService(org.openmrs.util.OpenmrsClassLoader.getInstance().loadClass('org.openmrs.module.phsurveillance.api.PatienthandoverService')).getHandoverSignImages(config.type, config.key) ?: [:]
        } catch (Exception ignored) { }
    }
    def initials = { p -> (p?.personName?.fullName ?: '?').split(/\s+/).findAll { it }.take(2).collect { it[0].toUpperCase() }.join('') }
    def column = { title, list, role ->
        def out = new StringBuilder()
        out << """<section class="ph-teamcard-col"><h4>${ title } <span>${ list.count { it.signed } }/${ list.size() }</span></h4><ul>"""
        if (!list) out << """<li class="ph-teamcard-empty">Nobody assigned</li>"""
        list.each { m ->
            def pid = m.person?.personId
            def mine = me != null && pid == me
            def waitingSenders = role == 'RECEIVING' && !sendersDone
            out << """<li class="ph-teamcard-seat${ m.signed ? ' is-signed' : '' }${ mine ? ' is-me' : '' }">"""
            out << """<span class="ph-teamcard-avatar">${ m.signed ? '&#10003;' : ui.escapeHtml(initials(m.person)) }</span>"""
            out << """<div class="ph-teamcard-who"><strong>${ ui.escapeHtml(m.person?.personName?.fullName ?: '-') }</strong>${ mine ? ' <em>(you)</em>' : '' }"""
            out << """<small>${ m.signed ? 'Signed ' + fmt(m.dateSigned) : (waitingSenders ? 'Signs after the sending team' : 'Waiting for signature') }</small></div>"""
            out << """<div class="ph-teamcard-act">${ ui.includeFragment('phsurveillance', 'signOptions', [type: config.type, key: config.key, personId: pid, signed: m.signed, open: config.open && !waitingSenders, signImages: signImages, name: m.person?.personName?.fullName]) }</div>"""
            out << """</li>"""
        }
        out << """</ul></section>"""
        out.toString()
    }
%>
<% if (members) { %>
<section class="ph-teamcard" id="${ config.id ?: 'team' }">
    <div class="ph-teamcard-head">
        <div>
            <h3>Team signatures</h3>
            <p class="ph-hint">${ config.note ?: 'Each person signs only as themselves: with the Sign button, by drawing their signature, or on their own phone (QR code and their own EMR password). Senders sign first, then receivers.' }</p>
        </div>
        <% if (config.open && members.any { !it.signed && it.person?.personId != me }) { %>
        <form method="post" action="/${ ui.contextPath() }/module/phsurveillance/handoverSignLink.form" class="ph-sign-form" target="_blank">
            <input type="hidden" name="type" value="${ ui.escapeAttribute(config.type) }"/><input type="hidden" name="key" value="${ ui.escapeAttribute(config.key) }"/><input type="hidden" name="mode" value="team"/>
            <button type="submit" class="ph-sign-btn is-ghost" title="Signing links of everyone still to sign, to copy and send by SMS, WhatsApp or e-mail">&#128279; Copy signing links</button>
        </form>
        <% } %>
        <span class="ph-teamcard-count">${ members.count { it.signed } }<small>/${ members.size() } signed</small></span>
    </div>
    <div class="ph-teamcard-cols">
        ${ column('Sending team', senders, 'OUTGOING') }
        ${ column('Receiving team', receivers, 'RECEIVING') }
    </div>
</section>
<% } %>

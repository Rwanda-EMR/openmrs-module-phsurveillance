package org.openmrs.module.phsurveillance.web.controller;

import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.Map;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

import org.openmrs.User;
import org.openmrs.api.APIException;
import org.openmrs.api.context.Context;
import org.openmrs.api.context.ContextAuthenticationException;
import org.openmrs.module.phsurveillance.HandoverTeamSupport;
import org.openmrs.module.phsurveillance.TeamSigning;
import org.openmrs.module.phsurveillance.api.PatienthandoverService;
import org.openmrs.module.phsurveillance.page.controller.DeathReviewSupport;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * Handwritten signatures for every handover team (patient, pharmacy, trolley, equipment,
 * laboratory), the same way as the death review: each person signs only as themselves, either on a
 * computer where they are logged in (they draw their signature) or on their own phone with a QR
 * code and their own EMR password. The handover rules are those of the Sign button (
 * {@link TeamSigning}).
 */
@Controller
public class HandoverSignController {
	
	static final int LINK_HOURS = 24;
	
	static final String SIGN_PATH = "/module/phsurveillance/handoverSign.form";
	
	/**
	 * Signing links sent before the module was renamed (Handover, id patienthandover) keep working.
	 */
	static final String OLD_SIGN_PATH = "/module/patienthandover/handoverSign.form";
	
	/**
	 * Creates a link for a member: "draw" opens the signature pad for the logged-in member, "qr"
	 * shows a QR code the member scans with their phone.
	 */
	@RequestMapping(value = { "/module/phsurveillance/handoverSignLink.form",
	        "/module/patienthandover/handoverSignLink.form" }, method = { RequestMethod.GET, RequestMethod.POST })
	public void link(@RequestParam("type") String type, @RequestParam("key") String key,
	        @RequestParam(value = "personId", required = false) Integer personId,
	        @RequestParam(value = "mode", required = false) String mode, HttpServletRequest request,
	        HttpServletResponse response) throws IOException {
		String ctx = request.getContextPath();
		if (!Context.isAuthenticated()) {
			response.sendRedirect(ctx + "/login.htm");
			return;
		}
		TeamSigning.Handover h = TeamSigning.load(type, key);
		// Team members picked from providers registered without their EMR account: move their seat
		// to the person of their account, so they can sign.
		if (h != null && h.open && linkAccounts(type, key) > 0)
			h = TeamSigning.load(type, key);
		if ("team".equals(mode)) {
			teamLinks(h, request, response);
			return;
		}
		if (h != null && personId != null && h.pending(personId) == null) {
			org.openmrs.Person moved = HandoverTeamSupport.signer(Context.getPersonService().getPerson(personId));
			if (moved != null && h.pending(moved.getPersonId()) != null)
				personId = moved.getPersonId();
		}
		TeamSigning.Seat seat = h == null || personId == null ? null : h.pending(personId);
		User me = Context.getAuthenticatedUser();
		boolean self = me.getPerson() != null && me.getPerson().getPersonId().equals(personId);
		String problem = h == null ? "This handover was not found." : seat == null ? "This person has no signature to give."
		        : h.cannotSign(personId);
		if (problem == null && "draw".equals(mode) && !self)
			problem = "You can only sign for yourself.";
		if (problem == null)
			problem = accountProblem(seat);
		String back = h == null ? ctx + "/phsurveillance/handoverDashboard.page" : ctx + "/" + h.backPath;
		if (problem != null) {
			page(response, h == null ? "Handover signature" : h.title, "<div class=\"box warn\"><h2>Cannot sign</h2><p>"
			        + DeathReviewSignController.esc(problem) + "</p><p><a class=\"back\" href=\""
			        + DeathReviewSignController.esc(back) + "\">&larr; Back</a></p></div>");
			return;
		}
		String token = service().createHandoverSignLink(type, key, Context.getPersonService().getPerson(personId),
		    LINK_HOURS);
		if ("draw".equals(mode)) {
			response.sendRedirect(ctx + SIGN_PATH + "?t=" + token);
			return;
		}
		String url = DeathReviewSupport.handoverSigningUrl(request, token);
		String reach = DeathReviewSupport.reach(url);
		StringBuilder b = new StringBuilder();
		b.append("<p class=\"topback\"><a href=\"").append(DeathReviewSignController.esc(back))
		        .append("\">&larr; Back to the handover</a></p>");
		b.append("<h1>").append(DeathReviewSignController.esc(h.title)).append("</h1>");
		if ("local".equals(reach)) {
			b.append(
			    "<div class=\"box warn\"><h2>A phone cannot open this link</h2><p>This EMR is opened as "
			            + "<strong>localhost</strong>, which only works on this computer. ")
			        .append(DeathReviewSignController.esc(seat.name))
			        .append(
			            " signs on a computer, logged in with their own account; or an administrator sets the "
			                    + "<em>Smart-device signing address</em> in Handover administration.</p></div>");
		} else {
			b.append("<div class=\"box qr\"><img src=\"").append(DeathReviewSupport.qrDataUri(url))
			        .append("\" alt=\"QR code\" width=\"220\" height=\"220\"/>");
			b.append("<h2>").append(DeathReviewSignController.esc(seat.name)).append(", scan with your phone</h2>");
			b.append("<ol><li>Open the phone camera and point it at the code.</li><li>Enter <strong>your own EMR "
			        + "password</strong> and draw your signature with your finger.</li><li>Press <em>Sign</em>; your "
			        + "phone is not left logged in.</li></ol>");
			if ("private".equals(reach))
				b.append("<p class=\"note\">&#128246; The phone must be on the <strong>same network (hospital Wi-Fi)"
				        + "</strong> as the server, not on mobile data.</p>");
			b.append("<p class=\"hint\">Works once, only for ").append(DeathReviewSignController.esc(seat.name))
			        .append(", for ").append(LINK_HOURS).append(" hours.</p>");
			b.append("</div>");
			b.append("<div class=\"box\"><h2>Or send the link</h2>");
			shareRow(b, "one", url, message(h, seat, url));
			b.append("<p class=\"hint\">Send it to ")
			        .append(DeathReviewSignController.esc(seat.name))
			        .append(
			            " only (SMS, WhatsApp, e-mail). It opens the signing page; they still need their own EMR "
			                    + "password.</p></div>");
		}
		b.append("<p><a class=\"back\" href=\"").append(DeathReviewSignController.esc(teamUrl(ctx, h)))
		        .append("\">&#128279; Links for everyone still to sign</a></p>");
		page(response, h.title + " - sign on a phone", b.toString());
	}
	
	/**
	 * The signing links of every team member still to sign (but the logged-in person), to copy and
	 * send: the creator shares them with the other senders and the receivers. Receivers can open
	 * theirs at once; the page asks them to wait until every sender has signed.
	 */
	private void teamLinks(TeamSigning.Handover h, HttpServletRequest request, HttpServletResponse response)
	        throws IOException {
		String ctx = request.getContextPath();
		if (h == null) {
			page(response, "Handover signature", "<div class=\"box warn\"><h2>This handover was not found.</h2></div>");
			return;
		}
		StringBuilder b = new StringBuilder();
		b.append("<p class=\"topback\"><a href=\"").append(DeathReviewSignController.esc(ctx + "/" + h.backPath))
		        .append("\">&larr; Back to the handover</a></p>");
		b.append("<h1>").append(DeathReviewSignController.esc(h.title)).append(" - signing links</h1>");
		if (!h.open) {
			b.append("<div class=\"box warn\"><p>This handover is completed or cancelled: there is nothing left to sign."
			        + "</p></div>");
			page(response, h.title + " - signing links", b.toString());
			return;
		}
		User me = Context.getAuthenticatedUser();
		Integer myId = me.getPerson() == null ? null : me.getPerson().getPersonId();
		java.util.List<TeamSigning.Seat> waiting = new java.util.ArrayList<TeamSigning.Seat>();
		for (TeamSigning.Seat s : h.team)
			if (!s.signed && s.personId != null && !s.personId.equals(myId))
				waiting.add(s);
		if (waiting.isEmpty()) {
			b.append("<div class=\"box\"><p>Nobody else is waiting to sign.</p></div>");
			page(response, h.title + " - signing links", b.toString());
			return;
		}
		String reachAll = null;
		StringBuilder all = new StringBuilder();
		StringBuilder rows = new StringBuilder();
		for (TeamSigning.Seat s : waiting) {
			boolean sender = HandoverTeamSupport.OUTGOING.equals(s.role);
			rows.append("<div class=\"box share\"><h2>").append(DeathReviewSignController.esc(s.name))
			        .append(" <small class=\"role\">").append(sender ? "Sending team" : "Receiving team")
			        .append("</small></h2>");
			String problem = accountProblem(s);
			if (problem != null) {
				rows.append("<p class=\"note warn\">").append(DeathReviewSignController.esc(problem)).append("</p></div>");
				continue;
			}
			String token = service().createHandoverSignLink(h.type, h.key, Context.getPersonService().getPerson(s.personId),
			    LINK_HOURS);
			String url = DeathReviewSupport.handoverSigningUrl(request, token);
			reachAll = DeathReviewSupport.reach(url);
			String text = message(h, s, url);
			if (all.length() > 0)
				all.append("\n\n");
			all.append(text);
			if (!sender && !h.allSigned(HandoverTeamSupport.OUTGOING))
				rows.append("<p class=\"hint\">Can open it now; signs after every sender has signed.</p>");
			shareRow(rows, "s" + s.personId, url, text);
			rows.append("</div>");
		}
		if ("local".equals(reachAll))
			b.append("<div class=\"box warn\"><h2>These links do not open on other devices</h2><p>This EMR is opened as "
			        + "<strong>localhost</strong>. Open it with its network address, or ask an administrator to set the "
			        + "<em>Smart-device signing address</em> in Handover administration.</p></div>");
		else if ("private".equals(reachAll))
			b.append("<p class=\"note\">&#128246; These links open only on the <strong>hospital Wi-Fi</strong>, not on "
			        + "mobile data.</p>");
		b.append("<p class=\"hint\">Each link works once, only for that person (with their own EMR password), for ")
		        .append(LINK_HOURS).append(" hours. Opening this page makes new links: links sent before stop working.</p>");
		if (all.length() > 0)
			b.append("<div class=\"box\"><textarea id=\"all\" class=\"linkfield\" rows=\"3\" readonly>")
			        .append(DeathReviewSignController.esc(all.toString()))
			        .append(
			            "</textarea><div class=\"sharebar\"><button type=\"button\" class=\"copy\" data-copy=\"all\">"
			                    + "&#128203; Copy all messages</button></div></div>");
		b.append(rows);
		page(response, h.title + " - signing links", b.toString());
	}
	
	/** A read-only link field with Copy, Share (phone) and WhatsApp buttons. */
	private static void shareRow(StringBuilder b, String id, String url, String text) {
		String field = "link-" + id, msg = "msg-" + id;
		b.append("<a id=\"").append(field).append("\" class=\"linkfield\" target=\"_blank\" rel=\"noopener\" href=\"")
		        .append(DeathReviewSignController.esc(url)).append("\">").append(DeathReviewSignController.esc(url))
		        .append("</a>");
		b.append("<textarea id=\"").append(msg).append("\" hidden>").append(DeathReviewSignController.esc(text))
		        .append("</textarea>");
		b.append("<div class=\"sharebar\"><button type=\"button\" class=\"copy\" data-copy=\"").append(field)
		        .append("\">&#128203; Copy link</button><button type=\"button\" class=\"copy\" data-copy=\"").append(msg)
		        .append("\">Copy message</button><button type=\"button\" class=\"copy\" data-share=\"").append(msg)
		        .append("\" hidden>Share&hellip;</button><a class=\"copy\" target=\"_blank\" rel=\"noopener\" href=\"")
		        .append(DeathReviewSignController.esc(whatsapp(text))).append("\">WhatsApp</a></div>");
	}
	
	private static String whatsapp(String text) {
		try {
			return "https://wa.me/?text=" + java.net.URLEncoder.encode(text, "UTF-8").replace("+", "%20");
		}
		catch (java.io.UnsupportedEncodingException e) {
			return "https://wa.me/";
		}
	}
	
	private static String message(TeamSigning.Handover h, TeamSigning.Seat s, String url) {
		boolean sender = HandoverTeamSupport.OUTGOING.equals(s.role);
		// The link alone on its line: chat apps, SMS and e-mail then make it clickable.
		return s.name + ", please sign the " + h.title.toLowerCase(Locale.ENGLISH)
		        + (h.reference == null ? "" : " " + h.reference) + " as " + (sender ? "a sender" : "a receiver") + ".\n"
		        + url + "\nUse your own EMR password. The link works once, for " + LINK_HOURS + " hours.";
	}
	
	private static String teamUrl(String ctx, TeamSigning.Handover h) {
		try {
			return ctx + "/module/phsurveillance/handoverSignLink.form?mode=team&type=" + h.type + "&key="
			        + java.net.URLEncoder.encode(h.key, "UTF-8");
		}
		catch (java.io.UnsupportedEncodingException e) {
			return ctx + "/" + h.backPath;
		}
	}
	
	/** Why this team member cannot sign with their EMR account, or null when they can. */
	static String accountProblem(TeamSigning.Seat seat) {
		if (seat == null || DeathReviewSupportBridge.userOf(seat.personId) != null)
			return null;
		if (service().hasDisabledUserAccount(seat.personId))
			return seat.name + "'s EMR account is disabled, so they cannot sign. Ask an administrator to enable it.";
		return seat.name + " has no EMR account linked to this provider, so they cannot sign. An administrator links "
		        + "the provider to the person of their user account (Manage Providers), or gives the provider identifier "
		        + "the same value as their EMR username; then open this page again.";
	}
	
	private static int linkAccounts(String type, String key) {
		try {
			return service().linkHandoverTeamToAccounts(type, key);
		}
		catch (RuntimeException e) {
			return 0;
		}
	}
	
	@RequestMapping(value = { SIGN_PATH, OLD_SIGN_PATH }, method = RequestMethod.GET)
	public void show(@RequestParam(value = "t", required = false) String token, HttpServletResponse response)
	        throws IOException {
		render(response, DeathReviewSignController.oneToken(token), null);
	}
	
	@RequestMapping(value = { SIGN_PATH, OLD_SIGN_PATH }, method = RequestMethod.POST)
	public void sign(@RequestParam(value = "t", required = false) String token,
	        @RequestParam(value = "passwordSealed", required = false) String sealed,
	        @RequestParam(value = "signature", required = false) String signature, HttpServletRequest request,
	        HttpServletResponse response) throws IOException {
		token = DeathReviewSignController.oneToken(token);
		Map<String, Object> link = service().getHandoverSignLink(token);
		if (link == null) {
			render(response, token, null);
			return;
		}
		String problem = DeathReviewSignController.drawn(signature);
		if (problem != null) {
			render(response, token, problem);
			return;
		}
		Integer userId = (Integer) link.get("userId");
		String login = (String) link.get("login");
		if (userId == null || login == null) {
			render(response, token, "This person has no EMR account, so they cannot sign.");
			return;
		}
		boolean loggedInHere = false;
		if (Context.isAuthenticated()) {
			if (!userId.equals(Context.getAuthenticatedUser().getUserId())) {
				render(response, token, null);
				return;
			}
		} else {
			String password = PasswordSeal.open(sealed, token);
			if (password == null || password.isEmpty()) {
				render(response, token, sealed == null || sealed.isEmpty() ? "Enter your EMR password."
				        : "This page has expired (the server was restarted). Reload the page and sign again.");
				return;
			}
			try {
				Context.authenticate(login, password);
				loggedInHere = true;
			}
			catch (ContextAuthenticationException e) {
				render(response, token, "The password is not correct (or the account is locked after too many tries).");
				return;
			}
			if (!userId.equals(Context.getAuthenticatedUser().getUserId())) {
				Context.logout();
				render(response, token, "The password is not correct.");
				return;
			}
		}
		String type = (String) link.get("type"), key = (String) link.get("key");
		try {
			linkAccounts(type, key);
			boolean complete = TeamSigning.sign(type, key);
			boolean stored = service().useHandoverSignLink(token, signature, DeathReviewSupport.clientIp(request),
			    request.getHeader("User-Agent"));
			TeamSigning.Handover h = TeamSigning.load(type, key);
			String back = loggedInHere || h == null ? null : request.getContextPath() + "/" + h.backPath;
			StringBuilder b = new StringBuilder("<div class=\"done\"><div class=\"tick\">&#10003;</div><p>");
			b.append(complete ? "Thank you. Your signature was recorded and the whole team has signed: the handover is "
			        + "complete." : "Thank you. Your signature was recorded on "
			        + new SimpleDateFormat("dd MMM yyyy 'at' HH:mm", Locale.ENGLISH).format(new Date()) + ".");
			b.append("</p>");
			if (stored)
				b.append("<div class=\"drawn\"><small>Your signature</small><img src=\"")
				        .append(DeathReviewSignController.esc(signature)).append("\" alt=\"Your signature\"/></div>");
			else
				b.append("<div class=\"box warn\">Your signature was recorded with your EMR login, but the drawing could not "
				        + "be saved. Tell the administrator.</div>");
			if (back != null)
				b.append("<p><a class=\"back\" href=\"").append(DeathReviewSignController.esc(back))
				        .append("\">&larr; Back to the handover</a></p>");
			else
				b.append("<p class=\"hint\">You can close this page.</p>");
			b.append("</div>");
			page(response, h == null ? "Handover signature" : h.title, b.toString());
		}
		catch (org.openmrs.api.APIAuthenticationException e) {
			render(response, token, "Your account does not have the privilege to sign this handover.");
		}
		catch (APIException e) {
			render(response, token, e.getMessage());
		}
		finally {
			if (loggedInHere && Context.isAuthenticated())
				Context.logout();
		}
	}
	
	private void render(HttpServletResponse response, String token, String error) throws IOException {
		Map<String, Object> link = service().getHandoverSignLink(token);
		TeamSigning.Handover h = link == null ? null : TeamSigning.load((String) link.get("type"), (String) link.get("key"));
		if (h == null) {
			page(response, "Handover signature", "<div class=\"box warn\"><h2>This link cannot be used</h2><p>It was "
			        + "already used, replaced by a newer link, or has expired (links are valid " + LINK_HOURS
			        + " hours). Ask for a new QR code on the handover page.</p></div>");
			return;
		}
		Integer personId = (Integer) link.get("personId");
		Integer userId = (Integer) link.get("userId");
		TeamSigning.Seat seat = h.pending(personId);
		String name = seat == null ? "" : seat.name;
		String ctx = "/" + org.openmrs.web.WebConstants.WEBAPP_NAME;
		StringBuilder b = new StringBuilder();
		boolean self = Context.isAuthenticated() && userId != null
		        && userId.equals(Context.getAuthenticatedUser().getUserId());
		if (self)
			b.append("<p class=\"topback\"><a href=\"").append(DeathReviewSignController.esc(ctx + "/" + h.backPath))
			        .append("\">&larr; Back to the handover</a></p>");
		b.append("<h1>").append(DeathReviewSignController.esc(h.title)).append("</h1>");
		if (error != null)
			b.append("<div class=\"box error\">").append(DeathReviewSignController.esc(error)).append("</div>");
		b.append("<div class=\"box\"><dl>");
		if (h.reference != null)
			pair(b, "Reference", h.reference);
		for (Map.Entry<String, String> e : h.details.entrySet())
			pair(b, e.getKey(), e.getValue());
		b.append("</dl></div>");
		b.append("<div class=\"box\"><h2>Team</h2><ul class=\"team\">");
		for (TeamSigning.Seat s : h.team)
			b.append("<li><span>").append(DeathReviewSignController.esc(s.name)).append(" <small>")
			        .append(HandoverTeamSupport.OUTGOING.equals(s.role) ? "sends" : "receives").append("</small></span>")
			        .append(s.signed ? "<b class=\"ok\">&#10003; signed</b>" : "<b>waiting</b>").append("</li>");
		b.append("</ul></div>");
		if (userId == null) {
			b.append("<div class=\"box warn\"><p>").append(DeathReviewSignController.esc(name))
			        .append(" has no EMR account, so they cannot sign.</p></div>");
		} else if (Context.isAuthenticated() && !self) {
			b.append("<div class=\"box warn\"><h2>Only ")
			        .append(DeathReviewSignController.esc(name))
			        .append(
			            " can sign</h2><p>This browser is logged in to the EMR as someone else. Nobody signs in someone else's "
			                    + "session: ").append(DeathReviewSignController.esc(name))
			        .append(" opens this link on their own phone, or logs in with their own account.</p></div>");
		} else {
			String why = h.cannotSign(personId);
			if (why != null) {
				b.append("<div class=\"box warn\"><h2>").append(DeathReviewSignController.esc(name)).append("</h2><p>")
				        .append(DeathReviewSignController.esc(why))
				        .append("</p><p class=\"hint\">Open this link again " + "later.</p></div>");
			} else {
				boolean sender = HandoverTeamSupport.OUTGOING.equals(seat.role);
				b.append("<form method=\"post\" id=\"signForm\" class=\"box sign\" autocomplete=\"off\">");
				b.append("<input type=\"hidden\" name=\"signature\" id=\"signature\"/>");
				b.append("<p class=\"who\">You sign as <strong>").append(DeathReviewSignController.esc(name))
				        .append("</strong> <span class=\"role\">").append(sender ? "Sending team" : "Receiving team")
				        .append("</span></p>");
				b.append("<blockquote>")
				        .append(
				            sender ? "I hand over what is recorded in this handover and confirm that it is correct."
				                    : "I received what is recorded in this handover.").append("</blockquote>");
				if (!self)
					b.append(
					    "<input type=\"hidden\" name=\"passwordSealed\" id=\"passwordSealed\"/><label>Your EMR password <em>*</em>"
					            + "<input type=\"password\" id=\"password\""
					            + PasswordSeal.fieldAttributes()
					            + " autocomplete=\"current-password\" required maxlength=\"150\"/>"
					            + "<small class=\"hint\">&#128274; Encrypted on this phone before it is sent. Proves you are ")
					        .append(DeathReviewSignController.esc(name))
					        .append(". You are not left logged in on this device.</small></label>");
				b.append("<div class=\"padhead\"><span>Sign with your finger or mouse <em>*</em></span>"
				        + "<button type=\"button\" id=\"clear\" class=\"link\">Clear</button></div>");
				b.append("<canvas id=\"pad\" aria-label=\"Signature box\"></canvas>");
				b.append("<button type=\"submit\" id=\"submit\" disabled>")
				        .append(sender ? "Sign and hand over" : "Sign: received").append("</button>");
				b.append("<p class=\"hint\">Your EMR account, your signature, the time and this device are recorded. "
				        + "This link works once.</p></form>");
			}
		}
		page(response, h.title + " - signature", b.toString());
	}
	
	private static void pair(StringBuilder b, String k, String v) {
		b.append("<div><dt>").append(DeathReviewSignController.esc(k)).append("</dt><dd>")
		        .append(DeathReviewSignController.esc(v == null ? "-" : v)).append("</dd></div>");
	}
	
	private static void page(HttpServletResponse response, String title, String body) throws IOException {
		response.setContentType("text/html;charset=UTF-8");
		response.setHeader("Cache-Control", "no-store");
		response.setHeader("Referrer-Policy", "same-origin");
		response.setHeader("X-Frame-Options", "DENY");
		response.getWriter().write(
		    DeathReviewSignController.template().replace("{{title}}", DeathReviewSignController.esc(title))
		            .replace("{{body}}", body).replace("{{ctx}}", "/" + org.openmrs.web.WebConstants.WEBAPP_NAME));
	}
	
	private static PatienthandoverService service() {
		return Context.getService(PatienthandoverService.class);
	}
	
	/** Account lookups that need no user privilege (plain SQL in the module). */
	static final class DeathReviewSupportBridge {
		
		static Integer userOf(Integer personId) {
			return service().hasUserAccount(personId) ? personId : null;
		}
	}
}

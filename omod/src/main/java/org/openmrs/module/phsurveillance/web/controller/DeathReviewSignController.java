package org.openmrs.module.phsurveillance.web.controller;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import javax.imageio.ImageIO;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

import org.openmrs.Location;
import org.openmrs.api.APIException;
import org.openmrs.api.context.Context;
import org.openmrs.module.phsurveillance.api.PatienthandoverService;
import org.openmrs.module.phsurveillance.deathreview.DeathAuditForm;
import org.openmrs.module.phsurveillance.deathreview.DeathReviewRules;
import org.openmrs.module.phsurveillance.domain.DeathReview;
import org.openmrs.module.phsurveillance.domain.HandoverTeamMember;
import org.openmrs.module.phsurveillance.page.controller.DeathReviewSupport;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * Signing a death review (child or maternal) with a one-time link: the page a committee member
 * opens on a phone, tablet or computer from the QR code or the link sent to them. An EMR user
 * proves who they are with their own password; a participant without an EMR account types their
 * name (and the last digits of their phone when one was recorded) and draws their signature: the
 * link, sent only to them, is the permission. Only initials of the deceased are shown, never the
 * full name.
 */
@Controller
@RequestMapping({ "/module/phsurveillance/deathReviewSign.form", "/module/patienthandover/deathReviewSign.form" })
public class DeathReviewSignController {
	
	private static final String TEMPLATE = "/phsurveillance-deathReviewSign.html";
	
	@RequestMapping(method = RequestMethod.GET)
	public void show(@RequestParam(value = "t", required = false) String token, HttpServletResponse response)
	        throws IOException {
		render(response, oneToken(token), null, null, null);
	}
	
	@RequestMapping(method = RequestMethod.POST)
	public void sign(@RequestParam(value = "t", required = false) String token,
	        @RequestParam(value = "passwordSealed", required = false) String sealed,
	        @RequestParam(value = "signature", required = false) String signature,
	        @RequestParam(value = "closeNote", required = false) String closeNote,
	        @RequestParam(value = "signedName", required = false) String signedName,
	        @RequestParam(value = "phoneDigits", required = false) String phoneDigits, HttpServletRequest request,
	        HttpServletResponse response) throws IOException {
		token = oneToken(token);
		String problem = drawn(signature);
		if (problem != null) {
			render(response, token, problem, null, null);
			return;
		}
		Map<String, Object> before = service().getDeathReviewSigningRequest(token);
		if (before == null) {
			render(response, token, null, null, null);
			return;
		}
		String reviewUuid = ((DeathReview) before.get("review")).getUuid();
		Integer userId = (Integer) before.get("userId");
		String login = (String) before.get("login");
		if (Boolean.TRUE.equals(before.get("external"))) {
			signExternal(token, before, signature, closeNote, signedName, phoneDigits, request, response);
			return;
		}
		// The member signs as themselves: their own session, or their own password on this device.
		boolean loggedInHere = false;
		if (userId == null || login == null) {
			render(response, token, "This person has no EMR account, so they cannot sign.", null, null);
			return;
		}
		if (Context.isAuthenticated()) {
			if (!userId.equals(Context.getAuthenticatedUser().getUserId())) {
				render(response, token, null, null, null);
				return;
			}
		} else {
			String password = PasswordSeal.open(sealed, token);
			if (password == null || password.isEmpty()) {
				render(response, token, sealed == null || sealed.isEmpty() ? "Enter your EMR password."
				        : "This page has expired (the server was restarted). Reload the page and sign again.", null, null);
				return;
			}
			try {
				Context.authenticate(login, password);
				loggedInHere = true;
			}
			catch (org.openmrs.api.context.ContextAuthenticationException e) {
				render(response, token, "The password is not correct (or the account is locked after too many tries).",
				    null, null);
				return;
			}
			if (!userId.equals(Context.getAuthenticatedUser().getUserId())) {
				Context.logout();
				render(response, token, "The password is not correct.", null, null);
				return;
			}
		}
		try {
			boolean closed = service().signDeathReviewOnDevice(token, null, signature, closeNote,
			    DeathReviewSupport.clientIp(request), request.getHeader("User-Agent"));
			render(response, null, null, closed ? "Thank you. You signed as chair: the review is now completed."
			        : "Thank you. Your signature was recorded on "
			                + new SimpleDateFormat("dd MMM yyyy 'at' HH:mm", Locale.ENGLISH).format(new Date()) + ".",
			    reviewUuid);
		}
		catch (APIException e) {
			render(response, token, e.getMessage(), null, null);
		}
		finally {
			// A phone that logged in only to sign is logged out again.
			if (loggedInHere && Context.isAuthenticated())
				Context.logout();
		}
	}
	
	/**
	 * A participant without an EMR account signs: their typed name, the last digits of the phone
	 * recorded for them (when there is one) and their drawn signature.
	 */
	private void signExternal(String token, Map<String, Object> request, String signature, String closeNote,
	        String signedName, String phoneDigits, HttpServletRequest http, HttpServletResponse response) throws IOException {
		String name = signedName == null ? "" : signedName.replaceAll("\\s+", " ").trim();
		if (!name.matches("\\p{L}[\\p{L}.'-]*( [\\p{L}.'-]+)+")) {
			render(response, token, "Type your full name (first and last name).", null, null);
			return;
		}
		String expected = org.openmrs.module.phsurveillance.deathreview.Participant.lastDigits(
		    (String) request.get("phone"), PHONE_DIGITS);
		String typed = phoneDigits == null ? "" : phoneDigits.replaceAll("[^0-9]", "");
		if (expected != null && !expected.equals(typed)) {
			render(response, token, "The last " + PHONE_DIGITS + " digits of your phone number do not match the number "
			        + "given to the committee. Check them, or ask the chair to correct your phone number.", null, null);
			return;
		}
		try {
			boolean closed = service().signDeathReviewOnDevice(token, name, signature, closeNote,
			    DeathReviewSupport.clientIp(http), http.getHeader("User-Agent"));
			render(response, null, null, closed ? "Thank you. You signed as chair: the review is now completed."
			        : "Thank you, " + name + ". Your signature was recorded on "
			                + new SimpleDateFormat("dd MMM yyyy 'at' HH:mm", Locale.ENGLISH).format(new Date()) + ".", null);
		}
		catch (APIException e) {
			render(response, token, e.getMessage(), null, null);
		}
	}
	
	/** Digits of the phone number asked to a participant without an EMR account. */
	static final int PHONE_DIGITS = 3;
	
	/** The link code; when it arrives twice (address and form), the first is kept. */
	static String oneToken(String token) {
		if (token == null)
			return null;
		String first = token.split(",")[0].trim();
		return first.isEmpty() ? null : first;
	}
	
	private static String reviewUrl(String uuid) {
		String context = org.openmrs.web.WebConstants.WEBAPP_NAME;
		return "/" + context + "/phsurveillance/deathReview.page?uuid=" + uuid;
	}
	
	private static PatienthandoverService service() {
		return Context.getService(PatienthandoverService.class);
	}
	
	/** Null when the data URL is a PNG with a real drawing on it, else why not. */
	static String drawn(String dataUrl) {
		String prefix = "data:image/png;base64,";
		if (dataUrl == null || !dataUrl.startsWith(prefix) || dataUrl.length() > 400000)
			return "Draw your signature in the box.";
		try {
			byte[] bytes = java.util.Base64.getDecoder().decode(dataUrl.substring(prefix.length()));
			BufferedImage img = ImageIO.read(new ByteArrayInputStream(bytes));
			if (img == null || img.getWidth() > 3000 || img.getHeight() > 3000)
				return "The signature could not be read. Draw it again.";
			int inked = 0;
			for (int y = 0; y < img.getHeight(); y += 2)
				for (int x = 0; x < img.getWidth(); x += 2) {
					int argb = img.getRGB(x, y);
					int alpha = argb >>> 24, lum = ((argb >> 16 & 255) + (argb >> 8 & 255) + (argb & 255)) / 3;
					if (alpha > 64 && lum < 160)
						inked++;
				}
			return inked < 40 ? "The signature is too small. Draw your full signature in the box." : null;
		}
		catch (IllegalArgumentException e) {
			return "The signature could not be read. Draw it again.";
		}
		catch (IOException e) {
			return "The signature could not be read. Draw it again.";
		}
	}
	
	@SuppressWarnings("unchecked")
	private void render(HttpServletResponse response, String token, String error, String done, String doneReview)
	        throws IOException {
		response.setContentType("text/html;charset=UTF-8");
		response.setHeader("Cache-Control", "no-store");
		// same-origin: the EMR CSRF script checks the referrer; other sites never see the signing link.
		response.setHeader("Referrer-Policy", "same-origin");
		response.setHeader("X-Frame-Options", "DENY");
		StringBuilder body = new StringBuilder();
		Map<String, Object> request = done == null ? service().getDeathReviewSigningRequest(token) : null;
		if (done != null) {
			body.append("<div class=\"done\"><div class=\"tick\">&#10003;</div><p>").append(esc(done)).append("</p>");
			if (doneReview != null && Context.isAuthenticated()
			        && Context.hasPrivilege(org.openmrs.module.phsurveillance.PatienthandoverConfig.PRIVILEGE_DEATH_REVIEW))
				body.append("<p><a class=\"back\" href=\"").append(esc(reviewUrl(doneReview)))
				        .append("\">&larr; Back to the review</a></p>");
			else
				body.append("<p class=\"hint\">You can close this page.</p>");
			body.append("</div>");
		} else if (request == null) {
			body.append(
			    "<div class=\"box warn\"><h2>This link cannot be used</h2><p>It was already used, replaced by a "
			            + "newer link, or has expired (links are valid ").append(DeathReviewSupport.linkHours())
			        .append(" hours). Ask the chair or the person who drafted the review for a new link.</p></div>");
		} else {
			DeathReview review = (DeathReview) request.get("review");
			HandoverTeamMember member = (HandoverTeamMember) request.get("member");
			List<HandoverTeamMember> team = (List<HandoverTeamMember>) request.get("team");
			if (Context.isAuthenticated())
				body.append("<p class=\"topback\"><a href=\"").append(esc(reviewUrl(review.getUuid())))
				        .append("\">&larr; Back to the review</a></p>");
			body.append(page(token, review, member, team, error, (Integer) request.get("userId"),
			    Boolean.TRUE.equals(request.get("external")), (String) request.get("phone")));
		}
		String html = template().replace("{{title}}", "Death Review - signature").replace("{{body}}", body.toString())
		        .replace("{{ctx}}", "/" + org.openmrs.web.WebConstants.WEBAPP_NAME);
		response.getWriter().write(html);
	}
	
	private String page(String token, DeathReview review, HandoverTeamMember member, List<HandoverTeamMember> team,
	        String error, Integer userId, boolean external, String phone) {
		Map<String, String> a = review.getAnswers();
		DeathAuditForm form = DeathReviewSupport.form(review);
		boolean chair = DeathReviewRules.ROLE_CHAIR.equals(member.getRole());
		StringBuilder b = new StringBuilder();
		Location facility = review.getLocation();
		while (facility != null && facility.getParentLocation() != null)
			facility = facility.getParentLocation();
		if (facility != null)
			b.append("<p class=\"facility\">").append(esc(facility.getName())).append("</p>");
		b.append("<h1>").append(esc(DeathReviewSupport.title(review.getReviewType()))).append("</h1>");
		if (error != null)
			b.append("<div class=\"box error\">").append(esc(error)).append("</div>");
		
		b.append("<div class=\"box\"><dl>");
		pair(b, review.isMaternal() ? "Deceased" : "Child", a.containsKey("initials") ? a.get("initials") : "-");
		pair(b, "Age at death",
		    DeathReviewSupport.ageText(review.getPatient(), review.getDeathDate(), review.getReviewType()));
		pair(b, "Date of death", new SimpleDateFormat("dd MMM yyyy", Locale.ENGLISH).format(review.getDeathDate()));
		if (a.get(DeathAuditForm.AUDIT_NUMBER) != null)
			pair(b, "Audit number", a.get(DeathAuditForm.AUDIT_NUMBER));
		b.append("</dl></div>");
		
		if (review.isMaternal())
			maternalConclusion(b, review);
		else
			childConclusion(b, form, a);
		signing(b, token, review, member, team, form, a, chair, userId, external, phone);
		return b.toString();
	}
	
	/** What the committee concluded on a maternal death. */
	@SuppressWarnings("unchecked")
	private static void maternalConclusion(StringBuilder b, DeathReview review) {
		Map<String, Object> facts = DeathReviewSupport.keyFacts(review);
		b.append("<div class=\"box\"><h2>Conclusion of the review</h2><dl class=\"wide\">");
		pair(b, "Cause of death", facts.get("cause") == null ? "Not recorded" : (String) facts.get("cause"));
		pair(b, "ICD-MM classification", facts.get("icdmm") == null ? "Not recorded" : (String) facts.get("icdmm"));
		StringBuilder d = new StringBuilder();
		for (String x : (List<String>) facts.get("delays"))
			d.append(d.length() == 0 ? "" : "\n").append("• ").append(x);
		pair(b, "Delays and modifiable factors", d.length() == 0 ? "None recorded" : d.toString());
		StringBuilder plan = new StringBuilder();
		for (List<String> row : (List<List<String>>) facts.get("plan"))
			plan.append(plan.length() == 0 ? "" : "\n").append("• ").append(row.size() > 1 ? row.get(1) : "")
			        .append(row.size() > 2 && !row.get(2).isEmpty() ? " (" + row.get(2) + ")" : "");
		pair(b, "Response plan", plan.length() == 0 ? "Not recorded" : plan.toString());
		b.append("</dl></div>");
	}
	
	/** What the committee concluded on a child's death. */
	private static void childConclusion(StringBuilder b, DeathAuditForm form, Map<String, String> a) {
		b.append("<div class=\"box\"><h2>Conclusion of the audit</h2><dl class=\"wide\">");
		String dx = DeathAuditForm.diagnosis(a);
		pair(b, "Final diagnosis", dx == null ? "Not recorded" : dx);
		List<String> factors = form.factors(a);
		StringBuilder f = new StringBuilder();
		for (String x : factors)
			f.append(f.length() == 0 ? "" : "\n").append("• ").append(x);
		pair(b, "Contributing factors", f.length() > 0 ? f.toString()
		        : "No".equals(a.get(DeathAuditForm.FACTORS_PRESENT)) ? "None" : "Not recorded");
		String rec = a.get(DeathAuditForm.RECOMMENDATIONS);
		pair(b, "Recommendations and key actions", rec == null ? "Not recorded" : rec);
		b.append("</dl></div>");
	}
	
	/** The signing box: who signs, the statement, the password or name, the signature pad. */
	private static void signing(StringBuilder b, String token, DeathReview review, HandoverTeamMember member,
	        List<HandoverTeamMember> team, DeathAuditForm form, Map<String, String> a, boolean chair, Integer userId,
	        boolean external, String phone) {
		String name = DeathReviewSupport.personNameText(member.getPerson());
		String blocked = DeathReviewRules.cannotSign(member, false, form.complete(a), team, "-");
		List<HandoverTeamMember> unsigned = DeathReviewRules.unsigned(team, DeathReviewRules.ROLE_MEMBER);
		boolean chairNote = chair && !unsigned.isEmpty() && form.complete(a);
		if (userId == null && !external) {
			b.append("<div class=\"box warn\"><h2>")
			        .append(esc(name))
			        .append(
			            "</h2><p>This person is recorded as an EMR user but has no EMR account. Ask the chair to "
			                    + "remove them and add them again as not an EMR user; then they can sign with a new link.</p></div>");
			return;
		}
		boolean self = !external && Context.isAuthenticated() && userId.equals(Context.getAuthenticatedUser().getUserId());
		if (!external && Context.isAuthenticated() && !self) {
			b.append("<div class=\"box warn\"><h2>Only ").append(esc(name))
			        .append(" can sign</h2><p>This browser is " + "logged in to the EMR as ")
			        .append(esc(DeathReviewSupport.personNameText(Context.getAuthenticatedUser().getPerson())))
			        .append(". Nobody signs in someone else's session: ").append(esc(name))
			        .append(" opens this link on their own phone, or logs in to the EMR with their own account.</p></div>");
			return;
		}
		if (blocked != null && !chairNote) {
			b.append("<div class=\"box warn\"><h2>").append(esc(name)).append("</h2><p>").append(esc(blocked))
			        .append("</p><p class=\"hint\">Open this link again later.</p></div>");
			return;
		}
		// The code travels in the address only (a second copy in the form would double it).
		b.append("<form method=\"post\" id=\"signForm\" class=\"box sign\" autocomplete=\"off\">");
		b.append("<input type=\"hidden\" name=\"signature\" id=\"signature\"/>");
		b.append("<p class=\"who\">You sign as <strong>").append(esc(name)).append("</strong> <span class=\"role\">")
		        .append(chair ? "Chair" : "Member").append("</span></p>");
		b.append("<blockquote>")
		        .append(esc(chair ? DeathReviewSupport.chairStatement(review) : DeathReviewSupport.signStatement(review)))
		        .append("</blockquote>");
		if (chairNote) {
			StringBuilder names = new StringBuilder();
			for (HandoverTeamMember m : unsigned)
				names.append(names.length() == 0 ? "" : ", ").append(DeathReviewSupport.personNameText(m.getPerson()));
			b.append("<div class=\"box warn\">Not signed yet: ").append(esc(names.toString()))
			        .append(". Wait for them, or write why they did not sign.</div>");
			b.append("<label>Why they did not sign <em>*</em><textarea name=\"closeNote\" rows=\"2\" maxlength=\"2000\" "
			        + "required></textarea></label>");
		}
		if (external) {
			b.append(
			    "<label>Your full name <em>*</em><input type=\"text\" name=\"signedName\" id=\"signedName\" "
			            + "required maxlength=\"150\" autocomplete=\"name\" placeholder=\"").append(esc(name))
			        .append("\"/><small class=\"hint\">Type your name as you sign.</small></label>");
			if (org.openmrs.module.phsurveillance.deathreview.Participant.lastDigits(phone, PHONE_DIGITS) != null)
				b.append("<label>Last ").append(PHONE_DIGITS).append(" digits of your phone number <em>*</em>")
				        .append("<input type=\"text\" name=\"phoneDigits\" id=\"phoneDigits\" inputmode=\"numeric\" ")
				        .append("pattern=\"[0-9]{").append(PHONE_DIGITS).append("}\" maxlength=\"").append(PHONE_DIGITS)
				        .append("\" required autocomplete=\"off\"/><small class=\"hint\">Of the number you gave the ")
				        .append("committee. It shows that the link reached you.</small></label>");
		} else if (!self)
			b.append(
			    "<input type=\"hidden\" name=\"passwordSealed\" id=\"passwordSealed\"/><label>Your EMR password <em>*</em>"
			            + "<input type=\"password\" id=\"password\"" + PasswordSeal.fieldAttributes()
			            + " autocomplete=\"current-password\" required maxlength=\"150\"/><small class=\"hint\">"
			            + "&#128274; Encrypted on this phone before it is sent. Proves you are ").append(esc(name))
			        .append(". You are not left logged in on this device.</small></label>");
		b.append("<div class=\"padhead\"><span>Sign with your finger <em>*</em></span>"
		        + "<button type=\"button\" id=\"clear\" class=\"link\">Clear</button></div>");
		b.append("<canvas id=\"pad\" aria-label=\"Signature box\"></canvas>");
		b.append("<button type=\"submit\" id=\"submit\" disabled>")
		        .append(chair ? "Sign and close the review" : "Sign the review").append("</button>");
		b.append("<p class=\"hint\">")
		        .append(
		            external ? "Your typed name, your signature, the time and this device are recorded. "
		                    : "Your EMR account, your signature, the time and this device are recorded. ")
		        .append("This link works once.</p></form>");
		return;
	}
	
	private static void pair(StringBuilder b, String k, String v) {
		b.append("<div><dt>").append(esc(k)).append("</dt><dd>").append(esc(v)).append("</dd></div>");
	}
	
	static String esc(String s) {
		if (s == null)
			return "";
		return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")
		        .replace("'", "&#39;");
	}
	
	static String template() throws IOException {
		InputStream in = DeathReviewSignController.class.getResourceAsStream(TEMPLATE);
		if (in == null)
			return "<!DOCTYPE html><html><body>{{body}}</body></html>";
		try {
			java.util.Scanner scanner = new java.util.Scanner(in, "UTF-8").useDelimiter("\\A");
			return scanner.hasNext() ? scanner.next() : "";
		}
		finally {
			in.close();
		}
	}
}

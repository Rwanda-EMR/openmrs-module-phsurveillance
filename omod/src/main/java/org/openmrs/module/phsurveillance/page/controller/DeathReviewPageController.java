package org.openmrs.module.phsurveillance.page.controller;

import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpSession;

import org.openmrs.User;
import org.openmrs.api.APIException;
import org.openmrs.api.context.Context;
import org.openmrs.module.phsurveillance.PatienthandoverConfig;
import org.openmrs.module.phsurveillance.api.PatienthandoverService;
import org.openmrs.module.phsurveillance.deathreview.DeathAuditForm;
import org.openmrs.module.phsurveillance.deathreview.DeathReviewRules;
import org.openmrs.module.phsurveillance.deathreview.Participant;
import org.openmrs.module.phsurveillance.domain.DeathReview;
import org.openmrs.module.phsurveillance.domain.HandoverTeamMember;
import org.openmrs.ui.framework.page.PageModel;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * One death review (child under 5 or maternal): the deceased and the deadlines, the review form
 * (fill, edit, view), a summary of what the committee recorded, and the committee with its
 * signatures. EMR users sign with their own login; people without an EMR account sign with a
 * one-time link (copied and sent to them, or a QR code); the chair signs last and so closes the
 * review.
 */
public class DeathReviewPageController {
	
	public void get(PageModel model, @RequestParam("uuid") String uuid, HttpServletRequest request, HttpSession session) {
		uuid = DeathReviewSupport.oneUuid(uuid);
		Context.requirePrivilege(PatienthandoverConfig.PRIVILEGE_DEATH_REVIEW);
		PatienthandoverService service = Context.getService(PatienthandoverService.class);
		DeathReview review = service.getDeathReviewByUuid(uuid);
		model.addAttribute("review", review);
		model.addAttribute("message", DeathReviewsPageController.take(session, "deathReviewMessage"));
		model.addAttribute("error", DeathReviewsPageController.take(session, "deathReviewError"));
		if (review == null)
			return;
		String type = review.getReviewType();
		DeathAuditForm form = DeathReviewSupport.form(review);
		List<HandoverTeamMember> team = DeathReviewSupport.team(review);
		HandoverTeamMember mine = DeathReviewSupport.mine(team);
		boolean filled = form.complete(review.getAnswers());
		Date formChanged = review.getFormSaved();
		int reviewDays = DeathReviewSupport.intSetting(DeathReviewSupport.GP_REVIEW_DAYS, 7);
		Map<Integer, Participant> details = DeathReviewSupport.details(review);
		
		Set<Integer> changedSince = new HashSet<Integer>();
		for (HandoverTeamMember m : DeathReviewRules.signedBeforeChange(team, formChanged))
			changedSince.add(m.getId());
		
		model.addAttribute("type", type);
		model.addAttribute("maternal", review.isMaternal());
		model.addAttribute("title", DeathReviewSupport.title(type));
		model.addAttribute("formTitle", DeathReviewSupport.formTitle(type));
		model.addAttribute("patient", review.getPatient());
		model.addAttribute("identifier", DeathReviewSupport.identifier(review.getPatient()));
		model.addAttribute("ageText", DeathReviewSupport.ageText(review.getPatient(), review.getDeathDate(), type));
		model.addAttribute("ward", DeathReviewSupport.ward(review.getPatient(), review.getDeathDate()));
		model.addAttribute("reviewDue", DeathReviewRules.reviewDue(review.getDeathDate(), reviewDays));
		model.addAttribute("entryDeadline", DeathReviewRules.entryDeadline(review.getDeathDate()));
		model.addAttribute("now", new Date());
		model.addAttribute("formStarted", !review.getAnswers().isEmpty());
		model.addAttribute("formComplete", filled);
		model.addAttribute("formChanged", formChanged);
		model.addAttribute("missing", form.missing(review.getAnswers()));
		model.addAttribute("progress", form.progress(review.getAnswers()));
		model.addAttribute("answered", DeathReviewSupport.answered(review));
		model.addAttribute("facts", DeathReviewSupport.keyFacts(review));
		model.addAttribute("chair", DeathReviewRules.chair(team));
		model.addAttribute("members", DeathReviewRules.members(team, DeathReviewRules.ROLE_MEMBER));
		model.addAttribute("changedSince", changedSince);
		String stage = DeathReviewRules.stage(review.isClosed(), filled, team);
		model.addAttribute("stage", stage);
		model.addAttribute("stageLabel", DeathReviewRules.stageLabel(stage));
		model.addAttribute("mine", mine);
		model.addAttribute("signBlocked",
		    mine == null ? null : DeathReviewRules.cannotSign(mine, review.isClosed(), filled, team, "-"));
		model.addAttribute("unsignedMembers", DeathReviewRules.unsigned(team, DeathReviewRules.ROLE_MEMBER));
		boolean canManage = DeathReviewSupport.canManage(review, team);
		model.addAttribute("canManage", canManage);
		model.addAttribute("canEditForm", !review.isClosed() && !Boolean.TRUE.equals(review.getVoided()));
		model.addAttribute("canVoid",
		    !Boolean.TRUE.equals(review.getVoided()) && Context.hasPrivilege(PatienthandoverConfig.PRIVILEGE_ADMINISTER));
		model.addAttribute("providers", DeathReviewsPageController.activeProviders());
		model.addAttribute("externals", DeathReviewSupport.externalPeople());
		model.addAttribute("signStatement", DeathReviewSupport.signStatement(review));
		model.addAttribute("chairStatement", DeathReviewSupport.chairStatement(review));
		model.addAttribute("signatures", DeathReviewSupport.signaturesByMember(review));
		model.addAttribute("canLink", canManage);
		boolean open = !review.isClosed() && !Boolean.TRUE.equals(review.getVoided());
		model.addAttribute("canAddSelf", open && mine == null && Context.getAuthenticatedUser().getPerson() != null);
		model.addAttribute("noProviderForMe", false);
		model.addAttribute("canAddMembers", open);
		model.addAttribute("details", details);
		model.addAttribute("linkHours", DeathReviewSupport.linkHours());
		Set<Integer> accounts = service.getPersonIdsWithUserAccount();
		Set<Integer> noAccount = new HashSet<Integer>(), external = new HashSet<Integer>();
		for (HandoverTeamMember m : team) {
			Participant d = details.get(m.getId());
			if (d != null && d.external)
				external.add(m.getId());
			else if (!accounts.contains(m.getPerson().getPersonId()))
				noAccount.add(m.getId());
		}
		model.addAttribute("noAccount", noAccount);
		model.addAttribute("external", external);
		// Signing links just created: shown once (a QR code for one person, or the list to copy).
		@SuppressWarnings("unchecked")
		List<Map<String, Object>> links = (List<Map<String, Object>>) DeathReviewsPageController.take(session,
		    "deathReviewLinks");
		String reviewUuid = (String) DeathReviewsPageController.take(session, "deathReviewLinksReview");
		if (links != null && uuid.equals(reviewUuid)) {
			String reach = null;
			StringBuilder all = new StringBuilder();
			for (Map<String, Object> link : links) {
				String url = DeathReviewSupport.signingUrl(request, (String) link.get("token"));
				reach = DeathReviewSupport.reach(url);
				link.put("url", url);
				link.put("message", message(review, link, url));
				link.put("whatsapp", whatsapp((String) link.get("message")));
				link.put("qr", DeathReviewSupport.qrDataUri(url));
				all.append(all.length() == 0 ? "" : "\n\n").append(link.get("message"));
			}
			model.addAttribute("links", links);
			model.addAttribute("linksText", all.toString());
			model.addAttribute("linksReach", reach);
			model.addAttribute("linksConfigured",
			    DeathReviewSupport.setting(DeathReviewSupport.GP_SIGNING_URL, null) != null);
		} else {
			model.addAttribute("links", null);
			model.addAttribute("linksText", null);
			model.addAttribute("linksReach", null);
			model.addAttribute("linksConfigured", false);
		}
	}
	
	/** The text sent with a signing link: the link alone on its line, so phones make it clickable. */
	private static String message(DeathReview review, Map<String, Object> link, String url) {
		boolean outside = Boolean.TRUE.equals(link.get("external"));
		String role = Boolean.TRUE.equals(link.get("chair")) ? "as chair of the committee" : "as a committee member";
		return link.get("name")
		        + ", please sign the "
		        + DeathReviewSupport.title(review.getReviewType()).toLowerCase()
		        + " "
		        + role
		        + " ("
		        + DeathReviewSupport.facilityName(review.getLocation())
		        + ").\n"
		        + url
		        + "\n"
		        + (outside ? "Open it on your phone, read the conclusion, type your name and sign with your finger."
		                : "Open it, enter your own EMR password and sign with your finger.") + " The link works once, for "
		        + DeathReviewSupport.linkHours() + " hours.";
	}
	
	private static String whatsapp(String text) {
		try {
			return "https://wa.me/?text=" + java.net.URLEncoder.encode(text, "UTF-8").replace("+", "%20");
		}
		catch (java.io.UnsupportedEncodingException e) {
			return "https://wa.me/";
		}
	}
	
	public String post(@RequestParam("uuid") String uuid, @RequestParam("action") String action, HttpServletRequest request,
	        HttpSession session) {
		uuid = DeathReviewSupport.oneUuid(uuid);
		Context.requirePrivilege(PatienthandoverConfig.PRIVILEGE_DEATH_REVIEW);
		String back = "redirect:phsurveillance/deathReview.page?uuid=" + uuid;
		PatienthandoverService service = Context.getService(PatienthandoverService.class);
		DeathReview review = service.getDeathReviewByUuid(uuid);
		if (review == null || Boolean.TRUE.equals(review.getVoided())) {
			session.setAttribute("deathReviewError", "This review was not found or was voided.");
			return back;
		}
		try {
			if ("sign".equals(action))
				return sign(review, request, service, session, back);
			if ("signHere".equals(action))
				return signHere(review, DeathReviewsPageController.parseInt(request.getParameter("memberId")), service,
				    session, back);
			if ("addMembers".equals(action))
				return addMembers(review, request, service, session, back);
			if ("addSelf".equals(action))
				return addSelf(review, service, session, back);
			if ("link".equals(action))
				return links(review, DeathReviewsPageController.parseInt(request.getParameter("memberId")), service,
				    session, back);
			if ("links".equals(action))
				return links(review, null, service, session, back);
			if ("details".equals(action))
				return saveDetails(review, request, service, session, back);
			if ("team".equals(action))
				return editTeam(review, request, service, session, back);
			if ("void".equals(action))
				return voidReview(review, request.getParameter("reason"), service, session);
		}
		catch (APIException e) {
			session.setAttribute("deathReviewError", e.getMessage());
		}
		return back;
	}
	
	private String sign(DeathReview review, HttpServletRequest request, PatienthandoverService service, HttpSession session,
	        String back) {
		String closeNote = request.getParameter("closeNote");
		List<HandoverTeamMember> team = DeathReviewSupport.team(review);
		HandoverTeamMember mine = DeathReviewSupport.mine(team);
		if (mine == null || mine.isSigned()) {
			session.setAttribute("deathReviewError", mine == null ? "You are not on the committee of this review."
			        : "You have already signed this review.");
			return back;
		}
		boolean filled = DeathReviewSupport.complete(review);
		boolean chair = DeathReviewRules.ROLE_CHAIR.equals(mine.getRole());
		boolean closed = service.signDeathReview(review, mine, filled, chair ? closeNote : null,
		    DeathReviewSupport.clientIp(request), request.getHeader("User-Agent"));
		PatientHandoverAuditSupport.record(
		    service,
		    closed ? "DEATH_REVIEW_CLOSED" : "DEATH_REVIEW_SIGNED",
		    review.getUuid(),
		    null,
		    null,
		    true,
		    (chair ? "Chair" : "Member") + " " + DeathReviewSupport.personName(mine.getPerson()) + " signed the "
		            + DeathReviewSupport.title(review.getReviewType()).toLowerCase() + " of "
		            + DeathReviewSupport.identifier(review.getPatient())
		            + (closed && closeNote != null && !closeNote.trim().isEmpty() ? ". Note: " + closeNote.trim() : "."));
		session.setAttribute("deathReviewMessage", closed ? "You signed as chair. The review is completed."
		        : "Your signature was recorded.");
		return back;
	}
	
	/**
	 * Handwritten signature on this screen (a tablet or computer in the meeting): a one-time link
	 * is created for the logged-in member and the signing page opens right away.
	 */
	private String signHere(DeathReview review, Integer memberId, PatienthandoverService service, HttpSession session,
	        String back) {
		HandoverTeamMember mine = DeathReviewSupport.mine(DeathReviewSupport.team(review));
		if (mine == null || !mine.getId().equals(memberId)) {
			session.setAttribute("deathReviewError", "You can only sign for yourself here. The others sign with the link "
			        + "sent to them (copy it from their row) or after logging in with their own account.");
			return back;
		}
		String result = links(review, memberId, service, session, back);
		@SuppressWarnings("unchecked")
		List<Map<String, Object>> links = (List<Map<String, Object>>) session.getAttribute("deathReviewLinks");
		if (links == null || links.size() != 1 || !result.endsWith("#link"))
			return result;
		session.removeAttribute("deathReviewLinks");
		session.removeAttribute("deathReviewLinksReview");
		return "redirect:" + DeathReviewSupport.SIGN_PATH.substring(1) + "?t=" + links.get(0).get("token");
	}
	
	/** Adds participants while the review is open (anyone working on it can). */
	private String addMembers(DeathReview review, HttpServletRequest request, PatienthandoverService service,
	        HttpSession session, String back) {
		if (review.isClosed()) {
			session.setAttribute("deathReviewError", "This review is completed; its committee can no longer change.");
			return back;
		}
		List<Participant> people = DeathReviewSupport.participants(request, "m");
		List<HandoverTeamMember> added = service.addDeathReviewParticipants(review, people, DeathReviewRules.ROLE_MEMBER);
		if (!added.isEmpty())
			PatientHandoverAuditSupport.record(service, "DEATH_REVIEW_TEAM", review.getUuid(), null, null, true,
			    added.size() + " participant(s) added: " + names(added) + ".");
		session.setAttribute(
		    added.isEmpty() ? "deathReviewError" : "deathReviewMessage",
		    added.isEmpty() ? "Nobody was added: people already on the committee are skipped (their details were updated)."
		            : added.size()
		                    + " participant"
		                    + (added.size() == 1 ? " was" : "s were")
		                    + " added."
		                    + (hasExternal(people) ? " Send each person who is not an EMR user their signing link (Copy link "
		                            + "on their row) once the form is complete."
		                            : ""));
		return back + "#team";
	}
	
	private static boolean hasExternal(List<Participant> people) {
		for (Participant p : people)
			if (p.external)
				return true;
		return false;
	}
	
	private static String names(List<HandoverTeamMember> members) {
		StringBuilder b = new StringBuilder();
		for (HandoverTeamMember m : members)
			b.append(b.length() == 0 ? "" : ", ").append(DeathReviewSupport.personName(m.getPerson()));
		return b.toString();
	}
	
	/** Adds the logged-in user (their own account's person) as a member. */
	private String addSelf(DeathReview review, PatienthandoverService service, HttpSession session, String back) {
		if (review.isClosed()) {
			session.setAttribute("deathReviewError", "This review is completed.");
			return back;
		}
		Participant me = new Participant();
		me.userId = Context.getAuthenticatedUser().getUserId();
		List<Participant> list = new ArrayList<Participant>();
		list.add(me);
		boolean added = !service.addDeathReviewParticipants(review, list, DeathReviewRules.ROLE_MEMBER).isEmpty();
		session.setAttribute("deathReviewMessage", added ? "You were added to the committee. You can sign once the "
		        + "form is complete." : "You are already on the committee.");
		return back + "#team";
	}
	
	/**
	 * Creates one-time signing links: for one committee member (memberId), or for everyone still to
	 * sign (memberId null). A member may make their own; the chair, who started or drafted the
	 * review, or an administrator make them for others, to copy and send (SMS, WhatsApp, e-mail) or
	 * to show as a QR code. A new link cancels the person's earlier one.
	 */
	private String links(DeathReview review, Integer memberId, PatienthandoverService service, HttpSession session,
	        String back) {
		List<HandoverTeamMember> team = DeathReviewSupport.team(review);
		HandoverTeamMember mine = DeathReviewSupport.mine(team);
		boolean manage = DeathReviewSupport.canManage(review, team);
		Map<Integer, Participant> details = DeathReviewSupport.details(review);
		Set<Integer> accounts = service.getPersonIdsWithUserAccount();
		List<HandoverTeamMember> targets = new ArrayList<HandoverTeamMember>();
		for (HandoverTeamMember m : team) {
			if (Boolean.TRUE.equals(m.getVoided()) || m.isSigned())
				continue;
			if (memberId != null ? m.getId().equals(memberId) : (mine == null || !mine.getId().equals(m.getId())))
				targets.add(m);
		}
		if (targets.isEmpty()) {
			session.setAttribute("deathReviewError", memberId != null ? "This person is not on the committee or has "
			        + "already signed." : "Nobody else is waiting to sign.");
			return back;
		}
		boolean self = memberId != null && mine != null && mine.getId().equals(memberId);
		if (!self && !manage) {
			session.setAttribute("deathReviewError", "Only the member themselves, the chair, who started or drafted the "
			        + "review, or an administrator can create signing links.");
			return back;
		}
		List<Map<String, Object>> out = new ArrayList<Map<String, Object>>();
		List<String> skipped = new ArrayList<String>();
		Date expires = new Date(System.currentTimeMillis() + DeathReviewSupport.linkHours() * 3600L * 1000);
		for (HandoverTeamMember m : targets) {
			Participant d = details.get(m.getId());
			boolean outside = d != null && d.external;
			if (!outside && !accounts.contains(m.getPerson().getPersonId())) {
				skipped.add(DeathReviewSupport.personName(m.getPerson()));
				continue;
			}
			String token = service.createDeathReviewSigningLink(review, m, DeathReviewSupport.linkHours());
			Map<String, Object> link = new HashMap<String, Object>();
			link.put("token", token);
			link.put("memberId", m.getId());
			link.put("name", DeathReviewSupport.personName(m.getPerson()));
			link.put("chair", DeathReviewRules.ROLE_CHAIR.equals(m.getRole()));
			link.put("external", outside);
			link.put("phone", d == null ? null : d.phone);
			link.put("expires", expires);
			out.add(link);
		}
		if (!skipped.isEmpty())
			session.setAttribute("deathReviewError", "No link for " + join(skipped) + ": not linked to an EMR account. "
			        + "Remove them and add them again (from the list of EMR users, or as not an EMR user).");
		if (out.isEmpty())
			return back;
		session.setAttribute("deathReviewLinks", out);
		session.setAttribute("deathReviewLinksReview", review.getUuid());
		List<String> names = new ArrayList<String>();
		for (Map<String, Object> l : out)
			names.add((String) l.get("name"));
		PatientHandoverAuditSupport.record(
		    service,
		    "DEATH_REVIEW_SIGN_LINK",
		    review.getUuid(),
		    null,
		    null,
		    true,
		    "Signing link" + (out.size() == 1 ? "" : "s") + " created for " + join(names) + " (valid "
		            + DeathReviewSupport.linkHours() + " h).");
		return back + "#link";
	}
	
	private static String join(List<String> values) {
		StringBuilder b = new StringBuilder();
		for (String v : values)
			b.append(b.length() == 0 ? "" : ", ").append(v);
		return b.toString();
	}
	
	/** Saves the designation, institution and phone typed for the committee members. */
	private String saveDetails(DeathReview review, HttpServletRequest request, PatienthandoverService service,
	        HttpSession session, String back) {
		List<HandoverTeamMember> team = DeathReviewSupport.team(review);
		if (!DeathReviewSupport.canManage(review, team)) {
			session.setAttribute("deathReviewError", "Only the chair, who started or drafted the review or an "
			        + "administrator can change the committee details.");
			return back;
		}
		int saved = 0;
		for (HandoverTeamMember m : team) {
			if (Boolean.TRUE.equals(m.getVoided()) || request.getParameter("d" + m.getId() + "Designation") == null)
				continue;
			Participant p = new Participant();
			p.designation = request.getParameter("d" + m.getId() + "Designation");
			p.institution = request.getParameter("d" + m.getId() + "Institution");
			p.phone = request.getParameter("d" + m.getId() + "Phone");
			service.saveDeathReviewMemberDetails(review, m.getId(), p);
			saved++;
		}
		session.setAttribute("deathReviewMessage", "The details of " + saved + " participant"
		        + (saved == 1 ? " were" : "s were") + " saved.");
		return back + "#team";
	}
	
	/**
	 * Changes the committee while the review is open: meeting date, chair (while unsigned), members
	 * added, unsigned members removed. Signed members always stay.
	 */
	private String editTeam(DeathReview review, HttpServletRequest request, PatienthandoverService service,
	        HttpSession session, String back) {
		List<HandoverTeamMember> team = DeathReviewSupport.team(review);
		if (!DeathReviewSupport.canManage(review, team)) {
			session.setAttribute("deathReviewError", "Only the chair, who started the review or an administrator can "
			        + "change the committee, and only while the review is open.");
			return back;
		}
		User user = Context.getAuthenticatedUser();
		Date now = new Date();
		List<HandoverTeamMember> changed = new ArrayList<HandoverTeamMember>();
		Set<String> removed = new HashSet<String>();
		String[] removeIds = request.getParameterValues("removeMemberIds");
		if (removeIds != null)
			for (String id : removeIds)
				removed.add(id);
		HandoverTeamMember chair = DeathReviewRules.chair(team);
		// A new chair: a member promoted, or someone typed (EMR user or not).
		Integer promoteId = DeathReviewsPageController.parseInt(request.getParameter("chairMemberId"));
		HandoverTeamMember promoted = null;
		if (promoteId != null)
			for (HandoverTeamMember m : team)
				if (m.getId().equals(promoteId) && DeathReviewRules.ROLE_MEMBER.equals(m.getRole())
				        && !Boolean.TRUE.equals(m.getVoided()))
					promoted = m;
		List<Participant> newChair = promoted == null ? DeathReviewSupport.participants(request, "c")
		        : new ArrayList<Participant>();
		boolean chairChange = promoted != null || !newChair.isEmpty();
		if (chairChange && chair != null && chair.isSigned())
			throw new APIException("The chair has already signed and cannot be replaced.");
		if (promoted != null && promoted.isSigned())
			throw new APIException(DeathReviewSupport.personName(promoted.getPerson())
			        + " has already signed as a member and cannot become the chair.");
		boolean keepOldChair = chairChange && chair != null && request.getParameter("keepOldChair") != null;
		Map<Integer, Participant> details = DeathReviewSupport.details(review);
		if (promoted != null)
			removed.add(String.valueOf(promoted.getId()));
		if (chairChange && chair != null)
			removed.add(String.valueOf(chair.getId()));
		int membersLeft = 0;
		for (HandoverTeamMember m : team) {
			if (removed.contains(String.valueOf(m.getId()))) {
				if (m.isSigned())
					throw new APIException(DeathReviewSupport.personName(m.getPerson())
					        + " has already signed and cannot be removed.");
				m.setVoided(true);
				m.setVoidedBy(user);
				m.setDateVoided(now);
				m.setVoidReason(m == chair ? "Replaced as chair of the death review committee"
				        : "Removed from the death review committee");
				changed.add(m);
			} else if (DeathReviewRules.ROLE_MEMBER.equals(m.getRole()) && !Boolean.TRUE.equals(m.getVoided()))
				membersLeft++;
		}
		List<Participant> added = DeathReviewSupport.participants(request, "m");
		if (keepOldChair)
			membersLeft++;
		if (membersLeft + added.size() == 0) {
			session.setAttribute("deathReviewError", "Keep at least one committee member besides the chair.");
			return back;
		}
		String meeting = request.getParameter("meetingDate");
		if (meeting != null)
			review.setMeetingDate(DeathReviewsPageController.parseDateTime(meeting));
		review.setChangedBy(user);
		review.setDateChanged(now);
		service.saveDeathReview(review, changed);
		if (promoted != null) {
			newChair.add(asParticipant(promoted, details.get(promoted.getId())));
		}
		if (!newChair.isEmpty())
			service.addDeathReviewParticipants(review, newChair.subList(0, 1), DeathReviewRules.ROLE_CHAIR);
		if (keepOldChair) {
			List<Participant> old = new ArrayList<Participant>();
			old.add(asParticipant(chair, details.get(chair.getId())));
			service.addDeathReviewParticipants(review, old, DeathReviewRules.ROLE_MEMBER);
		}
		int addedCount = service.addDeathReviewParticipants(review, added, DeathReviewRules.ROLE_MEMBER).size();
		PatientHandoverAuditSupport.record(
		    service,
		    "DEATH_REVIEW_TEAM",
		    review.getUuid(),
		    null,
		    null,
		    true,
		    "Committee of the " + DeathReviewSupport.title(review.getReviewType()).toLowerCase() + " of "
		            + DeathReviewSupport.identifier(review.getPatient()) + " changed: " + addedCount + " added, "
		            + removed.size() + " removed" + (chairChange ? ", new chair " + newChair.get(0).name : "") + ".");
		session.setAttribute("deathReviewMessage", "The committee was saved.");
		return back + "#team";
	}
	
	/** A committee seat as a participant to seat again (same person, same details). */
	private static Participant asParticipant(HandoverTeamMember m, Participant details) {
		Participant p = new Participant();
		boolean outside = details != null && details.external;
		p.external = outside;
		p.personId = m.getPerson().getPersonId();
		p.name = DeathReviewSupport.personName(m.getPerson());
		if (!outside) {
			p.userId = Context.getService(PatienthandoverService.class).hasUserAccount(p.personId) ? userOf(p.personId)
			        : null;
		}
		if (details != null) {
			p.designation = details.designation;
			p.institution = details.institution;
			p.phone = details.phone;
		}
		return p;
	}
	
	private static Integer userOf(Integer personId) {
		for (User u : Context.getUserService().getUsersByPerson(Context.getPersonService().getPerson(personId), false))
			return u.getUserId();
		return null;
	}
	
	private String voidReview(DeathReview review, String reason, PatienthandoverService service, HttpSession session) {
		Context.requirePrivilege(PatienthandoverConfig.PRIVILEGE_ADMINISTER);
		if (reason == null || reason.trim().isEmpty())
			throw new APIException("Write why the review is voided.");
		User user = Context.getAuthenticatedUser();
		review.setVoided(true);
		review.setVoidedBy(user);
		review.setDateVoided(new Date());
		review.setVoidReason(reason.trim().length() > 255 ? reason.trim().substring(0, 255) : reason.trim());
		service.saveDeathReview(review, null);
		PatientHandoverAuditSupport.record(service, "DEATH_REVIEW_VOIDED", review.getUuid(), null, null, true,
		    DeathReviewSupport.title(review.getReviewType()) + " of " + DeathReviewSupport.identifier(review.getPatient())
		            + " voided: " + reason.trim());
		session.setAttribute("deathReviewMessage", "The review was voided. The death is listed again under Deaths to "
		        + "review; the voided review and its answers stay in the database and the audit log.");
		return "redirect:phsurveillance/deathReviews.page?type=" + review.getReviewType();
	}
}

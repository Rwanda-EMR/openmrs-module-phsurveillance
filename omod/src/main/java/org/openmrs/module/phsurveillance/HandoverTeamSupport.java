package org.openmrs.module.phsurveillance;

import java.util.Date;
import java.util.List;
import org.openmrs.Person;
import org.openmrs.User;
import org.openmrs.api.context.Context;
import org.openmrs.module.phsurveillance.api.PatienthandoverService;
import org.openmrs.module.phsurveillance.domain.HandoverTeamMember;

public final class HandoverTeamSupport {
	
	public static final String OUTGOING = "OUTGOING";
	
	public static final String RECEIVING = "RECEIVING";
	
	private HandoverTeamSupport() {
	}
	
	public static HandoverTeamMember assignment(List<HandoverTeamMember> team, User user) {
		if (user == null || user.getPerson() == null)
			return null;
		for (HandoverTeamMember member : team)
			if (!Boolean.TRUE.equals(member.getVoided()) && !member.isSigned()
			        && samePerson(member.getPerson(), user.getPerson()))
				return member;
		return null;
	}
	
	public static boolean isMember(List<HandoverTeamMember> team, User user) {
		if (user == null || user.getPerson() == null)
			return false;
		for (HandoverTeamMember member : team)
			if (!Boolean.TRUE.equals(member.getVoided()) && samePerson(member.getPerson(), user.getPerson()))
				return true;
		return false;
	}
	
	public static boolean allSigned(List<HandoverTeamMember> team, String role) {
		boolean found = false;
		for (HandoverTeamMember member : team)
			if (!Boolean.TRUE.equals(member.getVoided()) && role.equals(member.getRole())) {
				found = true;
				if (!member.isSigned())
					return false;
			}
		return found;
	}
	
	public static int count(List<HandoverTeamMember> team, String role, boolean signedOnly) {
		int count = 0;
		for (HandoverTeamMember member : team)
			if (!Boolean.TRUE.equals(member.getVoided()) && role.equals(member.getRole())
			        && (!signedOnly || member.isSigned()))
				count++;
		return count;
	}
	
	public static boolean maySign(HandoverTeamMember member, List<HandoverTeamMember> team) {
		return member != null && (OUTGOING.equals(member.getRole()) || allSigned(team, OUTGOING));
	}
	
	/**
	 * Records the member's signature. Concurrent signers of the same team are serialized by the
	 * service.
	 * 
	 * @return true when the team is now complete (every outgoing and receiving member has signed)
	 */
	public static boolean sign(HandoverTeamMember member, PatienthandoverService service) {
		return service.signHandoverTeamMember(member);
	}
	
	/**
	 * Builds an unsaved team member; persist it with the handover via the service's save(handover,
	 * team) methods.
	 */
	public static HandoverTeamMember newMember(String handoverType, String transactionKey, Person person, String role,
	        boolean signed) {
		User user = Context.getAuthenticatedUser();
		Date now = new Date();
		HandoverTeamMember member = new HandoverTeamMember();
		member.setUuid(java.util.UUID.randomUUID().toString());
		member.setHandoverType(handoverType);
		member.setTransactionKey(transactionKey);
		member.setPerson(signer(person));
		member.setRole(role);
		member.setSigned(signed);
		member.setSignedBy(signed ? user : null);
		member.setDateSigned(signed ? now : null);
		member.setCreator(user);
		member.setDateCreated(now);
		return member;
	}
	
	/**
	 * Builds the initial team for a new handover: the submitting user (already signed) plus the
	 * selected outgoing and receiving people. A person appears at most once per role.
	 */
	public static List<HandoverTeamMember> newTeam(String handoverType, String transactionKey, Person submitter,
	        List<Person> outgoing, List<Person> receiving) {
		return newTeam(handoverType, transactionKey, submitter, true, outgoing, receiving);
	}
	
	/**
	 * Same, with the submitter left unsigned when they chose to draw their signature or sign on
	 * their phone (see {@link #signsNow}).
	 */
	public static List<HandoverTeamMember> newTeam(String handoverType, String transactionKey, Person submitter,
	        boolean submitterSigned, List<Person> outgoing, List<Person> receiving) {
		List<HandoverTeamMember> team = new java.util.ArrayList<HandoverTeamMember>();
		java.util.Set<String> seen = new java.util.HashSet<String>();
		if (submitter != null && seen.add(OUTGOING + "|" + submitter.getPersonId()))
			team.add(newMember(handoverType, transactionKey, submitter, OUTGOING, submitterSigned));
		for (Person person : outgoing)
			if (person != null && seen.add(OUTGOING + "|" + person.getPersonId()))
				team.add(newMember(handoverType, transactionKey, person, OUTGOING, false));
		for (Person person : receiving)
			if (person != null && seen.add(RECEIVING + "|" + person.getPersonId()))
				team.add(newMember(handoverType, transactionKey, person, RECEIVING, false));
		return team;
	}
	
	/** Collects the people of the given providers, skipping providers without a person. */
	public static List<Person> people(List<org.openmrs.Provider> providers) {
		List<Person> people = new java.util.ArrayList<Person>();
		for (org.openmrs.Provider provider : providers)
			if (provider != null && provider.getPerson() != null)
				people.add(signer(provider.getPerson()));
		return people;
	}
	
	/**
	 * The person who signs for a team member chosen among the providers: the person of their EMR
	 * account when the provider was registered with a separate person record (see
	 * PatienthandoverService#getSigningPerson). Without a matching account, the person itself.
	 */
	public static Person signer(Person person) {
		if (person == null)
			return null;
		try {
			return Context.getService(PatienthandoverService.class).getSigningPerson(person);
		}
		catch (RuntimeException e) {
			return person;
		}
	}
	
	private static boolean samePerson(Person left, Person right) {
		return left != null && right != null && left.getPersonId() != null && left.getPersonId().equals(right.getPersonId());
	}
	
	/** Form field of every "make a handover" form: how the submitter signs. */
	public static final String SIGN_METHOD = "signMethod";
	
	/**
	 * True when the submitter signs on submit with the button (the default). False when they chose
	 * "draw" (handwritten signature on this screen) or "phone" (QR code, their own phone).
	 */
	public static boolean signsNow(javax.servlet.http.HttpServletRequest request) {
		String method = request.getParameter(SIGN_METHOD);
		return !"draw".equals(method) && !"phone".equals(method);
	}
	
	/**
	 * Where to send the submitter after saving a handover they did not sign yet: their signature
	 * pad or the QR code for their phone. Null when they signed with the button.
	 */
	public static String signRedirect(javax.servlet.http.HttpServletRequest request, String handoverType,
	        String transactionKey) {
		if (signsNow(request))
			return null;
		org.openmrs.User user = org.openmrs.api.context.Context.getAuthenticatedUser();
		if (user == null || user.getPerson() == null)
			return null;
		try {
			return "redirect:module/phsurveillance/handoverSignLink.form?type=" + handoverType + "&key="
			        + java.net.URLEncoder.encode(transactionKey, "UTF-8") + "&personId=" + user.getPerson().getPersonId()
			        + "&mode=" + ("draw".equals(request.getParameter(SIGN_METHOD)) ? "draw" : "qr");
		}
		catch (java.io.UnsupportedEncodingException e) {
			return null;
		}
	}
	
	/**
	 * True once a receiver has signed: the content of the handover is then locked (they signed what
	 * they saw). Only unsigned team seats can still be changed, or the handover cancelled.
	 */
	public static boolean receiverSigned(List<HandoverTeamMember> team) {
		if (team != null)
			for (HandoverTeamMember m : team)
				if (!Boolean.TRUE.equals(m.getVoided()) && RECEIVING.equals(m.getRole()) && m.isSigned())
					return true;
		return false;
	}
	
	public static final String LOCKED_MESSAGE = "A receiver has already signed this handover, so its content can no longer be edited. Cancel it and make a new one if it is wrong.";
}

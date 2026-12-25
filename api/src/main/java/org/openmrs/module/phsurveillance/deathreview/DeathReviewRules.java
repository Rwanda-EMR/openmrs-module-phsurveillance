package org.openmrs.module.phsurveillance.deathreview;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;

import org.openmrs.module.phsurveillance.domain.HandoverTeamMember;

/**
 * Rules of the child (under 5) death review, kept free of the database so they can be tested:
 * stages of a review, who may sign and when, deadlines and the age at death.
 * <p>
 * A review moves through four stages:
 * <ol>
 * <li>{@link #STAGE_FORM}: the death review form is not filled yet;</li>
 * <li>{@link #STAGE_SIGNING}: the form is filled, members are signing;</li>
 * <li>{@link #STAGE_CHAIR}: every member signed, the chair can sign and close;</li>
 * <li>{@link #STAGE_CLOSED}: the chair signed; the review is complete and read-only.</li>
 * </ol>
 * Members sign before the chair; the chair may close with unsigned members only by writing why (for
 * example a member who was absent).
 */
public final class DeathReviewRules {
	
	/** handover_team_member.handover_type of the review committee. */
	public static final String TEAM_TYPE = "DEATH_REVIEW";
	
	public static final String ROLE_CHAIR = "CHAIR";
	
	public static final String ROLE_MEMBER = "MEMBER";
	
	public static final String STAGE_FORM = "FORM";
	
	public static final String STAGE_SIGNING = "SIGNING";
	
	public static final String STAGE_CHAIR = "CHAIR";
	
	public static final String STAGE_CLOSED = "CLOSED";
	
	private static final long DAY = 24L * 3600 * 1000;
	
	private DeathReviewRules() {
	}
	
	/** Current stage of a review. */
	public static String stage(boolean closed, boolean formFilled, List<HandoverTeamMember> team) {
		if (closed)
			return STAGE_CLOSED;
		if (!formFilled)
			return STAGE_FORM;
		return unsigned(team, ROLE_MEMBER).isEmpty() ? STAGE_CHAIR : STAGE_SIGNING;
	}
	
	/** Short label of a stage for lists. */
	public static String stageLabel(String stage) {
		if (STAGE_FORM.equals(stage))
			return "Form to fill";
		if (STAGE_SIGNING.equals(stage))
			return "Members signing";
		if (STAGE_CHAIR.equals(stage))
			return "Awaiting the chair";
		if (STAGE_CLOSED.equals(stage))
			return "Completed";
		return "-";
	}
	
	/** Active (not voided) members of a role. */
	public static List<HandoverTeamMember> members(List<HandoverTeamMember> team, String role) {
		List<HandoverTeamMember> out = new ArrayList<HandoverTeamMember>();
		if (team != null)
			for (HandoverTeamMember m : team)
				if (!Boolean.TRUE.equals(m.getVoided()) && role.equals(m.getRole()))
					out.add(m);
		return out;
	}
	
	public static List<HandoverTeamMember> unsigned(List<HandoverTeamMember> team, String role) {
		List<HandoverTeamMember> out = new ArrayList<HandoverTeamMember>();
		for (HandoverTeamMember m : members(team, role))
			if (!m.isSigned())
				out.add(m);
		return out;
	}
	
	public static HandoverTeamMember chair(List<HandoverTeamMember> team) {
		List<HandoverTeamMember> chairs = members(team, ROLE_CHAIR);
		return chairs.isEmpty() ? null : chairs.get(0);
	}
	
	/**
	 * Why the member cannot sign now, or null when they can. A member signs once the form is
	 * filled; the chair signs (and so closes the review) after the members, or with a note naming
	 * why some did not sign.
	 */
	public static String cannotSign(HandoverTeamMember member, boolean closed, boolean formFilled,
	        List<HandoverTeamMember> team, String closeNote) {
		if (member == null || Boolean.TRUE.equals(member.getVoided()))
			return "You are not on the committee of this review.";
		if (closed)
			return "This review is already completed.";
		if (member.isSigned())
			return "You have already signed this review.";
		if (!formFilled)
			return "The death review form must be complete (every required question answered) before anyone signs.";
		if (ROLE_CHAIR.equals(member.getRole())) {
			int waiting = unsigned(team, ROLE_MEMBER).size();
			if (waiting > 0 && (closeNote == null || closeNote.trim().isEmpty()))
				return waiting + " member" + (waiting == 1 ? " has" : "s have")
				        + " not signed yet. Wait for them, or write why they did not sign.";
		}
		return null;
	}
	
	/**
	 * Why the team cannot be saved, or null: exactly one chair, at least one other member, nobody
	 * twice.
	 */
	public static String invalidTeam(Integer chairPersonId, List<Integer> memberPersonIds) {
		if (chairPersonId == null)
			return "Choose the chair of the review committee.";
		if (memberPersonIds == null || memberPersonIds.isEmpty())
			return "Add at least one committee member besides the chair.";
		java.util.Set<Integer> seen = new java.util.HashSet<Integer>();
		seen.add(chairPersonId);
		for (Integer id : memberPersonIds)
			if (id != null && !seen.add(id))
				return "A person is listed twice. Each person is on the committee once.";
		return null;
	}
	
	/**
	 * Signatures given before the form was last changed: the signer agreed with an earlier version
	 * of the answers. Shown so the committee can check the change.
	 */
	public static List<HandoverTeamMember> signedBeforeChange(List<HandoverTeamMember> team, Date formChanged) {
		List<HandoverTeamMember> out = new ArrayList<HandoverTeamMember>();
		if (team == null || formChanged == null)
			return out;
		for (HandoverTeamMember m : team)
			if (!Boolean.TRUE.equals(m.getVoided()) && m.isSigned() && m.getDateSigned() != null
			        && m.getDateSigned().before(formChanged))
				out.add(m);
		return out;
	}
	
	/** Date by which the review should be held: the death plus the review days. */
	public static Date reviewDue(Date death, int reviewDays) {
		return death == null ? null : new Date(death.getTime() + reviewDays * DAY);
	}
	
	/** Date by which the review must be entered: the 5th of the month after the death, end of day. */
	public static Date entryDeadline(Date death) {
		if (death == null)
			return null;
		Calendar c = Calendar.getInstance();
		c.setTime(death);
		c.set(Calendar.DAY_OF_MONTH, 1);
		c.add(Calendar.MONTH, 1);
		c.set(Calendar.DAY_OF_MONTH, 5);
		c.set(Calendar.HOUR_OF_DAY, 23);
		c.set(Calendar.MINUTE, 59);
		c.set(Calendar.SECOND, 59);
		c.set(Calendar.MILLISECOND, 0);
		return c.getTime();
	}
	
	/**
	 * Whether a death is within the child death review ages: minAgeDays to before the 5th birthday.
	 */
	public static boolean underFive(Date birth, Date death, int minAgeDays) {
		if (birth == null || death == null)
			return false;
		Calendar fifth = Calendar.getInstance();
		fifth.setTime(birth);
		fifth.add(Calendar.YEAR, 5);
		return ageDays(birth, death) >= minAgeDays && death.before(fifth.getTime());
	}
	
	/** Whole days from birth to death. */
	public static int ageDays(Date birth, Date death) {
		Calendar b = dayOf(birth), d = dayOf(death);
		return (int) Math.round((d.getTimeInMillis() - b.getTimeInMillis()) / (double) DAY);
	}
	
	/** Age at death in words: "15 days", "3 months", "2 years 4 months". */
	public static String ageText(Date birth, Date death) {
		if (birth == null || death == null || death.before(birth))
			return "-";
		Calendar b = dayOf(birth), d = dayOf(death);
		int months = (d.get(Calendar.YEAR) - b.get(Calendar.YEAR)) * 12 + d.get(Calendar.MONTH) - b.get(Calendar.MONTH);
		if (d.get(Calendar.DAY_OF_MONTH) < b.get(Calendar.DAY_OF_MONTH))
			months--;
		if (months < 1) {
			int days = ageDays(birth, death);
			return days + (days == 1 ? " day" : " days");
		}
		int years = months / 12, rest = months % 12;
		if (years == 0)
			return months + (months == 1 ? " month" : " months");
		return years + (years == 1 ? " year" : " years")
		        + (rest == 0 ? "" : " " + rest + (rest == 1 ? " month" : " months"));
	}
	
	private static Calendar dayOf(Date date) {
		Calendar c = Calendar.getInstance();
		c.setTime(date);
		c.set(Calendar.HOUR_OF_DAY, 12);
		c.set(Calendar.MINUTE, 0);
		c.set(Calendar.SECOND, 0);
		c.set(Calendar.MILLISECOND, 0);
		return c;
	}
}

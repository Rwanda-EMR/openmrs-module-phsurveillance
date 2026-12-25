package org.openmrs.module.phsurveillance.deathreview;

/**
 * A person on a death review committee, as entered on a page or read back: an EMR user (signs with
 * their account) or someone without an EMR account (a person record is made for them; they sign
 * with a one-time link, typing their name and drawing their signature), with the details of the
 * attendance list of the paper form: designation, institution / department and phone.
 */
public class Participant {
	
	/** The committee seat (handover_team_member id), once saved. */
	public Integer memberId;
	
	/** EMR account chosen on the page (users.user_id). */
	public Integer userId;
	
	/** Person of an earlier outside participant, to reuse instead of making a new one. */
	public Integer personId;
	
	public String name;
	
	public String designation;
	
	public String institution;
	
	public String phone;
	
	/** True for someone without an EMR account. */
	public boolean external;
	
	public Integer getMemberId() {
		return memberId;
	}
	
	public Integer getUserId() {
		return userId;
	}
	
	public Integer getPersonId() {
		return personId;
	}
	
	public String getName() {
		return name;
	}
	
	public String getDesignation() {
		return designation;
	}
	
	public String getInstitution() {
		return institution;
	}
	
	public String getPhone() {
		return phone;
	}
	
	public boolean isExternal() {
		return external;
	}
	
	/** Trims the texts and cuts them to the column sizes. */
	public Participant clean() {
		name = cut(name, 150);
		designation = cut(designation, 120);
		institution = cut(institution, 160);
		phone = cut(phone, 40);
		return this;
	}
	
	/** Why this participant cannot be added, or null. */
	public String invalid() {
		if (external) {
			if (name == null || !name.matches("\\p{L}[\\p{L}.'-]*( [\\p{L}.'-]+)+"))
				return "Write the full name (first and last name) of each participant who is not an EMR user"
				        + (name == null ? "." : ": \"" + name + "\" is not complete.");
			if (phone != null && !phone.matches("[+0-9 ()./-]{6,40}"))
				return "The phone number of " + name + " is not valid.";
			return null;
		}
		return userId == null ? "Choose every EMR user from the list of names." : null;
	}
	
	/** The last digits of the phone, to check on the signing page (null without a phone). */
	public static String lastDigits(String phone, int n) {
		if (phone == null)
			return null;
		String digits = phone.replaceAll("[^0-9]", "");
		return digits.length() < n + 3 ? null : digits.substring(digits.length() - n);
	}
	
	static String cut(String value, int max) {
		if (value == null)
			return null;
		String v = value.replaceAll("\\s+", " ").trim();
		return v.isEmpty() ? null : v.length() > max ? v.substring(0, max) : v;
	}
}

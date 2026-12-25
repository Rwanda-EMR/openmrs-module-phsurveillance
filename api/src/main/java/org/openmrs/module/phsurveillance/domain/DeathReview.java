package org.openmrs.module.phsurveillance.domain;

import java.util.Date;
import java.util.LinkedHashMap;
import java.util.Map;

import org.openmrs.BaseOpenmrsData;
import org.openmrs.Location;
import org.openmrs.Patient;
import org.openmrs.User;

/**
 * The hospital review of one death: a child under 5 (Under 5 Death Review Form, Child Death Audit
 * Tool, MCCH 2020) or a woman (Maternal Death Review Form, MPCDSR Annex 9), filled in the module
 * (answers: question key to text, see DeathAuditForm), when the committee met, who took part, who
 * signed and when the chair closed it. The committee are {@link HandoverTeamMember}s of type
 * {@code DEATH_REVIEW} whose transaction key is this review's uuid.
 */
public class DeathReview extends BaseOpenmrsData {
	
	public static final String TYPE_CHILD = "CHILD";
	
	public static final String TYPE_MATERNAL = "MATERNAL";
	
	public static final String STATUS_OPEN = "OPEN";
	
	public static final String STATUS_CLOSED = "CLOSED";
	
	private Integer id;
	
	/** {@link #TYPE_CHILD} or {@link #TYPE_MATERNAL}. */
	private String reviewType = TYPE_CHILD;
	
	private Patient patient;
	
	/** Where the review is held (the login location of the person who started it). */
	private Location location;
	
	private Date deathDate;
	
	private Date meetingDate;
	
	private String status = STATUS_OPEN;
	
	private User closedBy;
	
	private Date dateClosed;
	
	/** Written by the chair when closing, e.g. why a member did not sign. */
	private String closeNote;
	
	/** Answers of the death review form: question key (DeathAuditForm) to answer text. */
	private Map<String, String> answers = new LinkedHashMap<String, String>();
	
	/** When the form's answers last changed, and by whom (signatures older than this are flagged). */
	private Date formSaved;
	
	private User formSavedBy;
	
	public String getReviewType() {
		return reviewType;
	}
	
	public void setReviewType(String reviewType) {
		this.reviewType = reviewType;
	}
	
	public boolean isMaternal() {
		return TYPE_MATERNAL.equals(reviewType);
	}
	
	public Map<String, String> getAnswers() {
		return answers;
	}
	
	public void setAnswers(Map<String, String> answers) {
		this.answers = answers;
	}
	
	public Date getFormSaved() {
		return formSaved;
	}
	
	public void setFormSaved(Date formSaved) {
		this.formSaved = formSaved;
	}
	
	public User getFormSavedBy() {
		return formSavedBy;
	}
	
	public void setFormSavedBy(User formSavedBy) {
		this.formSavedBy = formSavedBy;
	}
	
	public Integer getId() {
		return id;
	}
	
	public void setId(Integer id) {
		this.id = id;
	}
	
	public Patient getPatient() {
		return patient;
	}
	
	public void setPatient(Patient patient) {
		this.patient = patient;
	}
	
	public Location getLocation() {
		return location;
	}
	
	public void setLocation(Location location) {
		this.location = location;
	}
	
	public Date getDeathDate() {
		return deathDate;
	}
	
	public void setDeathDate(Date deathDate) {
		this.deathDate = deathDate;
	}
	
	public Date getMeetingDate() {
		return meetingDate;
	}
	
	public void setMeetingDate(Date meetingDate) {
		this.meetingDate = meetingDate;
	}
	
	public String getStatus() {
		return status;
	}
	
	public void setStatus(String status) {
		this.status = status;
	}
	
	public boolean isClosed() {
		return STATUS_CLOSED.equals(status);
	}
	
	public User getClosedBy() {
		return closedBy;
	}
	
	public void setClosedBy(User closedBy) {
		this.closedBy = closedBy;
	}
	
	public Date getDateClosed() {
		return dateClosed;
	}
	
	public void setDateClosed(Date dateClosed) {
		this.dateClosed = dateClosed;
	}
	
	public String getCloseNote() {
		return closeNote;
	}
	
	public void setCloseNote(String closeNote) {
		this.closeNote = closeNote;
	}
}

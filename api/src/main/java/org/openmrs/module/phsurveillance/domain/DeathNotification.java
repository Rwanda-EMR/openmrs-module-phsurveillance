package org.openmrs.module.phsurveillance.domain;

import java.util.Date;
import java.util.LinkedHashMap;
import java.util.Map;

import org.openmrs.BaseOpenmrsData;
import org.openmrs.Location;
import org.openmrs.Patient;
import org.openmrs.User;

/**
 * The notification of a maternal death in a health facility (MPCDSR Annex 3), filled in the module:
 * a draft until the notifier signs it; then it is sent by e-mail to the central level and can no
 * longer change. Answers: question key to text (see DeathAuditForm#maternalNotification).
 */
public class DeathNotification extends BaseOpenmrsData {
	
	public static final String TYPE_MATERNAL = "MATERNAL";
	
	public static final String STATUS_DRAFT = "DRAFT";
	
	public static final String STATUS_NOTIFIED = "NOTIFIED";
	
	private Integer id;
	
	private String notificationType = TYPE_MATERNAL;
	
	private Patient patient;
	
	/** Login location of the person who started it. */
	private Location location;
	
	private Date deathDate;
	
	private String status = STATUS_DRAFT;
	
	/** Who signed and sent the notification, and when (the date and time of notification). */
	private User notifiedBy;
	
	private Date dateNotified;
	
	/** Handwritten signature of the notifier, a PNG data URL. */
	private String signatureImage;
	
	/** Addresses the notification was last e-mailed to, when it went and the last error. */
	private String emailTo;
	
	private Date emailSent;
	
	private String emailError;
	
	private Map<String, String> answers = new LinkedHashMap<String, String>();
	
	public boolean isNotified() {
		return STATUS_NOTIFIED.equals(status);
	}
	
	public Integer getId() {
		return id;
	}
	
	public void setId(Integer id) {
		this.id = id;
	}
	
	public String getNotificationType() {
		return notificationType;
	}
	
	public void setNotificationType(String notificationType) {
		this.notificationType = notificationType;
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
	
	public String getStatus() {
		return status;
	}
	
	public void setStatus(String status) {
		this.status = status;
	}
	
	public User getNotifiedBy() {
		return notifiedBy;
	}
	
	public void setNotifiedBy(User notifiedBy) {
		this.notifiedBy = notifiedBy;
	}
	
	public Date getDateNotified() {
		return dateNotified;
	}
	
	public void setDateNotified(Date dateNotified) {
		this.dateNotified = dateNotified;
	}
	
	public String getSignatureImage() {
		return signatureImage;
	}
	
	public void setSignatureImage(String signatureImage) {
		this.signatureImage = signatureImage;
	}
	
	public String getEmailTo() {
		return emailTo;
	}
	
	public void setEmailTo(String emailTo) {
		this.emailTo = emailTo;
	}
	
	public Date getEmailSent() {
		return emailSent;
	}
	
	public void setEmailSent(Date emailSent) {
		this.emailSent = emailSent;
	}
	
	public String getEmailError() {
		return emailError;
	}
	
	public void setEmailError(String emailError) {
		this.emailError = emailError;
	}
	
	public Map<String, String> getAnswers() {
		return answers;
	}
	
	public void setAnswers(Map<String, String> answers) {
		this.answers = answers;
	}
}

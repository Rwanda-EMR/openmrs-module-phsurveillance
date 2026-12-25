package org.openmrs.module.phsurveillance.domain;

import java.util.Date;

import org.openmrs.User;

/**
 * How one committee member signed a child death review, or a pending smart-device signing link.
 * <ul>
 * <li>{@link #METHOD_LOGIN}: the member logged in to the EMR and pressed Sign.</li>
 * <li>{@link #METHOD_DEVICE}: a one-time link (QR code) opened on a phone or tablet, where the
 * member typed their name and drew their signature; no EMR login needed. Until it is used the row
 * is a pending link (only the SHA-256 of its token is kept).</li>
 * </ul>
 * The member's {@code signed} flag on {@link HandoverTeamMember} stays the source of truth.
 */
public class DeathReviewSignature {
	
	public static final String METHOD_LOGIN = "LOGIN";
	
	public static final String METHOD_DEVICE = "DEVICE";
	
	private Integer id;
	
	private HandoverTeamMember member;
	
	private String method;
	
	private String tokenHash;
	
	private Date expires;
	
	private boolean cancelled;
	
	/** Who signed with their login, or who created the smart-device link. */
	private User createdBy;
	
	private Date dateCreated;
	
	private Date dateSigned;
	
	/** Name the member typed on the device. */
	private String signedName;
	
	/** Handwritten signature, a PNG data URL (smart device only). */
	private String signatureImage;
	
	private String ipAddress;
	
	private String userAgent;
	
	public boolean isPending() {
		return dateSigned == null && !cancelled;
	}
	
	public boolean isDevice() {
		return METHOD_DEVICE.equals(method);
	}
	
	public Integer getId() {
		return id;
	}
	
	public void setId(Integer id) {
		this.id = id;
	}
	
	public HandoverTeamMember getMember() {
		return member;
	}
	
	public void setMember(HandoverTeamMember member) {
		this.member = member;
	}
	
	public String getMethod() {
		return method;
	}
	
	public void setMethod(String method) {
		this.method = method;
	}
	
	public String getTokenHash() {
		return tokenHash;
	}
	
	public void setTokenHash(String tokenHash) {
		this.tokenHash = tokenHash;
	}
	
	public Date getExpires() {
		return expires;
	}
	
	public void setExpires(Date expires) {
		this.expires = expires;
	}
	
	public boolean isCancelled() {
		return cancelled;
	}
	
	public void setCancelled(boolean cancelled) {
		this.cancelled = cancelled;
	}
	
	public User getCreatedBy() {
		return createdBy;
	}
	
	public void setCreatedBy(User createdBy) {
		this.createdBy = createdBy;
	}
	
	public Date getDateCreated() {
		return dateCreated;
	}
	
	public void setDateCreated(Date dateCreated) {
		this.dateCreated = dateCreated;
	}
	
	public Date getDateSigned() {
		return dateSigned;
	}
	
	public void setDateSigned(Date dateSigned) {
		this.dateSigned = dateSigned;
	}
	
	public String getSignedName() {
		return signedName;
	}
	
	public void setSignedName(String signedName) {
		this.signedName = signedName;
	}
	
	public String getSignatureImage() {
		return signatureImage;
	}
	
	public void setSignatureImage(String signatureImage) {
		this.signatureImage = signatureImage;
	}
	
	public String getIpAddress() {
		return ipAddress;
	}
	
	public void setIpAddress(String ipAddress) {
		this.ipAddress = ipAddress;
	}
	
	public String getUserAgent() {
		return userAgent;
	}
	
	public void setUserAgent(String userAgent) {
		this.userAgent = userAgent;
	}
}

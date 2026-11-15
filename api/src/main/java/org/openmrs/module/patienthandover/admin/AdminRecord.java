package org.openmrs.module.patienthandover.admin;

import java.util.Date;

/**
 * One row of the administration record list: a patient handover batch, a pharmacy, emergency
 * trolley, equipment or laboratory handover, or a ward flash report.
 */
public class AdminRecord {
	
	/** PATIENT, PHARMACY, TROLLEY, EQUIPMENT, LABORATORY or FLASH. */
	public String type;
	
	/** Batch uuid (patient handovers) or record uuid. */
	public String key;
	
	public String reference;
	
	public Date date;
	
	public String location;
	
	public String shift;
	
	/** PENDING, RECEIVED, CANCELLED (flash reports: SAVED). */
	public String status;
	
	/** Patients, items or filled values. */
	public int items;
	
	public String createdBy;
	
	/** Receiving provider, when the record has one. */
	public String receiver;
	
	public Integer receiverId;
	
	/** Care setting (patient), pharmacy name, trolley name or flash service. */
	public String detail;
	
	public boolean voided;
	
	public String voidReason;
	
	public Date dateVoided;
	
	public String voidedBy;
	
	public String getType() {
		return type;
	}
	
	public String getKey() {
		return key;
	}
	
	public String getReference() {
		return reference;
	}
	
	public Date getDate() {
		return date;
	}
	
	public String getLocation() {
		return location;
	}
	
	public String getShift() {
		return shift;
	}
	
	public String getStatus() {
		return status;
	}
	
	public int getItems() {
		return items;
	}
	
	public String getCreatedBy() {
		return createdBy;
	}
	
	public String getReceiver() {
		return receiver;
	}
	
	public Integer getReceiverId() {
		return receiverId;
	}
	
	public String getDetail() {
		return detail;
	}
	
	public boolean isVoided() {
		return voided;
	}
	
	public String getVoidReason() {
		return voidReason;
	}
	
	public Date getDateVoided() {
		return dateVoided;
	}
	
	public String getVoidedBy() {
		return voidedBy;
	}
	
	/** Whether this kind of record has a receiving provider that can be changed. */
	public boolean isHasReceiver() {
		return "PATIENT".equals(type) || "PHARMACY".equals(type) || "TROLLEY".equals(type);
	}
	
	/** Whether this kind of record has a handover status that can be changed. */
	public boolean isHasStatus() {
		return !"FLASH".equals(type);
	}
}

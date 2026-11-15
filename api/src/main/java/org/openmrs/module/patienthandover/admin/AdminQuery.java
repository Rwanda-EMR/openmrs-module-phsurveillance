package org.openmrs.module.patienthandover.admin;

import java.util.Date;

/** Filters of the administration record list. */
public class AdminQuery {
	
	public String type = "PATIENT";
	
	public Date from;
	
	/** Exclusive. */
	public Date to;
	
	public Integer locationId;
	
	/** PENDING, RECEIVED, CANCELLED or null for all. */
	public String status;
	
	/** "active" (default), "voided" or "all". */
	public String voided = "active";
	
	/** Reference (e.g. HX-1A2B3C4D) or the start of a uuid. */
	public String reference;
	
	public int first;
	
	public int max = 20;
	
	/** The first 8 characters of the uuid behind a reference, lower case, or null. */
	public String uuidPrefix() {
		if (reference == null)
			return null;
		String r = reference.trim().toLowerCase();
		int dash = r.indexOf('-');
		if (dash > 0 && dash <= 4 && r.length() > dash + 1)
			r = r.substring(dash + 1);
		r = r.replace("-", "");
		if (!r.matches("[0-9a-f]{1,32}"))
			return "#none#";
		return r.length() > 8 ? r.substring(0, 8) : r;
	}
}

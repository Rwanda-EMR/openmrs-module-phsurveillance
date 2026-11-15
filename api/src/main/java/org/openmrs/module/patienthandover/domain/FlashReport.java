package org.openmrs.module.patienthandover.domain;

import java.io.UnsupportedEncodingException;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.Map;

import org.openmrs.BaseOpenmrsData;
import org.openmrs.Location;

/**
 * One ward's flash report for a date and shift: the counts of its service template (see
 * FlashReportTemplates), typed by the ward. Linked to the patient handover batch submitted for the
 * same location, date and shift.
 */
public class FlashReport extends BaseOpenmrsData {
	
	private Integer id;
	
	private Location location;
	
	private Date reportDate;
	
	private String shift;
	
	private String service;
	
	/** Values as URL-encoded key=value pairs joined by '&'. */
	private String reportValues;
	
	private String batchUuid;
	
	public Integer getId() {
		return id;
	}
	
	public void setId(Integer id) {
		this.id = id;
	}
	
	public Location getLocation() {
		return location;
	}
	
	public void setLocation(Location location) {
		this.location = location;
	}
	
	public Date getReportDate() {
		return reportDate;
	}
	
	public void setReportDate(Date reportDate) {
		this.reportDate = reportDate;
	}
	
	public String getShift() {
		return shift;
	}
	
	public void setShift(String shift) {
		this.shift = shift;
	}
	
	public String getService() {
		return service;
	}
	
	public void setService(String service) {
		this.service = service;
	}
	
	public String getReportValues() {
		return reportValues;
	}
	
	public void setReportValues(String reportValues) {
		this.reportValues = reportValues;
	}
	
	public String getBatchUuid() {
		return batchUuid;
	}
	
	public void setBatchUuid(String batchUuid) {
		this.batchUuid = batchUuid;
	}
	
	public Map<String, String> getValues() {
		Map<String, String> values = new LinkedHashMap<String, String>();
		if (reportValues == null || reportValues.isEmpty())
			return values;
		try {
			for (String pair : reportValues.split("&")) {
				int eq = pair.indexOf('=');
				if (eq > 0)
					values.put(URLDecoder.decode(pair.substring(0, eq), "UTF-8"),
					    URLDecoder.decode(pair.substring(eq + 1), "UTF-8"));
			}
		}
		catch (UnsupportedEncodingException impossible) {
			throw new IllegalStateException(impossible);
		}
		return values;
	}
	
	public void setValues(Map<String, String> values) {
		StringBuilder out = new StringBuilder();
		try {
			for (Map.Entry<String, String> entry : values.entrySet()) {
				if (out.length() > 0)
					out.append('&');
				out.append(URLEncoder.encode(entry.getKey(), "UTF-8")).append('=')
				        .append(URLEncoder.encode(entry.getValue(), "UTF-8"));
			}
		}
		catch (UnsupportedEncodingException impossible) {
			throw new IllegalStateException(impossible);
		}
		reportValues = out.toString();
	}
}

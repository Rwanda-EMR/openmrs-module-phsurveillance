package org.openmrs.module.patienthandover.page.controller;

import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import org.openmrs.Location;
import org.openmrs.api.context.Context;
import org.openmrs.module.patienthandover.api.PatienthandoverService;
import org.openmrs.module.patienthandover.domain.FlashReport;
import org.openmrs.module.patienthandover.flash.FlashReportTemplates;

/** Shared rules of the ward flash report (dates, shifts, saving). */
public final class FlashReportSupport {
	
	private FlashReportSupport() {
	}
	
	/** Day shift from 07:00 to 18:59, night otherwise. */
	public static String currentShift() {
		int hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
		return hour >= 7 && hour < 19 ? "DAY" : "NIGHT";
	}
	
	/**
	 * Date the current shift belongs to: the night shift runs past midnight, so from 00:00 to 06:59
	 * it is still the previous day's night.
	 */
	public static Date currentShiftDate() {
		Calendar c = Calendar.getInstance();
		if (c.get(Calendar.HOUR_OF_DAY) < 7)
			c.add(Calendar.DAY_OF_MONTH, -1);
		return parseDate(formatDate(c.getTime()));
	}
	
	public static String normalizeShift(String shift) {
		return "NIGHT".equalsIgnoreCase(shift) ? "NIGHT" : "DAY".equalsIgnoreCase(shift) ? "DAY" : currentShift();
	}
	
	/** Parses yyyy-MM-dd; blank or invalid gives today. Always midnight. */
	public static Date parseDate(String text) {
		Date date = null;
		if (text != null && !text.trim().isEmpty())
			try {
				SimpleDateFormat format = new SimpleDateFormat("yyyy-MM-dd");
				format.setLenient(false);
				date = format.parse(text.trim());
			}
			catch (ParseException ignored) {}
		Calendar c = Calendar.getInstance();
		c.setTime(date == null ? new Date() : date);
		c.set(Calendar.HOUR_OF_DAY, 0);
		c.set(Calendar.MINUTE, 0);
		c.set(Calendar.SECOND, 0);
		c.set(Calendar.MILLISECOND, 0);
		return c.getTime();
	}
	
	public static String formatDate(Date date) {
		return new SimpleDateFormat("yyyy-MM-dd").format(date);
	}
	
	/** What the flash report card fragment shows for a report. */
	public static Map<String, Object> detail(FlashReport report) {
		Map<String, Object> d = new LinkedHashMap<String, Object>();
		d.put("label", FlashReportTemplates.label(report.getService()));
		d.put("filled", FlashReportTemplates.filled(report));
		d.put("total", FlashReportTemplates.total(report.getService()));
		d.put("rows", FlashReportTemplates.rows(report));
		d.put("text", FlashReportTemplates.format(report));
		d.put("savedAt", report.getDateChanged() != null ? report.getDateChanged() : report.getDateCreated());
		return d;
	}
	
	/** Service of the ward: from its latest report, else guessed from the location name. */
	public static String defaultService(Location location, PatienthandoverService service) {
		FlashReport latest = service.getLatestFlashReport(location);
		if (latest != null && FlashReportTemplates.get(latest.getService()) != null)
			return latest.getService();
		return FlashReportTemplates.guessService(location.getName());
	}
	
	/** JSON of the report state shown in the panel: date, shift, service, values, saved info. */
	public static String stateJson(Location location, Date date, String shift, PatienthandoverService service) {
		FlashReport report = service.getFlashReport(location, date, shift);
		String serviceCode = report != null ? report.getService() : defaultService(location, service);
		Map<String, String> values = report != null ? report.getValues() : new LinkedHashMap<String, String>();
		String saved = null;
		if (report != null) {
			Date when = report.getDateChanged() != null ? report.getDateChanged() : report.getDateCreated();
			org.openmrs.User who = report.getChangedBy() != null ? report.getChangedBy() : report.getCreator();
			saved = "Saved " + new SimpleDateFormat("dd MMM HH:mm").format(when)
			        + (who != null && who.getPersonName() != null ? " by " + who.getPersonName().getFullName() : "");
		}
		return "{\"date\":" + FlashReportTemplates.json(formatDate(date)) + ",\"shift\":" + FlashReportTemplates.json(shift)
		        + ",\"service\":" + FlashReportTemplates.json(serviceCode) + ",\"values\":"
		        + FlashReportTemplates.valuesJson(values) + ",\"saved\":" + FlashReportTemplates.json(saved) + "}";
	}
	
	/** Creates or updates the ward's report for the date and shift. */
	public static FlashReport save(Location location, Date date, String shift, String serviceCode,
	        Map<String, String> rawValues, PatienthandoverService service) {
		FlashReportTemplates.Service template = FlashReportTemplates.get(serviceCode);
		if (template == null)
			throw new IllegalArgumentException("Choose the service of this ward.");
		Map<String, String> values = FlashReportTemplates.clean(template, rawValues);
		FlashReport report = service.getFlashReport(location, date, shift);
		Date now = new Date();
		if (report == null) {
			report = new FlashReport();
			report.setUuid(UUID.randomUUID().toString());
			report.setLocation(location);
			report.setReportDate(date);
			report.setShift(shift);
			report.setCreator(Context.getAuthenticatedUser());
			report.setDateCreated(now);
		} else {
			report.setChangedBy(Context.getAuthenticatedUser());
			report.setDateChanged(now);
		}
		report.setService(serviceCode);
		report.setValues(values);
		return service.saveFlashReport(report);
	}
	
	/**
	 * Called when a patient handover batch is submitted. Saves the flash panel values sent with the
	 * handover (if the panel was edited and not saved yet), then attaches the ward's report to the
	 * batch: the report shown in the panel, else today's report of the handover shift, else today's
	 * other shift. Never fails the handover: returns a warning to show, or null.
	 */
	public static String saveWithHandover(Location location, String handoverShift, String batchUuid,
	        Map<String, String[]> params, PatienthandoverService service) {
		String warning = null;
		String flashDate = first(params, "flash_date");
		String flashShift = first(params, "flash_shift");
		FlashReport report = null;
		if (flashDate != null && flashShift != null) {
			Date date = parseDate(flashDate);
			String shift = normalizeShift(flashShift);
			String serviceCode = first(params, "flash_service");
			if ("true".equals(first(params, "flash_dirty")) && serviceCode != null && !serviceCode.isEmpty()) {
				Map<String, String> values = new LinkedHashMap<String, String>();
				for (Map.Entry<String, String[]> entry : params.entrySet())
					if (entry.getKey().startsWith("flash_v_") && entry.getValue() != null && entry.getValue().length > 0)
						values.put(entry.getKey().substring("flash_v_".length()), entry.getValue()[0]);
				try {
					report = save(location, date, shift, serviceCode, values, service);
				}
				catch (IllegalArgumentException e) {
					warning = "The handover was saved, but the flash report was not: " + e.getMessage()
					        + " Open Make Patient Handover and save the flash report again.";
				}
			}
			if (report == null)
				report = service.getFlashReport(location, date, shift);
		}
		Date today = currentShiftDate();
		if (report == null)
			report = service.getFlashReport(location, today, normalizeShift(handoverShift));
		if (report == null)
			report = service.getFlashReport(location, today, "DAY".equals(normalizeShift(handoverShift)) ? "NIGHT" : "DAY");
		if (report != null && report.getBatchUuid() == null) {
			report.setBatchUuid(batchUuid);
			service.saveFlashReport(report);
		}
		return warning;
	}
	
	private static String first(Map<String, String[]> params, String name) {
		String[] values = params.get(name);
		return values == null || values.length == 0 || values[0] == null ? null : values[0].trim();
	}
}

package org.openmrs.module.phsurveillance.page.controller;

import java.util.ArrayList;
import java.util.Date;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.openmrs.Location;
import org.openmrs.api.context.Context;
import org.openmrs.module.appui.UiSessionContext;
import org.openmrs.module.phsurveillance.PatienthandoverConfig;
import org.openmrs.module.phsurveillance.api.PatienthandoverService;
import org.openmrs.module.phsurveillance.domain.FlashReport;
import org.openmrs.module.phsurveillance.flash.FlashReportTemplates;
import org.openmrs.ui.framework.page.PageModel;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * Daily Hospital Flash Report. Ward staff see the reports of their login location (and its
 * sub-locations); users with "PH Surveillance: View Reports" can switch to the whole hospital. Each
 * ward is a collapsible row with its own copy button.
 */
public class FlashReportPageController {
	
	public void get(@RequestParam(value = "date", required = false) String dateText,
	        @RequestParam(value = "shift", defaultValue = "LATEST") String shift,
	        @RequestParam(value = "scope", defaultValue = "WARD") String scope, PageModel model,
	        UiSessionContext sessionContext) {
		Context.requirePrivilege(PatienthandoverConfig.PRIVILEGE_VIEW);
		PatienthandoverService service = Context.getService(PatienthandoverService.class);
		Location location = sessionContext.getSessionLocation();
		boolean canSeeHospital = Context.hasPrivilege(PatienthandoverConfig.PRIVILEGE_VIEW_REPORTS);
		boolean hospital = canSeeHospital && "HOSPITAL".equals(scope);
		Date date = FlashReportSupport.parseDate(dateText);
		shift = "DAY".equals(shift) || "NIGHT".equals(shift) ? shift : "LATEST";
		
		List<FlashReport> reports = pick(service.getFlashReports(date), shift);
		if (!hospital)
			reports = inScope(reports, location);
		
		Map<Integer, Map<String, Object>> details = new LinkedHashMap<Integer, Map<String, Object>>();
		Date latest = null;
		for (FlashReport report : reports) {
			Date when = savedAt(report);
			if (latest == null || when.after(latest))
				latest = when;
			details.put(report.getId(), FlashReportSupport.detail(report));
		}
		boolean today = FlashReportSupport.formatDate(date).equals(FlashReportSupport.formatDate(new Date()));
		Set<String> reported = new HashSet<String>();
		for (FlashReport report : reports)
			reported.add(FlashReportTemplates.group(report.getService()));
		List<String> missing = new ArrayList<String>();
		if (hospital)
			for (FlashReportTemplates.Service s : FlashReportTemplates.services())
				if (s.parent == null && !s.retired && !reported.contains(s.code))
					missing.add(s.label);
		
		model.addAttribute("currentLocation", location);
		model.addAttribute("date", FlashReportSupport.formatDate(date));
		model.addAttribute("shift", shift);
		model.addAttribute("scope", hospital ? "HOSPITAL" : "WARD");
		model.addAttribute("canSeeHospital", canSeeHospital);
		model.addAttribute("reports", reports);
		model.addAttribute("details", details);
		model.addAttribute("missing", missing);
		model.addAttribute("reportText", FlashReportTemplates.format(reports, date, today ? new Date() : latest, hospital));
	}
	
	/** Reports of the login location and its sub-locations. */
	public static List<FlashReport> inScope(List<FlashReport> reports, Location location) {
		List<FlashReport> result = new ArrayList<FlashReport>();
		if (location == null)
			return result;
		Set<Integer> ids = new HashSet<Integer>();
		ids.add(location.getLocationId());
		for (Location child : location.getDescendantLocations(true))
			ids.add(child.getLocationId());
		for (FlashReport report : reports)
			if (report.getLocation() != null && ids.contains(report.getLocation().getLocationId()))
				result.add(report);
		return result;
	}
	
	/** One report per ward: the chosen shift, or the most recently saved one. */
	public static List<FlashReport> pick(List<FlashReport> all, String shift) {
		Map<Integer, FlashReport> byWard = new LinkedHashMap<Integer, FlashReport>();
		for (FlashReport report : all) {
			if (!"LATEST".equals(shift) && !shift.equals(report.getShift()))
				continue;
			Integer ward = report.getLocation().getLocationId();
			FlashReport current = byWard.get(ward);
			if (current == null || savedAt(report).after(savedAt(current)))
				byWard.put(ward, report);
		}
		return new ArrayList<FlashReport>(byWard.values());
	}
	
	public static Date savedAt(FlashReport report) {
		return report.getDateChanged() != null ? report.getDateChanged() : report.getDateCreated();
	}
}

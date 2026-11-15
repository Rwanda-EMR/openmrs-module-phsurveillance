package org.openmrs.module.patienthandover.fragment.controller;

import java.util.HashMap;
import java.util.Map;

import javax.servlet.http.HttpServletRequest;

import org.openmrs.Location;
import org.openmrs.api.context.Context;
import org.openmrs.module.appui.UiSessionContext;
import org.openmrs.module.patienthandover.PatienthandoverConfig;
import org.openmrs.module.patienthandover.api.PatienthandoverService;
import org.openmrs.module.patienthandover.page.controller.FlashReportSupport;
import org.openmrs.ui.framework.SimpleObject;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * AJAX actions of the ward flash report panel on Make Patient Handover, for the login location:
 * {@code flashReport/load.action?date=&shift=} and {@code flashReport/save.action} (values as
 * {@code v_<field>} parameters). Both return {@code state}, the panel state as JSON text.
 */
public class FlashReportFragmentController {
	
	public SimpleObject load(@RequestParam(value = "date", required = false) String date,
	        @RequestParam(value = "shift", required = false) String shift, UiSessionContext sessionContext) {
		Context.requirePrivilege(PatienthandoverConfig.PRIVILEGE_CREATE);
		Location location = sessionContext.getSessionLocation();
		if (location == null)
			return SimpleObject.create("error", "Select a login location first.");
		PatienthandoverService service = Context.getService(PatienthandoverService.class);
		return SimpleObject.create(
		    "state",
		    FlashReportSupport.stateJson(location, FlashReportSupport.parseDate(date),
		        FlashReportSupport.normalizeShift(shift), service));
	}
	
	public SimpleObject save(@RequestParam(value = "date", required = false) String date,
	        @RequestParam(value = "shift", required = false) String shift,
	        @RequestParam(value = "service", required = false) String serviceCode, UiSessionContext sessionContext,
	        HttpServletRequest request) {
		Context.requirePrivilege(PatienthandoverConfig.PRIVILEGE_CREATE);
		Location location = sessionContext.getSessionLocation();
		if (location == null)
			return SimpleObject.create("error", "Select a login location first.");
		Map<String, String> values = new HashMap<String, String>();
		for (Map.Entry<String, String[]> entry : request.getParameterMap().entrySet())
			if (entry.getKey().startsWith("v_") && entry.getValue() != null && entry.getValue().length > 0)
				values.put(entry.getKey().substring(2), entry.getValue()[0]);
		PatienthandoverService service = Context.getService(PatienthandoverService.class);
		java.util.Date day = FlashReportSupport.parseDate(date);
		String normalizedShift = FlashReportSupport.normalizeShift(shift);
		try {
			FlashReportSupport.save(location, day, normalizedShift, serviceCode, values, service);
		}
		catch (IllegalArgumentException e) {
			return SimpleObject.create("error", e.getMessage());
		}
		return SimpleObject.create("state", FlashReportSupport.stateJson(location, day, normalizedShift, service));
	}
}

package org.openmrs.module.patienthandover.page.controller;

import org.openmrs.api.context.Context;
import org.openmrs.module.appui.UiSessionContext;
import org.openmrs.module.patienthandover.PatienthandoverConfig;
import org.openmrs.module.patienthandover.lab.LabDashboard;
import org.openmrs.ui.framework.page.PageModel;
import org.springframework.web.bind.annotation.RequestParam;

/** Laboratory Dashboard: headline numbers and charts for a period and ward (default: today). */
public class LaboratoryDashboardPageController {
	
	public void get(@RequestParam(value = "from", required = false) String from,
	        @RequestParam(value = "to", required = false) String to,
	        @RequestParam(value = "period", required = false) String period,
	        @RequestParam(value = "wardId", required = false) Integer wardId, PageModel model,
	        UiSessionContext sessionContext) {
		Context.requirePrivilege(PatienthandoverConfig.PRIVILEGE_VIEW_REPORTS);
		if (period == null && from == null && to == null)
			period = "today";
		LabReportSupport request = new LabReportSupport("answered", from, to, period, wardId,
		        sessionContext.getSessionLocation());
		model.addAttribute("from", LabReportSupport.format(request.from));
		model.addAttribute("to", LabReportSupport.format(request.toInclusive));
		model.addAttribute("period", request.period);
		model.addAttribute("wardId", request.wardId);
		model.addAttribute("wards", request.wards());
		model.addAttribute("wardName", request.wardName());
		model.addAttribute("hospital", request.hospital);
		model.addAttribute("rangeNote", request.error);
		LabDashboard dashboard = request.hospital == null ? null : request.dashboard();
		model.addAttribute("d", dashboard);
		model.addAttribute("chartJson", dashboard == null ? "null" : dashboard.toJson());
	}
}

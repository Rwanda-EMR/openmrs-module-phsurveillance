package org.openmrs.module.phsurveillance.page.controller;

import org.openmrs.api.context.Context;
import org.openmrs.module.appui.UiSessionContext;
import org.openmrs.module.phsurveillance.PatienthandoverConfig;
import org.openmrs.module.phsurveillance.lab.LabReports;
import org.openmrs.ui.framework.page.PageModel;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * Laboratory reports (test status, outcomes, volume/workload, TAT) for the whole hospital or a
 * ward.
 */
public class LaboratoryReportsPageController {
	
	public void get(@RequestParam(value = "report", defaultValue = "answered") String report,
	        @RequestParam(value = "from", required = false) String from,
	        @RequestParam(value = "to", required = false) String to,
	        @RequestParam(value = "period", required = false) String period,
	        @RequestParam(value = "wardId", required = false) Integer wardId,
	        @RequestParam(value = "test", required = false) Integer test,
	        @RequestParam(value = "answer", required = false) String answer,
	        @RequestParam(value = "patient", required = false) Integer patient, PageModel model,
	        UiSessionContext sessionContext, javax.servlet.http.HttpServletRequest httpRequest) {
		Context.requirePrivilege(PatienthandoverConfig.PRIVILEGE_VIEW_REPORTS);
		LabReportSupport request = new LabReportSupport(report, from, to, period, wardId,
		        sessionContext.getSessionLocation());
		boolean answers = "testAnswers".equals(request.report);
		request.testId = answers ? test : null;
		request.answer = answers ? answer : null;
		request.patientId = org.openmrs.module.phsurveillance.lab.PatientLabOrders.CODE.equals(request.report) ? patient
		        : null;
		model.addAttribute("patient", request.patientId);
		model.addAttribute("test", request.testId);
		model.addAttribute("answer", request.answer);
		model.addAttribute("testChoices", answers && request.hospital != null ? LabReportSupport.testChoices(request.data())
		        : null);
		model.addAttribute("contextPath", httpRequest.getContextPath());
		model.addAttribute("catalog", LabReports.CATALOG);
		model.addAttribute("report", request.report);
		model.addAttribute("from", LabReportSupport.format(request.from));
		model.addAttribute("to", LabReportSupport.format(request.toInclusive));
		model.addAttribute("period", request.period);
		model.addAttribute("wardId", request.wardId);
		model.addAttribute("wards", request.wards());
		model.addAttribute("hospital", request.hospital);
		model.addAttribute("canExport", Context.hasPrivilege(PatienthandoverConfig.PRIVILEGE_EXPORT_REPORTS));
		model.addAttribute("rangeNote", request.error);
		model.addAttribute("table", request.hospital == null ? null : request.build(false));
		boolean tat = "tat".equals(request.report) && request.hospital != null;
		LabReports.Options options = request.options(false);
		model.addAttribute("tatTests", tat ? LabReports.tatByTest(request.data(), options) : null);
		model.addAttribute("defaultTarget", LabReports.duration(options.defaultTargetHours));
		model.addAttribute("canManage", Context.hasPrivilege(PatienthandoverConfig.PRIVILEGE_MANAGE));
		model.addAttribute("targetMessage", take(httpRequest, LabTatTargetsPageController.MESSAGE));
		model.addAttribute("targetError", take(httpRequest, LabTatTargetsPageController.ERROR));
	}
	
	/** A one-time message left in the session by the target form. */
	private static String take(javax.servlet.http.HttpServletRequest request, String name) {
		javax.servlet.http.HttpSession session = request.getSession(false);
		if (session == null)
			return null;
		Object value = session.getAttribute(name);
		session.removeAttribute(name);
		return value == null ? null : value.toString();
	}
}

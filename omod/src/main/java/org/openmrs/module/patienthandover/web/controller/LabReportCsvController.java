package org.openmrs.module.patienthandover.web.controller;

import java.io.IOException;

import javax.servlet.http.HttpServletResponse;

import org.openmrs.api.context.Context;
import org.openmrs.module.patienthandover.PatienthandoverConfig;
import org.openmrs.module.patienthandover.lab.ReportTable;
import org.openmrs.module.patienthandover.page.controller.LabReportSupport;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RequestParam;

/** CSV download of one laboratory report, all rows (no display limit). */
@Controller
@RequestMapping("module/patienthandover/labReportCsv.form")
public class LabReportCsvController {
	
	@RequestMapping(method = RequestMethod.GET)
	public void download(@RequestParam(value = "report", defaultValue = "answered") String report,
	        @RequestParam(value = "from", required = false) String from,
	        @RequestParam(value = "to", required = false) String to,
	        @RequestParam(value = "wardId", required = false) Integer wardId, HttpServletResponse response)
	        throws IOException {
		Context.requirePrivilege(PatienthandoverConfig.PRIVILEGE_EXPORT_REPORTS);
		LabReportSupport request = new LabReportSupport(report, from, to, null, wardId, Context.getUserContext()
		        .getLocation());
		if (request.hospital == null) {
			response.sendError(HttpServletResponse.SC_BAD_REQUEST, "Select a login location first.");
			return;
		}
		ReportTable table = request.build(true);
		String name = "lab-" + request.report + "-" + LabReportSupport.format(request.from) + "-to-"
		        + LabReportSupport.format(request.toInclusive) + ".csv";
		response.setContentType("text/csv;charset=UTF-8");
		response.setHeader("Content-Disposition", "attachment; filename=\"" + name + "\"");
		// BOM so Excel opens accents and symbols correctly.
		response.getWriter().write('﻿');
		response.getWriter().write(table.toCsv());
		response.getWriter().flush();
	}
}

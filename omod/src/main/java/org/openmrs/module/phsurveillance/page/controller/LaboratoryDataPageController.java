package org.openmrs.module.phsurveillance.page.controller;

import org.openmrs.api.context.Context;
import org.openmrs.module.phsurveillance.PatienthandoverConfig;
import org.openmrs.ui.framework.page.Redirect;

/**
 * Laboratory Data: the Home app of the laboratory pages. Its home page is the Laboratory Dashboard;
 * the other pages are linked in the bar above it.
 */
public class LaboratoryDataPageController {
	
	public Redirect get() {
		Context.requirePrivilege(PatienthandoverConfig.PRIVILEGE_VIEW_REPORTS);
		return new Redirect("phsurveillance", "laboratoryDashboard", "");
	}
}

package org.openmrs.module.phsurveillance.fragment.controller;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.openmrs.Location;
import org.openmrs.Patient;
import org.openmrs.Visit;
import org.openmrs.api.context.Context;
import org.openmrs.module.appui.UiSessionContext;
import org.openmrs.module.phsurveillance.domain.FormWorkspace;
import org.openmrs.module.phsurveillance.page.controller.FormWorkspacePageController;
import org.openmrs.ui.framework.annotation.FragmentParam;
import org.openmrs.ui.framework.fragment.FragmentModel;

/**
 * Patient dashboard (patientDashboard.includeFragments): links to the form workspaces the user may
 * open at the login location. Workspaces marked "show in General Actions" (General Forms) go in
 * General Actions; the others (department workspaces) go in Current Visit Actions, only when the
 * patient has an active visit.
 */
public class FormWorkspaceLinksFragmentController {
	
	public void controller(FragmentModel model, @FragmentParam(value = "patient", required = false) Object patientParam,
	        UiSessionContext emrSession) {
		List<Map<String, Object>> links = new ArrayList<Map<String, Object>>();
		List<Map<String, Object>> visitLinks = new ArrayList<Map<String, Object>>();
		Patient patient = patient(patientParam);
		if (patient != null && Context.hasPrivilege(FormWorkspace.PRIVILEGE_USE)) {
			Location login = emrSession == null ? null : emrSession.getSessionLocation();
			Visit visit = FormWorkspacePageController.visit(patient, null, login);
			for (FormWorkspace w : FormWorkspacePageController.available(login)) {
				boolean general = FormWorkspacePageController.inGeneralActions(w);
				if (!general && visit == null)
					continue;
				Map<String, Object> l = new LinkedHashMap<String, Object>();
				l.put("uuid", w.getUuid());
				l.put("name", w.getName());
				l.put("params", visit == null ? "" : visit.getUuid());
				(general ? links : visitLinks).add(l);
			}
		}
		model.addAttribute("links", links);
		model.addAttribute("visitLinks", visitLinks);
		model.addAttribute("patientUuid", patient == null ? "" : patient.getUuid());
	}
	
	/** The dashboard passes a PatientDomainWrapper (coreapps); a Patient or uuid also works. */
	static Patient patient(Object p) {
		if (p instanceof Patient)
			return (Patient) p;
		if (p instanceof String)
			return Context.getPatientService().getPatientByUuid((String) p);
		if (p != null)
			try {
				Object inner = p.getClass().getMethod("getPatient").invoke(p);
				if (inner instanceof Patient)
					return (Patient) inner;
			}
			catch (Exception ignored) {}
		return null;
	}
}

package org.openmrs.module.phsurveillance.page.controller;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.openmrs.Form;
import org.openmrs.Location;
import org.openmrs.Patient;
import org.openmrs.PatientIdentifier;
import org.openmrs.Visit;
import org.openmrs.api.context.Context;
import org.openmrs.module.appui.UiSessionContext;
import org.openmrs.module.phsurveillance.api.PatienthandoverService;
import org.openmrs.module.phsurveillance.domain.FormWorkspace;
import org.openmrs.module.phsurveillance.formworkspace.FormWorkspaceDefinition;
import org.openmrs.ui.framework.page.PageModel;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * A form workspace opened for a patient (Masaka maternity register layout): the patient detail, the
 * section buttons of the workspace and, in the page, the form of the button chosen. Without a
 * workspace in the address, the workspaces the user may open here are listed (one: it opens).
 */
public class FormWorkspacePageController {
	
	public void get(PageModel model, @RequestParam(value = "patientId", required = false) String patientRef,
	        @RequestParam(value = "workspace", required = false) String workspaceUuid,
	        @RequestParam(value = "visitId", required = false) String visitRef, UiSessionContext emrSession,
	        org.openmrs.ui.framework.UiUtils ui) {
		Context.requirePrivilege(FormWorkspace.PRIVILEGE_USE);
		Patient patient = MaternalDeathNotificationPageController.patient(patientRef);
		Location login = emrSession == null ? null : emrSession.getSessionLocation();
		List<FormWorkspace> available = available(login);
		FormWorkspace workspace = null;
		String error = null;
		if (workspaceUuid != null && !workspaceUuid.trim().isEmpty()) {
			for (FormWorkspace w : available)
				if (w.getUuid().equals(workspaceUuid.trim()))
					workspace = w;
			if (workspace == null)
				error = "This form workspace does not exist, is retired, or is not available to you at this location.";
		} else if (available.size() == 1) {
			workspace = available.get(0);
		}
		Visit visit = patient == null ? null : visit(patient, visitRef, login);
		
		model.addAttribute("patient", patient);
		model.addAttribute("workspace", workspace);
		model.addAttribute("available", available);
		List<FormWorkspace> others = new ArrayList<FormWorkspace>(available);
		if (workspace != null)
			others.remove(workspace);
		model.addAttribute("others", others);
		model.addAttribute("error", error);
		model.addAttribute("visit", visit);
		model.addAttribute("canManage", Context.hasPrivilege(FormWorkspace.PRIVILEGE_MANAGE));
		model.addAttribute("identifier", identifier(patient));
		model.addAttribute("patientName", patient == null || patient.getPersonName() == null ? "" : patient.getPersonName()
		        .getFullName());
		List<Map<String, Object>> sections = new ArrayList<Map<String, Object>>();
		int missing = 0;
		String patientTab = "Patient detail";
		if (workspace != null) {
			FormWorkspaceDefinition d;
			try {
				d = FormWorkspaceDefinition.parse(workspace.getDefinition());
			}
			catch (IllegalArgumentException e) {
				d = new FormWorkspaceDefinition();
				model.addAttribute("error", "The workspace definition cannot be read: " + e.getMessage());
			}
			patientTab = d.getPatientTab();
			// Dashboard links this user may use for this patient and visit (privilege and condition checked)
			Map<String, Map<String, Object>> links = new LinkedHashMap<String, Map<String, Object>>();
			List<String> allLinkIds = new ArrayList<String>();
			boolean hasLinks = d.isAllGeneralActionLinks();
			for (FormWorkspaceDefinition.Section s : d.getSections())
				for (FormWorkspaceDefinition.Item it : s.getItems())
					hasLinks |= it.isLink();
			if (hasLinks && patient != null)
				try {
					links = DashboardLinks.forPatient(emrSession, patient, visit, "/" + ui.contextPath());
					allLinkIds = DashboardLinks.allIds();
				}
				catch (RuntimeException e) {
					org.apache.commons.logging.LogFactory.getLog(getClass()).warn("Dashboard links not available: " + e);
				}
			List<String> used = new ArrayList<String>();
			for (FormWorkspaceDefinition.Section s : d.getSections()) {
				Map<String, Object> sm = new LinkedHashMap<String, Object>();
				sm.put("key", s.getKey());
				sm.put("label", s.getLabel());
				sm.put("menu", s.isMenu());
				List<Map<String, Object>> items = new ArrayList<Map<String, Object>>();
				for (FormWorkspaceDefinition.Item it : s.getItems()) {
					Map<String, Object> im = new LinkedHashMap<String, Object>();
					im.put("label", it.getLabel());
					im.put("lcgSection", it.getLcgSection());
					im.put("hideHeader", it.getHideHeader());
					im.put("details", it.getDetails());
					if (it.isLink()) {
						used.add(it.getExtensionId());
						Map<String, Object> l = links.get(it.getExtensionId());
						if (l == null) {
							// not for this user / patient / visit (privilege or condition): not shown;
							// a link removed from the configuration: crossed out
							if (allLinkIds.contains(it.getExtensionId()) || allLinkIds.isEmpty())
								continue;
							im.put("formName", it.getLabel());
							im.put("missing", true);
							missing++;
						} else {
							im.put("link", true);
							im.put("url", l.get("url"));
							im.put("missing", false);
						}
						items.add(im);
						continue;
					}
					Form form = form(it);
					im.put("formName", form != null ? form.getName() : it.getFormName());
					im.put("formUuid", form != null ? form.getUuid() : it.getFormUuid());
					im.put("formId", form != null ? form.getFormId() : null);
					im.put("missing", form == null);
					if (form == null)
						missing++;
					items.add(im);
				}
				if (items.isEmpty())
					continue;
				sm.put("items", items);
				sections.add(sm);
			}
			if (d.isAllGeneralActionLinks()) {
				List<Map<String, Object>> items = new ArrayList<Map<String, Object>>();
				for (Map<String, Object> l : links.values()) {
					if (!FormWorkspaceDefinition.POINT_OVERALL.equals(l.get("point")) || used.contains(l.get("id")))
						continue;
					Map<String, Object> im = new LinkedHashMap<String, Object>();
					im.put("label", l.get("label"));
					im.put("link", true);
					im.put("url", l.get("url"));
					im.put("missing", false);
					im.put("hideHeader", "");
					im.put("details", "");
					items.add(im);
				}
				if (!items.isEmpty()) {
					Map<String, Object> sm = new LinkedHashMap<String, Object>();
					sm.put("key", "sga");
					sm.put("label", "General Actions");
					sm.put("menu", true);
					sm.put("items", items);
					sections.add(0, sm);
				}
			}
		}
		model.addAttribute("patientTab", patientTab);
		model.addAttribute("visitLocation", visitLocation(login));
		model.addAttribute("visitTypesJson", patient == null ? "[]" : visitTypesJson());
		model.addAttribute("sections", sections);
		model.addAttribute("missingForms", missing);
	}
	
	/**
	 * Workspaces the user may open at the login location: not retired, the user has the workspace's
	 * privilege, and the location (or a parent of it) is one of its locations when it has any.
	 * Workspaces limited to the location come first.
	 */
	public static List<FormWorkspace> available(Location login) {
		ensureGeneralForms();
		List<FormWorkspace> out = new ArrayList<FormWorkspace>();
		final List<String> here = new ArrayList<String>();
		for (Location l = login; l != null && here.size() < 20; l = l.getParentLocation())
			here.add(l.getUuid());
		for (FormWorkspace w : Context.getService(PatienthandoverService.class).getFormWorkspaces(false)) {
			if (w.getRequiredPrivilege() != null && !Context.hasPrivilege(w.getRequiredPrivilege()))
				continue;
			List<String> locations = w.getLocationUuidList();
			if (!locations.isEmpty() && Collections.disjoint(locations, here))
				continue;
			out.add(w);
		}
		Collections.sort(out, new Comparator<FormWorkspace>() {
			
			@Override
			public int compare(FormWorkspace a, FormWorkspace b) {
				int la = a.getLocationUuidList().isEmpty() ? 1 : 0;
				int lb = b.getLocationUuidList().isEmpty() ? 1 : 0;
				return la != lb ? la - lb : a.getName().compareToIgnoreCase(b.getName());
			}
		});
		return out;
	}
	
	/**
	 * Makes the General Forms workspace (forms of the dashboard's General Actions) the first time
	 * it is needed, whoever opens a patient: once made (even retired) it is left as the
	 * administrators change it.
	 */
	private static volatile boolean generalFormsChecked;
	
	public static void ensureGeneralForms() {
		if (generalFormsChecked)
			return;
		PatienthandoverService service = Context.getService(PatienthandoverService.class);
		boolean proxy = !Context.hasPrivilege(FormWorkspace.PRIVILEGE_MANAGE);
		try {
			if (proxy)
				Context.addProxyPrivilege(FormWorkspace.PRIVILEGE_MANAGE);
			service.ensureGeneralFormsWorkspace();
			generalFormsChecked = true;
		}
		catch (RuntimeException e) {
			org.apache.commons.logging.LogFactory.getLog(FormWorkspacePageController.class).warn(
			    "General Actions and Forms workspace could not be made: " + e.getMessage());
		}
		finally {
			if (proxy)
				Context.removeProxyPrivilege(FormWorkspace.PRIVILEGE_MANAGE);
		}
	}
	
	/**
	 * The login location or the first of its parents tagged "Visit Location" (where visits are
	 * made).
	 */
	static String visitLocation(Location login) {
		for (Location l = login; l != null; l = l.getParentLocation())
			if (l.hasTag("Visit Location"))
				return l.getUuid();
		return login == null ? "" : login.getUuid();
	}
	
	/**
	 * Visit types for the Start / Add Past Visit dialogs, the most used lately first: [{uuid,
	 * name}].
	 */
	static String visitTypesJson() {
		List<org.openmrs.VisitType> types = new ArrayList<org.openmrs.VisitType>(Context.getVisitService().getAllVisitTypes(
		    false));
		final Map<Integer, Integer> use = new java.util.HashMap<Integer, Integer>();
		try {
			for (List<Object> r : Context
			        .getAdministrationService()
			        .executeSQL(
			            "select visit_type_id, count(*) from visit where voided = 0 and date_started > now() - interval 90 day group by visit_type_id",
			            true))
				use.put(((Number) r.get(0)).intValue(), ((Number) r.get(1)).intValue());
		}
		catch (RuntimeException ignored) {}
		Collections.sort(types, new Comparator<org.openmrs.VisitType>() {
			
			@Override
			public int compare(org.openmrs.VisitType a, org.openmrs.VisitType b) {
				Integer ua = use.get(a.getVisitTypeId()), ub = use.get(b.getVisitTypeId());
				return (ub == null ? 0 : ub) - (ua == null ? 0 : ua);
			}
		});
		StringBuilder sb = new StringBuilder("[");
		for (org.openmrs.VisitType t : types) {
			if (sb.length() > 1)
				sb.append(',');
			sb.append("{\"uuid\":\"").append(t.getUuid()).append("\",\"name\":\"")
			        .append(t.getName().replace("\\", "").replace("\"", "'").replace("<", "")).append("\"}");
		}
		return sb.append(']').toString();
	}
	
	/** True when the workspace is marked to have its own General Actions link. */
	public static boolean inGeneralActions(FormWorkspace w) {
		try {
			return FormWorkspaceDefinition.parse(w.getDefinition()).isGeneralActions();
		}
		catch (IllegalArgumentException e) {
			return false;
		}
	}
	
	/** The form of a button: by uuid, else (workspace imported from another server) by name. */
	static Form form(FormWorkspaceDefinition.Item it) {
		Form f = it.getFormUuid().isEmpty() ? null : Context.getFormService().getFormByUuid(it.getFormUuid());
		if ((f == null || Boolean.TRUE.equals(f.getRetired())) && !it.getFormName().isEmpty()) {
			Form byName = null;
			for (Form candidate : Context.getFormService().getForms(it.getFormName(), false))
				if (candidate.getName().equalsIgnoreCase(it.getFormName()) && !Boolean.TRUE.equals(candidate.getRetired()))
					byName = byName == null || Boolean.TRUE.equals(candidate.getPublished()) ? candidate : byName;
			if (byName != null)
				f = byName;
		}
		return f == null || Boolean.TRUE.equals(f.getRetired()) ? null : f;
	}
	
	/**
	 * The visit the forms are saved in: the one in the address when it is the patient's, else the
	 * patient's active visit (at the login location's visit location first, then the latest).
	 */
	public static Visit visit(Patient patient, String ref, Location login) {
		if (ref != null && !ref.trim().isEmpty()) {
			String v = ref.trim();
			Visit visit = Context.getVisitService().getVisitByUuid(v);
			if (visit == null && v.matches("\\d{1,10}"))
				visit = Context.getVisitService().getVisit(Integer.valueOf(v));
			if (visit != null && visit.getPatient().equals(patient) && !Boolean.TRUE.equals(visit.getVoided()))
				return visit;
		}
		Visit best = null;
		for (Visit v : Context.getVisitService().getActiveVisitsByPatient(patient)) {
			boolean here = login != null && v.getLocation() != null
			        && (v.getLocation().equals(login) || v.getLocation().equals(login.getParentLocation()));
			boolean bestHere = best != null && login != null && best.getLocation() != null
			        && (best.getLocation().equals(login) || best.getLocation().equals(login.getParentLocation()));
			if (best == null || (here && !bestHere)
			        || (here == bestHere && v.getStartDatetime().after(best.getStartDatetime())))
				best = v;
		}
		return best;
	}
	
	static String identifier(Patient patient) {
		if (patient == null)
			return "";
		PatientIdentifier id = patient.getPatientIdentifier();
		return id == null ? "" : id.getIdentifier();
	}
}

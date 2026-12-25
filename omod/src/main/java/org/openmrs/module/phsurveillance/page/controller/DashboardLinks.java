package org.openmrs.module.phsurveillance.page.controller;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.apache.commons.logging.Log;
import org.apache.commons.logging.LogFactory;
import org.openmrs.Patient;
import org.openmrs.Visit;
import org.openmrs.api.context.Context;
import org.openmrs.module.appframework.context.AppContextModel;
import org.openmrs.module.appframework.domain.Extension;
import org.openmrs.module.appframework.service.AppFrameworkService;
import org.openmrs.module.appui.UiSessionContext;
import org.openmrs.module.phsurveillance.formworkspace.FormWorkspaceDefinition;
import org.openmrs.util.OpenmrsClassLoader;

/**
 * The patient dashboard's links (General Actions and Current Visit Actions) as the configuration
 * defines them, for Form Workspaces: links only (scripts such as Start visit need the dashboard,
 * forms are added as forms).
 */
public class DashboardLinks {
	
	private static final Log log = LogFactory.getLog(DashboardLinks.class);
	
	public static final String OVERALL = "patientDashboard.overallActions";
	
	public static final String VISIT = "patientDashboard.visitActions";
	
	// Workspace's own visit actions (the dashboard's are scripts that work only on the dashboard)
	public static final String START_VISIT = "phsurveillance.visit.start";
	
	public static final String PAST_VISIT = "phsurveillance.visit.past";
	
	public static final String END_VISIT = "phsurveillance.visit.end";
	
	static final String[][] VISIT_ACTIONS = {
	        { START_VISIT, FormWorkspaceDefinition.POINT_OVERALL, "Start Visit", "Task: coreapps.createVisit",
	                "no active visit, patient alive" },
	        { PAST_VISIT, FormWorkspaceDefinition.POINT_OVERALL, "Add Past Visit",
	                "Task: coreapps.createRetrospectiveVisit", "" },
	        { END_VISIT, FormWorkspaceDefinition.POINT_VISIT, "End Visit", "Task: coreapps.endVisit", "active visit" } };
	
	static boolean may(String privilege) {
		return Context.getUserService().getPrivilege(privilege) == null || Context.hasPrivilege(privilege);
	}
	
	/**
	 * The visit actions this user may use now for this patient: {id, point, label, url
	 * "#fw-visit-..."}.
	 */
	static List<Map<String, Object>> visitActions(Patient patient, Visit visit) {
		List<Map<String, Object>> out = new ArrayList<Map<String, Object>>();
		boolean active = visit != null && visit.getStopDatetime() == null;
		boolean dead = Boolean.TRUE.equals(patient.getDead());
		for (String[] a : VISIT_ACTIONS) {
			if (!may(a[3]))
				continue;
			if (START_VISIT.equals(a[0]) && (active || dead))
				continue;
			if (END_VISIT.equals(a[0]) && !active)
				continue;
			Map<String, Object> m = new LinkedHashMap<String, Object>();
			m.put("id", a[0]);
			m.put("point", a[1]);
			m.put("label", a[2]);
			m.put("url", "#fw-visit-" + a[0].substring(a[0].lastIndexOf('.') + 1));
			out.add(m);
		}
		return out;
	}
	
	static String pointId(String point) {
		return FormWorkspaceDefinition.POINT_VISIT.equals(point) ? VISIT : OVERALL;
	}
	
	static String pointName(String extensionPointId) {
		return VISIT.equals(extensionPointId) ? FormWorkspaceDefinition.POINT_VISIT : FormWorkspaceDefinition.POINT_OVERALL;
	}
	
	/** Link extensions only: not scripts, not forms, not the workspaces themselves. */
	static boolean usable(Extension e) {
		String url = e.getUrl();
		if (url == null || url.trim().isEmpty() || !"link".equalsIgnoreCase(e.getType() == null ? "link" : e.getType()))
			return false;
		if (url.contains("formWorkspace.page"))
			return false;
		// a form saved in the database is added as a form; a form opened from a configuration file
		// (definitionUiResource=file:..., as Registration and Vitals) can only be added as a link
		if (url.contains("htmlformentryui/htmlform/"))
			return fileOf(url) != null && !url.contains("formUuid=") && !url.contains("formId=");
		return !url.contains("formUuid=");
	}
	
	static final java.util.regex.Pattern FILE_RESOURCE = java.util.regex.Pattern
	        .compile("definitionUiResource=file:([^&#]+)");
	
	/** The configuration file a link opens its form from (definitionUiResource=file:...), or null. */
	static String fileOf(String url) {
		if (url == null)
			return null;
		java.util.regex.Matcher m = FILE_RESOURCE.matcher(url);
		if (!m.find())
			return null;
		try {
			return java.net.URLDecoder.decode(m.group(1), "UTF-8");
		}
		catch (java.io.UnsupportedEncodingException e) {
			return m.group(1);
		}
	}
	
	/** A file:... resource as htmlformentryui reads it: relative to the application data folder. */
	static java.io.File file(String resource) {
		java.io.File f = new java.io.File(resource);
		return f.isAbsolute() ? f : new java.io.File(org.openmrs.util.OpenmrsUtil.getApplicationDataDirectory(), resource);
	}
	
	/** "opens the form from X" or "X is missing", for the builder. */
	static String fileNote(String url) {
		String r = fileOf(url);
		if (r == null)
			return "";
		return file(r).isFile() ? "opens the form from the file " + r : "BROKEN: it opens the file " + r
		        + ", which is not on this server";
	}
	
	// ---- Where a form shows outside the workspaces ----
	
	// only the patient dashboard: other pages (Registration summary: Start Visit) open the same files
	// for other work, and must keep their buttons
	static final String[] FORM_POINTS = { OVERALL, VISIT };
	
	static final java.util.regex.Pattern ROOT_FORM_UUID = java.util.regex.Pattern
	        .compile("(?s)<htmlform\\b[^>]*\\bformUuid\\s*=\\s*[\"']([^\"']+)[\"']");
	
	/** True if the link opens this form (by uuid, by id, or from a file that holds it). */
	static boolean opens(Extension e, org.openmrs.Form form) {
		String url = e.getUrl();
		if (url == null || !"link".equalsIgnoreCase(e.getType() == null ? "link" : e.getType()))
			return false;
		if (url.contains("formUuid=" + form.getUuid()))
			return true;
		if (form.getFormId() != null && url.matches("(?s).*[?&]formId=" + form.getFormId() + "(?![0-9]).*"))
			return true;
		String r = fileOf(url);
		if (r != null) {
			java.io.File f = file(r);
			if (f.isFile() && f.length() < 20000000)
				try {
					String text = new String(java.nio.file.Files.readAllBytes(f.toPath()), "UTF-8");
					java.util.regex.Matcher m = ROOT_FORM_UUID.matcher(text);
					return m.find() && form.getUuid().equalsIgnoreCase(m.group(1).trim());
				}
				catch (java.io.IOException ex) {
					return false;
				}
		}
		return false;
	}
	
	static String pointLabel(String pointId) {
		return OVERALL.equals(pointId) ? "General Actions" : VISIT.equals(pointId) ? "Current Visit Actions" : pointId
		        .startsWith("registrationSummary") ? "Registration summary" : "Home page";
	}
	
	/**
	 * The dashboard links that open the form, shown or hidden: {id, label, place, shown}. Hiding
	 * uses the App Framework's own switch (Manage Apps), so nothing in the configuration files is
	 * changed and it can be undone.
	 */
	public static List<Map<String, Object>> placesOf(org.openmrs.Form form) {
		List<Map<String, Object>> out = new ArrayList<Map<String, Object>>();
		AppFrameworkService service = Context.getService(AppFrameworkService.class);
		java.util.Set<String> seen = new java.util.HashSet<String>();
		for (String pointId : FORM_POINTS) {
			java.util.Set<String> enabled = new java.util.HashSet<String>();
			for (Extension e : service.getAllEnabledExtensions(pointId))
				enabled.add(e.getId());
			for (Extension e : service.getAllExtensions(pointId)) {
				if (!seen.add(e.getId()) || !opens(e, form))
					continue;
				Map<String, Object> m = new LinkedHashMap<String, Object>();
				m.put("id", e.getId());
				m.put("label", label(e));
				m.put("place", pointLabel(pointId));
				m.put("shown", enabled.contains(e.getId()));
				out.add(m);
			}
		}
		return out;
	}
	
	/** Hides (or shows again) every dashboard link of the form; returns the links after. */
	public static List<Map<String, Object>> setShown(org.openmrs.Form form, boolean shown) {
		AppFrameworkService service = Context.getService(AppFrameworkService.class);
		for (Map<String, Object> m : placesOf(form))
			if (!Boolean.valueOf(shown).equals(m.get("shown"))) {
				if (shown)
					service.enableExtension((String) m.get("id"));
				else
					service.disableExtension((String) m.get("id"));
			}
		return placesOf(form);
	}
	
	static String label(Extension e) {
		String label = e.getLabel() == null ? e.getId() : e.getLabel();
		try {
			Locale locale = Context.getLocale();
			String text = Context.getMessageSourceService().getMessage(label, null, label, locale);
			return text == null || text.trim().isEmpty() ? label : text;
		}
		catch (RuntimeException ex) {
			return label;
		}
	}
	
	/** Every link the configuration has (for the builder), whoever may see it. */
	public static List<Map<String, Object>> choices() {
		List<Map<String, Object>> out = new ArrayList<Map<String, Object>>();
		for (String[] a : VISIT_ACTIONS) {
			Map<String, Object> m = new LinkedHashMap<String, Object>();
			m.put("id", a[0]);
			m.put("point", a[1]);
			m.put("label", a[2]);
			m.put("url", "");
			m.put("privilege", a[3]);
			m.put("require", a[4]);
			out.add(m);
		}
		AppFrameworkService service = Context.getService(AppFrameworkService.class);
		for (String pointId : new String[] { OVERALL, VISIT })
			for (Extension e : service.getAllEnabledExtensions(pointId)) {
				if (!usable(e))
					continue;
				Map<String, Object> m = new LinkedHashMap<String, Object>();
				m.put("id", e.getId());
				m.put("point", pointName(pointId));
				m.put("label", label(e));
				m.put("url", e.getUrl());
				m.put("privilege", e.getRequiredPrivilege() == null ? "" : e.getRequiredPrivilege());
				m.put("require", e.getRequire() == null ? "" : e.getRequire());
				m.put("note", fileNote(e.getUrl()));
				out.add(m);
			}
		return out;
	}
	
	/** Ids of every enabled link (a saved link missing from here no longer exists). */
	public static List<String> allIds() {
		List<String> ids = new ArrayList<String>();
		for (String[] a : VISIT_ACTIONS)
			ids.add(a[0]);
		AppFrameworkService service = Context.getService(AppFrameworkService.class);
		for (String pointId : new String[] { OVERALL, VISIT })
			for (Extension e : service.getAllEnabledExtensions(pointId))
				ids.add(e.getId());
		return ids;
	}
	
	/**
	 * The dashboard's context (patient, visit, ...) as coreapps builds it, for "require"
	 * expressions and addresses.
	 */
	static AppContextModel contextModel(UiSessionContext session, Patient patient, Visit visit) {
		try {
			Class<?> type = Class.forName("org.openmrs.module.coreapps.contextmodel.AppContextModelGenerator", true,
			    OpenmrsClassLoader.getInstance());
			List<?> beans = Context.getRegisteredComponents(type);
			if (!beans.isEmpty()) {
				Object generator = beans.get(0);
				if (visit != null) {
					Method m = type.getMethod("generateAppContextModel", UiSessionContext.class, Patient.class, Visit.class);
					return (AppContextModel) m.invoke(generator, session, patient, visit);
				}
				Method m = type.getMethod("generateAppContextModel", UiSessionContext.class, Patient.class);
				return (AppContextModel) m.invoke(generator, session, patient);
			}
		}
		catch (Exception e) {
			log.warn("Dashboard context not available, links shown without their conditions: " + e);
		}
		AppContextModel model = session.generateAppContextModel();
		Map<String, Object> p = new LinkedHashMap<String, Object>();
		p.put("uuid", patient.getUuid());
		p.put("patientId", patient.getPatientId());
		model.put("patient", p);
		model.put("patientId", patient.getUuid());
		if (visit != null) {
			Map<String, Object> v = new LinkedHashMap<String, Object>();
			v.put("uuid", visit.getUuid());
			v.put("id", visit.getVisitId());
			v.put("active", visit.getStopDatetime() == null);
			model.put("visit", v);
		}
		return model;
	}
	
	/**
	 * The links this user may use for this patient (and visit), in dashboard order, by extension
	 * id: {id, point, label, url (ready to open)}.
	 */
	public static Map<String, Map<String, Object>> forPatient(UiSessionContext session, Patient patient, Visit visit,
	        String contextPath) {
		Map<String, Map<String, Object>> out = new LinkedHashMap<String, Map<String, Object>>();
		AppFrameworkService service = Context.getService(AppFrameworkService.class);
		AppContextModel model = contextModel(session, patient, visit);
		for (String pointId : new String[] { OVERALL, VISIT }) {
			List<Extension> list;
			try {
				list = service.getExtensionsForCurrentUser(pointId, model);
			}
			catch (RuntimeException e) {
				log.warn("Dashboard links of " + pointId + " could not be checked: " + e);
				list = service.getExtensionsForCurrentUser(pointId);
			}
			for (Extension e : list) {
				if (!usable(e) || out.containsKey(e.getId()))
					continue;
				String url;
				try {
					url = e.url(contextPath, model);
				}
				catch (RuntimeException ex) {
					url = contextPath + "/" + e.getUrl().replace("{{patient.uuid}}", patient.getUuid());
				}
				if (url == null || url.contains("{{"))
					continue;
				Map<String, Object> m = new LinkedHashMap<String, Object>();
				m.put("id", e.getId());
				m.put("point", pointName(pointId));
				m.put("label", label(e));
				m.put("url", url);
				out.put(e.getId(), m);
			}
		}
		for (Map<String, Object> m : visitActions(patient, visit))
			out.put((String) m.get("id"), m);
		return out;
	}
}

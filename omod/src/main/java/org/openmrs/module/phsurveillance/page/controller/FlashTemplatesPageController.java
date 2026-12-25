package org.openmrs.module.phsurveillance.page.controller;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import javax.servlet.http.HttpServletRequest;

import org.openmrs.GlobalProperty;
import org.openmrs.api.AdministrationService;
import org.openmrs.api.context.Context;
import org.openmrs.module.phsurveillance.PatienthandoverConfig;
import org.openmrs.module.phsurveillance.api.PatienthandoverService;
import org.openmrs.module.phsurveillance.flash.FlashReportTemplates;
import org.openmrs.module.phsurveillance.flash.FlashTemplateConfig;
import org.openmrs.ui.framework.annotation.SpringBean;
import org.openmrs.ui.framework.page.PageModel;
import org.openmrs.ui.framework.session.Session;
import org.openmrs.util.PrivilegeConstants;

/**
 * Flash Report Templates (administrators): the hospital's list of flash report terms, and which
 * services and units (sub-services) collect which terms. Wards only choose their service. Terms and
 * services are retired, never deleted, so saved reports keep their meaning. Every change is written
 * to the audit log.
 */
public class FlashTemplatesPageController {
	
	static final String MESSAGE = "phsurveillance.flashTemplates.message";
	
	static final String ERROR = "phsurveillance.flashTemplates.error";
	
	/** Request attribute: wards taken from other services by the last saveService, for the message. */
	static final String MOVED = "phsurveillance.flashTemplates.moved";
	
	static final List<String> TABS = Arrays.asList("services", "wards", "terms", "share");
	
	public void get(PageModel model, Session session, HttpServletRequest request, @SpringBean PatienthandoverService service) {
		Context.requirePrivilege(PatienthandoverConfig.PRIVILEGE_ADMINISTER);
		FlashReportTemplates.reload();
		FlashTemplateConfig config = FlashReportTemplates.config();
		String tab = TABS.contains(request.getParameter("tab")) ? request.getParameter("tab") : "services";
		String code = request.getParameter("service");
		String parent = blank(request.getParameter("parent"));
		
		FlashTemplateConfig.ServiceDef selected = null;
		boolean creating = "new".equals(code);
		if (creating) {
			selected = new FlashTemplateConfig.ServiceDef();
			selected.parent = parent != null && config.service(parent) != null && config.service(parent).parent == null ? parent
			        : null;
		} else if (code != null)
			selected = config.service(code);
		if (selected == null && !creating && !config.services.isEmpty())
			selected = config.services.get(0);
		
		// Top-level services, each followed by its units, in template order.
		List<FlashTemplateConfig.ServiceDef> tops = new ArrayList<FlashTemplateConfig.ServiceDef>();
		Map<String, List<FlashTemplateConfig.ServiceDef>> units = new LinkedHashMap<String, List<FlashTemplateConfig.ServiceDef>>();
		for (FlashTemplateConfig.ServiceDef s : config.services)
			if (s.parent == null) {
				tops.add(s);
				units.put(s.code, config.children(s.code));
			}
		
		List<FlashTemplateConfig.Term> sortedTerms = new ArrayList<FlashTemplateConfig.Term>(config.terms);
		Collections.sort(sortedTerms, new Comparator<FlashTemplateConfig.Term>() {
			
			public int compare(FlashTemplateConfig.Term a, FlashTemplateConfig.Term b) {
				return a.label.compareToIgnoreCase(b.label);
			}
		});
		Map<String, String> usedBy = new LinkedHashMap<String, String>();
		for (FlashTemplateConfig.Term t : config.terms) {
			StringBuilder names = new StringBuilder();
			for (FlashTemplateConfig.ServiceDef s : config.usedBy(t.key))
				names.append(names.length() == 0 ? "" : ", ").append(fullLabel(config, s));
			usedBy.put(t.key, names.toString());
		}
		
		model.addAttribute("tab", tab);
		model.addAttribute("config", config);
		model.addAttribute("tops", tops);
		model.addAttribute("units", units);
		model.addAttribute("selected", selected);
		model.addAttribute("creating", creating);
		model.addAttribute("selectedHasUnits", selected != null && selected.code != null
		        && !config.children(selected.code).isEmpty());
		model.addAttribute("sortedTerms", sortedTerms);
		model.addAttribute("usedBy", usedBy);
		model.addAttribute("termsJson", termsJson(config));
		model.addAttribute("json", config.toJson());
		model.addAttribute("builtIn", currentSetting().trim().isEmpty());
		model.addAttribute("version", version());
		model.addAttribute("locationNames", locationNames(config));
		org.openmrs.Location facility = facility();
		model.addAttribute("facility", facility);
		model.addAttribute("wardRows", "wards".equals(tab) ? wardRows(facility, service) : null);
		model.addAttribute("serviceChoices", serviceChoices(config));
		model.addAttribute("locationChoices", "services".equals(tab) ? locationChoices(config, facility) : null);
		Map<String, String> linkedNames = new LinkedHashMap<String, String>();
		if (selected != null)
			for (String uuid : selected.locations) {
				org.openmrs.Location l = Context.getLocationService().getLocationByUuid(uuid);
				if (l != null)
					linkedNames.put(uuid, l.getName());
			}
		model.addAttribute("linkedNames", linkedNames);
		List<String> unlinked = new ArrayList<String>();
		for (FlashTemplateConfig.ServiceDef s : config.services)
			if (!s.retired && s.locations.isEmpty())
				unlinked.add(fullLabel(config, s));
		model.addAttribute("unlinked", unlinked);
		model.addAttribute("message", take(session, MESSAGE));
		model.addAttribute("error", take(session, ERROR));
	}
	
	public String post(HttpServletRequest request, Session session, @SpringBean PatienthandoverService service) {
		Context.requirePrivilege(PatienthandoverConfig.PRIVILEGE_ADMINISTER);
		String action = request.getParameter("action");
		String tab = TABS.contains(request.getParameter("tab")) ? request.getParameter("tab") : "services";
		// After an error, go back to the same form (the "new" form when creating).
		String back = blank(request.getParameter("code")) != null ? "service=" + urlEncode(request.getParameter("code"))
		        : "saveService".equals(action) ? "service=new&parent=" + urlEncode(request.getParameter("parent")) : "";
		try {
			if (!version().equals(request.getParameter("version")))
				throw new IllegalArgumentException("Someone else changed the templates while this page was open. "
				        + "Your change was not saved: look at the page again and redo it.");
			FlashTemplateConfig config = FlashReportTemplates.config();
			if ("saveService".equals(action)) {
				String code = saveService(config, request);
				save(config, "Service " + fullLabel(config, config.service(code)) + " saved", service);
				String moved = (String) request.getAttribute(MOVED);
				session.setAttribute(MESSAGE, fullLabel(config, config.service(code)) + " saved."
				        + (moved == null ? "" : " Moved to it: " + moved + "."));
				back = "service=" + urlEncode(code);
			} else if ("saveTerms".equals(action)) {
				int changed = saveTerms(config, request);
				save(config, changed + " term(s) changed", service);
				session.setAttribute(MESSAGE, changed == 0 ? "Nothing changed." : changed + " term(s) saved.");
			} else if ("addTerm".equals(action)) {
				FlashTemplateConfig.Term t = addTerm(config, request.getParameter("label"), request.getParameter("type"));
				save(config, "Term " + t.label + " (" + t.key + ") added", service);
				session.setAttribute(MESSAGE, "Term \"" + t.label + "\" added. Put it on a service's form from Services.");
			} else if ("import".equals(action)) {
				String text = request.getParameter("json");
				if (text == null || text.trim().isEmpty())
					throw new IllegalArgumentException("Paste the templates text first.");
				FlashTemplateConfig imported = FlashTemplateConfig.fromJson(text);
				keepUsedKeys(config, imported);
				save(imported, "Templates imported (" + imported.terms.size() + " terms, " + imported.services.size()
				        + " services)", service);
				session.setAttribute(MESSAGE, "Templates imported: " + imported.terms.size() + " terms, "
				        + imported.services.size() + " services and units.");
			} else if ("saveAssignments".equals(action)) {
				int changed = saveAssignments(config, request);
				save(config, changed + " location assignment(s) changed", service);
				session.setAttribute(MESSAGE, changed == 0 ? "Nothing changed." : changed
				        + " location(s) saved. Their next flash report opens with the chosen service.");
			} else if ("restore".equals(action)) {
				FlashTemplateConfig builtIn = FlashReportTemplates.builtInConfig();
				keepUsedKeys(config, builtIn);
				save(builtIn, "Built-in templates restored", service);
				session.setAttribute(MESSAGE, "The built-in templates are in use again.");
			} else
				throw new IllegalArgumentException("Unknown action.");
		}
		catch (IllegalArgumentException e) {
			session.setAttribute(ERROR, e.getMessage());
		}
		return "redirect:phsurveillance/flashTemplates.page?tab=" + tab + "&" + back;
	}
	
	// ---------------------------------------------------------------- changes
	
	/** Creates or updates the service of the form; returns its code. */
	static String saveService(FlashTemplateConfig config, HttpServletRequest request) {
		String code = blank(request.getParameter("code"));
		String label = blank(request.getParameter("label"));
		if (label == null)
			throw new IllegalArgumentException("Give the service a name.");
		FlashTemplateConfig.ServiceDef s = code == null ? null : config.service(code);
		if (code != null && s == null)
			throw new IllegalArgumentException("That service no longer exists.");
		for (FlashTemplateConfig.ServiceDef other : config.services)
			if (other != s && other.label.equalsIgnoreCase(label)
			        && equal(other.parent, blank(request.getParameter("parent"))))
				throw new IllegalArgumentException("There is already a \"" + label + "\" there.");
		if (s == null) {
			s = new FlashTemplateConfig.ServiceDef();
			s.code = FlashTemplateConfig.makeKey(
			    (blank(request.getParameter("parent")) == null ? "" : request.getParameter("parent") + " ") + label,
			    config.serviceCodes(), true);
			insert(config, s, blank(request.getParameter("parent")));
		}
		s.label = label;
		String parent = blank(request.getParameter("parent"));
		if (parent != null && !config.children(s.code).isEmpty())
			throw new IllegalArgumentException(label + " has units of its own, so it cannot become a unit.");
		if (parent != null && parent.equals(s.code))
			throw new IllegalArgumentException("A service cannot be a unit of itself.");
		if (!equal(parent, s.parent)) {
			config.services.remove(s);
			insert(config, s, parent);
		}
		s.parent = parent;
		s.retired = request.getParameter("retired") != null;
		linkLocations(config, s, request);
		s.hints.clear();
		String hints = request.getParameter("hints");
		if (hints != null)
			for (String h : hints.split(","))
				if (!h.trim().isEmpty())
					s.hints.add(h.trim().toLowerCase());
		
		s.fields.clear();
		String[] keys = request.getParameterValues("field_key");
		String[] labels = request.getParameterValues("field_label");
		if (keys != null)
			for (int i = 0; i < keys.length; i++) {
				String wording = labels != null && i < labels.length ? labels[i] : null;
				FlashTemplateConfig.Term term = config.term(keys[i]);
				if (term != null && wording != null && wording.trim().equals(term.label))
					wording = null;
				s.fields.add(new FlashTemplateConfig.FieldRef(keys[i], wording));
			}
		String newTerm = blank(request.getParameter("newTermLabel"));
		if (newTerm != null) {
			FlashTemplateConfig.Term existing = null;
			for (FlashTemplateConfig.Term t : config.terms)
				if (t.label.equalsIgnoreCase(newTerm))
					existing = t;
			FlashTemplateConfig.Term t = existing != null ? existing : addTerm(config, newTerm,
			    request.getParameter("newTermType"));
			if (t.retired)
				throw new IllegalArgumentException("\"" + t.label + "\" is a retired term: bring it back on Terms first.");
			boolean onForm = false;
			for (FlashTemplateConfig.FieldRef f : s.fields)
				onForm |= f.key.equals(t.key);
			if (!onForm)
				s.fields.add(new FlashTemplateConfig.FieldRef(t.key, null));
		}
		return s.code;
	}
	
	/** Puts a service at the end of its group: after its parent's last unit, or at the end. */
	private static void insert(FlashTemplateConfig config, FlashTemplateConfig.ServiceDef s, String parent) {
		if (parent == null) {
			config.services.add(s);
			return;
		}
		int at = -1;
		for (int i = 0; i < config.services.size(); i++) {
			FlashTemplateConfig.ServiceDef other = config.services.get(i);
			if (other.code.equals(parent) || parent.equals(other.parent))
				at = i;
		}
		if (at < 0)
			throw new IllegalArgumentException("The service " + parent + " does not exist.");
		config.services.add(at + 1, s);
	}
	
	static FlashTemplateConfig.Term addTerm(FlashTemplateConfig config, String label, String type) {
		label = blank(label);
		if (label == null)
			throw new IllegalArgumentException("Give the term a name.");
		for (FlashTemplateConfig.Term t : config.terms)
			if (t.label.equalsIgnoreCase(label))
				throw new IllegalArgumentException("The term \"" + t.label + "\" already exists.");
		FlashTemplateConfig.Term t = new FlashTemplateConfig.Term();
		t.key = FlashTemplateConfig.makeKey(label, config.termKeys(), false);
		t.label = label;
		t.type = FlashTemplateConfig.TEXT.equals(type) ? FlashTemplateConfig.TEXT : FlashTemplateConfig.NUMBER;
		config.terms.add(t);
		return t;
	}
	
	/** Names and retired flags from the Terms table; returns how many terms changed. */
	static int saveTerms(FlashTemplateConfig config, HttpServletRequest request) {
		String[] keys = request.getParameterValues("term_key");
		String[] labels = request.getParameterValues("term_label");
		List<String> retired = request.getParameterValues("term_retired") == null ? new ArrayList<String>() : Arrays
		        .asList(request.getParameterValues("term_retired"));
		int changed = 0;
		if (keys == null)
			return 0;
		for (int i = 0; i < keys.length; i++) {
			FlashTemplateConfig.Term t = config.term(keys[i]);
			if (t == null)
				continue;
			String label = labels != null && i < labels.length ? blank(labels[i]) : null;
			boolean isRetired = retired.contains(t.key);
			if ((label != null && !label.equals(t.label)) || isRetired != t.retired)
				changed++;
			if (label != null)
				t.label = label;
			t.retired = isRetired;
		}
		return changed;
	}
	
	/**
	 * Keys and codes stay meaningful: an imported or restored set must still have every term key
	 * and service code that the current templates have, retired if they are not wanted any more.
	 */
	static void keepUsedKeys(FlashTemplateConfig current, FlashTemplateConfig replacement) {
		// This hospital's ward assignments stay with the same service code (other servers' UUIDs mean nothing here).
		for (FlashTemplateConfig.ServiceDef s : replacement.services)
			s.locations.clear();
		for (FlashTemplateConfig.ServiceDef s : current.services) {
			FlashTemplateConfig.ServiceDef same = replacement.service(s.code);
			if (same != null)
				same.locations.addAll(s.locations);
		}
		for (FlashTemplateConfig.Term t : current.terms)
			if (replacement.term(t.key) == null) {
				FlashTemplateConfig.Term kept = new FlashTemplateConfig.Term();
				kept.key = t.key;
				kept.label = t.label;
				kept.type = t.type;
				kept.retired = true;
				replacement.terms.add(kept);
			}
		for (FlashTemplateConfig.ServiceDef s : current.services)
			if (replacement.service(s.code) == null) {
				FlashTemplateConfig.ServiceDef kept = new FlashTemplateConfig.ServiceDef();
				kept.code = s.code;
				kept.label = s.label;
				kept.parent = s.parent != null && replacement.service(s.parent) != null ? s.parent : null;
				kept.retired = true;
				kept.fields.addAll(s.fields);
				replacement.services.add(kept);
			}
	}
	
	/** Validates and stores the templates, puts them in use and writes the audit log. */
	static void save(FlashTemplateConfig config, String what, PatienthandoverService service) {
		config.validate();
		String text = config.toJson();
		String[] privileges = { PrivilegeConstants.GET_GLOBAL_PROPERTIES, PrivilegeConstants.MANAGE_GLOBAL_PROPERTIES };
		for (String p : privileges)
			Context.addProxyPrivilege(p);
		try {
			AdministrationService admin = Context.getAdministrationService();
			GlobalProperty gp = admin.getGlobalPropertyObject(FlashReportTemplates.GP_TEMPLATES);
			if (gp == null)
				gp = new GlobalProperty(FlashReportTemplates.GP_TEMPLATES, text,
				        "Flash report templates (terms, services and units), edited on Flash Report Templates. "
				                + "Empty: the built-in templates.");
			else
				gp.setPropertyValue(text);
			admin.saveGlobalProperty(gp);
		}
		finally {
			for (String p : privileges)
				Context.removeProxyPrivilege(p);
		}
		FlashReportTemplates.use(text);
		PatientHandoverAuditSupport.record(service, "FLASH_TEMPLATES_CHANGED", "flashTemplates", null, null, true, what);
	}
	
	// ---------------------------------------------------------------- locations
	
	/**
	 * Assignments from the Wards table: one select per location ({@code assign_<location uuid>}),
	 * empty for none. Only locations on the form change; others keep their assignment. Returns the
	 * number of locations whose assignment changed.
	 */
	static int saveAssignments(FlashTemplateConfig config, HttpServletRequest request) {
		List<FlashTemplateConfig.ServiceDef> linkedBefore = new ArrayList<FlashTemplateConfig.ServiceDef>();
		for (FlashTemplateConfig.ServiceDef s : config.services)
			if (!s.locations.isEmpty())
				linkedBefore.add(s);
		int changed = assign(config, request);
		// Every service must keep at least one ward: refuse a change that leaves one without.
		for (FlashTemplateConfig.ServiceDef s : linkedBefore)
			if (!s.retired && s.locations.isEmpty())
				throw new IllegalArgumentException(fullLabel(config, s)
				        + " would have no ward left. Give it another ward first, or retire it. Nothing was saved.");
		return changed;
	}
	
	private static int assign(FlashTemplateConfig config, HttpServletRequest request) {
		int changed = 0;
		for (Map.Entry<String, String[]> e : request.getParameterMap().entrySet()) {
			if (!e.getKey().startsWith("assign_") || e.getValue() == null || e.getValue().length == 0)
				continue;
			String uuid = e.getKey().substring("assign_".length());
			String code = blank(e.getValue()[0]);
			String before = null;
			for (FlashTemplateConfig.ServiceDef s : config.services)
				if (s.locations.contains(uuid))
					before = s.code;
			if (equal(before, code))
				continue;
			if (code != null && config.service(code) == null)
				throw new IllegalArgumentException("Unknown service " + code + ".");
			for (FlashTemplateConfig.ServiceDef s : config.services)
				s.locations.remove(uuid);
			if (code != null)
				config.service(code).locations.add(uuid);
			changed++;
		}
		return changed;
	}
	
	/**
	 * The wards (locations) of the service from its form ({@code location_uuid}). Every service in
	 * use must be linked to at least one location. A location taken from another service is moved
	 * (a location reports as one service only); the moved names are left in the request for the
	 * message.
	 */
	static void linkLocations(FlashTemplateConfig config, FlashTemplateConfig.ServiceDef s, HttpServletRequest request) {
		String[] uuids = request.getParameterValues("location_uuid");
		List<String> chosen = new ArrayList<String>();
		org.openmrs.Location facility = facility();
		if (uuids != null)
			for (String uuid : uuids) {
				if (blank(uuid) == null || chosen.contains(uuid.trim()))
					continue;
				org.openmrs.Location l = Context.getLocationService().getLocationByUuid(uuid.trim());
				if (l == null)
					continue;
				// Only wards of the facility (parent = the facility); links made earlier are kept.
				boolean ward = facility != null && l.getParentLocation() != null
				        && facility.getLocationId().equals(l.getParentLocation().getLocationId());
				if (!ward && !s.locations.contains(l.getUuid()))
					throw new IllegalArgumentException(l.getName() + " is not a ward of "
					        + (facility == null ? "your facility" : facility.getName()) + ".");
				chosen.add(l.getUuid());
			}
		if (chosen.isEmpty() && request.getParameter("retired") == null)
			throw new IllegalArgumentException("Link " + s.label
			        + " to at least one ward (location): choose it under \"Wards (locations)\".");
		StringBuilder moved = new StringBuilder();
		for (FlashTemplateConfig.ServiceDef other : config.services)
			if (other != s)
				for (String uuid : chosen)
					if (other.locations.remove(uuid))
						moved.append(moved.length() == 0 ? "" : ", ")
						        .append(Context.getLocationService().getLocationByUuid(uuid).getName()).append(" (was ")
						        .append(fullLabel(config, other)).append(')');
		s.locations.clear();
		s.locations.addAll(chosen);
		if (moved.length() > 0)
			request.setAttribute(MOVED, moved.toString());
	}
	
	/**
	 * The facility: the top location above the login location (the same rule as the laboratory
	 * reports). Null without a login location.
	 */
	static org.openmrs.Location facility() {
		org.openmrs.Location l = Context.getUserContext() == null ? null : Context.getUserContext().getLocation();
		while (l != null && l.getParentLocation() != null)
			l = l.getParentLocation();
		return l;
	}
	
	/** The wards of the facility: its own locations whose parent is the facility, by name. */
	static List<org.openmrs.Location> wards(org.openmrs.Location facility) {
		List<org.openmrs.Location> wards = new ArrayList<org.openmrs.Location>();
		if (facility != null && facility.getChildLocations() != null)
			for (org.openmrs.Location child : facility.getChildLocations())
				if (!child.isRetired())
					wards.add(child);
		return byName(wards);
	}
	
	/** {uuid, ward name, service it is linked to now or ""} of the facility's wards. */
	static List<String[]> locationChoices(FlashTemplateConfig config, org.openmrs.Location facility) {
		List<String[]> choices = new ArrayList<String[]>();
		for (org.openmrs.Location l : wards(facility)) {
			String linked = "";
			for (FlashTemplateConfig.ServiceDef s : config.services)
				if (s.locations.contains(l.getUuid()))
					linked = fullLabel(config, s);
			choices.add(new String[] { l.getUuid(), l.getName(), linked });
		}
		return choices;
	}
	
	/** The facility's wards with their assignment and the service each gets now. */
	static List<Map<String, Object>> wardRows(org.openmrs.Location facility, PatienthandoverService service) {
		List<Map<String, Object>> rows = new ArrayList<Map<String, Object>>();
		for (org.openmrs.Location l : wards(facility)) {
			Map<String, Object> row = new LinkedHashMap<String, Object>();
			row.put("uuid", l.getUuid());
			row.put("name", l.getName());
			row.put("depth", 0);
			row.put("assigned", FlashReportTemplates.assignedService(l.getUuid()));
			String[] decided = FlashReportSupport.decide(l, service);
			row.put("uses", decided[0] == null ? "-" : FlashReportTemplates.label(decided[0]));
			row.put("how", decided[1]);
			row.put("guessed", decided[1].startsWith("Guessed") || decided[1].startsWith("Not set"));
			rows.add(row);
		}
		return rows;
	}
	
	private static List<org.openmrs.Location> byName(List<org.openmrs.Location> locations) {
		List<org.openmrs.Location> sorted = new ArrayList<org.openmrs.Location>(locations);
		Collections.sort(sorted, new Comparator<org.openmrs.Location>() {
			
			public int compare(org.openmrs.Location a, org.openmrs.Location b) {
				return String.valueOf(a.getName()).compareToIgnoreCase(String.valueOf(b.getName()));
			}
		});
		return sorted;
	}
	
	/** Names of the locations assigned to each service: code -> names (unknown UUIDs left out). */
	static Map<String, List<String>> locationNames(FlashTemplateConfig config) {
		Map<String, List<String>> names = new LinkedHashMap<String, List<String>>();
		for (FlashTemplateConfig.ServiceDef s : config.services) {
			List<String> list = new ArrayList<String>();
			for (String uuid : s.locations) {
				org.openmrs.Location l = Context.getLocationService().getLocationByUuid(uuid);
				if (l != null)
					list.add(l.getName());
			}
			names.put(s.code, list);
		}
		return names;
	}
	
	/** {code, label} of the services and units wards can be assigned to, in template order. */
	static List<String[]> serviceChoices(FlashTemplateConfig config) {
		List<String[]> choices = new ArrayList<String[]>();
		for (FlashTemplateConfig.ServiceDef s : config.services)
			if (s.parent == null && !s.retired) {
				choices.add(new String[] { s.code, s.label });
				for (FlashTemplateConfig.ServiceDef u : config.children(s.code))
					if (!u.retired)
						choices.add(new String[] { u.code, s.label + " - " + u.label });
			}
		return choices;
	}
	
	// ---------------------------------------------------------------- helpers
	
	/** The stored setting as it is now (not the cached copy). */
	private static String currentSetting() {
		Context.addProxyPrivilege(PrivilegeConstants.GET_GLOBAL_PROPERTIES);
		try {
			String value = Context.getAdministrationService().getGlobalProperty(FlashReportTemplates.GP_TEMPLATES, "");
			return value == null ? "" : value;
		}
		finally {
			Context.removeProxyPrivilege(PrivilegeConstants.GET_GLOBAL_PROPERTIES);
		}
	}
	
	/** Fingerprint of the stored templates, to refuse a save over someone else's change. */
	static String version() {
		return Integer.toHexString(currentSetting().hashCode());
	}
	
	static String fullLabel(FlashTemplateConfig config, FlashTemplateConfig.ServiceDef s) {
		if (s == null)
			return "";
		FlashTemplateConfig.ServiceDef parent = s.parent == null ? null : config.service(s.parent);
		return parent == null ? s.label : parent.label + " - " + s.label;
	}
	
	/** Terms for the page script: key -> {label, type, retired}. */
	private static String termsJson(FlashTemplateConfig config) {
		StringBuilder out = new StringBuilder("{");
		for (FlashTemplateConfig.Term t : config.terms) {
			if (out.length() > 1)
				out.append(',');
			out.append(FlashReportTemplates.json(t.key)).append(":{\"label\":").append(FlashReportTemplates.json(t.label))
			        .append(",\"type\":").append(FlashReportTemplates.json(t.type)).append(",\"retired\":")
			        .append(t.retired).append('}');
		}
		return out.append('}').toString();
	}
	
	private static boolean equal(String a, String b) {
		return a == null ? b == null : a.equals(b);
	}
	
	private static String blank(String value) {
		return value == null || value.trim().isEmpty() ? null : value.trim();
	}
	
	private static String urlEncode(String value) {
		try {
			return value == null ? "" : java.net.URLEncoder.encode(value, "UTF-8");
		}
		catch (java.io.UnsupportedEncodingException e) {
			return "";
		}
	}
	
	private static String take(Session session, String name) {
		String value = session.getAttribute(name, String.class);
		if (value != null)
			session.setAttribute(name, null);
		return value;
	}
}

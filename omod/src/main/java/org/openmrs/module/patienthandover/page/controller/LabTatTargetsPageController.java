package org.openmrs.module.patienthandover.page.controller;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Enumeration;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import javax.servlet.http.HttpServletRequest;

import org.openmrs.Concept;
import org.openmrs.GlobalProperty;
import org.openmrs.api.AdministrationService;
import org.openmrs.api.context.Context;
import org.openmrs.module.patienthandover.PatienthandoverConfig;
import org.openmrs.module.patienthandover.api.PatienthandoverService;
import org.openmrs.module.patienthandover.lab.LabReports;
import org.openmrs.ui.framework.annotation.SpringBean;
import org.openmrs.ui.framework.page.PageModel;
import org.openmrs.ui.framework.session.Session;
import org.openmrs.util.PrivilegeConstants;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * Laboratory TAT target per test (lab code to result), stored in the patienthandover.lab.tatTargets
 * setting (hours). Targets may be entered in minutes or hours. Lists the tests ordered in the last
 * year plus any test that already has a target, searchable and paged; any other test can be added
 * by name or concept id.
 */
public class LabTatTargetsPageController {
	
	static final String MESSAGE = "labTatTargetsMessage";
	
	static final String ERROR = "labTatTargetsError";
	
	/** Longest target accepted, in hours (30 days). */
	static final double MAX_HOURS = 720;
	
	static final int PAGE_SIZE = 15;
	
	public void get(@RequestParam(value = "q", required = false) String q,
	        @RequestParam(value = "show", defaultValue = "all") String show,
	        @RequestParam(value = "page", defaultValue = "1") int page, PageModel model,
	        @SpringBean PatienthandoverService service) {
		Context.requirePrivilege(PatienthandoverConfig.PRIVILEGE_VIEW_REPORTS);
		LabReports.Options options = current();
		Calendar since = Calendar.getInstance();
		since.add(Calendar.YEAR, -1);
		Map<Integer, Integer> ordered = service.getOrderedLabTests(since.getTime());
		
		String query = trim(q) == null ? null : trim(q).toLowerCase(Locale.ENGLISH);
		boolean ownOnly = "own".equals(show);
		Set<Integer> ids = new LinkedHashSet<Integer>(ordered.keySet());
		ids.addAll(options.targets.keySet());
		List<Map<String, Object>> rows = new ArrayList<Map<String, Object>>();
		for (Integer id : ids) {
			Double target = options.targets.get(id);
			if (ownOnly && target == null)
				continue;
			Concept concept = Context.getConceptService().getConcept(id);
			String name = concept == null ? "Unknown test #" + id : name(concept);
			if (query != null && !name.toLowerCase(Locale.ENGLISH).contains(query) && !String.valueOf(id).equals(query))
				continue;
			Map<String, Object> row = new LinkedHashMap<String, Object>();
			row.put("id", id);
			row.put("name", name);
			row.put("missing", concept == null);
			row.put("orders", ordered.containsKey(id) ? ordered.get(id) : 0);
			String[] input = target == null ? new String[] { "", options.defaultTargetHours < 1 ? "min" : "h" } : LabReports
			        .targetInput(target);
			row.put("value", input[0]);
			row.put("unit", input[1]);
			row.put("own", target != null);
			row.put("targetText", LabReports.duration(target == null ? options.defaultTargetHours : target));
			rows.add(row);
		}
		model.addAttribute("rows", PaginationSupport.list(rows, page, model, "tat", PAGE_SIZE));
		String[] def = LabReports.targetInput(options.defaultTargetHours);
		model.addAttribute("defaultValue", def[0]);
		model.addAttribute("defaultUnit", def[1]);
		model.addAttribute("defaultText", LabReports.duration(options.defaultTargetHours));
		model.addAttribute("ownTargets", options.targets.size());
		model.addAttribute("testCount", ids.size());
		model.addAttribute("q", q == null ? "" : q.trim());
		model.addAttribute("show", ownOnly ? "own" : "all");
		model.addAttribute("canManage", Context.hasPrivilege(PatienthandoverConfig.PRIVILEGE_MANAGE));
	}
	
	public String post(HttpServletRequest request, Session session) {
		Context.requirePrivilege(PatienthandoverConfig.PRIVILEGE_MANAGE);
		try {
			LabReports.Options options = current();
			// the TAT report's form has no default field: keep the current default
			double defaultHours = request.getParameter("defaultValue") == null ? options.defaultTargetHours : hours(
			    request.getParameter("defaultValue"), request.getParameter("defaultUnit"), "Default target");
			if (Double.isNaN(defaultHours))
				throw new IllegalArgumentException("Default target is required.");
			Map<Integer, Double> targets = new LinkedHashMap<Integer, Double>(options.targets);
			Enumeration<?> names = request.getParameterNames();
			while (names.hasMoreElements()) {
				String name = String.valueOf(names.nextElement());
				if (!name.startsWith("target_"))
					continue;
				Integer id = Integer.valueOf(name.substring("target_".length()));
				double h = hours(request.getParameter(name), request.getParameter("unit_" + id), "Target of test #" + id);
				if (Double.isNaN(h))
					targets.remove(id); // blank: back to the default
				else
					targets.put(id, h);
			}
			
			String added = null;
			String addTest = trim(request.getParameter("addTest"));
			if (addTest != null) {
				Concept concept = find(addTest);
				if (concept == null)
					throw new IllegalArgumentException("No test found with the name or concept id \"" + addTest + "\".");
				double h = hours(request.getParameter("addValue"), request.getParameter("addUnit"), "Target of "
				        + name(concept));
				if (Double.isNaN(h))
					throw new IllegalArgumentException("Enter the target for " + name(concept) + ".");
				targets.put(concept.getConceptId(), h);
				added = name(concept);
			}
			save(LabReportSupport.writeTargets(defaultHours, targets));
			session.setAttribute(MESSAGE, "TAT targets saved" + (added == null ? "" : "; " + added + " added") + ".");
		}
		catch (IllegalArgumentException e) {
			session.setAttribute(ERROR, e.getMessage());
		}
		return "redirect:patienthandover/" + returnTo(request.getParameter("returnQuery"));
	}
	
	/** Back to the page and filter the form was sent from. */
	static String returnTo(String query) {
		if (query != null && query.matches("[A-Za-z0-9=&%._+-]{1,500}"))
			return (query.startsWith("report=") ? "laboratoryReports.page?" : "labTatTargets.page?") + query;
		return "labTatTargets.page";
	}
	
	private static LabReports.Options current() {
		LabReports.Options options = new LabReports.Options();
		LabReportSupport.readTargets(
		    Context.getAdministrationService().getGlobalProperty(LabReportSupport.GP_TAT_TARGETS, ""), options);
		return options;
	}
	
	/**
	 * A target from a form field, in hours: NaN when blank. {@code unit} "min" means minutes,
	 * anything else hours. More than 0 and at most 30 days.
	 */
	static double hours(String text, String unit, String label) {
		text = trim(text);
		if (text == null)
			return Double.NaN;
		boolean minutes = "min".equals(unit);
		double value;
		try {
			value = Double.parseDouble(text.replace(',', '.'));
		}
		catch (NumberFormatException e) {
			throw new IllegalArgumentException(label + " must be a number of " + (minutes ? "minutes." : "hours."));
		}
		double h = minutes ? value / 60 : value;
		if (!(h > 0) || h > MAX_HOURS)
			throw new IllegalArgumentException(label + " must be more than 0 and at most " + (int) MAX_HOURS
			        + " hours (30 days).");
		return Math.round(h * 10000) / 10000.0;
	}
	
	private static Concept find(String text) {
		if (text.matches("[0-9]{1,9}"))
			return Context.getConceptService().getConcept(Integer.valueOf(text));
		Concept concept = Context.getConceptService().getConceptByName(text);
		if (concept != null)
			return concept;
		List<Concept> matches = Context.getConceptService().getConceptsByName(text, Context.getLocale(), false);
		return matches.size() == 1 ? matches.get(0) : null;
	}
	
	private static String name(Concept concept) {
		return concept.getName(Context.getLocale()) == null ? String.valueOf(concept.getConceptId()) : concept.getName(
		    Context.getLocale()).getName();
	}
	
	private static void save(String value) {
		AdministrationService admin = Context.getAdministrationService();
		try {
			Context.addProxyPrivilege(PrivilegeConstants.MANAGE_GLOBAL_PROPERTIES);
			Context.addProxyPrivilege(PrivilegeConstants.GET_GLOBAL_PROPERTIES);
			GlobalProperty gp = admin.getGlobalPropertyObject(LabReportSupport.GP_TAT_TARGETS);
			if (gp == null)
				gp = new GlobalProperty(LabReportSupport.GP_TAT_TARGETS, value,
				        "Laboratory TAT target per test (test concept id=hours), set on the Lab TAT Targets page.");
			else
				gp.setPropertyValue(value);
			admin.saveGlobalProperty(gp);
		}
		finally {
			Context.removeProxyPrivilege(PrivilegeConstants.MANAGE_GLOBAL_PROPERTIES);
			Context.removeProxyPrivilege(PrivilegeConstants.GET_GLOBAL_PROPERTIES);
		}
	}
	
	private static String trim(String text) {
		if (text == null)
			return null;
		text = text.trim();
		return text.isEmpty() ? null : text;
	}
}

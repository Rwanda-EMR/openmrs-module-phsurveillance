package org.openmrs.module.phsurveillance.page.controller;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import javax.servlet.http.HttpSession;

import org.openmrs.Form;
import org.openmrs.Location;
import org.openmrs.Privilege;
import org.openmrs.api.APIException;
import org.openmrs.api.context.Context;
import org.openmrs.module.phsurveillance.api.PatienthandoverService;
import org.openmrs.module.phsurveillance.domain.FormWorkspace;
import org.openmrs.module.phsurveillance.formworkspace.FormWorkspaceDefinition;
import org.openmrs.ui.framework.page.PageModel;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * Form workspace builder: the list of workspaces, and one workspace to create or change (name, who
 * and where, sections with their form buttons). Export gives a file to import on another server; on
 * import the forms are found by uuid, then by name.
 */
public class FormWorkspacesPageController {
	
	private static final String MESSAGE = "formWorkspaceMessage";
	
	private static final String ERROR = "formWorkspaceError";
	
	private static final String DRAFT = "formWorkspaceDraft";
	
	public void get(PageModel model, @RequestParam(value = "uuid", required = false) String uuid,
	        @RequestParam(value = "new", required = false) String creating, HttpSession session,
	        org.openmrs.module.appui.UiSessionContext emrSession) {
		Context.requirePrivilege(FormWorkspace.PRIVILEGE_MANAGE);
		PatienthandoverService service = Context.getService(PatienthandoverService.class);
		FormWorkspace editing = null;
		if (uuid != null && !uuid.trim().isEmpty())
			editing = service.getFormWorkspaceByUuid(uuid.trim());
		boolean edit = editing != null || creating != null;
		model.addAttribute("generalFormsError", null);
		if (!edit)
			try {
				service.ensureGeneralFormsWorkspace();
			}
			catch (RuntimeException e) {
				model.addAttribute("generalFormsError", e.getMessage());
				org.apache.commons.logging.LogFactory.getLog(FormWorkspacesPageController.class).warn(
				    "General Actions and Forms workspace could not be made", e);
			}
		
		List<Map<String, Object>> rows = new ArrayList<Map<String, Object>>();
		for (FormWorkspace w : service.getFormWorkspaces(true)) {
			Map<String, Object> r = new LinkedHashMap<String, Object>();
			FormWorkspaceDefinition d = definition(w.getDefinition());
			r.put("workspace", w);
			r.put("sections", d.getSections().size());
			r.put("buttons", d.getItemCount());
			r.put("generalActions", d.isGeneralActions());
			int menus = 0;
			for (FormWorkspaceDefinition.Section sec : d.getSections())
				if (sec.isMenu())
					menus++;
			r.put("menus", menus);
			r.put("locations", locationNames(w.getLocationUuidList()));
			rows.add(r);
		}
		model.addAttribute("rows", rows);
		model.addAttribute("canTransferForms",
		    Context.hasPrivilege(org.openmrs.module.phsurveillance.domain.FormImport.PRIVILEGE));
		model.addAttribute("edit", edit);
		model.addAttribute("editing", editing);
		
		@SuppressWarnings("unchecked")
		Map<String, String> draft = (Map<String, String>) DeathReviewsPageController.take(session, DRAFT);
		String definitionJson = draft != null ? draft.get("definition") : editing != null ? editing.getDefinition() : null;
		FormWorkspaceDefinition d;
		try {
			d = FormWorkspaceDefinition.parse(definitionJson);
		}
		catch (IllegalArgumentException e) {
			d = new FormWorkspaceDefinition();
		}
		if (editing == null && definitionJson == null)
			d.setPatientTab("Mother detail");
		model.addAttribute("definitionJson", d.toJson());
		model.addAttribute("name", draft != null ? draft.get("name") : editing != null ? editing.getName() : "");
		model.addAttribute("description",
		    draft != null ? draft.get("description") : editing != null ? editing.getDescription() : "");
		model.addAttribute("requiredPrivilege",
		    draft != null ? draft.get("requiredPrivilege") : editing != null ? editing.getRequiredPrivilege() : "");
		FormWorkspace chosenFrom = editing;
		if (draft != null) {
			chosenFrom = new FormWorkspace();
			chosenFrom.setLocationUuids(draft.get("locationUuids"));
		}
		List<String> chosen = chosenFrom != null ? chosenFrom.getLocationUuidList() : new ArrayList<String>();
		model.addAttribute("chosenLocations", chosen);
		
		List<Map<String, Object>> forms = new ArrayList<Map<String, Object>>();
		if (edit)
			for (Object[] f : service.getFormWorkspaceFormChoices()) {
				Map<String, Object> m = new LinkedHashMap<String, Object>();
				m.put("uuid", f[1]);
				m.put("name", f[2]);
				m.put("version", f[3]);
				m.put("encounterType", f[4]);
				m.put("published", f[5] != null && !"0".equals(f[5].toString()) && !"false".equals(f[5].toString()));
				forms.add(m);
			}
		model.addAttribute("formsJson", json(forms));
		List<Map<String, Object>> links = new ArrayList<Map<String, Object>>();
		if (edit)
			try {
				links = DashboardLinks.choices();
			}
			catch (RuntimeException e) {
				org.apache.commons.logging.LogFactory.getLog(getClass()).warn("Dashboard links not available: " + e);
			}
		model.addAttribute("linksJson", json(links));
		Location hospital = hospital(emrSession == null ? null : emrSession.getSessionLocation());
		model.addAttribute("hospital", hospital);
		model.addAttribute("locations", locationTree(hospital, chosen));
		List<String> privileges = new ArrayList<String>();
		for (Privilege p : Context.getUserService().getAllPrivileges())
			privileges.add(p.getPrivilege());
		java.util.Collections.sort(privileges, String.CASE_INSENSITIVE_ORDER);
		model.addAttribute("privileges", privileges);
		model.addAttribute("lcgSections", FormWorkspaceDefinition.LCG_SECTIONS);
		model.addAttribute("exportJson", editing == null ? null : export(editing));
		model.addAttribute("exportName", editing == null ? null : editing.getName().replaceAll("[^A-Za-z0-9]+", "_")
		        .replaceAll("^_|_$", "")
		        + "_workspace.json");
		model.addAttribute("message", DeathReviewsPageController.take(session, MESSAGE));
		model.addAttribute("error", DeathReviewsPageController.take(session, ERROR));
	}
	
	public String post(@RequestParam("action") String action,
	        @RequestParam(value = "workspaceUuid", required = false) String workspaceUuid,
	        @RequestParam(value = "uuid", required = false) String uuid,
	        @RequestParam(value = "name", required = false) String name,
	        @RequestParam(value = "description", required = false) String description,
	        @RequestParam(value = "requiredPrivilege", required = false) String requiredPrivilege,
	        @RequestParam(value = "locationUuids", required = false) String[] locationUuids,
	        @RequestParam(value = "definition", required = false) String definition,
	        @RequestParam(value = "reason", required = false) String reason,
	        @RequestParam(value = "importText", required = false) String importText, HttpSession session) {
		Context.requirePrivilege(FormWorkspace.PRIVILEGE_MANAGE);
		PatienthandoverService service = Context.getService(PatienthandoverService.class);
		// The form posts to its own address (?uuid=... when editing), so the workspace comes in its own field;
		// a repeated "uuid" would arrive joined as "x,x".
		String id = workspaceUuid != null && !workspaceUuid.trim().isEmpty() ? workspaceUuid : uuid;
		if (id != null && id.contains(","))
			id = id.substring(0, id.indexOf(','));
		FormWorkspace w = id == null || id.trim().isEmpty() ? null : service.getFormWorkspaceByUuid(id.trim());
		try {
			if ("import".equals(action))
				return importWorkspace(service, importText, session);
			if ("retire".equals(action) || "restore".equals(action)) {
				if (w == null)
					throw new APIException("The workspace was not found.");
				boolean retire = "retire".equals(action);
				w.setRetired(retire);
				w.setRetiredBy(retire ? Context.getAuthenticatedUser() : null);
				w.setDateRetired(retire ? new java.util.Date() : null);
				w.setRetireReason(retire ? (reason == null || reason.trim().isEmpty() ? "Retired in the builder" : reason
				        .trim()) : null);
				service.saveFormWorkspace(w);
				session.setAttribute(MESSAGE, (retire ? "Retired: " : "Restored: ") + w.getName());
				return "redirect:phsurveillance/formWorkspaces.page";
			}
			if (!"save".equals(action))
				throw new APIException("Unknown action.");
			boolean created = w == null;
			if (created)
				w = new FormWorkspace();
			w.setName(name);
			w.setDescription(description == null || description.trim().isEmpty() ? null : description.trim());
			w.setRequiredPrivilege(requiredPrivilege);
			w.setLocationUuids(locationUuids == null ? null : String.join(",", locationUuids));
			w.setDefinition(definition);
			service.saveFormWorkspace(w);
			session.setAttribute(MESSAGE, (created ? "Created: " : "Saved: ") + w.getName());
			return "redirect:phsurveillance/formWorkspaces.page?uuid=" + w.getUuid();
		}
		catch (APIException e) {
			if ("save".equals(action)) {
				Map<String, String> draft = new LinkedHashMap<String, String>();
				draft.put("name", name);
				draft.put("description", description);
				draft.put("requiredPrivilege", requiredPrivilege);
				draft.put("locationUuids", locationUuids == null ? null : String.join(",", locationUuids));
				draft.put("definition", definition);
				session.setAttribute(DRAFT, draft);
			}
			session.setAttribute(ERROR, e.getMessage());
			if (w != null && w.getId() != null)
				return "redirect:phsurveillance/formWorkspaces.page?uuid=" + w.getUuid();
			return "redirect:phsurveillance/formWorkspaces.page" + ("save".equals(action) ? "?new=1" : "");
		}
	}
	
	/**
	 * Imports an export: the workspace with the same uuid is updated, else a new one is made. Each
	 * button's form is found by uuid, then by name (buttons whose form is not on this server are
	 * kept and shown as missing); locations by uuid, then by name.
	 */
	private String importWorkspace(PatienthandoverService service, String text, HttpSession session) {
		FormWorkspaceDefinition.Imported in;
		try {
			in = FormWorkspaceDefinition.readExport(text);
		}
		catch (IllegalArgumentException e) {
			throw new APIException(e.getMessage());
		}
		int found = 0, missing = 0;
		List<String> missingNames = new ArrayList<String>();
		for (FormWorkspaceDefinition.Section s : in.definition.getSections())
			for (FormWorkspaceDefinition.Item it : s.getItems()) {
				Form f = FormWorkspacePageController.form(it);
				if (f != null) {
					it.setFormUuid(f.getUuid());
					it.setFormName(f.getName());
					found++;
				} else {
					missing++;
					if (!missingNames.contains(it.getFormName()))
						missingNames.add(it.getFormName());
				}
			}
		List<String> locs = new ArrayList<String>();
		for (String[] l : in.locations) {
			Location loc = l[0].isEmpty() ? null : Context.getLocationService().getLocationByUuid(l[0]);
			if (loc == null && !l[1].isEmpty())
				loc = Context.getLocationService().getLocation(l[1]);
			if (loc != null && !locs.contains(loc.getUuid()))
				locs.add(loc.getUuid());
		}
		List<String> notes = new ArrayList<String>();
		if (!in.locations.isEmpty() && locs.isEmpty())
			notes.add("none of its locations exist here, so it is offered everywhere");
		String privilege = in.requiredPrivilege;
		if (!privilege.isEmpty() && Context.getUserService().getPrivilege(privilege) == null) {
			notes.add("privilege \"" + privilege + "\" does not exist here and was left out");
			privilege = "";
		}
		FormWorkspace w = in.uuid.isEmpty() ? null : service.getFormWorkspaceByUuid(in.uuid);
		boolean created = w == null;
		if (created) {
			w = new FormWorkspace();
			if (in.uuid.matches("[0-9a-fA-F-]{36}"))
				w.setUuid(in.uuid);
		}
		String name = in.name;
		for (FormWorkspace other : service.getFormWorkspaces(false))
			if (!other.getUuid().equals(w.getUuid()) && other.getName().equalsIgnoreCase(name)) {
				name = in.name + " (imported)";
				notes.add("renamed to \"" + name + "\" because the name is used");
			}
		w.setName(name);
		w.setDescription(in.description.isEmpty() ? null : in.description);
		w.setRequiredPrivilege(privilege);
		w.setLocationUuids(String.join(",", locs));
		w.setDefinition(in.definition.toJson());
		service.saveFormWorkspace(w);
		String msg = (created ? "Imported: " : "Updated from the file: ") + w.getName() + " (" + found
		        + " form buttons found on this server";
		if (missing > 0)
			msg += ", " + missing + " not found: " + String.join(", ", missingNames)
			        + " - install those forms or change the buttons";
		msg += ")";
		if (!notes.isEmpty())
			msg += "; " + String.join("; ", notes);
		session.setAttribute(missing > 0 ? ERROR : MESSAGE, msg);
		return "redirect:phsurveillance/formWorkspaces.page?uuid=" + w.getUuid();
	}
	
	static String export(FormWorkspace w) {
		List<String[]> locations = new ArrayList<String[]>();
		for (String u : w.getLocationUuidList()) {
			Location l = Context.getLocationService().getLocationByUuid(u);
			locations.add(new String[] { u, l == null ? "" : l.getName() });
		}
		return FormWorkspaceDefinition.export(w.getUuid(), w.getName(), w.getDescription(), w.getRequiredPrivilege(),
		    locations, definition(w.getDefinition()));
	}
	
	static FormWorkspaceDefinition definition(String json) {
		try {
			return FormWorkspaceDefinition.parse(json);
		}
		catch (IllegalArgumentException e) {
			return new FormWorkspaceDefinition();
		}
	}
	
	/**
	 * Locations that are not retired, each main location followed by the locations inside it
	 * (indented): rows {uuid, name, depth, children}.
	 */
	static List<Map<String, Object>> locationTree(Location hospital, List<String> chosen) {
		List<Location> all = Context.getLocationService().getAllLocations(false);
		if (hospital != null) {
			// only the hospital and the locations inside it (plus locations already chosen elsewhere)
			List<Location> inside = new ArrayList<Location>();
			for (Location l : all) {
				boolean in = chosen.contains(l.getUuid());
				for (Location a = l; a != null && !in && inside.size() < 100000; a = a.getParentLocation())
					in = a.equals(hospital);
				if (in)
					inside.add(l);
			}
			all = inside;
		}
		java.util.Collections.sort(all, new java.util.Comparator<Location>() {
			
			@Override
			public int compare(Location a, Location b) {
				return String.valueOf(a.getName()).compareToIgnoreCase(String.valueOf(b.getName()));
			}
		});
		java.util.Set<Location> present = new java.util.HashSet<Location>(all);
		List<Map<String, Object>> out = new ArrayList<Map<String, Object>>();
		java.util.Set<Location> done = new java.util.HashSet<Location>();
		for (Location l : all) {
			Location parent = l.getParentLocation();
			if (parent == null || !present.contains(parent))
				addTree(l, 0, all, out, done);
		}
		for (Location l : all)
			// in a loop of parents: shown at the top level
			if (!done.contains(l))
				addTree(l, 0, all, out, done);
		return out;
	}
	
	/**
	 * The hospital of the login location: its main (top) parent, when that has locations inside it;
	 * else the default_location setting; null shows every location.
	 */
	static Location hospital(Location login) {
		Location top = login;
		for (int i = 0; top != null && top.getParentLocation() != null && i < 20; i++)
			top = top.getParentLocation();
		if (top != null && top.getChildLocations() != null && !top.getChildLocations().isEmpty())
			return top;
		String name = Context.getAdministrationService().getGlobalProperty("default_location");
		Location def = name == null || name.trim().isEmpty() ? null : Context.getLocationService().getLocation(name.trim());
		return def;
	}
	
	private static void addTree(Location l, int depth, List<Location> all, List<Map<String, Object>> out,
	        java.util.Set<Location> done) {
		if (!done.add(l) || depth > 10)
			return;
		Map<String, Object> row = new LinkedHashMap<String, Object>();
		row.put("uuid", l.getUuid());
		row.put("name", l.getName());
		row.put("depth", depth);
		int children = 0;
		for (Location c : all)
			if (l.equals(c.getParentLocation()))
				children++;
		row.put("children", children);
		out.add(row);
		for (Location c : all)
			if (l.equals(c.getParentLocation()))
				addTree(c, depth + 1, all, out, done);
	}
	
	static List<String> locationNames(List<String> uuids) {
		List<String> out = new ArrayList<String>();
		for (String u : uuids) {
			Location l = Context.getLocationService().getLocationByUuid(u);
			out.add(l == null ? "(missing location)" : l.getName());
		}
		return out;
	}
	
	/** JSON of a list of maps of plain values (safe inside a script element). */
	public static String json(List<Map<String, Object>> rows) {
		StringBuilder out = new StringBuilder("[");
		for (int i = 0; i < rows.size(); i++) {
			if (i > 0)
				out.append(',');
			out.append('{');
			int k = 0;
			for (Map.Entry<String, Object> e : rows.get(i).entrySet()) {
				if (k++ > 0)
					out.append(',');
				out.append(quote(e.getKey())).append(':');
				Object v = e.getValue();
				out.append(v == null ? "null" : v instanceof Boolean || v instanceof Number ? v.toString() : quote(v
				        .toString()));
			}
			out.append('}');
		}
		return out.append(']').toString();
	}
	
	public static String quote(String s) {
		StringBuilder out = new StringBuilder("\"");
		for (char c : s.toCharArray()) {
			if (c == '"' || c == '\\')
				out.append('\\').append(c);
			else if (c < 0x20 || c == '<' || c == '>' || c == '&' || c == 0x2028 || c == 0x2029)
				out.append(String.format("\\u%04x", (int) c));
			else
				out.append(c);
		}
		return out.append('"').toString();
	}
}

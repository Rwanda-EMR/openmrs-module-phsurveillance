package org.openmrs.module.phsurveillance.formworkspace;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The sections and buttons of a form workspace, kept as JSON in the workspace:
 * 
 * <pre>
 * {"patientTab": "Mother detail",
 *  "sections": [{"key": "s1", "label": "Admission",
 *                "items": [{"formUuid": "...", "formName": "Maternity Triage Form", "label": "Triage",
 *                           "lcgSection": "", "hideHeader": "", "details": ""}]}]}
 * </pre>
 * 
 * A button opens the form with that uuid; the form name is kept to find the form on another server
 * (import) and to show it when the form is missing. {@code lcgSection} opens a section of the Labor
 * Care Guide (summary, newborn, woman, baby, hourly), {@code hideHeader} is the title of the form's
 * own header to hide in the workspace, {@code details} moves the form's details table (top or
 * bottom).
 */
public class FormWorkspaceDefinition {
	
	public static final List<String> LCG_SECTIONS = Arrays.asList("summary", "newborn", "woman", "baby", "hourly");
	
	public static final List<String> DETAILS = Arrays.asList("top", "bottom");
	
	public static final String DISPLAY_BUTTONS = "buttons";
	
	public static final String DISPLAY_MENU = "menu";
	
	static final int MAX_SECTIONS = 30;
	
	static final int MAX_ITEMS = 80;
	
	public static class Item {
		
		private String formUuid;
		
		private String formName;
		
		private String label;
		
		private String lcgSection = "";
		
		private String hideHeader = "";
		
		private String details = "";
		
		public String getFormUuid() {
			return formUuid;
		}
		
		public void setFormUuid(String formUuid) {
			this.formUuid = formUuid;
		}
		
		public String getFormName() {
			return formName;
		}
		
		public void setFormName(String formName) {
			this.formName = formName;
		}
		
		public String getLabel() {
			return label;
		}
		
		public void setLabel(String label) {
			this.label = label;
		}
		
		public String getLcgSection() {
			return lcgSection;
		}
		
		public void setLcgSection(String lcgSection) {
			this.lcgSection = lcgSection;
		}
		
		public String getHideHeader() {
			return hideHeader;
		}
		
		public void setHideHeader(String hideHeader) {
			this.hideHeader = hideHeader;
		}
		
		public String getDetails() {
			return details;
		}
		
		public void setDetails(String details) {
			this.details = details;
		}
		
		/** A dashboard link (General Actions / Current Visit Actions) instead of a form. */
		private String extensionId = "";
		
		/** "overall" (General Actions) or "visit" (Current Visit Actions). */
		private String point = "";
		
		/** The link's address when chosen (the live address is used when the link still exists). */
		private String url = "";
		
		public boolean isLink() {
			return !extensionId.isEmpty();
		}
		
		public String getExtensionId() {
			return extensionId;
		}
		
		public void setExtensionId(String extensionId) {
			this.extensionId = extensionId == null ? "" : extensionId;
		}
		
		public String getPoint() {
			return point;
		}
		
		public void setPoint(String point) {
			this.point = POINT_VISIT.equals(point) ? POINT_VISIT : (point == null || point.isEmpty() ? "" : POINT_OVERALL);
		}
		
		public String getUrl() {
			return url;
		}
		
		public void setUrl(String url) {
			this.url = url == null ? "" : url;
		}
	}
	
	public static final String POINT_OVERALL = "overall";
	
	public static final String POINT_VISIT = "visit";
	
	public static class Section {
		
		private String key;
		
		private String label;
		
		/**
		 * "buttons" (each form a button in the row) or "menu" (one drop-down named after the
		 * section).
		 */
		private String display = DISPLAY_BUTTONS;
		
		private List<Item> items = new ArrayList<Item>();
		
		public String getDisplay() {
			return display;
		}
		
		public void setDisplay(String display) {
			this.display = DISPLAY_MENU.equals(display) ? DISPLAY_MENU : DISPLAY_BUTTONS;
		}
		
		public boolean isMenu() {
			return DISPLAY_MENU.equals(display);
		}
		
		public String getKey() {
			return key;
		}
		
		public void setKey(String key) {
			this.key = key;
		}
		
		public String getLabel() {
			return label;
		}
		
		public void setLabel(String label) {
			this.label = label;
		}
		
		public List<Item> getItems() {
			return items;
		}
	}
	
	private String patientTab = "Patient detail";
	
	/** True when the workspace has its own link in the patient dashboard's General Actions. */
	private boolean generalActions;
	
	/**
	 * True when all the dashboard's General Actions links are shown too (a "General Actions"
	 * drop-down).
	 */
	private boolean allGeneralActionLinks;
	
	public boolean isAllGeneralActionLinks() {
		return allGeneralActionLinks;
	}
	
	public void setAllGeneralActionLinks(boolean allGeneralActionLinks) {
		this.allGeneralActionLinks = allGeneralActionLinks;
	}
	
	private List<Section> sections = new ArrayList<Section>();
	
	public boolean isGeneralActions() {
		return generalActions;
	}
	
	public void setGeneralActions(boolean generalActions) {
		this.generalActions = generalActions;
	}
	
	public String getPatientTab() {
		return patientTab;
	}
	
	public void setPatientTab(String patientTab) {
		this.patientTab = patientTab;
	}
	
	public List<Section> getSections() {
		return sections;
	}
	
	/** Number of buttons in all sections. */
	public int getItemCount() {
		int n = 0;
		for (Section s : sections)
			n += s.getItems().size();
		return n;
	}
	
	/**
	 * Reads a definition. Empty text gives an empty definition. Throws IllegalArgumentException
	 * with a message for the user when the text is not a valid definition.
	 */
	public static FormWorkspaceDefinition parse(String json) {
		FormWorkspaceDefinition d = new FormWorkspaceDefinition();
		if (json == null || json.trim().isEmpty())
			return d;
		Object root = WorkspaceJson.parse(json);
		if (!(root instanceof Map))
			throw new IllegalArgumentException("The workspace definition must be a JSON object.");
		return fromMap(asMap(root));
	}
	
	static FormWorkspaceDefinition fromMap(Map<String, Object> m) {
		FormWorkspaceDefinition d = new FormWorkspaceDefinition();
		String tab = text(m.get("patientTab"), 60);
		if (!tab.isEmpty())
			d.setPatientTab(tab);
		d.setGeneralActions(Boolean.TRUE.equals(m.get("generalActions")));
		d.setAllGeneralActionLinks(Boolean.TRUE.equals(m.get("allGeneralActionLinks")));
		Object sections = m.get("sections");
		if (sections != null && !(sections instanceof List))
			throw new IllegalArgumentException("\"sections\" must be a list.");
		int n = 0;
		if (sections != null)
			for (Object o : (List<?>) sections) {
				if (!(o instanceof Map))
					throw new IllegalArgumentException("Every section must be an object.");
				Map<String, Object> sm = asMap(o);
				Section s = new Section();
				s.setLabel(text(sm.get("label"), 80));
				if (s.getLabel().isEmpty())
					throw new IllegalArgumentException("Drop-down button " + (d.sections.size() + 1) + " has no name.");
				s.setKey("s" + (d.sections.size() + 1));
				s.setDisplay(text(sm.get("display"), 10).toLowerCase());
				Object items = sm.get("items");
				if (items != null && !(items instanceof List))
					throw new IllegalArgumentException("The buttons of section \"" + s.getLabel() + "\" must be a list.");
				if (items != null)
					for (Object io : (List<?>) items) {
						if (!(io instanceof Map))
							throw new IllegalArgumentException("Every button must be an object.");
						Map<String, Object> im = asMap(io);
						Item it = new Item();
						it.setExtensionId(text(im.get("extensionId"), 255));
						it.setFormUuid(it.isLink() ? "" : text(im.get("formUuid"), 38));
						it.setFormName(it.isLink() ? "" : text(im.get("formName"), 255));
						it.setLabel(text(im.get("label"), 80));
						if (it.isLink()) {
							it.setPoint(text(im.get("point"), 10));
							it.setUrl(text(im.get("url"), 1000));
						}
						if (!it.isLink() && it.getFormUuid().isEmpty() && it.getFormName().isEmpty())
							throw new IllegalArgumentException("A button of section \"" + s.getLabel() + "\" has no form.");
						if (it.getLabel().isEmpty())
							it.setLabel(it.isLink() ? it.getExtensionId() : it.getFormName().isEmpty() ? "Form" : it
							        .getFormName());
						String lcg = text(im.get("lcgSection"), 20).toLowerCase();
						it.setLcgSection(LCG_SECTIONS.contains(lcg) ? lcg : "");
						it.setHideHeader(text(im.get("hideHeader"), 120));
						String details = text(im.get("details"), 10).toLowerCase();
						it.setDetails(DETAILS.contains(details) ? details : "");
						s.getItems().add(it);
						if (++n > MAX_ITEMS)
							throw new IllegalArgumentException("A workspace can have at most " + MAX_ITEMS + " buttons.");
					}
				d.sections.add(s);
				if (d.sections.size() > MAX_SECTIONS)
					throw new IllegalArgumentException("A workspace can have at most " + MAX_SECTIONS
					        + " button groups and drop-downs.");
			}
		return d;
	}
	
	/** The definition as a map, ready for {@link #toJson()} or an export. */
	public Map<String, Object> toMap() {
		Map<String, Object> m = new LinkedHashMap<String, Object>();
		m.put("patientTab", patientTab);
		m.put("generalActions", generalActions);
		m.put("allGeneralActionLinks", allGeneralActionLinks);
		List<Object> list = new ArrayList<Object>();
		for (Section s : sections) {
			Map<String, Object> sm = new LinkedHashMap<String, Object>();
			sm.put("key", s.getKey());
			sm.put("label", s.getLabel());
			sm.put("display", s.getDisplay());
			List<Object> items = new ArrayList<Object>();
			for (Item it : s.getItems()) {
				Map<String, Object> im = new LinkedHashMap<String, Object>();
				if (it.isLink()) {
					im.put("extensionId", it.getExtensionId());
					im.put("point", it.getPoint());
					im.put("url", it.getUrl());
				}
				im.put("formUuid", it.getFormUuid());
				im.put("formName", it.getFormName());
				im.put("label", it.getLabel());
				im.put("lcgSection", it.getLcgSection());
				im.put("hideHeader", it.getHideHeader());
				im.put("details", it.getDetails());
				items.add(im);
			}
			sm.put("items", items);
			list.add(sm);
		}
		m.put("sections", list);
		return m;
	}
	
	/** The definition as JSON (safe to put inside a script element). */
	public String toJson() {
		return WorkspaceJson.write(toMap());
	}
	
	// ------------------------------------------------------------------ default General Forms
	
	/** Uuid of the General Forms workspace made from the dashboard's General Actions forms. */
	public static final String GENERAL_FORMS_UUID = "7d1f3b4e-2c6a-4e0f-9b8d-5a3c1e7f9b20";
	
	/**
	 * The General Forms definition: one section with the forms that the Form Entry app shows in the
	 * patient dashboard's General Actions. Rows {form uuid, form name, extension JSON}; the button
	 * text is the extension's label, by label.
	 */
	public static FormWorkspaceDefinition generalForms(List<Object[]> rows) {
		FormWorkspaceDefinition d = new FormWorkspaceDefinition();
		d.setGeneralActions(true);
		d.setAllGeneralActionLinks(true);
		Section s = new Section();
		s.setKey("s1");
		s.setLabel("General Forms");
		List<String> seen = new ArrayList<String>();
		for (Object[] r : rows) {
			String uuid = r[0] == null ? "" : r[0].toString();
			if (uuid.isEmpty() || seen.contains(uuid))
				continue;
			seen.add(uuid);
			Item it = new Item();
			it.setFormUuid(uuid);
			it.setFormName(r[1] == null ? "" : r[1].toString());
			String label = "";
			try {
				Object ext = r[2] == null ? null : WorkspaceJson.parse(r[2].toString());
				if (ext instanceof Map)
					label = text(asMap(ext).get("label"), 80);
			}
			catch (IllegalArgumentException ignored) {}
			it.setLabel(label.isEmpty() ? it.getFormName() : label);
			s.getItems().add(it);
		}
		java.util.Collections.sort(s.getItems(), new java.util.Comparator<Item>() {
			
			@Override
			public int compare(Item a, Item b) {
				return a.getLabel().compareToIgnoreCase(b.getLabel());
			}
		});
		while (s.getItems().size() > MAX_ITEMS)
			s.getItems().remove(s.getItems().size() - 1);
		d.getSections().add(s);
		return d;
	}
	
	// ------------------------------------------------------------------ export / import
	
	/** Marks an export file of this module. */
	public static final String EXPORT_TYPE = "ph-surveillance-form-workspace";
	
	/**
	 * Export text of a workspace: {"type", "version", "uuid", "name", "description",
	 * "requiredPrivilege", "locations": [{"uuid", "name"}], "definition"}.
	 */
	public static String export(String uuid, String name, String description, String requiredPrivilege,
	        List<String[]> locations, FormWorkspaceDefinition definition) {
		Map<String, Object> m = new LinkedHashMap<String, Object>();
		m.put("type", EXPORT_TYPE);
		m.put("version", 1);
		m.put("uuid", uuid);
		m.put("name", name);
		m.put("description", description == null ? "" : description);
		m.put("requiredPrivilege", requiredPrivilege == null ? "" : requiredPrivilege);
		List<Object> locs = new ArrayList<Object>();
		if (locations != null)
			for (String[] l : locations) {
				Map<String, Object> lm = new LinkedHashMap<String, Object>();
				lm.put("uuid", l[0]);
				lm.put("name", l[1]);
				locs.add(lm);
			}
		m.put("locations", locs);
		m.put("definition", definition.toMap());
		return WorkspaceJson.write(m);
	}
	
	/** An export read back. */
	public static class Imported {
		
		public String uuid;
		
		public String name;
		
		public String description;
		
		public String requiredPrivilege;
		
		/** {uuid, name} of each location. */
		public List<String[]> locations = new ArrayList<String[]>();
		
		public FormWorkspaceDefinition definition;
	}
	
	/** Reads an export file; IllegalArgumentException with a message when it is not one. */
	public static Imported readExport(String json) {
		if (json == null || json.trim().isEmpty())
			throw new IllegalArgumentException("Choose an export file.");
		Object root;
		try {
			root = WorkspaceJson.parse(json.trim());
		}
		catch (IllegalArgumentException e) {
			throw new IllegalArgumentException("The file is not a form workspace export (" + e.getMessage() + ")");
		}
		if (!(root instanceof Map) || !EXPORT_TYPE.equals(asMap(root).get("type")))
			throw new IllegalArgumentException("The file is not a form workspace export of PH Surveillance.");
		Map<String, Object> m = asMap(root);
		Imported out = new Imported();
		out.uuid = text(m.get("uuid"), 38);
		out.name = text(m.get("name"), 255);
		if (out.name.isEmpty())
			throw new IllegalArgumentException("The export has no workspace name.");
		out.description = text(m.get("description"), 1000);
		out.requiredPrivilege = text(m.get("requiredPrivilege"), 255);
		Object locs = m.get("locations");
		if (locs instanceof List)
			for (Object o : (List<?>) locs)
				if (o instanceof Map)
					out.locations.add(new String[] { text(asMap(o).get("uuid"), 38), text(asMap(o).get("name"), 255) });
		Object def = m.get("definition");
		if (!(def instanceof Map))
			throw new IllegalArgumentException("The export has no sections.");
		out.definition = fromMap(asMap(def));
		return out;
	}
	
	@SuppressWarnings("unchecked")
	private static Map<String, Object> asMap(Object o) {
		return (Map<String, Object>) o;
	}
	
	private static String text(Object o, int max) {
		if (o == null)
			return "";
		String s = o instanceof Double && ((Double) o) == Math.rint((Double) o) ? String.valueOf(((Double) o).longValue())
		        : o.toString();
		s = s.replaceAll("[\\u0000-\\u001f]", " ").trim();
		return s.length() > max ? s.substring(0, max).trim() : s;
	}
}

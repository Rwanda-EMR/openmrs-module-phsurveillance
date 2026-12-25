package org.openmrs.module.phsurveillance.formworkspace;

import java.io.File;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import org.openmrs.Form;
import org.openmrs.api.context.Context;
import org.openmrs.module.ModuleUtil;
import org.openmrs.module.phsurveillance.api.dao.FormWorkspaceDao;

/**
 * The checks of a form package before it is installed, and the plan to install it. Nothing is
 * changed here. Each finding has a level:
 * <ul>
 * <li>block: cannot be installed (damaged file, a tag no module gives here...)</li>
 * <li>decide: a choice with a suggested answer (form already here, concept found by name...)</li>
 * <li>fix: a repair of this server, ticked by default (Numeric concept without numeric details,
 * coded question without some answers, configuration file of the form...)</li>
 * <li>warn: works, but check (fields of this server's form missing in the import...)</li>
 * <li>info: what will be done</li>
 * </ul>
 * The checks come from errors met when forms were moved between servers by hand: concepts with
 * other uuids, names already used (also as synonyms or short names), Numeric concepts without
 * numeric details (form never saves), datatypes that differ, missing answers, configuration files
 * that put the old form back, tags of modules not installed, ids instead of uuids, fields added on
 * the server lost when the form is replaced, imports half done.
 */
public class FormPackageImport implements Serializable {
	
	private static final long serialVersionUID = 1L;
	
	static final java.util.regex.Pattern NOTE_CONCEPT = java.util.regex.Pattern
	        .compile("(.*): concept (.*) is not on this server\\.");
	
	static final java.util.regex.Pattern NOTE_FORM = java.util.regex.Pattern
	        .compile("(.*): the form it opens \"(.*)\" is not on this server\\.");
	
	public static final String BLOCK = "block", DECIDE = "decide", FIX = "fix", WARN = "warn", INFO = "info";
	
	/** One finding of the checks. */
	public static class Issue implements Serializable {
		
		private static final long serialVersionUID = 1L;
		
		public String level, area, subject, message, suggestion, key;
		
		/** Choices {value, label} of a decision. */
		public List<String[]> options = new ArrayList<String[]>();
		
		public String defaultValue;
		
		/** Shown first (a decision to look at, not only to confirm). */
		public boolean attention;
		
		public String getLevel() {
			return level;
		}
		
		public String getArea() {
			return area;
		}
		
		public String getSubject() {
			return subject;
		}
		
		public String getMessage() {
			return message;
		}
		
		public String getSuggestion() {
			return suggestion;
		}
		
		public String getKey() {
			return key;
		}
		
		public List<String[]> getOptions() {
			return options;
		}
		
		public String getDefaultValue() {
			return defaultValue;
		}
		
		public boolean isAttention() {
			return attention;
		}
	}
	
	/** A concept of the package and where it is on this server. */
	public static class ConceptPlan implements Serializable {
		
		private static final long serialVersionUID = 1L;
		
		public String uuid, name, datatype, role, status, target, createName;
		
		/** Concepts of this server that could be it: {uuid, name, datatype, "1" when usable}. */
		public List<String[]> candidates = new ArrayList<String[]>();
	}
	
	/** A form of the package and what to do with it. */
	public static class FormPlan implements Serializable {
		
		private static final long serialVersionUID = 1L;
		
		public String uuid, name, version, existingName, nameMatchUuid, nameMatchName, action;
		
		public boolean sameUuid, identical;
		
		public List<String> configFiles = new ArrayList<String>();
		
		public String getUuid() {
			return uuid;
		}
		
		public String getName() {
			return name;
		}
		
		public String getVersion() {
			return version;
		}
		
		public String getAction() {
			return action;
		}
	}
	
	private String fileName;
	
	private Map<String, Object> pkg;
	
	private String checksum;
	
	private final List<Issue> issues = new ArrayList<Issue>();
	
	private final Map<String, ConceptPlan> concepts = new LinkedHashMap<String, ConceptPlan>();
	
	private final List<FormPlan> forms = new ArrayList<FormPlan>();
	
	/** Decision and fix keys -> suggested value ("on"/"off" for fixes). */
	private final Map<String, String> defaults = new LinkedHashMap<String, String>();
	
	/** Package encounter type uuid -> this server's uuid, or "" to create. */
	final Map<String, String> encounterTypes = new LinkedHashMap<String, String>();
	
	/** Package uuid -> this server's uuid of the same metadata found by name (programs, drugs...). */
	final Map<String, String> otherReplacements = new LinkedHashMap<String, String>();
	
	/** Lower-case concept names used on this server (among those of the package). */
	final Set<String> namesInUse = new HashSet<String>();
	
	/** Concepts of this server (uuid) that are Numeric without numeric details. */
	final Set<String> numericMissing = new HashSet<String>();
	
	/** Concepts of this server (uuid) that are retired. */
	final Set<String> retiredHere = new HashSet<String>();
	
	/** Answers (uuids) of coded concepts of this server. */
	final Map<String, Set<String>> answersHere = new HashMap<String, Set<String>>();
	
	private final transient FormWorkspaceDao dao;
	
	FormPackageImport(FormWorkspaceDao dao) {
		this.dao = dao;
	}
	
	// ---- getters for the page ----
	
	public String getFileName() {
		return fileName;
	}
	
	public Map<String, Object> getPackage() {
		return pkg;
	}
	
	public String getChecksum() {
		return checksum;
	}
	
	public List<Issue> getIssues() {
		return issues;
	}
	
	public List<FormPlan> getForms() {
		return forms;
	}
	
	public Map<String, ConceptPlan> getConcepts() {
		return concepts;
	}
	
	public Map<String, String> getDefaults() {
		return defaults;
	}
	
	public boolean isBlocked() {
		for (Issue i : issues)
			if (BLOCK.equals(i.level))
				return true;
		return false;
	}
	
	public int count(String level) {
		int n = 0;
		for (Issue i : issues)
			if (level.equals(i.level))
				n++;
		return n;
	}
	
	public int countConcepts(String status) {
		int n = 0;
		for (ConceptPlan c : concepts.values())
			if (status.equals(c.status))
				n++;
		return n;
	}
	
	@SuppressWarnings("unchecked")
	public Map<String, Object> getSource() {
		Object s = pkg == null ? null : pkg.get("source");
		return s instanceof Map ? (Map<String, Object>) s : new HashMap<String, Object>();
	}
	
	Issue add(String level, String area, String subject, String message, String suggestion) {
		Issue i = new Issue();
		i.level = level;
		i.area = area;
		i.subject = subject;
		i.message = message;
		i.suggestion = suggestion;
		issues.add(i);
		return i;
	}
	
	Issue decide(String key, String area, String subject, String message, String suggestion, String defaultValue,
	        boolean attention, String... options) {
		Issue i = add(DECIDE, area, subject, message, suggestion);
		i.key = key;
		i.defaultValue = defaultValue;
		i.attention = attention;
		for (int k = 0; k + 1 < options.length; k += 2)
			i.options.add(new String[] { options[k], options[k + 1] });
		defaults.put(key, defaultValue);
		return i;
	}
	
	Issue fix(String key, String area, String subject, String message, String suggestion) {
		Issue i = add(FIX, area, subject, message, suggestion);
		i.key = key;
		i.defaultValue = "on";
		defaults.put(key, "on");
		return i;
	}
	
	// ---- reading the package ----
	
	@SuppressWarnings("unchecked")
	static List<Map<String, Object>> list(Object o) {
		List<Map<String, Object>> out = new ArrayList<Map<String, Object>>();
		if (o instanceof List)
			for (Object x : (List<Object>) o)
				if (x instanceof Map)
					out.add((Map<String, Object>) x);
		return out;
	}
	
	@SuppressWarnings("unchecked")
	static Map<String, Object> map(Object o) {
		return o instanceof Map ? (Map<String, Object>) o : new LinkedHashMap<String, Object>();
	}
	
	@SuppressWarnings("unchecked")
	static List<String> strings(Object o) {
		List<String> out = new ArrayList<String>();
		if (o instanceof List)
			for (Object x : (List<Object>) o)
				if (x != null)
					out.add(x.toString());
		return out;
	}
	
	List<Map<String, Object>> packageForms() {
		return list(pkg.get("forms"));
	}
	
	Map<String, Object> packageConcept(String uuid) {
		return map(map(pkg.get("concepts")).get(uuid));
	}
	
	/** Analyses a package. */
	@SuppressWarnings("unchecked")
	public static FormPackageImport analyse(FormWorkspaceDao dao, String text, String fileName, String hospitalUuid) {
		FormPackageImport p = new FormPackageImport(dao);
		p.fileName = fileName;
		Object root;
		try {
			root = WorkspaceJson.parse(text);
		}
		catch (RuntimeException e) {
			p.add(BLOCK, "File", fileName, "This is not a form package (not JSON): " + e.getMessage(),
			    "Choose the .forms.json file made by \"Export forms\" on the other server.");
			return p;
		}
		if (!(root instanceof Map) || !FormPackage.FORMAT.equals(((Map<String, Object>) root).get("format"))) {
			p.add(BLOCK, "File", fileName, "This file is not a form package of PH Surveillance.",
			    "Choose the .forms.json file made by \"Export forms\". A workspace file is imported in Form Workspaces.");
			return p;
		}
		p.pkg = (Map<String, Object>) root;
		int version = (int) Double.parseDouble(String.valueOf(p.pkg.get("formatVersion")));
		if (version > FormPackage.FORMAT_VERSION) {
			p.add(BLOCK, "File", fileName, "The package was made by a newer PH Surveillance (format " + version + ").",
			    "Install the same PH Surveillance version here as on the server that exported it.");
			return p;
		}
		List<Object> formList = (List<Object>) p.pkg.get("forms");
		if (formList == null || formList.isEmpty()) {
			p.add(BLOCK, "File", fileName, "The package has no form.", "Export again and tick at least one form.");
			return p;
		}
		p.checksum = FormPackage.checksum(formList);
		if (!p.checksum.equals(p.pkg.get("checksum")))
			p.add(BLOCK, "File", fileName,
			    "The forms in this file are not the ones that were exported: the file was damaged or edited after export.",
			    "Export the forms again on the other server and copy the new file. Do not edit the file by hand.");
		new Analysis(p, dao, hospitalUuid).run();
		return p;
	}
	
	/** The checks, step by step. */
	private static final class Analysis {
		
		final FormPackageImport p;
		
		final FormWorkspaceDao dao;
		
		final String hospitalUuid;
		
		Analysis(FormPackageImport p, FormWorkspaceDao dao, String hospitalUuid) {
			this.p = p;
			this.dao = dao;
			this.hospitalUuid = hospitalUuid;
		}
		
		List<Object[]> rows(String sql, String param, java.util.Collection<String> values) {
			List<Object[]> out = new ArrayList<Object[]>();
			List<String> all = new ArrayList<String>(new LinkedHashSet<String>(values));
			for (int i = 0; i < all.size(); i += 500) {
				Map<String, Object> m = new HashMap<String, Object>();
				m.put(param, all.subList(i, Math.min(all.size(), i + 500)));
				out.addAll(dao.rows(sql, m));
			}
			return out;
		}
		
		void run() {
			versions();
			tags();
			concepts();
			encounterTypes();
			locations();
			references();
			forms();
			for (String w : strings(p.pkg.get("warnings")))
				exportNote(w);
		}
		
		/**
		 * A problem noted on the server that exported the file, checked again here: the person
		 * importing usually cannot reach that server, so each note says what it means on this one
		 * and what can be done here.
		 */
		void exportNote(String w) {
			java.util.regex.Matcher m = NOTE_CONCEPT.matcher(w);
			if (m.matches()) {
				String form = m.group(1), ref = m.group(2);
				org.openmrs.Concept here = conceptHere(ref);
				if (here == null && FormPackage.isMapping(ref) && !ref.matches("(?s).*[0-9a-f]{8}-.*")) {
					String src = FormPackage.normalise(ref);
					src = src.substring(0, src.indexOf(':'));
					if (Context.getConceptService().getConceptSourceByName(src) == null) {
						p.add(INFO, "Export", form, "\"" + ref
						        + "\" was taken for a concept when exporting, but there is no concept source \"" + src
						        + "\": it is a label of the page (as data-concept=\"...\"), not a concept. Nothing to do.",
						    null);
						return;
					}
				}
				if (here != null)
					p.add(INFO, "Export", form, "The form refers to concept " + ref
					        + ", which the exporting server does not have. This server has it: \"" + here.getDisplayString()
					        + "\". The form will use it.", null);
				else
					p.add(WARN, "Export", form, "The form refers to concept " + ref
					        + ", which neither the exporting server nor this one has. The field using it records nothing.",
					    "If that field is needed, create the concept here (Dictionary, with "
					            + (FormPackage.isMapping(ref) ? "the mapping " + FormPackage.normalise(ref) : "uuid " + ref)
					            + ") before installing. Otherwise install as it is: Test install shows if the form opens.");
				return;
			}
			m = NOTE_FORM.matcher(w);
			if (m.matches()) {
				String form = m.group(1), ref = m.group(2);
				Form here = formHere(ref);
				if (here != null)
					p.add(INFO, "Export", form, "The flowsheet opens the form \"" + ref
					        + "\", which was not in the file. This server has it: \"" + here.getName()
					        + "\". The flowsheet will use it.", null);
				else
					p.add(
					    WARN,
					    "Export",
					    form,
					    "The flowsheet opens the form \""
					            + ref
					            + "\", which is neither in the file nor on this server: that part of the flowsheet will not open.",
					    "Install that form here first (from a file that has it), or install as it is and remove that link from the flowsheet afterwards.");
				return;
			}
			if (w.startsWith("More than "))
				p.add(WARN, "Export", "Too many concepts", w + " Some concepts were not put in the file.",
				    "Install as it is: Test install shows what is missing. If forms are incomplete, ask for the forms in smaller exports.");
			else if (w.contains("is Numeric but has no numeric details"))
				p.add(INFO, "Export", "Noted when exporting", w
				        + " Here it gets its numeric details when created or repaired, so the form will save.", null);
			else
				p.add(WARN, "Export", "Noted when exporting", w,
				    "Nothing to do on the exporting server: Test install here shows if the form opens and saves.");
		}
		
		org.openmrs.Concept conceptHere(String ref) {
			org.openmrs.api.ConceptService cs = Context.getConceptService();
			try {
				if (FormPackage.isMapping(ref)) {
					String n = FormPackage.normalise(ref);
					int i = n.indexOf(':');
					return cs.getConceptByMapping(n.substring(i + 1), n.substring(0, i));
				}
				org.openmrs.Concept c = cs.getConceptByUuid(ref);
				if (c == null && ref.matches("\\d+"))
					c = cs.getConcept(Integer.valueOf(ref));
				return c;
			}
			catch (RuntimeException e) {
				return null;
			}
		}
		
		Form formHere(String ref) {
			org.openmrs.api.FormService fs = Context.getFormService();
			Form f = fs.getFormByUuid(ref);
			if (f == null)
				f = fs.getForm(ref);
			return f;
		}
		
		void versions() {
			Map<String, Object> source = p.getSource();
			String from = FormPackage.str(source.get("htmlformentry"));
			String here = HtmlForms.version();
			if (from != null && !from.isEmpty() && !here.isEmpty() && ModuleUtil.compareVersion(here, from) < 0)
				p.add(WARN, "Modules", "HTML Form Entry", "This server has HTML Form Entry " + here + ", older than on "
				        + source.get("server") + " (" + from + ").",
				    "The test after installing shows whether the forms work. Upgrade HTML Form Entry if a form fails.");
		}
		
		/** Tags of the forms that no module gives here (as openmrs:htmlInclude after an upgrade). */
		void tags() {
			Map<String, String> here = HtmlForms.tags();
			Map<String, Object> sourceModules = map(p.getSource().get("modules"));
			for (Map<String, Object> f : p.packageForms()) {
				Map<String, Object> tags = map(f.get("tags"));
				for (Map.Entry<String, Object> t : tags.entrySet()) {
					String module = FormPackage.str(t.getValue());
					String moduleId = module == null ? "" : module.split(" ")[0];
					if (!here.containsKey(t.getKey())) {
						p.add(
						    BLOCK,
						    "Modules",
						    String.valueOf(f.get("name")),
						    "The form uses the tag <" + t.getKey() + ">, given by the module " + module
						            + " on the server that exported it. No module gives it here.",
						    "Install or upgrade the module "
						            + moduleId
						            + " on this server, restart, then import again. Or remove the tag from the form on the other server.");
						continue;
					}
					String hereModule = here.get(t.getKey());
					String[] h = hereModule.split(" ");
					Object fromVersion = sourceModules.get(moduleId);
					if (h.length > 1 && h[0].equals(moduleId) && fromVersion != null
					        && ModuleUtil.compareVersion(h[1], fromVersion.toString()) < 0)
						p.add(WARN, "Modules", String.valueOf(f.get("name")), "The tag <" + t.getKey() + "> comes from "
						        + moduleId + " " + h[1] + " here, " + fromVersion + " on the server that exported it.",
						    "If the form fails its test or behaves differently, upgrade " + moduleId + ".");
				}
			}
		}
		
		static String lower(String s) {
			return s == null ? "" : s.trim().toLowerCase(Locale.ROOT);
		}
		
		static boolean compatible(String role, String packageDatatype, String hereDatatype) {
			if (!"question".equals(role))
				return true;
			return lower(packageDatatype).equals(lower(hereDatatype));
		}
		
		static String fsn(Map<String, Object> c) {
			String any = null;
			for (Map<String, Object> n : list(c.get("names"))) {
				String name = FormPackage.str(n.get("name"));
				if ("FULLY_SPECIFIED".equals(n.get("type"))) {
					if (String.valueOf(n.get("locale")).startsWith("en"))
						return name;
					if (any == null)
						any = name;
				}
			}
			return any != null ? any : FormPackage.str(c.get("name"));
		}
		
		void concepts() {
			Map<String, Object> pc = map(p.pkg.get("concepts"));
			if (pc.isEmpty())
				return;
			// This server's concepts by uuid
			Map<String, Object[]> byUuid = new HashMap<String, Object[]>();
			String conceptCols = "select c.uuid as c_uuid, coalesce((select n.name from concept_name n where n.concept_id = c.concept_id "
			        + "and n.voided = 0 and n.concept_name_type = 'FULLY_SPECIFIED' order by n.locale = 'en' desc limit 1), '') as c_name, "
			        + "dt.name as dt_name, c.retired as c_retired, (select count(*) from concept_numeric x where x.concept_id = c.concept_id) as numeric_rows "
			        + "from concept c join concept_datatype dt on dt.concept_datatype_id = c.datatype_id ";
			for (Object[] r : rows(conceptCols + "where c.uuid in (:u)", "u", pc.keySet()))
				byUuid.put(r[0].toString(), r);
			// ... by mapping
			Map<String, List<String>> mapCandidates = new HashMap<String, List<String>>();
			Set<String> codes = new LinkedHashSet<String>();
			for (Object o : pc.values())
				for (Map<String, Object> m : list(map(o).get("mappings")))
					codes.add(String.valueOf(m.get("code")));
			Map<String, String> mappedUuid = new HashMap<String, String>();
			if (!codes.isEmpty())
				for (Object[] r : rows(
				    "select lower(s.name) as src, t.code as code, c.uuid as c_uuid from concept_reference_map m "
				            + "join concept_reference_term t on t.concept_reference_term_id = m.concept_reference_term_id "
				            + "join concept_reference_source s on s.concept_source_id = t.concept_source_id "
				            + "join concept c on c.concept_id = m.concept_id where t.code in (:c)", "c", codes)) {
					String key = r[0] + ":" + r[1];
					List<String> l = mapCandidates.get(key);
					if (l == null)
						mapCandidates.put(key, l = new ArrayList<String>());
					if (!l.contains(r[2].toString()))
						l.add(r[2].toString());
					mappedUuid.put(r[2].toString(), "");
				}
			// ... by name (every name: fully specified, synonyms, short names, any locale)
			Set<String> names = new LinkedHashSet<String>();
			for (Object o : pc.values()) {
				Map<String, Object> c = map(o);
				for (Map<String, Object> n : list(c.get("names")))
					names.add(String.valueOf(n.get("name")).trim());
				String f = fsn(c);
				if (f != null)
					names.add(f + " (" + c.get("datatype") + ")");
			}
			Map<String, Set<String>> nameCandidates = new HashMap<String, Set<String>>();
			Set<String> fsnUse = new HashSet<String>();
			for (Object[] r : rows(
			    "select c.uuid as c_uuid, cn.name as n_name, cn.concept_name_type as n_type from concept_name cn "
			            + "join concept c on c.concept_id = cn.concept_id where cn.voided = 0 and cn.name in (:n)", "n",
			    names)) {
				String n = lower(String.valueOf(r[1]));
				p.namesInUse.add(n);
				Set<String> s = nameCandidates.get(n);
				if (s == null)
					nameCandidates.put(n, s = new LinkedHashSet<String>());
				s.add(r[0].toString());
				if ("FULLY_SPECIFIED".equals(r[2]))
					fsnUse.add(r[0] + "|" + n);
			}
			Set<String> candidateUuids = new HashSet<String>(mappedUuid.keySet());
			for (Set<String> s : nameCandidates.values())
				candidateUuids.addAll(s);
			candidateUuids.removeAll(byUuid.keySet());
			if (!candidateUuids.isEmpty())
				for (Object[] r : rows(conceptCols + "where c.uuid in (:u)", "u", candidateUuids))
					byUuid.put(r[0].toString(), r);
			for (Object[] r : byUuid.values()) {
				if (FormPackage.bool(r[3]))
					p.retiredHere.add(r[0].toString());
				if ("numeric".equalsIgnoreCase(String.valueOf(r[2])) && Integer.parseInt(r[4].toString()) == 0)
					p.numericMissing.add(r[0].toString());
			}
			// Answers of this server's coded concepts
			for (Object[] r : rows(
			    "select q.uuid as q_uuid, a.uuid as a_uuid from concept_answer ca join concept q on q.concept_id = ca.concept_id "
			            + "join concept a on a.concept_id = ca.answer_concept where q.uuid in (:u)", "u", byUuid.keySet())) {
				Set<String> s = p.answersHere.get(r[0].toString());
				if (s == null)
					p.answersHere.put(r[0].toString(), s = new HashSet<String>());
				s.add(r[1].toString());
			}
			
			for (Map.Entry<String, Object> e : pc.entrySet()) {
				Map<String, Object> c = map(e.getValue());
				ConceptPlan cp = new ConceptPlan();
				cp.uuid = e.getKey();
				cp.name = FormPackage.str(c.get("name"));
				cp.datatype = FormPackage.str(c.get("datatype"));
				cp.role = FormPackage.str(c.get("role"));
				p.concepts.put(cp.uuid, cp);
				String fsn = fsn(c);
				cp.createName = fsn;
				if (fsn != null && p.namesInUse.contains(lower(fsn))) {
					String renamed = fsn + " (" + cp.datatype + ")";
					cp.createName = p.namesInUse.contains(lower(renamed)) ? renamed + " - " + cp.uuid.substring(0, 4)
					        : renamed;
				}
				Object[] here = byUuid.get(cp.uuid);
				if (here != null) {
					cp.status = "uuid";
					cp.target = cp.uuid;
					if (!compatible(cp.role, cp.datatype, String.valueOf(here[2])))
						p.add(WARN, "Concepts", cp.name, "The concept is " + here[2] + " here and " + cp.datatype
						        + " in the package (same uuid). The field will work as " + here[2] + " here.",
						    "If the form expects " + cp.datatype + ", correct the concept on one of the two servers.");
					continue;
				}
				// candidates: mapping first, then names
				Map<String, String> found = new LinkedHashMap<String, String>();
				for (Map<String, Object> m : list(c.get("mappings"))) {
					String type = String.valueOf(m.get("type"));
					if (!type.equalsIgnoreCase("SAME-AS"))
						continue;
					List<String> l = mapCandidates.get(lower(String.valueOf(m.get("source"))) + ":" + m.get("code"));
					if (l != null)
						for (String u : l)
							found.put(u, "mapping " + m.get("source") + ":" + m.get("code"));
				}
				for (Map<String, Object> n : list(c.get("names"))) {
					Set<String> s = nameCandidates.get(lower(String.valueOf(n.get("name"))));
					if (s != null)
						for (String u : s)
							if (!found.containsKey(u))
								found.put(u, "name \"" + n.get("name") + "\"");
				}
				if (found.isEmpty()) {
					cp.status = "create";
					continue;
				}
				String best = null;
				int bestScore = -1, tops = 0;
				for (Map.Entry<String, String> f : found.entrySet()) {
					Object[] r = byUuid.get(f.getKey());
					if (r == null)
						continue;
					boolean usable = compatible(cp.role, cp.datatype, String.valueOf(r[2]));
					cp.candidates.add(new String[] { f.getKey(), String.valueOf(r[1]), String.valueOf(r[2]),
					        usable ? "1" : "", f.getValue() });
					int score = (usable ? 100 : 0) + (f.getValue().startsWith("mapping") ? 20 : 0)
					        + (fsn != null && fsnUse.contains(f.getKey() + "|" + lower(fsn)) ? 10 : 0)
					        + (p.retiredHere.contains(f.getKey()) ? 0 : 5);
					if (score > bestScore) {
						bestScore = score;
						best = f.getKey();
						tops = 1;
					} else if (score == bestScore)
						tops++;
				}
				boolean usableBest = best != null && bestScore >= 100;
				cp.status = usableBest ? (found.get(best).startsWith("mapping") ? "mapping" : "name") : "conflict";
				cp.target = usableBest ? best : null;
				List<String> options = new ArrayList<String>();
				for (String[] cand : cp.candidates) {
					options.add("use:" + cand[0]);
					options.add("Use this server's \"" + cand[1] + "\" (" + cand[2] + ", found by " + cand[4] + ")"
					        + (cand[3].isEmpty() ? " - type differs" : "")
					        + (p.retiredHere.contains(cand[0]) ? " - retired" : ""));
				}
				options.add("create");
				options.add("Create the package's concept"
				        + (cp.createName != null && !cp.createName.equals(fsn) ? " named \"" + cp.createName + "\"" : ""));
				String message;
				String suggestion;
				if (usableBest) {
					message = "Not here with the package's uuid, found by " + found.get(best) + ": \"" + byUuid.get(best)[1]
					        + "\" (" + byUuid.get(best)[2] + ").";
					suggestion = "Use the server's concept (the form is adjusted to it): data stays with the concept everyone uses here.";
				} else {
					message = "Its name is used here by a concept of another type (" + cp.candidates.get(0)[2] + " here, "
					        + cp.datatype + " in the package): it cannot be created with that name.";
					suggestion = "Create it under the name \""
					        + cp.createName
					        + "\" (name clash of the kind that stopped earlier imports), or use the server's concept if the form can work with it.";
				}
				p.decide("concept:" + cp.uuid, "Concepts", cp.name + " (" + cp.datatype + ", " + cp.role + ")", message,
				    suggestion, usableBest ? "use:" + best : "create", !usableBest || tops > 1,
				    options.toArray(new String[0]));
			}
			// Repairs of this server's concepts the forms will use
			for (ConceptPlan cp : p.concepts.values()) {
				if (cp.target == null)
					continue;
				if (p.numericMissing.contains(cp.target))
					p.fix(
					    "numeric:" + cp.target,
					    "Concepts",
					    cp.name,
					    "Numeric here but without numeric details (no concept_numeric row): forms using it do not save, without any message.",
					    "Add the numeric details (decimals allowed) - recommended.");
				if (p.retiredHere.contains(cp.target) && "question".equals(cp.role))
					p.fix("unretire:" + cp.target, "Concepts", cp.name, "Retired on this server.",
					    "Bring it back (unretire): a retired concept is not offered in forms.");
			}
			for (ConceptPlan cp : p.concepts.values()) {
				if (cp.target == null || !"question".equals(cp.role))
					continue;
				List<String> missing = missingAnswers(cp, p.getDefaults());
				if (!missing.isEmpty())
					p.fix("answers:" + cp.uuid, "Concepts", cp.name, "Missing " + missing.size() + " answer(s) here: "
					        + names(missing, 8) + ".",
					    "Add them to the server's concept, so the form's choices can be saved.");
			}
			int created = p.countConcepts("create");
			if (created > 0)
				p.add(INFO, "Concepts", created + " concept(s)",
				    "Not on this server: they will be created with the package's uuid, "
				            + "names, datatype, class, numeric details, answers and mappings.", null);
			int same = p.countConcepts("uuid");
			if (same > 0)
				p.add(INFO, "Concepts", same + " concept(s)", "Already on this server with the same uuid.", null);
		}
		
		String names(List<String> uuids, int max) {
			StringBuilder sb = new StringBuilder();
			int n = 0;
			for (String u : uuids) {
				if (n++ == max) {
					sb.append(", ...");
					break;
				}
				ConceptPlan cp = p.concepts.get(u);
				sb.append(n > 1 ? ", " : "").append(cp != null ? cp.name : u);
			}
			return sb.toString();
		}
		
		/** Package answers (package uuids) of a question that this server's concept does not have. */
		List<String> missingAnswers(ConceptPlan cp, Map<String, String> choices) {
			return p.missingAnswers(cp, choices);
		}
		
		void encounterTypes() {
			for (Map<String, Object> et : list(p.pkg.get("encounterTypes"))) {
				String uuid = FormPackage.str(et.get("uuid"));
				String name = FormPackage.str(et.get("name"));
				if (Context.getEncounterService().getEncounterTypeByUuid(uuid) != null) {
					p.encounterTypes.put(uuid, uuid);
					continue;
				}
				org.openmrs.EncounterType same = Context.getEncounterService().getEncounterType(name);
				if (same != null) {
					p.encounterTypes.put(uuid, same.getUuid());
					p.add(INFO, "Encounter types", name, "Found here by name (other uuid): the form will use it.", null);
				} else {
					p.encounterTypes.put(uuid, "");
					p.add(INFO, "Encounter types", name, "Not on this server: it will be created.", null);
				}
			}
		}
		
		void locations() {
			List<String[]> all = new ArrayList<String[]>();
			for (Object[] r : dao.rows(
			    "select uuid as l_uuid, name as l_name from location where retired = 0 order by name", null))
				all.add(new String[] { r[0].toString(), String.valueOf(r[1]) });
			for (Map<String, Object> l : list(p.pkg.get("locations"))) {
				String uuid = FormPackage.str(l.get("uuid"));
				String name = FormPackage.str(l.get("name"));
				if (Context.getLocationService().getLocationByUuid(uuid) != null)
					continue;
				String match = null;
				for (String[] a : all)
					if (a[1].equalsIgnoreCase(name))
						match = a[0];
				String def = match != null ? match : hospitalUuid != null ? hospitalUuid : "keep";
				List<String> options = new ArrayList<String>();
				for (String[] a : all) {
					options.add(a[0]);
					options.add(a[1]);
				}
				options.add("keep");
				options.add("Leave it (the field will have no such location here)");
				p.decide("location:" + uuid, "Locations", name, match != null ? "Found here by name (other uuid)."
				        : "This location of " + p.getSource().get("server") + " is not on this server.",
				    "Choose the location of this server the form should use.", def, match == null, options
				            .toArray(new String[0]));
			}
		}
		
		void references() {
			for (Map<String, Object> r : list(p.pkg.get("references"))) {
				String table = FormPackage.str(r.get("table"));
				String uuid = FormPackage.str(r.get("uuid"));
				String name = FormPackage.str(r.get("name"));
				String type = FormPackage.str(r.get("type"));
				String nameColumn = null;
				for (String[] t : FormPackageExporter.OTHER_TABLES)
					if (t[0].equals(table))
						nameColumn = t[2];
				if (nameColumn == null)
					continue;
				if ("form".equals(table)) {
					boolean inPackage = false;
					for (Map<String, Object> f : p.packageForms())
						if (uuid.equals(f.get("uuid")))
							inPackage = true;
					if (inPackage)
						continue;
				}
				try {
					Map<String, Object> m = new HashMap<String, Object>();
					m.put("u", uuid);
					if (!dao.rows("select uuid from " + table + " where uuid = :u", m).isEmpty())
						continue;
					String found = null;
					if (!"uuid".equals(nameColumn) && name != null) {
						m.clear();
						m.put("n", name);
						List<Object[]> same = dao.rows("select uuid from " + table + " where " + nameColumn + " = :n", m);
						if (same.size() == 1)
							found = same.get(0)[0].toString();
					}
					if (found != null) {
						p.otherReplacements.put(uuid, found);
						p.add(INFO, "Other metadata", type + " " + name,
						    "Found here by name (other uuid): the form will use it.", null);
					} else
						p.add(
						    WARN,
						    "Other metadata",
						    type + " " + name,
						    "The form names this " + type.toLowerCase() + " but it is not on this server.",
						    "form".equals(table) ? "Export and import that form too (a form opened from this one)."
						            : "Create it here first if the form needs it. The test after installing shows whether the form opens.");
				}
				catch (RuntimeException ignored) {}
			}
		}
		
		void forms() {
			for (Map<String, Object> f : p.packageForms()) {
				FormPlan fp = new FormPlan();
				fp.uuid = FormPackage.str(f.get("uuid"));
				fp.name = FormPackage.str(f.get("name"));
				fp.version = FormPackage.str(f.get("version"));
				p.forms.add(fp);
				List<String> kids = new ArrayList<String>();
				for (String c : strings(f.get("children")))
					for (Map<String, Object> o : p.packageForms())
						if (c.equals(o.get("uuid")))
							kids.add(String.valueOf(o.get("name")));
				if (!kids.isEmpty())
					p.add(INFO, "Forms", fp.name, "Flowsheet: it opens " + kids.size() + " form(s), all in this file: "
					        + String.join(", ", kids) + ".", null);
				List<String> parentsOf = strings(f.get("childOf"));
				if (!parentsOf.isEmpty())
					p.add(INFO, "Forms", fp.name, "Part of the flowsheet " + String.join(", ", parentsOf)
					        + " (exported with it).", null);
				Form here = Context.getFormService().getFormByUuid(fp.uuid);
				String key = "form:" + fp.uuid;
				String newXml = p.finalXml(f, p.getDefaults(), new HashMap<String, String>());
				if (here != null) {
					fp.sameUuid = true;
					fp.existingName = here.getName();
					Object html = HtmlForms.byForm(here);
					String oldXml = html == null ? "" : HtmlForms.xml(html);
					fp.identical = normalise(oldXml).equals(normalise(newXml));
					fp.action = "replace";
					String what = "This form is already here (same uuid"
					        + (here.getName().equals(fp.name) ? "" : ", named \"" + here.getName() + "\" here")
					        + ", version " + here.getVersion() + (here.getRetired() ? ", retired" : "") + ")."
					        + (fp.identical ? " Its content is the same as in the package." : "");
					p.decide(key, "Forms", fp.name + " " + fp.version, what,
					    "Replace it: the form keeps its uuid, so workspaces, links and saved encounters keep working. "
					            + "This server's form is kept as a copy named \"" + keptName(here) + "\".", "replace",
					    false, "replace", "Replace existing (keep the current one as \"" + keptName(here) + "\")", "new",
					    "Create it as new, named \"" + fp.name + " (imported)\"");
					if (!fp.identical)
						serverOnlyFields(fp, oldXml, newXml);
					configFiles(fp, here.getUuid());
					continue;
				}
				List<Object[]> sameName = new ArrayList<Object[]>();
				Map<String, Object> m = new HashMap<String, Object>();
				m.put("n", fp.name);
				sameName.addAll(dao
				        .rows(
				            "select f.uuid as f_uuid, f.name as f_name, f.version as f_version from form f where f.retired = 0 and f.name = :n",
				            m));
				if (!sameName.isEmpty()) {
					Object[] s = sameName.get(0);
					fp.nameMatchUuid = s[0].toString();
					fp.nameMatchName = String.valueOf(s[1]);
					fp.action = "replace:" + fp.nameMatchUuid;
					Form other0 = Context.getFormService().getFormByUuid(fp.nameMatchUuid);
					String kept = other0 == null ? fp.nameMatchName + " (old)" : keptName(other0);
					p.decide(key, "Forms", fp.name + " " + fp.version,
					    "A form with this name is already here, with another uuid " + "(version " + s[2]
					            + "): made separately on this server.",
					    "Replace existing to have one form as on the other server: it keeps this server's uuid, so its workspaces, "
					            + "links and saved encounters keep working, and the current one is kept as \"" + kept
					            + "\". Or create it as new if both are needed.", fp.action, true, fp.action,
					    "Replace existing (keep the current one as \"" + kept + "\")", "new", "Create it as new, named \""
					            + fp.name + " (imported)\"");
					Form other = Context.getFormService().getFormByUuid(fp.nameMatchUuid);
					Object html = other == null ? null : HtmlForms.byForm(other);
					if (html != null)
						serverOnlyFields(fp, HtmlForms.xml(html), newXml);
					configFiles(fp, fp.nameMatchUuid);
				} else {
					fp.action = "create";
					p.decide(key, "Forms", fp.name + " " + fp.version, "New on this server.", "Install it.", "create",
					    false, "create", "Install this form", "skip", "Do not install this form");
					configFiles(fp, fp.uuid);
				}
			}
		}
		
		static String normalise(String xml) {
			return xml == null ? "" : xml.replaceAll("\\s+", " ").trim();
		}
		
		/** Fields (concepts) of this server's form that the package's form does not have. */
		void serverOnlyFields(FormPlan fp, String oldXml, String newXml) {
			FormFieldMerge.Result merge = new FormFieldMerge().merge(oldXml, newXml);
			if (merge.fieldsCopied > 0) {
				StringBuilder sb = new StringBuilder();
				for (int i = 0; i < merge.copied.size() && i < 30; i++)
					sb.append(i == 0 ? "" : ", ").append(merge.copied.get(i));
				if (merge.copied.size() > 30)
					sb.append(", ...");
				p.fix("merge:" + fp.uuid, "Forms", fp.name, "This server's form has " + merge.fieldsCopied
				        + " field(s) the imported form does not have: " + sb + ".",
				    "Add them to the new form, in a box \"Additional fields\" before Save, exactly as they are on this server "
				            + "(they were probably added here, for example a department question or a billing line).");
			}
			for (String n : merge.notCopied)
				p.add(INFO, "Forms", fp.name, "Field not added to the new form: " + n, null);
			Set<String> handlerTags = HtmlForms.tags().keySet();
			Set<String> newTags = FormPackage.tagNames(newXml);
			List<String> lost = new ArrayList<String>();
			for (String t : FormPackage.tagNames(oldXml))
				if (handlerTags.contains(t) && !newTags.contains(t) && !"obs".equals(t) && !"obsgroup".equals(t))
					lost.add("<" + t + ">");
			if (!lost.isEmpty())
				p.add(WARN, "Forms", fp.name,
				    "This server's form uses tag(s) the imported form does not: " + String.join(", ", lost)
				            + " (they are not fields and are not added).",
				    "If they are needed (for example billing, a widget), add them to the form after the import. "
				            + "The current form is kept under another name.");
		}
		
		/**
		 * configuration/htmlforms files of the form: Initializer loads them again at a restart, and
		 * some pages open the form from the file, so they must be changed too (old forms came back
		 * that way).
		 */
		void configFiles(FormPlan fp, String targetUuid) {
			for (File file : FormPackage.configurationFiles(targetUuid)) {
				fp.configFiles.add(file.getPath());
				if (!file.canWrite())
					p.add(
					    WARN,
					    "Configuration",
					    fp.name,
					    "The configuration file " + file.getPath() + " has this form and cannot be written by OpenMRS.",
					    "The import still works. But pages that open the form from this file show the old form, and if the file is changed later Initializer loads it over the import. Give the Tomcat user write access to it before importing (sudo chown tomcat:tomcat <file>).");
				else
					p.fix("file:" + fp.uuid, "Configuration", fp.name,
					    "The form is also in the configuration file " + file.getName()
					            + ": Initializer would load the old form again at a restart, and pages that open it "
					            + "from the file would show the old form.",
					    "Write the new form into that file too (the old file is kept for undo).");
			}
		}
	}
	
	/** Name given to this server's form kept when it is replaced. */
	public static String keptName(Form form) {
		return form.getName() + " (old " + form.getVersion() + ", "
		        + new java.text.SimpleDateFormat("yyyy-MM-dd", Locale.ENGLISH).format(new java.util.Date()) + ")";
	}
	
	/** The package concept's fully specified name (English first). */
	static String fsnOf(Map<String, Object> c) {
		return Analysis.fsn(c);
	}
	
	/**
	 * Package uuids of the answers of a question that the chosen concept of this server does not
	 * have.
	 */
	List<String> missingAnswers(ConceptPlan cp, Map<String, String> choices) {
		List<String> out = new ArrayList<String>();
		String target = targetOf(cp, choices);
		if (target == null || "create".equals(choiceOf(cp, choices)))
			return out;
		Set<String> here = answersHere.get(target);
		for (String a : strings(packageConcept(cp.uuid).get("answers"))) {
			ConceptPlan ap = concepts.get(a);
			String at = ap == null ? null : targetOf(ap, choices);
			if (at == null)
				at = a;
			if (here == null || !here.contains(at))
				out.add(a);
		}
		return out;
	}
	
	String choiceOf(ConceptPlan cp, Map<String, String> choices) {
		String key = "concept:" + cp.uuid;
		String v = choices.get(key);
		return v != null ? v : defaults.get(key);
	}
	
	/** This server's uuid for a package concept, or null when it is created. */
	String targetOf(ConceptPlan cp, Map<String, String> choices) {
		if ("uuid".equals(cp.status))
			return cp.uuid;
		String v = choiceOf(cp, choices);
		if (v != null && v.startsWith("use:"))
			return v.substring(4);
		if ("create".equals(cp.status) || "create".equals(v))
			return null;
		return cp.target;
	}
	
	/**
	 * Package uuid -> this server's uuid for every reference of the forms (concepts, encounter
	 * types, locations, other metadata, forms installed under another uuid), and SOURCE:CODE
	 * references of concepts -> uuid.
	 */
	Map<String, String> replacements(Map<String, String> choices, Map<String, String> formUuids) {
		Map<String, String> r = new HashMap<String, String>();
		for (ConceptPlan cp : concepts.values()) {
			String t = targetOf(cp, choices);
			if (t != null && !t.equals(cp.uuid))
				r.put(cp.uuid, t);
		}
		for (Map.Entry<String, Object> m : map(pkg.get("mappingReferences")).entrySet()) {
			String pkgUuid = String.valueOf(m.getValue());
			ConceptPlan cp = concepts.get(pkgUuid);
			String t = cp == null ? pkgUuid : targetOf(cp, choices);
			r.put(m.getKey(), t == null ? pkgUuid : t);
		}
		for (Map.Entry<String, String> e : encounterTypes.entrySet())
			if (!e.getValue().isEmpty() && !e.getValue().equals(e.getKey()))
				r.put(e.getKey(), e.getValue());
		for (Map.Entry<String, String> e : choices.entrySet())
			if (e.getKey().startsWith("location:") && e.getValue() != null && !"keep".equals(e.getValue()))
				r.put(e.getKey().substring(9), e.getValue());
		for (Map.Entry<String, String> e : defaults.entrySet())
			if (e.getKey().startsWith("location:") && !choices.containsKey(e.getKey()) && !"keep".equals(e.getValue()))
				r.put(e.getKey().substring(9), e.getValue());
		r.putAll(otherReplacements);
		r.putAll(formUuids);
		return r;
	}
	
	String finalXml(Map<String, Object> form, Map<String, String> choices, Map<String, String> formUuids) {
		return FormPackage.rewrite(String.valueOf(form.get("xml")), replacements(choices, formUuids));
	}
	
	/** Text of the checks, for the import history. */
	public String reportText() {
		StringBuilder sb = new StringBuilder();
		for (Issue i : issues)
			sb.append('[').append(i.level.toUpperCase()).append("] ").append(i.area).append(" - ").append(i.subject)
			        .append(": ").append(i.message).append(i.suggestion == null ? "" : " -> " + i.suggestion).append('\n');
		return sb.toString();
	}
}

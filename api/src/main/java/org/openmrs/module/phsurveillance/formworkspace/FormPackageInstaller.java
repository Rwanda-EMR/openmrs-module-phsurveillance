package org.openmrs.module.phsurveillance.formworkspace;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import org.openmrs.Concept;
import org.openmrs.ConceptAnswer;
import org.openmrs.ConceptClass;
import org.openmrs.ConceptComplex;
import org.openmrs.ConceptDatatype;
import org.openmrs.ConceptDescription;
import org.openmrs.ConceptMap;
import org.openmrs.ConceptMapType;
import org.openmrs.ConceptName;
import org.openmrs.ConceptNumeric;
import org.openmrs.ConceptReferenceTerm;
import org.openmrs.ConceptSource;
import org.openmrs.EncounterType;
import org.openmrs.Form;
import org.openmrs.Patient;
import org.openmrs.api.APIException;
import org.openmrs.api.ConceptNameType;
import org.openmrs.api.ConceptService;
import org.openmrs.api.context.Context;
import org.openmrs.module.phsurveillance.api.dao.FormWorkspaceDao;
import org.openmrs.module.phsurveillance.domain.FormImport;
import org.openmrs.module.phsurveillance.formworkspace.FormPackageImport.ConceptPlan;
import org.openmrs.util.LocaleUtility;

/**
 * Installs a checked package (see {@link FormPackageImport}) in one transaction: concepts, repairs,
 * encounter types, forms, then each form is opened as a test. If anything fails, nothing stays (the
 * caller's transaction is rolled back). A test install does all of it and is rolled back too.
 */
public class FormPackageInstaller {
	
	/** Thrown at the end of a test install so that the transaction is rolled back. */
	public static class TestOnly extends APIException {
		
		private static final long serialVersionUID = 1L;
		
		private final List<String> notes;
		
		public TestOnly(List<String> notes) {
			super("Test install passed: nothing was changed.");
			this.notes = notes;
		}
		
		public List<String> getNotes() {
			return notes;
		}
	}
	
	static final String[] PRIVILEGES = { "Get Concepts", "Manage Concepts", "Get Forms", "Manage Forms",
	        "Get Encounter Types", "Manage Encounter Types", "Get Locations", "Get Patients", "Get Concept Sources",
	        "Manage Concept Reference Terms", "Get Concept Reference Terms", "Get Concept Map Types", "Get Concept Classes",
	        "Get Concept Datatypes", "Get Users", "Get Providers", "Get Encounter Roles", "Get Visit Types", "Get Programs",
	        "Get Global Properties", "Get Identifier Types", "Get Person Attribute Types", "Get Encounters", "Get Visits",
	        "Get Observations", "Get Orders", "Get Care Settings", "Get Order Frequencies", "Get Drugs" };
	
	private final FormWorkspaceDao dao;
	
	private final ConceptService cs = Context.getConceptService();
	
	private final List<String> notes = new ArrayList<String>();
	
	public FormPackageInstaller(FormWorkspaceDao dao) {
		this.dao = dao;
	}
	
	public static void withPrivileges(boolean add) {
		for (String p : PRIVILEGES)
			if (add)
				Context.addProxyPrivilege(p);
			else
				Context.removeProxyPrivilege(p);
	}
	
	/** Choices: decision keys -> value, fix keys -> "on"/"off"; missing keys take the suggestion. */
	public FormImport install(FormPackageImport plan, Map<String, String> choicesIn, Object httpSession, boolean testOnly) {
		if (plan.isBlocked())
			throw new APIException("This package cannot be installed: see the problems in red.");
		Map<String, String> choices = new HashMap<String, String>(plan.getDefaults());
		if (choicesIn != null)
			choices.putAll(choicesIn);
		Map<String, Object> backup = new LinkedHashMap<String, Object>();
		List<Object> formBackups = new ArrayList<Object>();
		List<Object> fileBackups = new ArrayList<Object>();
		List<Object> createdConcepts = new ArrayList<Object>();
		backup.put("forms", formBackups);
		backup.put("files", fileBackups);
		backup.put("conceptsCreated", createdConcepts);
		
		// Steps 1-3 save many objects: one flush at the end instead of one before every lookup
		Map<String, Concept> created = null;
		int numeric = 0, answers = 0, unretired = 0;
		long t0 = System.currentTimeMillis();
		Object flushMode = dao.startBulk();
		try {
			// 1. Concepts to create, then their answers and set members
			created = new LinkedHashMap<String, Concept>();
			for (ConceptPlan cp : plan.getConcepts().values())
				if (plan.targetOf(cp, choices) == null) {
					Concept c = newConcept(plan, cp);
					created.put(cp.uuid, c);
				}
			for (Concept c : created.values())
				cs.saveConcept(c);
			for (Map.Entry<String, Concept> e : created.entrySet()) {
				Map<String, Object> pc = plan.packageConcept(e.getKey());
				Concept c = e.getValue();
				boolean changed = false;
				for (String a : FormPackageImport.strings(pc.get("answers"))) {
					Concept answer = resolve(plan, a, choices);
					if (answer != null) {
						c.addAnswer(new ConceptAnswer(answer));
						changed = true;
					}
				}
				for (String m : FormPackageImport.strings(pc.get("members"))) {
					Concept member = resolve(plan, m, choices);
					if (member != null && !c.getSetMembers().contains(member)) {
						c.addSetMember(member);
						changed = true;
					}
				}
				if (changed)
					cs.saveConcept(c);
				createdConcepts.add(c.getUuid());
			}
			if (!created.isEmpty())
				notes.add(created.size() + " concept(s) created.");
			
			// 2. Repairs of this server's concepts
			numeric = 0;
			answers = 0;
			unretired = 0;
			for (ConceptPlan cp : plan.getConcepts().values()) {
				String target = plan.targetOf(cp, choices);
				if (target == null)
					continue;
				if (plan.numericMissing.contains(target) && !"off".equals(choices.get("numeric:" + target))) {
					Concept c = cs.getConceptByUuid(target);
					if (c != null && addNumericRow(c, plan.packageConcept(cp.uuid)))
						numeric++;
				}
				if (plan.retiredHere.contains(target) && "question".equals(cp.role)
				        && !"off".equals(choices.get("unretire:" + target))) {
					Concept c = cs.getConceptByUuid(target);
					if (c != null && c.getRetired()) {
						c.setRetired(false);
						c.setRetiredBy(null);
						c.setDateRetired(null);
						c.setRetireReason(null);
						cs.saveConcept(c);
						unretired++;
					}
				}
				if ("question".equals(cp.role) && !"off".equals(choices.get("answers:" + cp.uuid))) {
					List<String> missing = plan.missingAnswers(cp, choices);
					if (!missing.isEmpty()) {
						Concept c = cs.getConceptByUuid(target);
						if (c != null) {
							for (String a : missing) {
								Concept answer = resolve(plan, a, choices);
								if (answer != null && !hasAnswer(c, answer)) {
									c.addAnswer(new ConceptAnswer(answer));
									answers++;
								}
							}
							cs.saveConcept(c);
						}
					}
				}
			}
			if (numeric > 0)
				notes.add(numeric + " Numeric concept(s) given their numeric details.");
			if (answers > 0)
				notes.add(answers + " answer(s) added to this server's concepts.");
			if (unretired > 0)
				notes.add(unretired + " concept(s) unretired.");
			
			// 3. Encounter types
			for (Map<String, Object> et : FormPackageImport.list(plan.getPackage().get("encounterTypes"))) {
				String uuid = FormPackage.str(et.get("uuid"));
				if (!"".equals(plan.encounterTypes.get(uuid)))
					continue;
				EncounterType t = new EncounterType();
				t.setUuid(uuid);
				t.setName(FormPackage.str(et.get("name")));
				String d = FormPackage.str(et.get("description"));
				t.setDescription(d == null || d.trim().isEmpty() ? t.getName() : d);
				Context.getEncounterService().saveEncounterType(t);
				plan.encounterTypes.put(uuid, uuid);
				notes.add("Encounter type created: " + t.getName());
			}
			
		}
		finally {
			dao.endBulk(flushMode);
		}
		
		long t1 = System.currentTimeMillis();
		// 4. Forms
		Map<String, String> formUuids = new HashMap<String, String>();
		List<Object[]> todo = new ArrayList<Object[]>();
		for (Map<String, Object> f : plan.packageForms()) {
			String uuid = FormPackage.str(f.get("uuid"));
			String action = choices.get("form:" + uuid);
			if (action == null || "skip".equals(action))
				continue;
			Form target;
			if ("replace".equals(action))
				target = Context.getFormService().getFormByUuid(uuid);
			else if (action.startsWith("replace:")) {
				target = Context.getFormService().getFormByUuid(action.substring(8));
				if (target != null)
					formUuids.put(uuid, target.getUuid());
			} else
				target = null;
			if (target == null && Context.getFormService().getFormByUuid(uuid) != null)
				formUuids.put(uuid, UUID.randomUUID().toString());
			String hfUuid = FormPackage.str(f.get("htmlFormUuid"));
			if (hfUuid != null && (target == null || !hfUuid.equals(htmlUuidOf(target))) && HtmlForms.byUuid(hfUuid) != null)
				formUuids.put(hfUuid, UUID.randomUUID().toString());
			todo.add(new Object[] { f, target });
		}
		List<Object[]> installed = new ArrayList<Object[]>();
		for (Object[] t : todo) {
			@SuppressWarnings("unchecked")
			Map<String, Object> f = (Map<String, Object>) t[0];
			Form target = (Form) t[1];
			String xml = plan.finalXml(f, choices, formUuids);
			String version = version(FormPackage.str(f.get("version")));
			String etUuid = FormPackage.str(f.get("encounterType"));
			EncounterType et = etUuid == null ? null : Context.getEncounterService().getEncounterTypeByUuid(
			    plan.encounterTypes.containsKey(etUuid) && !plan.encounterTypes.get(etUuid).isEmpty() ? plan.encounterTypes
			            .get(etUuid) : etUuid);
			Object html;
			Map<String, Object> b = new LinkedHashMap<String, Object>();
			if (target != null) {
				html = HtmlForms.byForm(target);
				b.put("action", "replaced");
				b.put("formUuid", target.getUuid());
				b.put("name", target.getName());
				b.put("version", target.getVersion());
				b.put("description", target.getDescription());
				b.put("encounterType", target.getEncounterType() == null ? null : target.getEncounterType().getUuid());
				b.put("retired", target.getRetired());
				b.put("htmlFormUuid", html == null ? null : HtmlForms.uuid(html));
				b.put("xml", html == null ? null : HtmlForms.xml(html));
				if (html != null)
					b.put("keptFormUuid", keepCopy(target, html));
				String pkgUuid0 = FormPackage.str(f.get("uuid"));
				if (html != null && !"off".equals(choices.get("merge:" + pkgUuid0))) {
					FormFieldMerge.Result merge = new FormFieldMerge().merge(HtmlForms.xml(html), xml);
					if (merge.fieldsCopied > 0) {
						xml = merge.xml;
						notes.add(target.getName() + ": " + merge.fieldsCopied
						        + " field(s) of this server's form added to the new form.");
					}
				}
				target.setVersion(version);
				if (et != null)
					target.setEncounterType(et);
				if (target.getRetired()) {
					target.setRetired(false);
					target.setRetiredBy(null);
					target.setDateRetired(null);
					target.setRetireReason(null);
				}
				Context.getFormService().saveForm(target);
				if (html == null)
					html = HtmlForms.create(target, xml, null);
				else
					HtmlForms.setXml(html, xml);
				notes.add("Replaced: " + target.getName() + " (now version " + version + ")");
			} else {
				Form form = new Form();
				String uuid = FormPackage.str(f.get("uuid"));
				form.setUuid(formUuids.containsKey(uuid) ? formUuids.get(uuid) : uuid);
				form.setName(freeName(FormPackage.str(f.get("name"))));
				form.setVersion(version);
				form.setDescription(FormPackage.str(f.get("description")));
				form.setEncounterType(et);
				form.setPublished(FormPackage.bool(f.get("published")));
				Context.getFormService().saveForm(form);
				target = form;
				String hfUuid = FormPackage.str(f.get("htmlFormUuid"));
				html = HtmlForms.create(form, xml,
				    hfUuid == null ? null : formUuids.containsKey(hfUuid) ? formUuids.get(hfUuid) : hfUuid);
				b.put("action", "created");
				b.put("formUuid", form.getUuid());
				b.put("name", form.getName());
				notes.add("Installed: " + form.getName() + " " + version);
			}
			html = HtmlForms.save(html);
			b.put("installedXmlHash", FormPackage.sha256(HtmlForms.xml(html)));
			formBackups.add(b);
			installed.add(new Object[] { target, html, f, xml, version });
		}
		HtmlForms.clearCaches();
		
		long t2 = System.currentTimeMillis();
		// 5. Test: open each form as HTML Form Entry does
		Patient patient = testPatient();
		if (patient == null)
			notes.add("No patient on this server: the forms were not test-opened.");
		else
			for (Object[] i : installed) {
				Form form = (Form) i[0];
				try {
					HtmlForms.render(i[1], patient, httpSession);
				}
				catch (RuntimeException e) {
					throw new APIException(
					        "The form \""
					                + form.getName()
					                + "\" does not open after the import: "
					                + HtmlForms.message(e)
					                + ". Nothing was installed. Solve the cause named here on this server (often a missing concept, "
					                + "module or tag) and import the same file again.", e);
				}
			}
		if (patient != null && !installed.isEmpty())
			notes.add(installed.size() + " form(s) opened without error as a test.");
		
		long t3 = System.currentTimeMillis();
		// 6. Configuration files (written by the caller once the transaction is committed)
		FormImport record = new FormImport();
		for (Object[] i : installed) {
			Form form = (Form) i[0];
			@SuppressWarnings("unchecked")
			Map<String, Object> f = (Map<String, Object>) i[2];
			String pkgUuid = FormPackage.str(f.get("uuid"));
			if ("off".equals(choices.get("file:" + pkgUuid)))
				continue;
			for (File file : FormPackage.configurationFiles(form.getUuid()))
				try {
					String old = FormPackage.read(file);
					String content = FormPackage.forConfigurationFile(old, (String) i[3], (String) i[4]);
					Map<String, Object> fb = new LinkedHashMap<String, Object>();
					fb.put("path", file.getPath());
					fb.put("content", old);
					fileBackups.add(fb);
					record.getFilesToWrite().add(new String[] { file.getPath(), content });
				}
				catch (IOException e) {
					notes.add("Could not read " + file.getPath() + ": " + e.getMessage());
				}
		}
		
		// 7. The record, with the backup for undo
		notes.add(String.format(Locale.ROOT,
		    "Time: %.1f s (concepts and metadata %.1f s, forms %.1f s, opening test %.1f s).",
		    (System.currentTimeMillis() - t0) / 1000.0, (t1 - t0) / 1000.0, (t2 - t1) / 1000.0, (t3 - t2) / 1000.0));
		record.setFileName(plan.getFileName());
		record.setChecksum(plan.getChecksum());
		Object server = plan.getSource().get("server");
		record.setSource(server == null ? null : cut(server.toString(), 255));
		record.setSummary(cut(String.join(" ", summary(installed.size(), created.size(), numeric, answers)), 1000));
		record.setReport(plan.reportText() + "\n" + String.join("\n", notes));
		record.setBackup(WorkspaceJson.write(backup));
		record.setCreator(Context.getAuthenticatedUser());
		record.setDateCreated(new Date());
		record.setUuid(UUID.randomUUID().toString());
		record.getNotes().addAll(notes);
		if (testOnly)
			throw new TestOnly(new ArrayList<String>(notes));
		dao.saveFormImport(record);
		return record;
	}
	
	/**
	 * Keeps this server's form before it is replaced: a copy (new uuids) named "NAME (old VERSION,
	 * DATE)", not published, with the same content and encounter type.
	 */
	private String keepCopy(Form form, Object html) {
		Form copy = new Form();
		copy.setUuid(UUID.randomUUID().toString());
		copy.setName(freeName(FormPackageImport.keptName(form)));
		copy.setVersion(version(form.getVersion()));
		copy.setDescription(form.getDescription());
		copy.setEncounterType(form.getEncounterType());
		copy.setPublished(false);
		Context.getFormService().saveForm(copy);
		String htmlUuid = UUID.randomUUID().toString();
		Map<String, String> ids = new HashMap<String, String>();
		ids.put(form.getUuid(), copy.getUuid());
		String oldHtmlUuid = HtmlForms.uuid(html);
		if (oldHtmlUuid != null)
			ids.put(oldHtmlUuid, htmlUuid);
		String xml = FormPackage.rewrite(HtmlForms.xml(html), ids);
		java.util.regex.Matcher m = FormPackage.ROOT.matcher(xml);
		if (m.find() && FormPackage.rootAttribute(m.group(), "formName") != null)
			xml = xml.substring(0, m.start()) + FormPackage.setRootAttribute(m.group(), "formName", copy.getName())
			        + xml.substring(m.end());
		HtmlForms.save(HtmlForms.create(copy, xml, htmlUuid));
		notes.add("Kept the form as it was: \"" + copy.getName() + "\"");
		return copy.getUuid();
	}
	
	private static List<String> summary(int forms, int concepts, int numeric, int answers) {
		List<String> s = new ArrayList<String>();
		s.add(forms + " form(s) installed.");
		if (concepts > 0)
			s.add(concepts + " concept(s) created.");
		if (numeric > 0)
			s.add(numeric + " numeric repair(s).");
		if (answers > 0)
			s.add(answers + " answer(s) added.");
		return s;
	}
	
	static String cut(String s, int n) {
		return s == null || s.length() <= n ? s : s.substring(0, n);
	}
	
	private static String htmlUuidOf(Form form) {
		Object h = HtmlForms.byForm(form);
		return h == null ? null : HtmlForms.uuid(h);
	}
	
	/** OpenMRS wants a version starting with a digit. */
	static String version(String v) {
		return v == null || !v.trim().matches("\\d.*") ? "1.0" : v.trim();
	}
	
	private String freeName(String name) {
		String n = name;
		Map<String, Object> m = new HashMap<String, Object>();
		for (int i = 0; i < 20; i++) {
			m.put("n", n);
			if (dao.rows("select form_id from form where retired = 0 and name = :n", m).isEmpty())
				return n;
			n = name + (i == 0 ? " (imported)" : " (imported " + (i + 1) + ")");
		}
		return n;
	}
	
	private Patient testPatient() {
		List<Object[]> r = dao
		        .rows("select patient_id from patient where voided = 0 order by patient_id desc limit 1", null);
		return r.isEmpty() ? null : Context.getPatientService().getPatient(((Number) r.get(0)[0]).intValue());
	}
	
	private static boolean hasAnswer(Concept c, Concept answer) {
		for (ConceptAnswer a : c.getAnswers(true))
			if (a.getAnswerConcept() != null && a.getAnswerConcept().getUuid().equals(answer.getUuid()))
				return true;
		return false;
	}
	
	/** This server's concept for a package concept (created or found), or null. */
	private Concept resolve(FormPackageImport plan, String pkgUuid, Map<String, String> choices) {
		ConceptPlan cp = plan.getConcepts().get(pkgUuid);
		String target = cp == null ? pkgUuid : plan.targetOf(cp, choices);
		return cs.getConceptByUuid(target == null ? pkgUuid : target);
	}
	
	/** Adds the missing concept_numeric row (decimals allowed, units of the package). */
	private boolean addNumericRow(Concept c, Map<String, Object> pc) {
		Map<String, Object> m = new HashMap<String, Object>();
		m.put("id", c.getConceptId());
		Map<String, Object> n = FormPackageImport.map(pc.get("numeric"));
		m.put("units", n.get("units") == null ? null : cut(n.get("units").toString(), 50));
		int done;
		try {
			done = dao
			        .update(
			            "insert into concept_numeric (concept_id, allow_decimal, units) "
			                    + "select :id, 1, :units from dual where not exists (select 1 from concept_numeric where concept_id = :id)",
			            m);
		}
		catch (RuntimeException e) {
			// before OpenMRS 2.0 the column was "precise"
			done = dao
			        .update(
			            "insert into concept_numeric (concept_id, precise, units) "
			                    + "select :id, 1, :units from dual where not exists (select 1 from concept_numeric where concept_id = :id)",
			            m);
		}
		dao.evictConcept(c);
		return done > 0;
	}
	
	private Concept newConcept(FormPackageImport plan, ConceptPlan cp) {
		Map<String, Object> pc = plan.packageConcept(cp.uuid);
		String datatypeName = FormPackage.str(pc.get("datatype"));
		ConceptDatatype dt = datatypeName == null ? null : cs.getConceptDatatypeByName(datatypeName);
		if (dt == null)
			dt = cs.getConceptDatatypeByName("N/A");
		Concept c;
		if (dt.isNumeric()) {
			ConceptNumeric n = new ConceptNumeric();
			Map<String, Object> num = FormPackageImport.map(pc.get("numeric"));
			n.setHiAbsolute(dbl(num.get("hiAbsolute")));
			n.setHiCritical(dbl(num.get("hiCritical")));
			n.setHiNormal(dbl(num.get("hiNormal")));
			n.setLowAbsolute(dbl(num.get("lowAbsolute")));
			n.setLowCritical(dbl(num.get("lowCritical")));
			n.setLowNormal(dbl(num.get("lowNormal")));
			n.setUnits(FormPackage.str(num.get("units")));
			n.setAllowDecimal(num.get("allowDecimal") == null || FormPackage.bool(num.get("allowDecimal")));
			Double precision = dbl(num.get("displayPrecision"));
			n.setDisplayPrecision(precision == null ? null : precision.intValue());
			c = n;
		} else if (dt.isComplex()) {
			ConceptComplex x = new ConceptComplex();
			x.setHandler(FormPackage.str(pc.get("complexHandler")));
			c = x;
		} else
			c = new Concept();
		c.setUuid(cp.uuid);
		c.setDatatype(dt);
		String className = FormPackage.str(pc.get("conceptClass"));
		ConceptClass cc = className == null ? null : cs.getConceptClassByName(className);
		if (cc == null)
			cc = cs.getConceptClassByName("Misc");
		if (cc == null)
			cc = cs.getAllConceptClasses(false).get(0);
		c.setConceptClass(cc);
		c.setSet(FormPackage.bool(pc.get("isSet")));
		String fsn = FormPackageImport.fsnOf(pc);
		boolean hasFsn = false;
		for (Map<String, Object> n : FormPackageImport.list(pc.get("names"))) {
			String name = FormPackage.str(n.get("name"));
			if (name == null || name.trim().isEmpty())
				continue;
			String type = FormPackage.str(n.get("type"));
			boolean isFsn = "FULLY_SPECIFIED".equals(type);
			if (taken(plan, name)) {
				if (!isFsn)
					continue; // used by another concept here: left out (it would stop the save)
				name = name.equals(fsn) && cp.createName != null && !taken(plan, cp.createName) ? cp.createName : name
				        + " (" + dt.getName() + ")";
				if (taken(plan, name))
					name = name + " - " + cp.uuid.substring(0, 4);
			}
			namesTaken.add(name.trim().toLowerCase(Locale.ROOT));
			ConceptName cn = new ConceptName(name, locale(FormPackage.str(n.get("locale"))));
			if (isFsn) {
				cn.setConceptNameType(ConceptNameType.FULLY_SPECIFIED);
				hasFsn = true;
			} else if ("SHORT".equals(type))
				cn.setConceptNameType(ConceptNameType.SHORT);
			else if ("INDEX_TERM".equals(type))
				cn.setConceptNameType(ConceptNameType.INDEX_TERM);
			if (FormPackage.bool(n.get("preferred")) && !"SHORT".equals(type) && !"INDEX_TERM".equals(type))
				cn.setLocalePreferred(true);
			c.addName(cn);
		}
		if (!hasFsn) {
			ConceptName cn = new ConceptName(cp.createName != null ? cp.createName : cp.name, Locale.ENGLISH);
			cn.setConceptNameType(ConceptNameType.FULLY_SPECIFIED);
			c.addName(cn);
		}
		for (Map<String, Object> d : FormPackageImport.list(pc.get("descriptions")))
			c.addDescription(new ConceptDescription(FormPackage.str(d.get("description")), locale(FormPackage.str(d
			        .get("locale")))));
		for (Map<String, Object> m : FormPackageImport.list(pc.get("mappings"))) {
			String sourceName = FormPackage.str(m.get("source"));
			if (sourceName == null)
				continue;
			if (!sources.containsKey(sourceName))
				sources.put(sourceName, cs.getConceptSourceByName(sourceName));
			ConceptSource source = sources.get(sourceName);
			String code = FormPackage.str(m.get("code"));
			if (source == null || code == null)
				continue;
			ConceptReferenceTerm term = cs.getConceptReferenceTermByCode(code, source);
			if (term == null) {
				term = new ConceptReferenceTerm(source, code, null);
				cs.saveConceptReferenceTerm(term);
			}
			String typeName = String.valueOf(FormPackage.str(m.get("type")));
			if (!mapTypes.containsKey(typeName)) {
				ConceptMapType t = cs.getConceptMapTypeByName(typeName);
				if (t == null)
					t = cs.getConceptMapTypeByName("SAME-AS");
				if (t == null)
					t = cs.getDefaultConceptMapType();
				mapTypes.put(typeName, t);
			}
			ConceptMapType type = mapTypes.get(typeName);
			c.addConceptMapping(new ConceptMap(term, type));
		}
		return c;
	}
	
	private final Map<String, ConceptSource> sources = new HashMap<String, ConceptSource>();
	
	private final Map<String, ConceptMapType> mapTypes = new HashMap<String, ConceptMapType>();
	
	/** Names of concepts created in this import, lower case. */
	private final java.util.Set<String> namesTaken = new java.util.HashSet<String>();
	
	private boolean taken(FormPackageImport plan, String name) {
		String n = name.trim().toLowerCase(Locale.ROOT);
		return plan.namesInUse.contains(n) || namesTaken.contains(n);
	}
	
	private static Locale locale(String s) {
		Locale l = s == null || s.isEmpty() ? null : LocaleUtility.fromSpecification(s);
		return l == null ? Locale.ENGLISH : l;
	}
	
	private static Double dbl(Object o) {
		if (o == null)
			return null;
		try {
			return Double.valueOf(o.toString());
		}
		catch (NumberFormatException e) {
			return null;
		}
	}
	
	// ---- Undo ----
	
	/**
	 * Puts back the forms an import replaced and retires the forms it created; configuration files
	 * to write back are given in {@link FormImport#getFilesToWrite()}. A form changed again since
	 * the import is left as it is. Concepts created stay (they do no harm and may hold data).
	 */
	@SuppressWarnings("unchecked")
	public FormImport undo(FormImport record) {
		if (Boolean.TRUE.equals(record.getUndone()))
			throw new APIException("This import was already undone.");
		Map<String, Object> backup = FormPackageImport.map(WorkspaceJson.parse(record.getBackup()));
		for (Map<String, Object> b : FormPackageImport.list(backup.get("forms"))) {
			Form form = Context.getFormService().getFormByUuid(FormPackage.str(b.get("formUuid")));
			if (form == null)
				continue;
			Object html = HtmlForms.byForm(form);
			String hash = FormPackage.str(b.get("installedXmlHash"));
			if (html != null && hash != null && !hash.equals(FormPackage.sha256(HtmlForms.xml(html)))) {
				record.getNotes().add("Left as it is (changed since the import): " + form.getName());
				continue;
			}
			if ("created".equals(b.get("action"))) {
				form.setRetired(true);
				form.setRetiredBy(Context.getAuthenticatedUser());
				form.setDateRetired(new Date());
				form.setRetireReason("Form import undone");
				Context.getFormService().saveForm(form);
				record.getNotes().add("Retired (it was created by the import): " + form.getName());
				continue;
			}
			Form kept = b.get("keptFormUuid") == null ? null : Context.getFormService().getFormByUuid(
			    FormPackage.str(b.get("keptFormUuid")));
			if (kept != null && !kept.getRetired()) {
				kept.setRetired(true);
				kept.setRetiredBy(Context.getAuthenticatedUser());
				kept.setDateRetired(new Date());
				kept.setRetireReason("Form import undone: the original form was put back");
				Context.getFormService().saveForm(kept);
			}
			form.setVersion(version(FormPackage.str(b.get("version"))));
			form.setDescription(FormPackage.str(b.get("description")));
			String et = FormPackage.str(b.get("encounterType"));
			form.setEncounterType(et == null ? null : Context.getEncounterService().getEncounterTypeByUuid(et));
			if (FormPackage.bool(b.get("retired"))) {
				form.setRetired(true);
				form.setRetiredBy(Context.getAuthenticatedUser());
				form.setDateRetired(new Date());
				form.setRetireReason("Form import undone");
			}
			Context.getFormService().saveForm(form);
			String xml = FormPackage.str(b.get("xml"));
			if (html != null && xml != null) {
				HtmlForms.setXml(html, xml);
				HtmlForms.save(html);
			}
			record.getNotes().add("Put back as before the import: " + form.getName() + " " + form.getVersion());
		}
		for (Map<String, Object> f : FormPackageImport.list(backup.get("files")))
			record.getFilesToWrite().add(new String[] { FormPackage.str(f.get("path")), FormPackage.str(f.get("content")) });
		HtmlForms.clearCaches();
		record.setUndone(true);
		record.setUndoneBy(Context.getAuthenticatedUser());
		record.setDateUndone(new Date());
		dao.saveFormImport(record);
		return record;
	}
	
	List<String> getNotes() {
		return notes;
	}
}

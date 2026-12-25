package org.openmrs.module.phsurveillance.formworkspace;

import java.text.SimpleDateFormat;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;

import org.openmrs.Concept;
import org.openmrs.ConceptAnswer;
import org.openmrs.ConceptComplex;
import org.openmrs.ConceptDescription;
import org.openmrs.ConceptMap;
import org.openmrs.ConceptName;
import org.openmrs.ConceptNumeric;
import org.openmrs.Form;
import org.openmrs.api.APIException;
import org.openmrs.api.ConceptService;
import org.openmrs.api.context.Context;
import org.openmrs.module.phsurveillance.api.dao.FormWorkspaceDao;
import org.openmrs.util.OpenmrsConstants;

/**
 * Writes chosen forms to a package (see {@link FormPackage}) with everything the import needs to
 * check them on another server: every concept the forms use (and their answers and set members)
 * with all names, datatype, numeric details and mappings, encounter types, locations, other
 * metadata, the tags and the modules that give them, and a checksum.
 */
public class FormPackageExporter {
	
	/** Other metadata a form can name by uuid: table, type shown, name column. */
	static final String[][] OTHER_TABLES = { { "program", "Program", "name" },
	        { "program_workflow", "Program workflow", "uuid" }, { "program_workflow_state", "Program state", "uuid" },
	        { "drug", "Drug", "name" }, { "person_attribute_type", "Person attribute type", "name" },
	        { "patient_identifier_type", "Identifier type", "name" }, { "encounter_role", "Encounter role", "name" },
	        { "visit_type", "Visit type", "name" }, { "relationship_type", "Relationship type", "a_is_to_b" },
	        { "order_frequency", "Order frequency", "uuid" }, { "care_setting", "Care setting", "name" },
	        { "provider", "Provider", "identifier" }, { "role", "Role", "role" }, { "form", "Form", "name" } };
	
	private static final int MAX_CONCEPTS = 6000;
	
	private final FormWorkspaceDao dao;
	
	private final ConceptService concepts = Context.getConceptService();
	
	private final Map<String, Map<String, Object>> conceptOut = new LinkedHashMap<String, Map<String, Object>>();
	
	private final List<String> warnings = new ArrayList<String>();
	
	public FormPackageExporter(FormWorkspaceDao dao) {
		this.dao = dao;
	}
	
	/** Warnings for the person exporting (e.g. a Numeric concept without numeric details here). */
	public List<String> getWarnings() {
		return warnings;
	}
	
	public String export(List<String> formUuids, String serverName) {
		if (formUuids == null || formUuids.isEmpty())
			throw new APIException("Choose at least one form to export.");
		Map<String, Object> root = new LinkedHashMap<String, Object>();
		root.put("format", FormPackage.FORMAT);
		root.put("formatVersion", FormPackage.FORMAT_VERSION);
		root.put("exportedAt", new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssZ", Locale.ENGLISH).format(new Date()));
		root.put("exportedBy", Context.getAuthenticatedUser() == null ? "" : Context.getAuthenticatedUser().getUsername());
		Map<String, Object> source = new LinkedHashMap<String, Object>();
		source.put("server", serverName == null ? "" : serverName);
		source.put("openmrs", OpenmrsConstants.OPENMRS_VERSION_SHORT);
		source.put("htmlformentry", HtmlForms.version());
		source.put("modules", HtmlForms.modules());
		root.put("source", source);
		
		Map<String, String> tagModules = HtmlForms.tags();
		List<Object> forms = new ArrayList<Object>();
		Set<String> allTokens = new LinkedHashSet<String>();
		Map<String, String> roles = new LinkedHashMap<String, String>();
		Map<String, String> mappingRefs = new LinkedHashMap<String, String>();
		List<String> queue = new ArrayList<String>(new LinkedHashSet<String>(formUuids));
		Map<String, List<String>> parents = new HashMap<String, List<String>>();
		for (int qi = 0; qi < queue.size(); qi++) {
			String uuid = queue.get(qi);
			Form form = Context.getFormService().getFormByUuid(uuid);
			if (form == null)
				throw new APIException("Form not found: " + uuid);
			Object html = HtmlForms.byForm(form);
			if (html == null)
				throw new APIException("The form '" + form.getName() + "' has no HTML form and cannot be exported.");
			String xml = idsToUuids(HtmlForms.exportXml(html));
			// flowsheet parts go with the flowsheet (and theirs with them)
			List<Object> children = new ArrayList<Object>();
			for (String ref : FormPackage.childFormReferences(xml)) {
				Form child = childForm(ref);
				if (child == null) {
					warnings.add(form.getName() + ": the form it opens \"" + ref + "\" is not on this server.");
					continue;
				}
				if (child.getUuid().equals(form.getUuid()) || HtmlForms.byForm(child) == null)
					continue;
				if (!children.contains(child.getUuid()))
					children.add(child.getUuid());
				if (!queue.contains(child.getUuid()))
					queue.add(child.getUuid());
				List<String> ps = parents.get(child.getUuid());
				if (ps == null)
					parents.put(child.getUuid(), ps = new ArrayList<String>());
				if (!ps.contains(form.getName()))
					ps.add(form.getName());
			}
			Map<String, Object> f = new LinkedHashMap<String, Object>();
			f.put("uuid", form.getUuid());
			f.put("name", form.getName());
			f.put("version", form.getVersion());
			f.put("description", form.getDescription());
			f.put("published", form.getPublished());
			f.put("retired", form.getRetired());
			f.put("htmlFormUuid", HtmlForms.uuid(html));
			f.put("children", children);
			f.put("childOf", parents.containsKey(form.getUuid()) ? new ArrayList<Object>(parents.get(form.getUuid()))
			        : new ArrayList<Object>());
			f.put("encounterType", form.getEncounterType() == null ? null : form.getEncounterType().getUuid());
			Map<String, Object> tags = new LinkedHashMap<String, Object>();
			for (String t : FormPackage.tagNames(xml))
				if (tagModules.containsKey(t))
					tags.put(t, tagModules.get(t));
			f.put("tags", tags);
			Set<String> used = new LinkedHashSet<String>();
			for (Map.Entry<String, String> r : FormPackage.conceptReferences(xml).entrySet()) {
				String ref = r.getKey();
				Concept c = null;
				if (FormPackage.isMapping(ref)) {
					int i = ref.indexOf(':');
					List<Concept> found = concepts.getConceptsByMapping(ref.substring(i + 1), ref.substring(0, i), false);
					c = found.isEmpty() ? null : found.get(0);
					if (c != null)
						mappingRefs.put(ref, c.getUuid());
					else
						warnings.add(form.getName() + ": concept " + ref + " is not on this server.");
				} else if (ref.length() >= 36)
					c = concepts.getConceptByUuid(ref);
				if (c != null) {
					used.add(c.getUuid());
					if (!"question".equals(roles.get(c.getUuid())))
						roles.put(c.getUuid(), r.getValue());
				}
			}
			Set<String> tokens = FormPackage.tokens(xml);
			allTokens.addAll(tokens);
			f.put("xml", xml);
			f.put("tokens", new ArrayList<Object>(tokens));
			f.put("concepts", new ArrayList<Object>(used));
			forms.add(f);
		}
		root.put("forms", forms);
		
		// Every uuid of the XML, by kind
		Map<String, Object[]> conceptRows = byUuid("select c.uuid from concept c where c.uuid in (:u)", allTokens);
		for (String u : conceptRows.keySet())
			if (!roles.containsKey(u))
				roles.put(u, "other");
		collectConcepts(roles);
		root.put("concepts", conceptOut);
		root.put("mappingReferences", mappingRefs);
		
		List<Object> encounterTypes = new ArrayList<Object>();
		Set<String> etUuids = new LinkedHashSet<String>(allTokens);
		for (Object o : forms) {
			Object et = ((Map<?, ?>) o).get("encounterType");
			if (et != null)
				etUuids.add(et.toString());
		}
		for (Object[] r : byUuid(
		    "select uuid as et_uuid, name as et_name, description as et_description from encounter_type where uuid in (:u)",
		    etUuids).values())
			encounterTypes.add(row("uuid", r[0], "name", r[1], "description", r[2]));
		root.put("encounterTypes", encounterTypes);
		List<Object> locations = new ArrayList<Object>();
		for (Object[] r : byUuid(
		    "select l.uuid as l_uuid, l.name as l_name, p.name as parent_name from location l left join location p on p.location_id = l.parent_location "
		            + "where l.uuid in (:u)", allTokens).values())
			locations.add(row("uuid", r[0], "name", r[1], "parent", r[2]));
		root.put("locations", locations);
		List<Object> others = new ArrayList<Object>();
		Set<String> formUuidSet = new LinkedHashSet<String>(queue);
		for (String[] t : OTHER_TABLES)
			try {
				for (Object[] r : byUuid(
				    "select uuid as x_uuid, " + t[2] + " as x_name from " + t[0] + " where uuid in (:u)", allTokens)
				        .values())
					if (!("form".equals(t[0]) && formUuidSet.contains(r[0].toString())))
						others.add(row("type", t[1], "table", t[0], "uuid", r[0], "name", r[1]));
			}
			catch (RuntimeException ignored) {
				// table not on this server
			}
		root.put("references", others);
		root.put("checksum", FormPackage.checksum(forms));
		root.put("warnings", new ArrayList<Object>(warnings));
		return WorkspaceJson.write(root);
	}
	
	private Map<String, Object> row(Object... kv) {
		Map<String, Object> m = new LinkedHashMap<String, Object>();
		for (int i = 0; i < kv.length; i += 2)
			m.put(kv[i].toString(), kv[i + 1] == null ? null : kv[i + 1].toString());
		return m;
	}
	
	private Map<String, Object[]> byUuid(String sql, Set<String> uuids) {
		Map<String, Object[]> out = new LinkedHashMap<String, Object[]>();
		if (uuids.isEmpty())
			return out;
		List<String> all = new ArrayList<String>(uuids);
		for (int i = 0; i < all.size(); i += 500) {
			Map<String, Object> p = new HashMap<String, Object>();
			p.put("u", all.subList(i, Math.min(all.size(), i + 500)));
			for (Object[] r : dao.rows(sql, p))
				out.put(r[0].toString(), r);
		}
		return out;
	}
	
	/**
	 * Ids become uuids (ids differ on every server): concept ids in concept attributes and form ids
	 * of flowsheet parts (htmlformflowsheet formId), also when written in macros.
	 */
	String idsToUuids(String xml) {
		String out = FormPackage.mapReferences(xml, FormPackage.CONCEPT_ATTRIBUTE, new FormPackage.ValueMap() {
			
			@Override
			public String map(String value) {
				if (!value.matches("\\d{1,9}"))
					return null;
				Concept c = concepts.getConcept(Integer.valueOf(value));
				return c == null ? null : c.getUuid();
			}
		});
		return FormPackage.mapReferences(out, FormPackage.FORM_ATTRIBUTE, new FormPackage.ValueMap() {
			
			@Override
			public String map(String value) {
				Form f = childForm(value);
				return f == null || value.equals(f.getUuid()) ? null : f.getUuid();
			}
		});
	}
	
	/** A form named by a flowsheet: by uuid, id or name. */
	static Form childForm(String value) {
		String v = value.trim();
		if (v.isEmpty())
			return null;
		try {
			Form f = Context.getFormService().getFormByUuid(v);
			if (f == null && v.matches("\\d{1,9}"))
				f = Context.getFormService().getForm(Integer.valueOf(v));
			if (f == null)
				f = Context.getFormService().getForm(v);
			return f;
		}
		catch (RuntimeException e) {
			return null;
		}
	}
	
	/** The concepts used, then their answers and set members (members of members too). */
	private void collectConcepts(Map<String, String> roles) {
		Deque<Object[]> queue = new ArrayDeque<Object[]>();
		for (Map.Entry<String, String> e : roles.entrySet())
			queue.add(new Object[] { e.getKey(), e.getValue(), 0 });
		Set<String> numericRows = new LinkedHashSet<String>();
		while (!queue.isEmpty() && conceptOut.size() < MAX_CONCEPTS) {
			Object[] q = queue.poll();
			String uuid = (String) q[0];
			String role = (String) q[1];
			int depth = (Integer) q[2];
			Map<String, Object> existing = conceptOut.get(uuid);
			if (existing != null) {
				if ("question".equals(role))
					existing.put("role", role);
				continue;
			}
			Concept c = concepts.getConceptByUuid(uuid);
			if (c == null)
				continue;
			ConceptNumeric numeric = c instanceof ConceptNumeric ? (ConceptNumeric) c : null;
			if (numeric == null && c.getDatatype() != null && c.getDatatype().isNumeric()) {
				// a lazy proxy is never a ConceptNumeric: ask for it
				numeric = numericOf(concepts, c);
				if (numeric == null)
					numericRows.add(uuid);
			}
			Map<String, Object> j = describe(c, numeric, role);
			conceptOut.put(uuid, j);
			if (!"answer".equals(role) || depth == 0)
				for (ConceptAnswer a : c.getAnswers(false))
					if (a.getAnswerConcept() != null)
						queue.add(new Object[] { a.getAnswerConcept().getUuid(), "answer", depth + 1 });
			if (depth < 4)
				for (Concept member : c.getSetMembers())
					queue.add(new Object[] { member.getUuid(), "member", depth + 1 });
		}
		if (conceptOut.size() >= MAX_CONCEPTS)
			warnings.add("More than " + MAX_CONCEPTS + " concepts: export fewer forms at a time.");
		for (String u : numericRows) {
			Map<String, Object> j = conceptOut.get(u);
			j.put("numericMissing", true);
			warnings.add("Concept '" + j.get("name") + "' is Numeric but has no numeric details on this server "
			        + "(forms using it may not save here). It is exported as Numeric.");
		}
	}
	
	/** The numeric details of a Numeric concept (also when it was loaded as a lazy proxy), or null. */
	static ConceptNumeric numericOf(ConceptService service, Concept c) {
		if (c instanceof ConceptNumeric)
			return (ConceptNumeric) c;
		try {
			return service.getConceptNumeric(c.getConceptId());
		}
		catch (RuntimeException e) {
			return null;
		}
	}
	
	static Map<String, Object> describe(Concept c, ConceptNumeric numeric, String role) {
		Map<String, Object> j = new LinkedHashMap<String, Object>();
		j.put("uuid", c.getUuid());
		ConceptName fsn = c.getFullySpecifiedName(Context.getLocale());
		if (fsn == null)
			fsn = c.getName();
		j.put("name", fsn == null ? c.getUuid() : fsn.getName());
		j.put("role", role);
		j.put("datatype", c.getDatatype() == null ? null : c.getDatatype().getName());
		j.put("conceptClass", c.getConceptClass() == null ? null : c.getConceptClass().getName());
		j.put("isSet", c.getSet());
		j.put("retired", c.getRetired());
		List<Object> names = new ArrayList<Object>();
		for (ConceptName n : c.getNames(false)) {
			Map<String, Object> m = new LinkedHashMap<String, Object>();
			m.put("name", n.getName());
			m.put("locale", n.getLocale() == null ? "en" : n.getLocale().toString());
			m.put("type", n.getConceptNameType() == null ? "" : n.getConceptNameType().name());
			m.put("preferred", n.getLocalePreferred());
			names.add(m);
		}
		j.put("names", names);
		List<Object> descriptions = new ArrayList<Object>();
		for (ConceptDescription d : c.getDescriptions())
			if (d.getDescription() != null && !d.getDescription().trim().isEmpty()) {
				Map<String, Object> m = new LinkedHashMap<String, Object>();
				m.put("description", d.getDescription());
				m.put("locale", d.getLocale() == null ? "en" : d.getLocale().toString());
				descriptions.add(m);
			}
		j.put("descriptions", descriptions);
		if (numeric != null) {
			ConceptNumeric n = numeric;
			Map<String, Object> m = new LinkedHashMap<String, Object>();
			m.put("hiAbsolute", n.getHiAbsolute());
			m.put("hiCritical", n.getHiCritical());
			m.put("hiNormal", n.getHiNormal());
			m.put("lowAbsolute", n.getLowAbsolute());
			m.put("lowCritical", n.getLowCritical());
			m.put("lowNormal", n.getLowNormal());
			m.put("units", n.getUnits());
			m.put("allowDecimal", n.getAllowDecimal());
			m.put("displayPrecision", n.getDisplayPrecision());
			j.put("numeric", m);
		}
		if (c instanceof ConceptComplex)
			j.put("complexHandler", ((ConceptComplex) c).getHandler());
		List<Object> answers = new ArrayList<Object>();
		for (ConceptAnswer a : c.getAnswers(false))
			if (a.getAnswerConcept() != null)
				answers.add(a.getAnswerConcept().getUuid());
		j.put("answers", answers);
		List<Object> members = new ArrayList<Object>();
		for (Concept m : c.getSetMembers())
			members.add(m.getUuid());
		j.put("members", members);
		List<Object> maps = new ArrayList<Object>();
		for (ConceptMap m : c.getConceptMappings())
			if (m.getConceptReferenceTerm() != null && m.getConceptReferenceTerm().getConceptSource() != null) {
				Map<String, Object> x = new LinkedHashMap<String, Object>();
				x.put("source", m.getConceptReferenceTerm().getConceptSource().getName());
				x.put("code", m.getConceptReferenceTerm().getCode());
				x.put("type", m.getConceptMapType() == null ? "SAME-AS" : m.getConceptMapType().getName());
				maps.add(x);
			}
		j.put("mappings", maps);
		return j;
	}
	
	/** Name for the file: the form name for one form, else "N_forms". */
	public static String fileName(List<String> names) {
		String base = names.size() == 1 ? names.get(0) : names.size() + "_forms";
		base = base.replaceAll("[^A-Za-z0-9]+", "_").replaceAll("^_|_$", "");
		if (base.isEmpty())
			base = "forms";
		return base + "_" + new SimpleDateFormat("yyyyMMdd", Locale.ENGLISH).format(new Date()) + ".forms.json";
	}
	
	static List<String> sorted(Set<String> s) {
		List<String> l = new ArrayList<String>(s);
		Collections.sort(l);
		return l;
	}
}

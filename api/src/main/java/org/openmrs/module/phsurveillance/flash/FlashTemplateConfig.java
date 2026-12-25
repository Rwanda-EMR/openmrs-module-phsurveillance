package org.openmrs.module.phsurveillance.flash;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * The editable flash report templates, as kept in the setting
 * {@link FlashReportTemplates#GP_TEMPLATES}: one list of terms (each count the hospital collects,
 * with a key that never changes) and the services and sub-services that pick terms for their form.
 * Terms and services are retired, never deleted, so reports saved earlier keep their meaning.
 */
public class FlashTemplateConfig {
	
	public static final String NUMBER = "number", TEXT = "text";
	
	/** One count or note collected in flash reports. The key is stored with each value. */
	public static class Term {
		
		public String key;
		
		public String label;
		
		public String type = NUMBER;
		
		public boolean retired;
		
		public String getKey() {
			return key;
		}
		
		public String getLabel() {
			return label;
		}
		
		public String getType() {
			return type;
		}
		
		public boolean isRetired() {
			return retired;
		}
	}
	
	/** A term on a service's form, with the service's own wording of it (null: the term's label). */
	public static class FieldRef {
		
		public String key;
		
		public String label;
		
		public FieldRef(String key, String label) {
			this.key = key;
			this.label = label == null || label.trim().isEmpty() ? null : label.trim();
		}
		
		public String getKey() {
			return key;
		}
		
		public String getLabel() {
			return label;
		}
	}
	
	public static class ServiceDef {
		
		public String code;
		
		public String label;
		
		/** Code of the service this is a unit of, or null for a service. */
		public String parent;
		
		public List<String> hints = new ArrayList<String>();
		
		public boolean retired;
		
		public List<FieldRef> fields = new ArrayList<FieldRef>();
		
		/**
		 * UUIDs of the locations that report as this service: their flash report opens with it
		 * already chosen (the nurse can still change it). Sub-locations follow their nearest
		 * assigned parent. UUIDs not known on a server (templates copied from another hospital) are
		 * ignored there.
		 */
		public List<String> locations = new ArrayList<String>();
		
		public List<String> getLocations() {
			return locations;
		}
		
		public String getCode() {
			return code;
		}
		
		public String getLabel() {
			return label;
		}
		
		public String getParent() {
			return parent;
		}
		
		public List<String> getHints() {
			return hints;
		}
		
		public boolean isRetired() {
			return retired;
		}
		
		public List<FieldRef> getFields() {
			return fields;
		}
	}
	
	public final List<Term> terms = new ArrayList<Term>();
	
	public final List<ServiceDef> services = new ArrayList<ServiceDef>();
	
	public List<Term> getTerms() {
		return terms;
	}
	
	public List<ServiceDef> getServices() {
		return services;
	}
	
	public Term term(String key) {
		for (Term t : terms)
			if (t.key.equals(key))
				return t;
		return null;
	}
	
	public ServiceDef service(String code) {
		for (ServiceDef s : services)
			if (s.code.equals(code))
				return s;
		return null;
	}
	
	/** Services and units that use the term. */
	public List<ServiceDef> usedBy(String key) {
		List<ServiceDef> users = new ArrayList<ServiceDef>();
		for (ServiceDef s : services)
			for (FieldRef f : s.fields)
				if (f.key.equals(key)) {
					users.add(s);
					break;
				}
		return users;
	}
	
	public List<ServiceDef> children(String code) {
		List<ServiceDef> children = new ArrayList<ServiceDef>();
		for (ServiceDef s : services)
			if (code.equals(s.parent))
				children.add(s);
		return children;
	}
	
	/** Labels that read better than the first service's wording when a key is shared. */
	private static final Map<String, String> GENERIC = new HashMap<String, String>();
	static {
		GENERIC.put("patients", "Patients");
		GENERIC.put("deaths", "Deaths");
	}
	
	/** The configuration equal to the given (built-in) templates. */
	static FlashTemplateConfig fromServices(List<FlashReportTemplates.Service> list) {
		FlashTemplateConfig config = new FlashTemplateConfig();
		for (FlashReportTemplates.Service service : list)
			for (FlashReportTemplates.Field field : service.fields)
				if (config.term(field.key) == null) {
					Term t = new Term();
					t.key = field.key;
					t.label = GENERIC.containsKey(field.key) ? GENERIC.get(field.key) : field.label;
					t.type = field.type;
					config.terms.add(t);
				}
		for (FlashReportTemplates.Service service : list) {
			ServiceDef s = new ServiceDef();
			s.code = service.code;
			s.label = service.label;
			s.parent = service.parent;
			s.hints.addAll(service.nameHints);
			for (FlashReportTemplates.Field field : service.fields) {
				String termLabel = config.term(field.key).label;
				s.fields.add(new FieldRef(field.key, field.label.equals(termLabel) ? null : field.label));
			}
			config.services.add(s);
		}
		return config;
	}
	
	/** Templates as used by the forms and reports: retired terms are left off the forms. */
	List<FlashReportTemplates.Service> compile() {
		List<FlashReportTemplates.Service> list = new ArrayList<FlashReportTemplates.Service>();
		for (ServiceDef s : services) {
			List<FlashReportTemplates.Field> fields = new ArrayList<FlashReportTemplates.Field>();
			for (FieldRef f : s.fields) {
				Term t = term(f.key);
				if (t == null || t.retired)
					continue;
				fields.add(new FlashReportTemplates.Field(t.key, f.label != null ? f.label : t.label, t.type, null));
			}
			List<String> hints = new ArrayList<String>();
			for (String h : s.hints)
				if (h != null && !h.trim().isEmpty())
					hints.add(h.trim().toLowerCase(Locale.ENGLISH));
			list.add(new FlashReportTemplates.Service(s.code, s.label, s.parent, hints, s.retired, fields
			        .toArray(new FlashReportTemplates.Field[fields.size()])));
		}
		return list;
	}
	
	/** Throws IllegalArgumentException with a message for the administrator when not valid. */
	public void validate() {
		Set<String> keys = new HashSet<String>();
		for (Term t : terms) {
			if (t.key == null || !t.key.matches("[a-z0-9_]{1,40}"))
				throw new IllegalArgumentException("Term key \"" + t.key
				        + "\" must be 1 to 40 lower-case letters, digits or _.");
			if (!keys.add(t.key))
				throw new IllegalArgumentException("Two terms have the key \"" + t.key + "\".");
			checkLabel(t.label, "term " + t.key);
			if (!NUMBER.equals(t.type) && !TEXT.equals(t.type))
				throw new IllegalArgumentException("Term " + t.label + ": type must be number or text.");
		}
		Set<String> codes = new HashSet<String>();
		for (ServiceDef s : services) {
			if (s.code == null || !s.code.matches("[A-Z0-9_]{1,40}"))
				throw new IllegalArgumentException("Service code \"" + s.code
				        + "\" must be 1 to 40 capital letters, digits or _.");
			if (!codes.add(s.code))
				throw new IllegalArgumentException("Two services have the code \"" + s.code + "\".");
			checkLabel(s.label, "service " + s.code);
		}
		Map<String, ServiceDef> assigned = new HashMap<String, ServiceDef>();
		for (ServiceDef s : services) {
			if (s.parent != null) {
				ServiceDef parent = service(s.parent);
				if (parent == null)
					throw new IllegalArgumentException(s.label + ": its service " + s.parent + " does not exist.");
				if (parent.parent != null)
					throw new IllegalArgumentException(s.label + ": a unit cannot belong to another unit (" + parent.label
					        + ").");
			}
			for (String uuid : s.locations) {
				ServiceDef other = assigned.get(uuid);
				if (other != null)
					throw new IllegalArgumentException("A location is assigned to both " + other.label + " and " + s.label
					        + "; a location reports as one service only.");
				assigned.put(uuid, s);
			}
			Set<String> used = new HashSet<String>();
			for (FieldRef f : s.fields) {
				if (term(f.key) == null)
					throw new IllegalArgumentException(s.label + ": unknown term \"" + f.key + "\".");
				if (!used.add(f.key))
					throw new IllegalArgumentException(s.label + ": \"" + term(f.key).label + "\" is twice on the form.");
				if (f.label != null)
					checkLabel(f.label, s.label + " field " + f.key);
			}
		}
	}
	
	private static void checkLabel(String label, String what) {
		if (label == null || label.trim().isEmpty())
			throw new IllegalArgumentException("Give a name to " + what + ".");
		if (label.length() > 80)
			throw new IllegalArgumentException("The name of " + what + " is longer than 80 characters.");
	}
	
	/** A new key or code from a label, made unique among the taken ones. */
	public static String makeKey(String label, Set<String> taken, boolean upperCase) {
		String base = label == null ? "" : label.toLowerCase(Locale.ENGLISH).replace('é', 'e').replace('è', 'e')
		        .replaceAll("[^a-z0-9]+", "_").replaceAll("^_+|_+$", "");
		if (base.isEmpty())
			base = "item";
		if (base.length() > 34)
			base = base.substring(0, 34);
		if (upperCase)
			base = base.toUpperCase(Locale.ENGLISH);
		String key = base;
		for (int i = 2; taken.contains(key); i++)
			key = base + "_" + i;
		return key;
	}
	
	public Set<String> termKeys() {
		Set<String> keys = new HashSet<String>();
		for (Term t : terms)
			keys.add(t.key);
		return keys;
	}
	
	public Set<String> serviceCodes() {
		Set<String> codes = new HashSet<String>();
		for (ServiceDef s : services)
			codes.add(s.code);
		return codes;
	}
	
	public FlashTemplateConfig copy() {
		return fromJson(toJson());
	}
	
	// ---------------------------------------------------------------- JSON
	
	@SuppressWarnings("unchecked")
	public static FlashTemplateConfig fromJson(String text) {
		Object root = Json.parse(text);
		if (!(root instanceof Map))
			throw new IllegalArgumentException("The templates must be a JSON object with \"terms\" and \"services\".");
		Map<String, Object> map = (Map<String, Object>) root;
		FlashTemplateConfig config = new FlashTemplateConfig();
		for (Object o : list(map.get("terms"), "terms")) {
			Map<String, Object> m = object(o, "term");
			Term t = new Term();
			t.key = str(m.get("key"));
			t.label = str(m.get("label"));
			t.type = m.get("type") == null ? NUMBER : str(m.get("type"));
			t.retired = Boolean.TRUE.equals(m.get("retired"));
			config.terms.add(t);
		}
		for (Object o : list(map.get("services"), "services")) {
			Map<String, Object> m = object(o, "service");
			ServiceDef s = new ServiceDef();
			s.code = str(m.get("code"));
			s.label = str(m.get("label"));
			s.parent = str(m.get("parent"));
			s.retired = Boolean.TRUE.equals(m.get("retired"));
			if (m.get("hints") != null)
				for (Object h : list(m.get("hints"), "hints"))
					if (h != null)
						s.hints.add(String.valueOf(h));
			if (m.get("locations") != null)
				for (Object l : list(m.get("locations"), "locations"))
					if (l != null && !String.valueOf(l).trim().isEmpty() && !s.locations.contains(String.valueOf(l).trim()))
						s.locations.add(String.valueOf(l).trim());
			if (m.get("fields") != null)
				for (Object f : list(m.get("fields"), "fields")) {
					if (f instanceof String)
						s.fields.add(new FieldRef((String) f, null));
					else {
						Map<String, Object> fm = object(f, "field");
						s.fields.add(new FieldRef(str(fm.get("key")), str(fm.get("label"))));
					}
				}
			config.services.add(s);
		}
		return config;
	}
	
	private static List<Object> list(Object value, String what) {
		if (value == null)
			return new ArrayList<Object>();
		if (!(value instanceof List))
			throw new IllegalArgumentException("\"" + what + "\" must be a list.");
		@SuppressWarnings("unchecked")
		List<Object> list = (List<Object>) value;
		return list;
	}
	
	@SuppressWarnings("unchecked")
	private static Map<String, Object> object(Object value, String what) {
		if (!(value instanceof Map))
			throw new IllegalArgumentException("Each " + what + " must be a JSON object.");
		return (Map<String, Object>) value;
	}
	
	private static String str(Object value) {
		if (value == null)
			return null;
		String s = String.valueOf(value).trim();
		return s.isEmpty() ? null : s;
	}
	
	/** JSON text, one term or service per line so it reads well when copied between hospitals. */
	public String toJson() {
		StringBuilder out = new StringBuilder("{\n\"terms\": [\n");
		for (int i = 0; i < terms.size(); i++) {
			Term t = terms.get(i);
			out.append(" {\"key\":").append(q(t.key)).append(",\"label\":").append(q(t.label)).append(",\"type\":")
			        .append(q(t.type));
			if (t.retired)
				out.append(",\"retired\":true");
			out.append('}').append(i < terms.size() - 1 ? ",\n" : "\n");
		}
		out.append("],\n\"services\": [\n");
		for (int i = 0; i < services.size(); i++) {
			ServiceDef s = services.get(i);
			out.append(" {\"code\":").append(q(s.code)).append(",\"label\":").append(q(s.label));
			if (s.parent != null)
				out.append(",\"parent\":").append(q(s.parent));
			if (s.retired)
				out.append(",\"retired\":true");
			out.append(",\"hints\":[");
			for (int h = 0; h < s.hints.size(); h++)
				out.append(h == 0 ? "" : ",").append(q(s.hints.get(h)));
			out.append("],\"fields\":[");
			for (int f = 0; f < s.fields.size(); f++) {
				FieldRef ref = s.fields.get(f);
				out.append(f == 0 ? "" : ",");
				if (ref.label == null)
					out.append(q(ref.key));
				else
					out.append("{\"key\":").append(q(ref.key)).append(",\"label\":").append(q(ref.label)).append('}');
			}
			out.append(']');
			if (!s.locations.isEmpty()) {
				out.append(",\"locations\":[");
				for (int l = 0; l < s.locations.size(); l++)
					out.append(l == 0 ? "" : ",").append(q(s.locations.get(l)));
				out.append(']');
			}
			out.append('}').append(i < services.size() - 1 ? ",\n" : "\n");
		}
		return out.append("]\n}\n").toString();
	}
	
	/** JSON string; unlike FlashReportTemplates.json it keeps &lt; &gt; &amp; readable. */
	private static String q(String value) {
		if (value == null)
			return "null";
		StringBuilder out = new StringBuilder("\"");
		for (char c : value.toCharArray()) {
			if (c == '"' || c == '\\')
				out.append('\\').append(c);
			else if (c < 0x20)
				out.append(String.format("\\u%04x", (int) c));
			else
				out.append(c);
		}
		return out.append('"').toString();
	}
	
	/** Code of the service (not retired) the location is assigned to, or null. */
	public String assignedService(String locationUuid) {
		if (locationUuid == null)
			return null;
		for (ServiceDef s : services)
			if (!s.retired && s.locations.contains(locationUuid))
				return s.code;
		return null;
	}
}

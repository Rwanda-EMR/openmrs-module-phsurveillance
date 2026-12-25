package org.openmrs.module.phsurveillance.formworkspace;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.openmrs.util.OpenmrsUtil;

/**
 * What the export and the import of form packages share: the file format, reading references out of
 * a form's XML, rewriting them, the checksum, and the configuration files of forms.
 * <p>
 * A package is one JSON file: {@code format}, {@code formatVersion}, {@code source} (server,
 * versions), {@code forms} (each with its XML, encounter type, tags used, concepts used),
 * {@code concepts} (names in every locale, datatype, class, numeric details, answers, set members,
 * mappings), {@code encounterTypes}, {@code locations}, {@code references} (other metadata the
 * forms use) and {@code checksum} (SHA-256 of the forms, to see a damaged or edited file).
 */
public final class FormPackage {
	
	public static final String FORMAT = "phsurveillance-forms";
	
	public static final int FORMAT_VERSION = 1;
	
	/** A uuid as OpenMRS servers use them: 36 characters, also CIEL style (5089AAAA...) or 38. */
	static final Pattern TOKEN = Pattern.compile("(?<![A-Za-z0-9_-])([A-Za-z0-9-]{36,38})(?![A-Za-z0-9_-])");
	
	static final Pattern ATTRIBUTE = Pattern.compile("([A-Za-z_][\\w:.-]*)\\s*=\\s*(\"([^\"]*)\"|'([^']*)')");
	
	static final Pattern TAG = Pattern.compile("<([A-Za-z][\\w:.-]*)");
	
	static final Pattern ROOT = Pattern.compile("<htmlform\\b[^>]*>", Pattern.CASE_INSENSITIVE);
	
	/** Attributes naming the question of a field (others, e.g. answerConceptIds, name answers). */
	static final Pattern QUESTION_ATTRIBUTE = Pattern.compile("(?i)conceptids?|groupingconceptid|concept");
	
	static final Pattern CONCEPT_ATTRIBUTE = Pattern.compile("(?i)(?!data-).*concept.*"); // data-* = HTML labels, not references
	
	private FormPackage() {
	}
	
	/** Tokens that look like uuids, in order of appearance. */
	static Set<String> tokens(String xml) {
		Set<String> out = new LinkedHashSet<String>();
		Matcher m = TOKEN.matcher(xml);
		while (m.find())
			out.add(m.group(1));
		return out;
	}
	
	static final Pattern MACROS = Pattern.compile("(?s)(<macros>)(.*?)(</macros>)");
	
	/**
	 * Attributes naming another form (flowsheets: htmlformflowsheet formId, encounterForm
	 * formUuid).
	 */
	static final Pattern FORM_ATTRIBUTE = Pattern.compile("(?i)formid|formuuid");
	
	/** Macros of the form: reference ("$@NAME@", "$name") -> value. */
	static Map<String, String> macros(String xml) {
		Map<String, String> out = new LinkedHashMap<String, String>();
		Matcher m = MACROS.matcher(xml.replaceAll("(?s)<!--.*?-->", ""));
		while (m.find())
			for (String line : m.group(2).split("\\r?\\n")) {
				int i = line.indexOf('=');
				if (i > 0)
					out.put("$" + line.substring(0, i).trim(), line.substring(i + 1).trim());
			}
		return out;
	}
	
	/** A value as written ("RWANDA: 1295", " uuid ") made comparable ("RWANDA:1295", "uuid"). */
	static String normalise(String value) {
		String v = value.trim();
		if (isMapping(v)) {
			int i = v.indexOf(':');
			return v.substring(0, i).trim() + ":" + v.substring(i + 1).trim();
		}
		return v;
	}
	
	/** Changes a value, or null to keep it. */
	interface ValueMap {
		
		String map(String value);
	}
	
	/**
	 * Applies a change to each value (comma separated) of the attributes whose name matches, and to
	 * the macro values those attributes use. The root &lt;htmlform&gt; is left as it is.
	 */
	static String mapReferences(String xml, Pattern names, ValueMap fn) {
		Map<String, String> macros = macros(xml);
		Set<String> used = new LinkedHashSet<String>();
		Matcher root = ROOT.matcher(xml);
		int rootStart = root.find() ? root.start() : -1, rootEnd = rootStart < 0 ? -1 : root.end();
		StringBuffer sb = new StringBuffer();
		Matcher m = ATTRIBUTE.matcher(xml);
		while (m.find()) {
			String whole = m.group(0);
			if (names.matcher(m.group(1)).matches() && !(m.start() >= rootStart && m.end() <= rootEnd)) {
				boolean dq = m.group(3) != null;
				String[] parts = (dq ? m.group(3) : m.group(4)).split(",", -1);
				boolean changed = false;
				for (int i = 0; i < parts.length; i++) {
					String t = parts[i].trim();
					if (t.isEmpty())
						continue;
					if (macros.containsKey(t)) {
						used.add(t);
						continue;
					}
					String to = fn.map(t);
					if (to != null && !to.equals(t)) {
						parts[i] = parts[i].replace(t, to);
						changed = true;
					}
				}
				if (changed) {
					String q = dq ? "\"" : "'";
					whole = whole.substring(0, whole.indexOf('=') + 1) + q + String.join(",", parts) + q;
				}
			}
			m.appendReplacement(sb, Matcher.quoteReplacement(whole));
		}
		m.appendTail(sb);
		String out = sb.toString();
		if (used.isEmpty())
			return out;
		sb = new StringBuffer();
		m = MACROS.matcher(out);
		while (m.find()) {
			StringBuilder body = new StringBuilder();
			for (String line : m.group(2).split("(?<=\\n)", -1)) {
				int i = line.indexOf('=');
				if (i > 0 && used.contains("$" + line.substring(0, i).trim())) {
					String rest = line.substring(i + 1);
					String v = rest.trim();
					String to = v.isEmpty() ? null : fn.map(v);
					if (to != null && !to.equals(v))
						line = line.substring(0, i + 1) + rest.replace(v, to);
				}
				body.append(line);
			}
			m.appendReplacement(sb, Matcher.quoteReplacement(m.group(1) + body + m.group(3)));
		}
		m.appendTail(sb);
		return sb.toString();
	}
	
	/**
	 * References in the attributes that name concepts (macros expanded): value (uuid, SOURCE:CODE
	 * mapping or id) -> "question" when it is the question of a field, else "answer".
	 */
	static Map<String, String> conceptReferences(String xml) {
		Map<String, String> macros = macros(xml);
		Map<String, String> out = new LinkedHashMap<String, String>();
		Matcher m = ATTRIBUTE.matcher(xml);
		while (m.find()) {
			String name = m.group(1);
			if (!CONCEPT_ATTRIBUTE.matcher(name).matches())
				continue;
			String value = m.group(3) != null ? m.group(3) : m.group(4);
			boolean question = QUESTION_ATTRIBUTE.matcher(name).matches();
			for (String v : value.split(",")) {
				v = v.trim();
				if (macros.containsKey(v))
					v = macros.get(v);
				v = normalise(v);
				if (v.isEmpty() || v.startsWith("$"))
					continue;
				if (question || !out.containsKey(v))
					out.put(v, question ? "question" : "answer");
			}
		}
		return out;
	}
	
	/** Other forms this form opens (flowsheet parts): values (uuid, id or name), macros expanded. */
	static Set<String> childFormReferences(String xml) {
		Map<String, String> macros = macros(xml);
		Set<String> out = new LinkedHashSet<String>();
		Matcher root = ROOT.matcher(xml);
		int rootEnd = root.find() ? root.end() : -1;
		Matcher m = ATTRIBUTE.matcher(xml);
		while (m.find()) {
			if (!FORM_ATTRIBUTE.matcher(m.group(1)).matches() || m.end() <= rootEnd)
				continue;
			for (String v : (m.group(3) != null ? m.group(3) : m.group(4)).split(",")) {
				v = v.trim();
				if (macros.containsKey(v))
					v = macros.get(v);
				if (!v.isEmpty() && !v.startsWith("$"))
					out.add(v);
			}
		}
		return out;
	}
	
	/** SOURCE:CODE values among concept references ("RWANDA: 1295" too). */
	static boolean isMapping(String reference) {
		String r = reference.trim();
		int i = r.indexOf(':');
		if (i <= 0 || i >= r.length() - 1 || r.startsWith("http"))
			return false;
		return r.substring(0, i).trim().matches("[A-Za-z0-9 ._-]+") && r.substring(i + 1).trim().matches("[A-Za-z0-9._-]+");
	}
	
	/** Tag names used in the XML. */
	static Set<String> tagNames(String xml) {
		Set<String> out = new LinkedHashSet<String>();
		Matcher m = TAG.matcher(xml);
		while (m.find())
			out.add(m.group(1));
		return out;
	}
	
	/**
	 * Replaces uuid tokens, and SOURCE:CODE references inside concept attributes, found in the map.
	 */
	static String rewrite(String xml, final Map<String, String> replace) {
		if (replace.isEmpty())
			return xml;
		StringBuffer sb = new StringBuffer();
		Matcher m = TOKEN.matcher(xml);
		while (m.find()) {
			String to = replace.get(m.group(1));
			m.appendReplacement(sb, Matcher.quoteReplacement(to != null ? to : m.group(1)));
		}
		m.appendTail(sb);
		String out = sb.toString();
		boolean mappings = false;
		for (String k : replace.keySet())
			if (isMapping(k))
				mappings = true;
		if (!mappings)
			return out;
		return mapReferences(out, CONCEPT_ATTRIBUTE, new ValueMap() {
			
			@Override
			public String map(String value) {
				return isMapping(value) ? replace.get(normalise(value)) : null;
			}
		});
	}
	
	static String sha256(String text) {
		try {
			byte[] d = MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8));
			StringBuilder sb = new StringBuilder();
			for (byte b : d)
				sb.append(String.format("%02x", b));
			return sb.toString();
		}
		catch (NoSuchAlgorithmException e) {
			throw new IllegalStateException(e);
		}
	}
	
	/** Checksum of the forms of a package: uuid and XML of each form, in order. */
	@SuppressWarnings("unchecked")
	static String checksum(List<Object> forms) {
		StringBuilder sb = new StringBuilder();
		for (Object o : forms) {
			Map<String, Object> f = (Map<String, Object>) o;
			sb.append(f.get("uuid")).append('\n').append(f.get("xml")).append('\n');
		}
		return sha256(sb.toString());
	}
	
	// ---- configuration/htmlforms ----
	
	static File configurationFolder() {
		return new File(new File(OpenmrsUtil.getApplicationDataDirectory(), "configuration"), "htmlforms");
	}
	
	/**
	 * Files of configuration/htmlforms whose root element is the form (formUuid on
	 * &lt;htmlform&gt;; a flowsheet naming the form in &lt;encounterForm formUuid&gt; is not one of
	 * them).
	 */
	static List<File> configurationFiles(String formUuid) {
		List<File> out = new ArrayList<File>();
		File dir = configurationFolder();
		if (formUuid == null || !dir.isDirectory())
			return out;
		List<File> all = new ArrayList<File>();
		collect(dir, all, 0);
		for (File f : all)
			try {
				String head = readHead(f);
				Matcher root = ROOT.matcher(head);
				if (root.find() && formUuid.equalsIgnoreCase(rootAttribute(root.group(), "formUuid")))
					out.add(f);
			}
			catch (IOException ignored) {}
		return out;
	}
	
	private static void collect(File dir, List<File> out, int depth) {
		File[] files = dir.listFiles();
		if (files == null || depth > 6)
			return;
		for (File f : files)
			if (f.isDirectory())
				collect(f, out, depth + 1);
			else if (f.getName().toLowerCase().endsWith(".xml"))
				out.add(f);
	}
	
	private static String readHead(File f) throws IOException {
		byte[] all = Files.readAllBytes(f.toPath());
		int n = Math.min(all.length, 8192);
		return new String(all, 0, n, StandardCharsets.UTF_8);
	}
	
	static String read(File f) throws IOException {
		return new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8);
	}
	
	static String rootAttribute(String rootTag, String name) {
		Matcher m = Pattern.compile("\\b" + Pattern.quote(name) + "\\s*=\\s*(\"([^\"]*)\"|'([^']*)')").matcher(rootTag);
		return m.find() ? (m.group(2) != null ? m.group(2) : m.group(3)) : null;
	}
	
	static String setRootAttribute(String rootTag, String name, String value) {
		Matcher m = Pattern.compile("\\b" + Pattern.quote(name) + "\\s*=\\s*(\"[^\"]*\"|'[^']*')").matcher(rootTag);
		String v = name + "=\"" + value.replace("&", "&amp;").replace("\"", "&quot;") + "\"";
		if (m.find())
			return rootTag.substring(0, m.start()) + v + rootTag.substring(m.end());
		int end = rootTag.endsWith("/>") ? rootTag.length() - 2 : rootTag.length() - 1;
		return rootTag.substring(0, end) + " " + v + rootTag.substring(end);
	}
	
	/**
	 * The content to write in a configuration file of the form: the new XML, with the root
	 * attributes of the file (formUuid, formName, encounter type, htmlformUuid...) kept, and the
	 * version of the new form.
	 */
	static String forConfigurationFile(String oldFile, String newXml, String version) {
		Matcher oldRoot = ROOT.matcher(oldFile);
		Matcher newRoot = ROOT.matcher(newXml);
		if (!oldRoot.find() || !newRoot.find())
			return newXml;
		String root = oldRoot.group();
		Matcher a = ATTRIBUTE.matcher(newRoot.group());
		while (a.find()) {
			String name = a.group(1);
			if (rootAttribute(root, name) == null && !name.toLowerCase().startsWith("form")
			        && !name.equalsIgnoreCase("htmlformUuid"))
				root = setRootAttribute(root, name, a.group(3) != null ? a.group(3) : a.group(4));
		}
		if (version != null && rootAttribute(root, "formVersion") != null)
			root = setRootAttribute(root, "formVersion", version);
		String prefix = oldFile.substring(0, oldRoot.start());
		return prefix + root + newXml.substring(newRoot.end());
	}
	
	static String str(Object o) {
		return o == null ? null : o.toString();
	}
	
	static boolean bool(Object o) {
		return o != null && ("true".equalsIgnoreCase(o.toString()) || "1".equals(o.toString()));
	}
}

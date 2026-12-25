package org.openmrs.module.phsurveillance.formworkspace;

import java.io.StringReader;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.xml.parsers.DocumentBuilderFactory;

import org.openmrs.Concept;
import org.openmrs.api.ConceptService;
import org.openmrs.api.context.Context;
import org.xml.sax.InputSource;

/**
 * Keeps the fields of this server's form when it is replaced by an imported one (same rules as
 * merge_fields.py of the form packages). A field is an &lt;obs&gt; (conceptId / conceptIds) or an
 * &lt;obsgroup&gt; (groupingConceptId); it is missing when none of its concepts is used by a field
 * of the new form. Each missing field is copied with its surroundings (the largest enclosing block
 * holding only missing fields and plain HTML), exactly as on this server, into one box before the
 * new form's &lt;submit&gt;. Not copied: old diagnosis fields when the new form has the ICD-11
 * widget, fields whose concept is not here, a field inside an obsgroup the new form also has, the
 * department popup block, the department question when the new form asks it with another concept.
 */
public class FormFieldMerge {
	
	static final String[] FIELD_ATTRS = { "conceptId", "conceptIds", "groupingConceptId" };
	
	static final Set<String> SAFE = new HashSet<String>(
	        Arrays.asList(("a abbr b big blockquote br caption center code col "
	                + "colgroup dd div dl dt em fieldset font h1 h2 h3 h4 h5 h6 hr i img label legend li ol p pre small span strong "
	                + "sub sup table tbody td tfoot th thead tr u ul obs obsgroup lookup uimessage").split(" ")));
	
	static final Map<String, String[]> WRAP = new HashMap<String, String[]>();
	static {
		for (String t : new String[] { "tr", "tbody", "thead" })
			WRAP.put(t, new String[] { "<table>", "</table>" });
		WRAP.put("td", new String[] { "<table><tr>", "</tr></table>" });
		WRAP.put("th", new String[] { "<table><tr>", "</tr></table>" });
		WRAP.put("li", new String[] { "<ul>", "</ul>" });
		WRAP.put("dt", new String[] { "<dl>", "</dl>" });
		WRAP.put("dd", new String[] { "<dl>", "</dl>" });
	}
	
	static final String SKIP_CLASS = "dept-popup-field";
	
	/** Primary / Secondary / Presumptive ICD diagnosis: replaced by the ICD-11 widget. */
	static final Set<String> ICD_REPLACED = new HashSet<String>(Arrays.asList("2dce81f9-3874-4247-b441-6369ca0725c2",
	    "afb8006f-e7c4-45bd-82bd-16f6e4b4b51d", "08dd5ecf-b381-47ea-a0f1-cd91a65505f7"));
	
	/** The same question under different concepts on different servers (department). */
	static final List<Set<String>> EQUIV = Collections.singletonList((Set<String>) new HashSet<String>(Arrays.asList(
	    "9b42e3b9-c648-4025-95db-8b72757e57d1", "676ad94a-b005-4354-9d49-d408432bbe5f",
	    "6637aa82-1466-464d-92d8-e6dda73ac295")));
	
	public static class Result {
		
		public String xml;
		
		public final List<String> copied = new ArrayList<String>();
		
		public final List<String> notCopied = new ArrayList<String>();
		
		public int fieldsCopied;
	}
	
	// ---- a small XML reader that keeps character offsets ----
	
	static class Node {
		
		final String tag;
		
		final Map<String, String> attrs;
		
		final int start;
		
		int end;
		
		final Node parent;
		
		final List<Node> children = new ArrayList<Node>();
		
		Node(String tag, Map<String, String> attrs, int start, Node parent) {
			this.tag = tag;
			this.attrs = attrs;
			this.start = start;
			this.parent = parent;
		}
		
		List<Node> walk() {
			List<Node> out = new ArrayList<Node>();
			walk(out);
			return out;
		}
		
		private void walk(List<Node> out) {
			out.add(this);
			for (Node c : children)
				c.walk(out);
		}
		
		String attr(String name) {
			return attrs.get(name);
		}
	}
	
	static int tagEnd(String s, int i) {
		char q = 0;
		for (; i < s.length(); i++) {
			char c = s.charAt(i);
			if (q != 0) {
				if (c == q)
					q = 0;
			} else if (c == '"' || c == '\'')
				q = c;
			else if (c == '>')
				return i + 1;
		}
		throw new IllegalArgumentException("unterminated tag");
	}
	
	static Node parse(String s) {
		Node root = new Node("#doc", new HashMap<String, String>(), 0, null);
		root.end = s.length();
		List<Node> stack = new ArrayList<Node>();
		stack.add(root);
		int i = 0;
		while (true) {
			int j = s.indexOf('<', i);
			if (j < 0)
				break;
			if (s.startsWith("<!--", j)) {
				int k = s.indexOf("-->", j);
				if (k < 0)
					break;
				i = k + 3;
			} else if (s.startsWith("<![CDATA[", j)) {
				int k = s.indexOf("]]>", j);
				if (k < 0)
					break;
				i = k + 3;
			} else if (s.startsWith("<?", j)) {
				int k = s.indexOf("?>", j);
				if (k < 0)
					break;
				i = k + 2;
			} else if (s.startsWith("<!", j)) {
				i = tagEnd(s, j);
			} else if (s.startsWith("</", j)) {
				int e = tagEnd(s, j);
				String name = s.substring(j + 2, e - 1).trim();
				for (int k = stack.size() - 1; k > 0; k--)
					if (stack.get(k).tag.equals(name)) {
						while (stack.size() > k + 1)
							stack.remove(stack.size() - 1).end = j;
						stack.remove(k).end = e;
						break;
					}
				i = e;
			} else {
				int e = tagEnd(s, j);
				String inner = s.substring(j + 1, e - 1);
				boolean selfClose = inner.trim().endsWith("/");
				Matcher nm = Pattern.compile("^\\s*([A-Za-z_][\\w:.-]*)").matcher(inner);
				if (!nm.find()) {
					i = e;
					continue;
				}
				Map<String, String> attrs = new LinkedHashMap<String, String>();
				Matcher a = FormPackage.ATTRIBUTE.matcher(inner.substring(nm.end()));
				while (a.find())
					attrs.put(a.group(1), a.group(3) != null ? a.group(3) : a.group(4));
				Node parent = stack.get(stack.size() - 1);
				Node n = new Node(nm.group(1), attrs, j, parent);
				parent.children.add(n);
				if (selfClose)
					n.end = e;
				else if (n.tag.equalsIgnoreCase("script") || n.tag.equalsIgnoreCase("style")) {
					int k = s.indexOf("</" + n.tag, e);
					n.end = k < 0 ? s.length() : tagEnd(s, k);
					e = n.end;
				} else
					stack.add(n);
				i = e;
			}
		}
		while (stack.size() > 1)
			stack.remove(stack.size() - 1).end = s.length();
		return root;
	}
	
	// ---- concepts ----
	
	private ConceptService cs;
	
	private ConceptService cs() {
		if (cs == null)
			cs = Context.getConceptService();
		return cs;
	}
	
	private final Map<String, String> resolved = new HashMap<String, String>();
	
	static Map<String, String> macros(String text) {
		Map<String, String> out = new HashMap<String, String>();
		Matcher m = Pattern.compile("@([^@\\s=]+)@\\s*=\\s*([^\\n<]+)").matcher(text.replaceAll("(?s)<!--.*?-->", ""));
		while (m.find())
			out.put(m.group(1), m.group(2).trim());
		return out;
	}
	
	/** This server's concept uuid for a reference (uuid, id, SOURCE:CODE, $@macro@), or null. */
	String conceptOf(String value, Map<String, String> macros) {
		String v = value.trim();
		Matcher m = Pattern.compile("^\\$@([^@]+)@$").matcher(v);
		if (m.find())
			v = macros.containsKey(m.group(1)) ? macros.get(m.group(1)) : "";
		if (v.isEmpty() || v.startsWith("$"))
			return null;
		if (resolved.containsKey(v))
			return resolved.get(v);
		Concept c = null;
		try {
			if (v.matches("\\d{1,9}"))
				c = cs().getConcept(Integer.valueOf(v));
			else if (FormPackage.isMapping(v)) {
				int i = v.indexOf(':');
				List<Concept> l = cs().getConceptsByMapping(v.substring(i + 1).trim(), v.substring(0, i).trim(), false);
				c = l.isEmpty() ? null : l.get(0);
			} else
				c = cs().getConceptByUuid(v);
		}
		catch (RuntimeException ignored) {}
		String u = c == null ? null : c.getUuid();
		resolved.put(v, u);
		return u;
	}
	
	static boolean isField(Node n) {
		return ("obs".equals(n.tag) && (n.attrs.containsKey("conceptId") || n.attrs.containsKey("conceptIds")))
		        || ("obsgroup".equals(n.tag) && n.attrs.containsKey("groupingConceptId"));
	}
	
	/** Concept uuids of a field (null for a reference not on this server). */
	List<String> concepts(Node n, Map<String, String> macros) {
		List<String> out = new ArrayList<String>();
		for (String a : FIELD_ATTRS) {
			String v = n.attr(a);
			if (v == null || ("obsgroup".equals(n.tag) != "groupingConceptId".equals(a)))
				continue;
			for (String part : v.split(","))
				if (!part.trim().isEmpty())
					out.add(conceptOf(part, macros));
		}
		return out;
	}
	
	static String label(Node n) {
		StringBuilder sb = new StringBuilder("<" + n.tag);
		for (String a : FIELD_ATTRS)
			if (n.attr(a) != null)
				sb.append(' ').append(a).append("=\"").append(n.attr(a)).append('"');
		return sb.append('>').toString();
	}
	
	String conceptName(String uuid) {
		Concept c = uuid == null ? null : cs().getConceptByUuid(uuid);
		return c == null || c.getName() == null ? "" : c.getName().getName();
	}
	
	/** The new form with the fields only this server's form has. */
	public Result merge(String serverXml, String newXml) {
		Result r = new Result();
		r.xml = newXml;
		Node sroot, proot;
		try {
			sroot = parse(serverXml);
			proot = parse(newXml);
		}
		catch (RuntimeException e) {
			r.notCopied.add("The forms could not be read to compare their fields: " + e.getMessage());
			return r;
		}
		Map<String, String> smac = macros(serverXml), pmac = macros(newXml);
		Set<String> pset = new HashSet<String>();
		for (Node n : proot.walk())
			if (isField(n))
				for (String c : concepts(n, pmac))
					if (c != null)
						pset.add(c);
		boolean icd = Pattern.compile("<icd11Diagnoses\\b").matcher(newXml.replaceAll("(?s)<!--.*?-->", "")).find();
		Set<String> equivAdded = new HashSet<String>();
		for (Set<String> g : EQUIV) {
			Set<String> inPkg = new HashSet<String>(g);
			inPkg.retainAll(pset);
			if (!inPkg.isEmpty()) {
				for (String u : g)
					if (pset.add(u))
						equivAdded.add(u);
			}
		}
		Map<Node, Boolean> missing = new IdentityHashMap<Node, Boolean>();
		for (Node n : sroot.walk()) {
			if (!isField(n))
				continue;
			boolean popup = false;
			for (Node a = n; a != null; a = a.parent)
				if (a.attr("class") != null && Arrays.asList(a.attr("class").split("\\s+")).contains(SKIP_CLASS))
					popup = true;
			if (popup)
				continue;
			List<String> cs = concepts(n, smac);
			boolean any = false, inPkg = false, viaEquiv = false, icdField = false;
			for (String c : cs)
				if (c != null) {
					any = true;
					if (pset.contains(c))
						inPkg = true;
					if (equivAdded.contains(c))
						viaEquiv = true;
					if (icd && ICD_REPLACED.contains(c))
						icdField = true;
				}
			if (icdField) {
				r.notCopied.add("Replaced by the ICD-11 diagnosis widget of the new form: " + label(n));
				continue;
			}
			if (inPkg) {
				if (viaEquiv)
					r.notCopied.add("Same question as a field of the new form (department): " + label(n));
				continue;
			}
			if (!any) {
				r.notCopied.add("Concept not on this server: " + label(n));
				continue;
			}
			missing.put(n, true);
		}
		List<Node> units = new ArrayList<Node>();
		for (Node n : missing.keySet()) {
			Node grp = null;
			for (Node a = n.parent; a != null; a = a.parent)
				if ("obsgroup".equals(a.tag)) {
					grp = a;
					break;
				}
			if (grp != null && missing.containsKey(grp))
				continue;
			if (grp != null) {
				r.notCopied.add("Inside a group the new form also has (" + grp.attr("groupingConceptId") + "): " + label(n));
				continue;
			}
			units.add(n);
		}
		Map<Node, Boolean> blockSet = new IdentityHashMap<Node, Boolean>();
		for (Node n : units) {
			Node b = n;
			while (b.parent != null && !"#doc".equals(b.parent.tag) && SAFE.contains(b.parent.tag)
			        && onlyMissingAndSafe(b.parent, missing))
				b = b.parent;
			blockSet.put(b, true);
		}
		List<Node> blocks = new ArrayList<Node>(blockSet.keySet());
		Collections.sort(blocks, new Comparator<Node>() {
			
			@Override
			public int compare(Node a, Node b) {
				return a.start - b.start;
			}
		});
		List<Node> outer = new ArrayList<Node>();
		for (Node b : blocks) {
			Node last = outer.isEmpty() ? null : outer.get(outer.size() - 1);
			if (last != null && b.start >= last.start && b.end <= last.end)
				continue;
			outer.add(b);
		}
		if (outer.isEmpty())
			return r;
		Set<String> pids = new HashSet<String>();
		for (Node n : proot.walk())
			if (n.attr("id") != null)
				pids.add(n.attr("id"));
		StringBuilder pieces = new StringBuilder();
		for (Node b : outer) {
			String frag = serverXml.substring(b.start, b.end);
			Matcher mm = Pattern.compile("\\$@([^@]+)@").matcher(frag);
			StringBuffer sb = new StringBuffer();
			while (mm.find())
				mm.appendReplacement(sb,
				    Matcher.quoteReplacement(smac.containsKey(mm.group(1)) ? smac.get(mm.group(1)) : mm.group()));
			mm.appendTail(sb);
			frag = sb.toString();
			for (Node x : b.walk()) {
				String id = x.attr("id");
				if (id != null && pids.contains(id)) {
					frag = frag.replaceAll("(\\sid=\")" + Pattern.quote(id) + "(\")", "$1" + Matcher.quoteReplacement(id)
					        + "_kept$2");
					r.notCopied.add("id \"" + id + "\" already used by the new form: renamed " + id + "_kept");
				}
			}
			String[] w = WRAP.containsKey(b.tag) ? WRAP.get(b.tag) : new String[] { "", "" };
			if ("obs".equals(b.tag) && b.attr("labelText") == null && b.attr("labelCode") == null) {
				String name = "";
				for (String c : concepts(b, smac))
					if (c != null && name.isEmpty())
						name = conceptName(c);
				frag = "<p><b>" + name.replace("&", "&amp;").replace("<", "&lt;") + "</b> " + frag + "</p>";
			}
			pieces.append(w[0]).append(frag).append(w[1]).append('\n');
			List<String> fl = new ArrayList<String>();
			for (Node x : b.walk())
				if (isField(x) && missing.containsKey(x) && !insideMissingGroup(x, missing)) {
					String name = "";
					for (String c : concepts(x, smac))
						if (c != null && name.isEmpty())
							name = conceptName(c);
					fl.add(name.isEmpty() ? label(x) : name);
				}
			r.fieldsCopied += fl.size();
			r.copied.addAll(fl);
		}
		String box = "\n<!-- fields this server's previous version had and the imported version has not -->\n"
		        + "<div class=\"kept-server-fields\" style=\"border:1px solid #bbb; padding:8px; margin:12px 0;\">\n"
		        + "<h4>Additional fields (from this hospital's previous version of the form)</h4>\n" + pieces + "</div>\n";
		Node submit = null;
		for (Node n : proot.walk())
			if ("submit".equals(n.tag)) {
				submit = n;
				break;
			}
		if (submit != null)
			while (submit.parent != null && !"#doc".equals(submit.parent.tag) && !"htmlform".equals(submit.parent.tag)
			        && !hasField(submit.parent))
				submit = submit.parent;
		int pos = submit != null ? submit.start : newXml.lastIndexOf("</htmlform>");
		if (pos < 0) {
			r.notCopied.add("The new form has no <submit> or </htmlform>: fields not added.");
			return r;
		}
		String merged = newXml.substring(0, pos) + box + newXml.substring(pos);
		try {
			DocumentBuilderFactory f = DocumentBuilderFactory.newInstance();
			f.setFeature("http://apache.org/xml/features/disallow-doctype-decl", false);
			f.newDocumentBuilder().parse(new InputSource(new StringReader(merged)));
		}
		catch (Exception e) {
			r.notCopied.add("The form with the added fields is not valid XML (" + e.getMessage() + "): fields not added.");
			r.copied.clear();
			r.fieldsCopied = 0;
			return r;
		}
		if (Pattern.compile("<script").matcher(serverXml).find())
			r.notCopied.add("Scripts of this server's form are not copied (the added fields work as plain fields).");
		r.xml = merged;
		return r;
	}
	
	private static boolean insideMissingGroup(Node x, Map<Node, Boolean> missing) {
		for (Node a = x.parent; a != null; a = a.parent)
			if ("obsgroup".equals(a.tag) && missing.containsKey(a))
				return true;
		return false;
	}
	
	private static boolean hasField(Node n) {
		for (Node x : n.walk())
			if (isField(x))
				return true;
		return false;
	}
	
	private static boolean onlyMissingAndSafe(Node node, Map<Node, Boolean> missing) {
		for (Node x : node.walk()) {
			if (!SAFE.contains(x.tag))
				return false;
			if (isField(x) && !missing.containsKey(x) && !insideMissingGroup(x, missing))
				return false;
		}
		return true;
	}
}

package org.openmrs.module.phsurveillance.formworkspace;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.Test;

public class FormPackageTest {
	
	static final String WEIGHT = "5089AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA";
	
	static final String HEIGHT = "5090AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA";
	
	static final String DEPT_LOCAL = "676ad94a-b005-4354-9d49-d408432bbe5f";
	
	static final String DEPT_NATIONAL = "9b42e3b9-c648-4025-95db-8b72757e57d1";
	
	static final String NOTE = "11111111-2222-3333-4444-555555555555";
	
	static final String GROUP = "aaaaaaaa-2222-3333-4444-555555555555";
	
	/** Concepts "on the server": every uuid except those starting with "dead". */
	static class TestMerge extends FormFieldMerge {
		
		@Override
		String conceptOf(String value, Map<String, String> macros) {
			String v = value.trim();
			if (v.startsWith("$@"))
				v = macros.get(v.substring(2, v.length() - 1));
			return v == null || v.startsWith("dead") ? null : v;
		}
		
		@Override
		String conceptName(String uuid) {
			return "Name of " + uuid.substring(0, 4);
		}
	}
	
	@Test
	public void referencesRolesAndRewrite() {
		String xml = "<htmlform><obs conceptId=\"" + WEIGHT + "\"/><obs conceptId=\"CIEL:1234\" answerConceptIds=\""
		        + HEIGHT + ",CIEL:1065\"/><encounterType default=\"" + NOTE + "\"/></htmlform>";
		Map<String, String> refs = FormPackage.conceptReferences(xml);
		assertEquals("question", refs.get(WEIGHT));
		assertEquals("question", refs.get("CIEL:1234"));
		assertEquals("answer", refs.get(HEIGHT));
		assertEquals("answer", refs.get("CIEL:1065"));
		assertTrue(FormPackage.tokens(xml).contains(NOTE));
		Map<String, String> r = new HashMap<String, String>();
		r.put(WEIGHT, "w-here-0000-0000-0000-000000000000aa");
		r.put("CIEL:1065", "yes-here-0000-0000-0000-00000000000a");
		r.put(NOTE, "et-here-00000-0000-0000-00000000000a");
		String out = FormPackage.rewrite(xml, r);
		assertTrue(out.contains("conceptId=\"w-here-0000-0000-0000-000000000000aa\""));
		assertTrue(out.contains("answerConceptIds=\"" + HEIGHT + ",yes-here-0000-0000-0000-00000000000a\""));
		assertTrue(out.contains("default=\"et-here-00000-0000-0000-00000000000a\""));
		assertTrue(out.contains("conceptId=\"CIEL:1234\""));
	}
	
	@Test
	public void configurationFileKeepsItsRootAttributes() {
		String file = "<?xml version=\"1.0\"?>\n<htmlform formUuid=\"F1\" formName=\"Here name\" formVersion=\"1.0\" htmlformUuid=\"H1\">\n<p>old</p></htmlform>";
		String xml = "<htmlform formUuid=\"F2\" formName=\"Other\" formVersion=\"2.0\"><p>new</p></htmlform>";
		String out = FormPackage.forConfigurationFile(file, xml, "2.0");
		assertTrue(out
		        .startsWith("<?xml version=\"1.0\"?>\n<htmlform formUuid=\"F1\" formName=\"Here name\" formVersion=\"2.0\" htmlformUuid=\"H1\">"));
		assertTrue(out.endsWith("<p>new</p></htmlform>"));
	}
	
	@Test
	public void checksumSeesAChangedForm() {
		Map<String, Object> f = new HashMap<String, Object>();
		f.put("uuid", "u");
		f.put("xml", "<htmlform/>");
		List<Object> forms = new java.util.ArrayList<Object>();
		forms.add(f);
		String a = FormPackage.checksum(forms);
		f.put("xml", "<htmlform> </htmlform>");
		assertFalse(a.equals(FormPackage.checksum(forms)));
	}
	
	@Test
	public void mergeAddsServerOnlyFieldsBeforeSubmit() {
		String server = "<htmlform>\n<macros>dept=" + DEPT_LOCAL + "</macros>"
		        + "<table><tr><td>Weight</td><td><obs conceptId=\"" + WEIGHT + "\"/></td></tr>"
		        + "<tr><td>Note</td><td><obs conceptId=\"" + NOTE + "\" id=\"note\"/></td></tr></table>"
		        + "<div class=\"dept-popup-field\"><obs conceptId=\"" + DEPT_LOCAL + "\"/></div>"
		        + "<p>Gone <obs conceptId=\"dead0000-2222-3333-4444-555555555555\"/></p>" + "<obsgroup groupingConceptId=\""
		        + GROUP + "\"><obs conceptId=\"" + HEIGHT + "\"/></obsgroup>" + "<submit/></htmlform>";
		String pkg = "<htmlform><p>Weight <obs conceptId=\"" + WEIGHT + "\" id=\"note\"/></p>" + "<p>Dept <obs conceptId=\""
		        + DEPT_NATIONAL + "\"/></p>" + "<ifMode mode=\"VIEW\" include=\"false\"><submit/></ifMode></htmlform>";
		FormFieldMerge.Result r = new TestMerge().merge(server, pkg);
		assertEquals(r.copied.toString(), 2, r.fieldsCopied);
		assertTrue(r.xml.contains("<tr><td>Note</td><td><obs conceptId=\"" + NOTE + "\" id=\"note_kept\"/></td></tr>"));
		assertTrue(r.xml.contains("<table><tr><td>Note</td>"));
		assertTrue(r.xml.contains("<obsgroup groupingConceptId=\"" + GROUP + "\">"));
		assertFalse(r.xml.contains("dead0000"));
		assertFalse(r.xml.contains(DEPT_LOCAL));
		assertTrue(r.xml.indexOf("kept-server-fields") < r.xml.indexOf("<ifMode mode=\"VIEW\""));
		assertTrue(String.valueOf(r.notCopied), r.notCopied.toString().contains("not on this server"));
	}
	
	@Test
	public void mergeAddsNothingWhenTheNewFormHasEverything() {
		String server = "<htmlform><obs conceptId=\"" + WEIGHT + "\"/><submit/></htmlform>";
		String pkg = "<htmlform><table><tr><td><obs conceptId=\"" + WEIGHT + "\"/></td></tr></table><submit/></htmlform>";
		FormFieldMerge.Result r = new TestMerge().merge(server, pkg);
		assertEquals(0, r.fieldsCopied);
		assertEquals(pkg, r.xml);
	}
	
	static final String FLOW = "<htmlform formUuid=\"root-form-uuid\">\n<macros>\n@CHILD_A@=21c5e91d-24b2-41f0-b3fa-e20b2401db06\n"
	        + "@CHILD_B@=59\n@WEIGHT@ = RWANDA: 5089\n@HEIGHT@=7\n</macros>\n"
	        + "<htmlformflowsheet formId=\"$@CHILD_A@\" sharedEncounter=\"true\"/>"
	        + "<htmlformflowsheet formId=\"$@CHILD_B@\"/><htmlformflowsheet formId=\"187\"/>"
	        + "<obs conceptId=\"$@WEIGHT@\"/><obs conceptId=\"$@HEIGHT@\"/></htmlform>";
	
	@Test
	public void flowsheetChildFormsAndMacroReferences() {
		java.util.Set<String> kids = FormPackage.childFormReferences(FLOW);
		assertEquals("[21c5e91d-24b2-41f0-b3fa-e20b2401db06, 59, 187]", kids.toString());
		Map<String, String> refs = FormPackage.conceptReferences(FLOW);
		assertEquals("question", refs.get("RWANDA:5089"));
		assertEquals("question", refs.get("7"));
		assertTrue(FormPackage.isMapping("RWANDA: 5089"));
		assertFalse(FormPackage.isMapping("http://x"));
	}
	
	@Test
	public void idsInFlowsheetsAndMacrosBecomeUuids() {
		String out = FormPackage.mapReferences(FLOW, FormPackage.FORM_ATTRIBUTE, new FormPackage.ValueMap() {
			
			@Override
			public String map(String v) {
				return v.matches("\\d+") ? "form-" + v + "-uuid" : null;
			}
		});
		assertTrue(out.contains("@CHILD_B@=form-59-uuid\n"));
		assertTrue(out.contains("formId=\"form-187-uuid\""));
		assertTrue(out.contains("@CHILD_A@=21c5e91d-24b2-41f0-b3fa-e20b2401db06"));
		assertTrue(out.contains("@HEIGHT@=7\n"));
		assertTrue(out.contains("formUuid=\"root-form-uuid\""));
		Map<String, String> r = new HashMap<String, String>();
		r.put("RWANDA:5089", "weight-here-uuid-0000-000000000000aa");
		String re = FormPackage.rewrite(FLOW, r);
		assertTrue(re, re.contains("@WEIGHT@ = weight-here-uuid-0000-000000000000aa\n"));
	}
	
	@Test
	public void htmlDataAttributesAreNotConcepts() {
		Map<String, String> refs = FormPackage.conceptReferences("<htmlform><div data-concept=\"Convulsion: Glucose\">"
		        + "<obs conceptId=\"RWANDA: 5089\"/></div></htmlform>");
		assertEquals("{RWANDA:5089=question}", refs.toString());
	}
}

package org.openmrs.module.phsurveillance.formworkspace;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.util.ArrayList;
import java.util.List;

import org.junit.Test;

public class FormWorkspaceDefinitionTest {
	
	private static final String DEF = "{\"patientTab\":\"Mother detail\",\"sections\":["
	        + "{\"label\":\"Admission\",\"items\":[{\"formUuid\":\"u1\",\"formName\":\"Maternity Triage Form\",\"label\":\"Triage\"},"
	        + "{\"formName\":\"Labor Care Guide\",\"label\":\"Labor summary\",\"lcgSection\":\"SUMMARY\",\"details\":\"bottom\"}]},"
	        + "{\"label\":\"Neo\",\"items\":[]}]}";
	
	@Test
	public void parse_shouldCleanAndKeySections() {
		FormWorkspaceDefinition d = FormWorkspaceDefinition.parse(DEF);
		assertEquals("Mother detail", d.getPatientTab());
		assertEquals(2, d.getSections().size());
		assertEquals("s1", d.getSections().get(0).getKey());
		assertEquals("s2", d.getSections().get(1).getKey());
		assertEquals(2, d.getItemCount());
		FormWorkspaceDefinition.Item lcg = d.getSections().get(0).getItems().get(1);
		assertEquals("summary", lcg.getLcgSection());
		assertEquals("bottom", lcg.getDetails());
		assertEquals("", lcg.getFormUuid());
	}
	
	@Test
	public void toJson_shouldRoundTripAndBeSafeInScript() {
		FormWorkspaceDefinition d = FormWorkspaceDefinition.parse(DEF);
		d.getSections().get(0).setLabel("A </script> & \"B\"");
		String json = d.toJson();
		assertFalse(json.contains("</script>"));
		assertFalse(json.contains("&"));
		FormWorkspaceDefinition back = FormWorkspaceDefinition.parse(json);
		assertEquals("A </script> & \"B\"", back.getSections().get(0).getLabel());
		assertEquals(json, back.toJson());
	}
	
	@Test
	public void parse_shouldRefuseBadDefinitions() {
		for (String bad : new String[] { "[]", "{\"sections\":[{\"label\":\"\",\"items\":[]}]}",
		        "{\"sections\":[{\"label\":\"X\",\"items\":[{\"label\":\"no form\"}]}]}", "{\"sections\":3}" }) {
			try {
				FormWorkspaceDefinition.parse(bad);
				fail("accepted " + bad);
			}
			catch (IllegalArgumentException expected) {}
		}
		assertTrue(FormWorkspaceDefinition.parse("").getSections().isEmpty());
	}
	
	@Test
	public void export_shouldReadBack() {
		List<String[]> locs = new ArrayList<String[]>();
		locs.add(new String[] { "loc-1", "Maternity" });
		String text = FormWorkspaceDefinition.export("ws-1", "Maternity Forms", null, "Some Privilege", locs,
		    FormWorkspaceDefinition.parse(DEF));
		FormWorkspaceDefinition.Imported in = FormWorkspaceDefinition.readExport(text);
		assertEquals("ws-1", in.uuid);
		assertEquals("Maternity Forms", in.name);
		assertEquals("Some Privilege", in.requiredPrivilege);
		assertEquals("Maternity", in.locations.get(0)[1]);
		assertEquals(2, in.definition.getItemCount());
		try {
			FormWorkspaceDefinition.readExport("{\"type\":\"other\"}");
			fail("accepted a foreign file");
		}
		catch (IllegalArgumentException expected) {}
	}
	
	@Test
	public void generalForms_shouldUseDashboardLabelsAndBeInGeneralActions() {
		List<Object[]> rows = new ArrayList<Object[]>();
		rows.add(new Object[] { "u2", "triage adult form", "{\"label\":\"Triage Adult\",\"url\":\"x\"}" });
		rows.add(new Object[] { "u1", "Ambulance Form", "{\"label\":\"Bon d'Ambulance\"}" });
		rows.add(new Object[] { "u1", "Ambulance Form", "{}" });
		rows.add(new Object[] { "u3", "Broken", "not json" });
		FormWorkspaceDefinition d = FormWorkspaceDefinition.generalForms(rows);
		assertTrue(d.isGeneralActions());
		assertEquals(3, d.getItemCount());
		assertEquals("Bon d'Ambulance", d.getSections().get(0).getItems().get(0).getLabel());
		assertEquals("Broken", d.getSections().get(0).getItems().get(1).getLabel());
		assertTrue(FormWorkspaceDefinition.parse(d.toJson()).isGeneralActions());
		assertFalse(FormWorkspaceDefinition.parse(DEF).isGeneralActions());
	}
	
	@Test
	public void linkItemsAndAllGeneralActionLinksSurviveARoundTrip() {
		String json = "{\"allGeneralActionLinks\":true,\"sections\":[{\"label\":\"Visit\",\"display\":\"menu\",\"items\":["
		        + "{\"extensionId\":\"referenceapplication.realTime.simpleTransfer\",\"point\":\"visit\",\"url\":\"x.page\",\"label\":\"\"},"
		        + "{\"formUuid\":\"f1\",\"formName\":\"Triage\",\"label\":\"Triage\"}]}]}";
		FormWorkspaceDefinition d = FormWorkspaceDefinition.parse(FormWorkspaceDefinition.parse(json).toJson());
		assertTrue(d.isAllGeneralActionLinks());
		FormWorkspaceDefinition.Item link = d.getSections().get(0).getItems().get(0);
		assertTrue(link.isLink());
		assertEquals("visit", link.getPoint());
		assertEquals("x.page", link.getUrl());
		assertEquals("", link.getFormUuid());
		assertEquals("referenceapplication.realTime.simpleTransfer", link.getLabel());
		assertFalse(d.getSections().get(0).getItems().get(1).isLink());
		assertTrue(FormWorkspaceDefinition.generalForms(new ArrayList<Object[]>()).isAllGeneralActionLinks());
	}
}

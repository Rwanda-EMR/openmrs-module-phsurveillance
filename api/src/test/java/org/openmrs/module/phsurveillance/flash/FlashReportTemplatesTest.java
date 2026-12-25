package org.openmrs.module.phsurveillance.flash;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

import org.junit.Test;
import org.openmrs.Location;
import org.openmrs.module.phsurveillance.domain.FlashReport;

public class FlashReportTemplatesTest {
	
	@Test
	public void guessService_shouldMatchCommonWardNames() {
		assertEquals("MATERNITY", FlashReportTemplates.guessService("Maternity Ward"));
		assertEquals("NEONATOLOGY", FlashReportTemplates.guessService("Neonatology"));
		assertEquals("PEDIATRICS", FlashReportTemplates.guessService("Pediatrie / Paediatrics"));
		assertEquals("EMERGENCY_OPD", FlashReportTemplates.guessService("Urgences"));
		assertNull(FlashReportTemplates.guessService("Pharmacy"));
	}
	
	@Test
	public void clean_shouldKeepTemplateFieldsAndRejectBadNumbers() {
		FlashReportTemplates.Service maternity = FlashReportTemplates.get("MATERNITY");
		Map<String, String> raw = new HashMap<String, String>();
		raw.put("mothers", " 26 ");
		raw.put("unknown", "5");
		raw.put("iol", "");
		Map<String, String> clean = FlashReportTemplates.clean(maternity, raw);
		assertEquals(Collections.singletonMap("mothers", "26"), clean);
		raw.put("mothers", "-2");
		try {
			FlashReportTemplates.clean(maternity, raw);
			throw new AssertionError("expected rejection");
		}
		catch (IllegalArgumentException expected) {}
	}
	
	@Test
	public void values_shouldSurviveEncoding() {
		FlashReport report = new FlashReport();
		Map<String, String> values = new LinkedHashMap<String, String>();
		values.put("infection_room", "1 (SSI) & 2=x");
		values.put("mothers", "26");
		report.setValues(values);
		assertEquals(values, report.getValues());
	}
	
	@Test
	public void format_shouldPrintTheSharedLayout() {
		FlashReport report = new FlashReport();
		report.setService("MATERNITY");
		Location ward = new Location();
		ward.setName("Maternity");
		report.setLocation(ward);
		Map<String, String> values = new LinkedHashMap<String, String>();
		values.put("mothers", "26");
		values.put("infection_room", "1");
		report.setValues(values);
		String text = FlashReportTemplates.format(Arrays.asList(report), new Date(0), null);
		assertTrue(text.startsWith("Daily Hospital Flash Report\n"));
		assertTrue(text.contains("🔰 Maternity\n\n"));
		assertTrue(text.contains("▪️Clients: 26\n"));
		assertTrue(text.contains("▪️IOL: __\n"));
		assertTrue(text.contains("▪️Surgical site infection: 1\n"));
		assertTrue(text.contains("▪️Counter-referred: __\n"));
		assertTrue(!text.contains("Emergency C/S"));
		assertTrue(text.contains("Not submitted: Pediatrics, Internal Medicine"));
	}
	
	@Test
	public void guessService_shouldFindMaternitySubServicesOnlyInsideMaternity() {
		assertEquals("MATERNITY_PP_CS", FlashReportTemplates.guessService("Maternity Post Partum C/S"));
		assertEquals("MATERNITY_PP_SVD", FlashReportTemplates.guessService("Maternity - Post partum SVD"));
		assertEquals("MATERNITY_LW_PP_IMMEDIATE",
		    FlashReportTemplates.guessService("Labor Ward Post Partum Immediate Maternity"));
		assertEquals("MATERNITY_LW_WAITING", FlashReportTemplates.guessService("Labor Ward Waiting"));
		assertEquals("MATERNITY_GYN_SENIOR_OPD", FlashReportTemplates.guessService("Gyneco Senior OPD"));
		assertEquals("MATERNITY_GYN_OPD", FlashReportTemplates.guessService("Gyneco OPD"));
		assertEquals("MATERNITY_RECOVERY", FlashReportTemplates.guessService("Recovery Maternity"));
		// Without the Maternity context these words do not pick a Maternity unit.
		assertNull(FlashReportTemplates.guessService("Recovery"));
		assertEquals("INTERNAL_MEDICINE", FlashReportTemplates.guessService("Internal Medicine Admission"));
	}
	
	@Test
	public void templates_shouldHaveTheNewMaternityTermsAndUniqueKeys() {
		FlashReportTemplates.Service maternity = FlashReportTemplates.get("MATERNITY");
		java.util.Set<String> keys = new java.util.HashSet<String>();
		for (FlashReportTemplates.Field f : maternity.fields)
			assertTrue("duplicate key " + f.key, keys.add(f.key));
		for (String key : Arrays.asList("scheduled_laparotomy", "scheduled_myomectomy", "scheduled_aspiration",
		    "scheduled_safe_abortion", "pending_admission", "active_phase", "latent_phase", "tocolysis",
		    "incomplete_abortion", "scheduled_iol", "threatened_abortion", "uti", "pprom", "prom", "scheduled_washout",
		    "scheduled_secondary_suture", "scheduled_next_day", "pacu", "postnatal_transfer"))
			assertTrue(key, keys.contains(key));
		assertEquals(12, FlashReportTemplates.subServices("MATERNITY").size());
		for (FlashReportTemplates.Service sub : FlashReportTemplates.subServices("MATERNITY")) {
			java.util.Set<String> subKeys = new java.util.HashSet<String>();
			for (FlashReportTemplates.Field f : sub.fields)
				assertTrue(sub.code + " duplicate key " + f.key, subKeys.add(f.key));
		}
		assertEquals("Maternity - Post Partum C/S", FlashReportTemplates.label("MATERNITY_PP_CS"));
		assertEquals("MATERNITY", FlashReportTemplates.group("MATERNITY_PP_CS"));
	}
	
	@Test
	public void format_shouldPrintSubServicesUnderOneMaternityHeading() {
		FlashReport cs = new FlashReport();
		cs.setService("MATERNITY_PP_CS");
		cs.setValues(Collections.singletonMap("mothers", "12"));
		FlashReport prenatal = new FlashReport();
		prenatal.setService("MATERNITY_PRENATAL");
		prenatal.setValues(Collections.singletonMap("pprom", "2"));
		String text = FlashReportTemplates.format(Arrays.asList(prenatal, cs), new Date(0), null);
		assertEquals(text.indexOf("🔰 Maternity"), text.lastIndexOf("🔰 Maternity"));
		assertTrue(text.indexOf("🔹 Post Partum C/S") < text.indexOf("🔹 Prenatal"));
		assertTrue(text.contains("▪️Clients: 12\n"));
		assertTrue(text.contains("▪️PPROM: 2\n"));
		assertTrue(!text.contains("Not submitted: Maternity"));
	}
}

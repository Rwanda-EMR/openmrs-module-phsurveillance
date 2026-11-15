package org.openmrs.module.patienthandover.flash;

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
import org.openmrs.module.patienthandover.domain.FlashReport;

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
}

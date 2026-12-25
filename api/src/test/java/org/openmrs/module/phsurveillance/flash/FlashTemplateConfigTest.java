package org.openmrs.module.phsurveillance.flash;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.After;
import org.junit.Test;
import org.openmrs.module.phsurveillance.domain.FlashReport;

public class FlashTemplateConfigTest {
	
	@After
	public void backToBuiltIn() {
		FlashReportTemplates.use(null);
	}
	
	@Test
	public void builtIn_shouldSurviveJsonAndGiveTheSameForms() {
		FlashTemplateConfig config = FlashReportTemplates.builtInConfig();
		config.validate();
		FlashTemplateConfig again = FlashTemplateConfig.fromJson(config.toJson());
		assertEquals(config.toJson(), again.toJson());
		List<FlashReportTemplates.Service> compiled = again.compile();
		assertEquals(FlashReportTemplates.BUILT_IN.size(), compiled.size());
		for (int i = 0; i < compiled.size(); i++) {
			FlashReportTemplates.Service a = FlashReportTemplates.BUILT_IN.get(i), b = compiled.get(i);
			assertEquals(a.code, b.code);
			assertEquals(a.parent, b.parent);
			assertEquals(a.fields.size(), b.fields.size());
			for (int f = 0; f < a.fields.size(); f++) {
				assertEquals(a.fields.get(f).key, b.fields.get(f).key);
				assertEquals(a.code + " " + a.fields.get(f).key, a.fields.get(f).label, b.fields.get(f).label);
			}
		}
		// A shared key with different wordings: one term, each service keeps its own wording.
		assertEquals("Patients", config.term("patients").label);
		assertEquals("Children", config.service("PEDIATRICS").fields.get(0).label);
	}
	
	@Test
	public void use_shouldApplyEditedTemplates() {
		FlashTemplateConfig config = FlashReportTemplates.builtInConfig();
		FlashTemplateConfig.Term cerclage = new FlashTemplateConfig.Term();
		cerclage.key = "scheduled_cerclage";
		cerclage.label = "Scheduled Cerclage";
		config.terms.add(cerclage);
		FlashTemplateConfig.ServiceDef triage = new FlashTemplateConfig.ServiceDef();
		triage.code = "MATERNITY_TRIAGE";
		triage.label = "Triage";
		triage.parent = "MATERNITY";
		triage.hints.add("triage");
		triage.fields.add(new FlashTemplateConfig.FieldRef("new_cases", null));
		triage.fields.add(new FlashTemplateConfig.FieldRef("scheduled_cerclage", "Cerclage planned"));
		config.services.add(triage);
		config.term("pacu").retired = true;
		config.service("SURGERY").retired = true;
		config.validate();
		FlashReportTemplates.use(config.toJson());
		
		FlashReportTemplates.Service t = FlashReportTemplates.get("MATERNITY_TRIAGE");
		assertNotNull(t);
		assertEquals("Cerclage planned", t.fields.get(1).label);
		assertEquals("MATERNITY_TRIAGE", FlashReportTemplates.guessService("Maternity Triage"));
		assertEquals(13, FlashReportTemplates.subServices("MATERNITY").size());
		// Retired term: off the forms; a value saved earlier still shows on the report rows.
		for (FlashReportTemplates.Field f : FlashReportTemplates.get("MATERNITY_RECOVERY").fields)
			assertTrue(!"pacu".equals(f.key));
		FlashReport old = new FlashReport();
		old.setService("MATERNITY_RECOVERY");
		old.setValues(Collections.singletonMap("pacu", "3"));
		List<String[]> rows = FlashReportTemplates.rows(old);
		assertEquals("PACU (no longer on the form)", rows.get(rows.size() - 1)[0]);
		// Retired service: not guessed, not listed as missing.
		assertNull(FlashReportTemplates.guessService("Surgery ward"));
		String text = FlashReportTemplates.format(Arrays.asList(old), new Date(0), null);
		assertTrue(text, !text.contains("Surgery"));
	}
	
	@Test
	public void validate_shouldRefuseBrokenTemplates() {
		FlashTemplateConfig config = FlashReportTemplates.builtInConfig();
		config.service("MATERNITY_PP_CS").fields.add(new FlashTemplateConfig.FieldRef("no_such_term", null));
		expectInvalid(config);
		config = FlashReportTemplates.builtInConfig();
		config.service("MATERNITY_PP_CS").parent = "MATERNITY_PRENATAL"; // unit of a unit
		expectInvalid(config);
		config = FlashReportTemplates.builtInConfig();
		config.service("PEDIATRICS").fields.add(new FlashTemplateConfig.FieldRef("critical", null)); // twice
		expectInvalid(config);
	}
	
	@Test
	public void invalidSetting_shouldFallBackToBuiltIn() {
		FlashReportTemplates.use("{ not json");
		assertNotNull(FlashReportTemplates.get("MATERNITY_PP_CS"));
	}
	
	@Test
	public void ordered_shouldFollowTheTemplateOrder() {
		FlashReport pediatrics = report("PEDIATRICS"), prenatal = report("MATERNITY_PRENATAL"), cs = report("MATERNITY_PP_CS");
		List<FlashReport> sorted = FlashReportTemplates.ordered(Arrays.asList(pediatrics, prenatal, cs));
		assertEquals(Arrays.asList(cs, prenatal, pediatrics), sorted);
	}
	
	@Test
	public void makeKey_shouldBeUnique() {
		java.util.Set<String> taken = new java.util.HashSet<String>(Arrays.asList("scheduled_c_s"));
		assertEquals("scheduled_c_s_2", FlashTemplateConfig.makeKey("Scheduled C/S", taken, false));
		assertEquals("MATERNITY_TRIAGE", FlashTemplateConfig.makeKey("Maternity Triage", taken, true));
	}
	
	@Test
	public void locations_shouldBeKeptOnceAndFound() {
		FlashTemplateConfig config = FlashReportTemplates.builtInConfig();
		config.service("MATERNITY_RECOVERY").locations.add("uuid-recovery");
		config.service("PEDIATRICS").locations.add("uuid-peds");
		config.validate();
		FlashTemplateConfig again = FlashTemplateConfig.fromJson(config.toJson());
		assertEquals(Arrays.asList("uuid-recovery"), again.service("MATERNITY_RECOVERY").locations);
		FlashReportTemplates.use(again.toJson());
		assertEquals("MATERNITY_RECOVERY", FlashReportTemplates.assignedService("uuid-recovery"));
		assertNull(FlashReportTemplates.assignedService("uuid-unknown"));
		// A retired service no longer pre-selects its wards.
		again.service("PEDIATRICS").retired = true;
		FlashReportTemplates.use(again.toJson());
		assertNull(FlashReportTemplates.assignedService("uuid-peds"));
		// One location, one service.
		again.service("SURGERY").locations.add("uuid-recovery");
		expectInvalid(again);
	}
	
	private static FlashReport report(String service) {
		FlashReport r = new FlashReport();
		r.setService(service);
		Map<String, String> values = new LinkedHashMap<String, String>();
		r.setValues(values);
		return r;
	}
	
	private static void expectInvalid(FlashTemplateConfig config) {
		try {
			config.validate();
			fail("expected invalid");
		}
		catch (IllegalArgumentException expected) {}
	}
}

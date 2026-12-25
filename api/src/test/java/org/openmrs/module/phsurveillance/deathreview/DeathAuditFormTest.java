package org.openmrs.module.phsurveillance.deathreview;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.Test;

public class DeathAuditFormTest {
	
	private final DeathAuditForm form = new DeathAuditForm();
	
	private static Map<String, String> required() {
		Map<String, String> a = new HashMap<String, String>();
		a.put("sex", "Female");
		a.put(DeathAuditForm.DATE_OF_DEATH, "2026-12-01");
		a.put("insurance", "No");
		a.put("facility_type", "District hospital");
		a.put("onset_duration", "1 to 3 days");
		a.put("death_after", "Less than 24 hours");
		a.put(DeathAuditForm.FINAL_DIAGNOSIS, "Pneumonia");
		a.put(DeathAuditForm.FACTORS_PRESENT, "No");
		a.put(DeathAuditForm.RECOMMENDATIONS, "Train staff on pneumonia protocol");
		return a;
	}
	
	@Test
	public void form_shouldHaveEveryQuestionOfThePaperToolOnce() {
		Set<String> keys = new HashSet<String>();
		for (DeathAuditForm.Question q : form.questions())
			assertTrue(q.key, keys.add(q.key));
		assertEquals(11, countGrid("19."));
		assertEquals(24, countGrid("21."));
		assertEquals(9, countGrid("41."));
		assertTrue(form.question(DeathAuditForm.FINAL_DIAGNOSIS).options.contains(DeathAuditForm.OTHER));
	}
	
	private int countGrid(String prefix) {
		int n = 0;
		for (DeathAuditForm.Question q : form.questions())
			if (q.grid != null && q.grid.startsWith(prefix))
				n++;
		return n;
	}
	
	@Test
	public void complete_shouldNeedTheRequiredQuestionsThatShow() {
		Map<String, String> a = required();
		assertTrue(form.complete(a));
		a.put(DeathAuditForm.FINAL_DIAGNOSIS, DeathAuditForm.OTHER);
		assertFalse("39 shows and is required", form.complete(a));
		assertEquals(DeathAuditForm.FINAL_DIAGNOSIS_OTHER, form.missing(a).get(0).key);
		a.put(DeathAuditForm.FINAL_DIAGNOSIS_OTHER, "Sickle cell crisis");
		assertTrue(form.complete(a));
		assertEquals("Sickle cell crisis", DeathAuditForm.diagnosis(a));
		assertFalse(form.complete(new HashMap<String, String>()));
	}
	
	@Test
	public void clean_shouldDropHiddenAndInvalidAnswers() {
		Map<String, String> in = required();
		in.put("insurance_type", "CBHI (Mutuelle de santé)"); // hidden: insurance = No
		in.put("factor_human_error", "Yes"); // hidden: factors_present = No
		in.put("sym_cough", "Maybe"); // not an answer of the question
		in.put("admission_date", "2026-13-40"); // not a date
		in.put("birth_order", " 2 ");
		in.put("unknown_question", "x");
		List<String> problems = new ArrayList<String>();
		Map<String, String> out = form.clean(in, problems, new Date());
		assertNull(out.get("insurance_type"));
		assertNull(out.get("factor_human_error"));
		assertNull(out.get("sym_cough"));
		assertNull(out.get("admission_date"));
		assertNull(out.get("unknown_question"));
		assertEquals("2", out.get("birth_order"));
		assertEquals(2, problems.size());
	}
	
	@Test
	public void visible_shouldFollowTheChainOfConditions() {
		Map<String, String> a = required();
		a.put("hiv_known", "Yes");
		a.put("hiv_result", "Positive");
		assertTrue(form.visible(form.question("on_art_ctz"), a));
		a.put("hiv_known", "No");
		assertFalse("its parent 29 is hidden", form.visible(form.question("on_art_ctz"), a));
	}
	
	@Test
	public void factors_shouldListTheFactorsAnsweredYes() {
		Map<String, String> a = required();
		a.put(DeathAuditForm.FACTORS_PRESENT, "Yes");
		a.put("factor_transfer_delay", "Yes");
		a.put("factor_logistics", "No");
		a.put("factor_other", "Yes");
		a.put(DeathAuditForm.FACTOR_OTHER, "No ambulance");
		assertEquals(Arrays.asList("Delay to transfer the patient", "Other factors", "No ambulance"), form.factors(a));
	}
	
	@Test
	public void diagnoses_shouldComeFromTheSettingWithOtherLast() {
		DeathAuditForm custom = new DeathAuditForm(DeathAuditForm.parseDiagnoses("Pneumonia\nMalaria, other"));
		assertEquals(Arrays.asList("Pneumonia", "Malaria", "Other"), custom.question(DeathAuditForm.FINAL_DIAGNOSIS).options);
	}
}

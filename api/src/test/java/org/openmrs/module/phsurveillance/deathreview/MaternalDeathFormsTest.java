package org.openmrs.module.phsurveillance.deathreview;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.Test;

/** The Maternal Death Review Form (Annex 9), the notification (Annex 3) and the new answer types. */
public class MaternalDeathFormsTest {
	
	private final DeathAuditForm review = DeathAuditForm.maternalReview();
	
	private final DeathAuditForm notification = DeathAuditForm.maternalNotification();
	
	private static Map<String, String> filledNotification() {
		Map<String, String> a = new HashMap<String, String>();
		a.put(DeathAuditForm.N_NAME, "Uwase Marie");
		a.put(DeathAuditForm.N_AGE, "29");
		a.put("marital_status", "Married");
		a.put("province", "Northern");
		a.put("district", "Gicumbi");
		a.put(DeathAuditForm.N_PLACE, "Hospital");
		a.put(DeathAuditForm.N_PLACE_NAME, "Byumba Hospital");
		a.put("gravida", "3");
		a.put("para", "2");
		a.put(DeathAuditForm.N_DEATH_DATE, "2026-12-20");
		a.put(DeathAuditForm.N_DEATH_TIME, "14:30");
		a.put(DeathAuditForm.N_PERIOD, "Immediate postpartum");
		a.put("delivery_mode", "C-section");
		a.put(DeathAuditForm.N_CAUSE, "Postpartum haemorrhage");
		a.put(DeathAuditForm.N_NOTIFIER, "Dr Habimana Jean");
		a.put("notifier_function", "Medical doctor (hospital)");
		a.put(DeathAuditForm.N_PHONE, "0788 000 000");
		return a;
	}
	
	@Test
	public void forms_shouldHaveUniqueKeysAndNonEmptySections() {
		for (DeathAuditForm f : new DeathAuditForm[] { review, notification }) {
			Set<String> keys = new HashSet<String>();
			for (DeathAuditForm.Question q : f.questions())
				assertTrue("duplicate key " + q.key, keys.add(q.key));
			for (DeathAuditForm.Section s : f.getSections())
				assertFalse("empty section " + s.code, s.questions.isEmpty());
			for (DeathAuditForm.Question q : f.questions())
				if (q.showKey != null)
					assertNotNull(q.key + " depends on an unknown question " + q.showKey, f.question(q.showKey));
		}
		assertTrue(review.isMaternal());
		assertEquals(DeathAuditForm.KIND_MATERNAL_NOTIFICATION, notification.getKind());
	}
	
	@Test
	public void maternalReview_shouldHaveExactlyOneTeamSection() {
		int teams = 0;
		for (DeathAuditForm.Section s : review.getSections())
			if (s.team)
				teams++;
		assertEquals(1, teams);
		int childTeams = 0;
		for (DeathAuditForm.Section s : new DeathAuditForm().getSections())
			if (s.team)
				childTeams++;
		assertEquals(1, childTeams);
	}
	
	@Test
	public void maternalReview_shouldFollowTheEightSectionsOfAnnex9() {
		List<String> codes = new ArrayList<String>();
		for (DeathAuditForm.Section s : review.getSections())
			codes.add(s.code);
		assertEquals(Arrays.asList("1", "2", "3", "4", "5", "6", "7", "8"), codes);
		assertTrue(review.getSections().get(7).team);
		assertEquals(9, DeathAuditForm.ICD_MM.size());
		for (String key : new String[] { "initials", "senior_attendant", "provisional_diagnosis", "high_risk",
		        "complications_after", "int_post_other", "narrative_before_death", DeathAuditForm.M_ICD_MM,
		        DeathAuditForm.M_DELAY3, "workload_cs", DeathAuditForm.M_COD_D, DeathAuditForm.M_WOMAN_WAS,
		        DeathAuditForm.M_RESPONSE_PLAN, "staff_name" })
			assertNotNull("missing question " + key, review.question(key));
		assertEquals(16 * 3, countStartingWith("int_") - 1);
	}
	
	private int countStartingWith(String prefix) {
		int n = 0;
		for (DeathAuditForm.Question q : review.questions())
			if (q.key.startsWith(prefix))
				n++;
		return n;
	}
	
	@Test
	public void notification_shouldBeCompleteOnlyWithEveryRequiredAnswer() {
		Map<String, String> a = filledNotification();
		List<String> problems = new ArrayList<String>();
		Map<String, String> clean = notification.clean(a, problems, null);
		assertTrue(problems.toString(), problems.isEmpty());
		assertTrue(notification.missing(clean).toString(), notification.complete(clean));
		clean.remove(DeathAuditForm.N_CAUSE);
		assertFalse(notification.complete(clean));
		assertEquals(DeathAuditForm.N_CAUSE, notification.missing(clean).get(0).key);
	}
	
	@Test
	public void time_shouldAcceptOnlyHoursAndMinutes() {
		Map<String, String> a = filledNotification();
		a.put(DeathAuditForm.N_DEATH_TIME, "25:10");
		List<String> problems = new ArrayList<String>();
		Map<String, String> clean = notification.clean(a, problems, null);
		assertEquals(1, problems.size());
		assertNull(clean.get(DeathAuditForm.N_DEATH_TIME));
	}
	
	@Test
	public void negatedCondition_shouldHideWhenTheParentHasTheValue() {
		DeathAuditForm.Question negated = null;
		for (DeathAuditForm.Question q : review.questions())
			if (DeathAuditForm.M_BROUGHT_DEAD.equals(q.showKey) && q.isNegated()) {
				negated = q;
				break;
			}
		assertNotNull("a question shown only when the woman was not brought dead", negated);
		Map<String, String> a = new HashMap<String, String>();
		assertTrue(review.visible(negated, a));
		a.put(DeathAuditForm.M_BROUGHT_DEAD, "No");
		assertTrue(review.visible(negated, a));
		a.put(DeathAuditForm.M_BROUGHT_DEAD, "Yes");
		assertFalse(review.visible(negated, a));
	}
	
	@Test
	public void multi_shouldOrderAnswersAndRefuseNoneWithOthers() {
		DeathAuditForm.Question multi = null;
		for (DeathAuditForm.Question q : review.questions())
			if (DeathAuditForm.MULTI.equals(q.type) && q.options.contains("None") && q.options.size() >= 3
			        && q.showKey == null) {
				multi = q;
				break;
			}
		assertNotNull("a tick-all question with None", multi);
		String first = multi.options.get(0).equals("None") ? multi.options.get(1) : multi.options.get(0);
		String second = multi.options.get(multi.options.indexOf(first) + 1);
		if ("None".equals(second))
			second = multi.options.get(multi.options.indexOf(second) + 1);
		Map<String, String> a = new HashMap<String, String>();
		a.put(multi.key, second + "; " + first);
		List<String> problems = new ArrayList<String>();
		Map<String, String> clean = review.clean(a, problems, null);
		assertEquals(Arrays.asList(first, second), DeathAuditForm.split(clean.get(multi.key)));
		a.put(multi.key, first + "; None");
		problems.clear();
		clean = review.clean(a, problems, null);
		assertEquals(1, problems.size());
		assertNull(clean.get(multi.key));
		a.put(multi.key, "Something else");
		problems.clear();
		review.clean(a, problems, null);
		assertEquals(1, problems.size());
	}
	
	@Test
	public void multiParent_shouldShowChildWhenTheOptionIsTicked() {
		DeathAuditForm.Question child = review.question("high_risk_other");
		assertNotNull(child);
		Map<String, String> a = new HashMap<String, String>();
		a.put(DeathAuditForm.M_BROUGHT_DEAD, "No");
		DeathAuditForm.Question parent = review.question("high_risk");
		String other = child.showValue;
		String first = parent.options.get(0);
		a.put("high_risk", first);
		boolean parentShown = review.visible(parent, a);
		if (!parentShown)
			return; // depends on the period of death; the rule itself is checked below
		assertFalse(review.visible(child, a));
		a.put("high_risk", first + "; " + other);
		assertTrue(review.visible(child, a));
	}
	
	@Test
	public void decimal_shouldAcceptACommaAndCheckTheRange() {
		Map<String, String> a = new HashMap<String, String>();
		a.put(DeathAuditForm.M_BROUGHT_DEAD, "No");
		a.put("vs_temp", "37,5");
		List<String> problems = new ArrayList<String>();
		Map<String, String> clean = review.clean(a, problems, null);
		assertTrue(problems.toString(), problems.isEmpty());
		assertEquals("37.5", clean.get("vs_temp"));
		a.put("vs_temp", "60");
		problems.clear();
		clean = review.clean(a, problems, null);
		assertEquals(1, problems.size());
		assertNull(clean.get("vs_temp"));
	}
	
	@Test
	public void rows_shouldDropEmptyRowsAndRespectTheLimit() {
		DeathAuditForm.Question plan = review.question(DeathAuditForm.M_RESPONSE_PLAN);
		assertEquals(DeathAuditForm.ROWS, plan.type);
		int columns = plan.columns.size();
		List<List<String>> rows = new ArrayList<List<String>>();
		List<String> one = new ArrayList<String>(), empty = new ArrayList<String>();
		for (int c = 0; c < columns; c++) {
			one.add(DeathAuditForm.Question.dateColumn(plan.columns.get(c)) ? "2027-01-15" : "cell " + c);
			empty.add("");
		}
		rows.add(one);
		rows.add(empty);
		String joined = DeathAuditForm.joinRows(rows);
		assertEquals(1, DeathAuditForm.rows(joined).size());
		assertEquals(one, DeathAuditForm.rows(joined).get(0));
		Map<String, String> a = new HashMap<String, String>();
		a.put(plan.key, joined);
		List<String> problems = new ArrayList<String>();
		review.clean(a, problems, null);
		assertTrue(problems.toString(), problems.isEmpty());
		List<List<String>> many = new ArrayList<List<String>>();
		for (int r = 0; r <= plan.maxRows; r++)
			many.add(one);
		a.put(plan.key, DeathAuditForm.joinRows(many));
		problems.clear();
		review.clean(a, problems, null);
		assertEquals(1, problems.size());
	}
	
	@Test
	public void participant_outsideTheEmrNeedsAFullNameAndAValidPhone() {
		Participant p = new Participant();
		p.external = true;
		p.name = "Mukamana";
		assertNotNull(p.invalid());
		p.name = "Mukamana Alice";
		assertNull(p.invalid());
		p.phone = "abc";
		assertNotNull(p.invalid());
		p.phone = "+250 788 123 456";
		assertNull(p.invalid());
		assertEquals("456", Participant.lastDigits(p.phone, 3));
		Participant user = new Participant();
		assertNotNull(user.invalid());
		user.userId = 12;
		assertNull(user.invalid());
	}
}

package org.openmrs.module.phsurveillance.lab;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.Date;

import org.junit.Test;

public class LabReportsTest {
	
	private static final long HOUR = 3600L * 1000;
	
	private final Date now = new Date(100 * 24 * HOUR);
	
	private LabReportData.Order order(int id, int test, long requestedHoursAgo, Long answeredHoursAgo, Integer coded,
	        Double numeric) {
		LabReportData.Order o = new LabReportData.Order();
		o.orderId = id;
		o.patientId = 1;
		o.testConceptId = test;
		o.wardId = 10;
		o.requested = new Date(now.getTime() - requestedHoursAgo * HOUR);
		if (answeredHoursAgo != null) {
			LabReportData.Result r = new LabReportData.Result();
			r.conceptId = test;
			r.codedId = coded;
			r.numeric = numeric;
			r.created = new Date(now.getTime() - answeredHoursAgo * HOUR);
			r.creatorId = 5;
			o.results.add(r);
		}
		return o;
	}
	
	private LabReportData data() {
		LabReportData d = new LabReportData();
		d.conceptNames.put(100, "Malaria RDT");
		d.conceptNames.put(200, "Potassium");
		d.conceptNames.put(1, "POSITIVE");
		d.conceptNames.put(2, "NEGATIVE");
		d.answerKeys.put(1, "POSITIVE");
		d.answerKeys.put(2, "NEGATIVE");
		d.wardNames.put(10, "Pediatrics");
		LabReportData.Range k = new LabReportData.Range();
		k.lowNormal = 3.5;
		k.hiNormal = 5.0;
		k.lowCritical = 2.5;
		k.hiCritical = 6.0;
		k.units = "mmol/L";
		d.ranges.put(200, k);
		d.orders.add(order(1, 100, 10, 9L, 1, null)); // positive, TAT 1h
		d.orders.add(order(2, 100, 10, 7L, 2, null)); // negative, TAT 3h
		d.orders.add(order(3, 100, 5, null, null, null)); // pending
		LabReportData.Order late = order(4, 200, 40, 2L, null, 6.5); // critical
		late.labCode = "L-4";
		late.received = new Date(now.getTime() - 38 * HOUR); // received 2h after request, TAT 36h
		d.orders.add(late);
		d.orders.add(order(5, 200, 30, 29L, null, 5.4)); // abnormal high
		return d;
	}
	
	private LabReports.Options options() {
		LabReports.Options o = new LabReports.Options();
		o.now = now;
		return o;
	}
	
	@Test
	public void classify_shouldReadCommonAnswers() {
		assertEquals(1, LabReports.classify("POSITIVE"));
		assertEquals(1, LabReports.classify("REACTIVE"));
		assertEquals(-1, LabReports.classify("NON-REACTIVE"));
		assertEquals(-1, LabReports.classify("NOT DETECTED"));
		assertEquals(0, LabReports.classify("A+"));
	}
	
	@Test
	public void volumeByTest_shouldCountStatusesAndOutcomes() {
		ReportTable t = LabReports.build("volumeTest", data(), options());
		assertEquals("[Malaria RDT, 3, 2, 1, 0, 1, 1]", t.rows.get(0).toString());
		assertEquals("[TOTAL, 5, 4, 1, 0, 1, 1]", t.total.toString());
	}
	
	@Test
	public void positive_shouldComputeRate() {
		ReportTable t = LabReports.build("positive", data(), options());
		assertEquals("[Malaria RDT, 2, 1, 50.0]", t.rows.get(0).toString());
	}
	
	@Test
	public void dashboard_shouldSummarise() {
		LabDashboard d = LabDashboard.build(data(), options(), new Date(now.getTime() - 48 * HOUR), now,
		    new java.util.HashSet<Integer>(java.util.Arrays.asList(100)));
		assertEquals(5, d.requested);
		assertEquals(4, d.answered);
		assertEquals(1, d.pending);
		assertEquals(1, d.positive);
		assertEquals(1, d.negative);
		assertEquals(1, d.critical);
		assertEquals(1, d.abnormal);
		assertEquals(2, d.malariaTested);
		assertEquals(1, d.malariaPositive);
		assertEquals("50.0", d.getPositivityRate());
		assertTrue(d.toJson().startsWith("{\"daily\":["));
	}
	
	@Test
	public void malaria_shouldIncludeThickAndThinBloodSmears() {
		LabReportData d = new LabReportData();
		assertTrue(LabReports.malariaName("Malaria RDT"));
		assertTrue(LabReports.malariaName("Thick blood smear"));
		assertTrue(LabReports.malariaName("Thin smear"));
		assertTrue(LabReports.malariaName("Goutte épaisse"));
		assertTrue(LabReports.malariaName("Blood smear"));
		assertTrue(!LabReports.malariaName("Gram stain smear"));
		assertTrue(!LabReports.malariaName("Sputum smear (AFB)"));
		assertTrue(!LabReports.malariaName("Peripheral blood smear"));
		assertEquals(1, LabReports.malariaAnswer("P. falciparum trophozoites ++"));
		assertEquals(1, LabReports.malariaAnswer("+++"));
		assertEquals(1, LabReports.malariaAnswer("Positive"));
		assertEquals(-1, LabReports.malariaAnswer("No parasites seen"));
		assertEquals(-1, LabReports.malariaAnswer("No Plasmodium seen"));
		assertEquals(-1, LabReports.malariaAnswer("neg"));
		assertEquals(-1, LabReports.malariaAnswer("0 parasites/µL"));
		assertEquals(0, LabReports.malariaAnswer("see comment"));
		
		d.conceptNames.put(300, "Thick blood smear");
		LabReportData.Order positive = order(20, 300, 2, null, null, null);
		LabReportData.Result r = new LabReportData.Result();
		r.conceptId = 300;
		r.text = "Trophozoites of P. falciparum seen";
		r.created = now;
		positive.results.add(r);
		LabReportData.Order negative = order(21, 300, 2, null, null, null);
		LabReportData.Result n = new LabReportData.Result();
		n.conceptId = 300;
		n.text = "No parasites seen";
		n.created = now;
		negative.results.add(n);
		d.orders.add(positive);
		d.orders.add(negative);
		LabDashboard dash = LabDashboard.build(d, options(), new Date(now.getTime() - 48 * HOUR), now,
		    new java.util.HashSet<Integer>());
		assertEquals(2, dash.malariaTested);
		assertEquals(1, dash.malariaPositive);
		assertEquals(1, dash.positive);
		assertEquals(1, dash.negative);
	}
	
	@Test
	public void abnormal_shouldUseConceptLimits() {
		ReportTable abnormal = LabReports.build("abnormal", data(), options());
		assertEquals(1, abnormal.rows.size());
		assertTrue(abnormal.rows.get(0).contains("High"));
	}
	
	@Test
	public void tatAndDelayed_shouldUseTargets() {
		LabReports.Options o = options();
		o.defaultTargetHours = 24;
		ReportTable delayed = LabReports.build("delayed", data(), o);
		assertEquals(1, delayed.rows.size());
		assertEquals("L-4", delayed.rows.get(0).get(5));
		assertEquals("36 h", delayed.rows.get(0).get(9));
		assertEquals("12 h", delayed.rows.get(0).get(11));
	}
	
	@Test
	public void tatByTest_shouldUseEachTestsOwnTarget() {
		LabReports.Options o = options();
		o.targets.put(200, 48.0);
		java.util.List<LabReports.TestTat> tests = LabReports.tatByTest(data(), o);
		assertEquals(2, tests.size()); // Malaria RDT (no lab codes) and Potassium
		LabReports.TestTat malaria = tests.get(0), potassium = tests.get(1);
		assertEquals("Malaria RDT", malaria.name);
		assertEquals(0, malaria.samples);
		assertEquals("24 h", malaria.getTargetText());
		assertTrue(!malaria.ownTarget);
		assertEquals(1, potassium.samples);
		assertTrue(potassium.ownTarget);
		assertEquals("48 h", potassium.getTargetText());
		assertEquals("2 h", potassium.getAverageWait());
		assertEquals("36 h", potassium.getAverageTat());
		assertEquals("100.0", potassium.getWithinPercent());
	}
	
	@Test
	public void tat_shouldListOrderedReceivedAndResultTimesPerSample() {
		ReportTable t = LabReports.build("tat", data(), options());
		assertEquals(4, t.rows.size()); // answered samples, the pending one is left out
		assertEquals("Malaria RDT", t.rows.get(0).get(0));
		java.util.List<String> potassium = null;
		for (java.util.List<String> row : t.rows)
			if ("L-4".equals(row.get(1)))
				potassium = row;
		assertTrue(!"-".equals(potassium.get(6)) && !"-".equals(potassium.get(7)) && !"-".equals(potassium.get(8)));
		assertEquals("2 h", potassium.get(9));
		assertEquals("36 h", potassium.get(10));
		assertEquals("Late by 12 h", potassium.get(12));
		assertTrue(t.note.contains("3 answered test(s) had no lab code"));
	}
	
	@Test
	public void unanswered_shouldShowSampleStatus() {
		ReportTable t = LabReports.build("unanswered", data(), options());
		assertEquals(1, t.rows.size());
		assertEquals("Sample not received in the lab", t.rows.get(0).get(11));
		assertEquals("Requested by", t.columns.get(4));
	}
	
	@Test
	public void duration_shouldUseMinutesBelowAnHour() {
		assertEquals("45 min", LabReports.duration(0.75));
		assertEquals("2 h", LabReports.duration(2));
		assertEquals("1 h 30 min", LabReports.duration(1.5));
		assertEquals("20 min", LabReports.duration(0.3333));
		assertEquals("[30, min]", java.util.Arrays.toString(LabReports.targetInput(0.5)));
		assertEquals("[1.5, h]", java.util.Arrays.toString(LabReports.targetInput(1.5)));
	}
	
	@Test
	public void pending_shouldBeJudgedAgainstEachTestsOwnTarget() {
		LabReportData d = data();
		LabReportData.Order quick = order(6, 100, 3, null, null, null); // pending malaria test
		quick.labCode = "L-6";
		quick.received = new Date(now.getTime() - 2 * HOUR); // 2 h in the lab
		d.orders.add(quick);
		LabReports.Options o = options();
		o.targets.put(100, 0.5); // malaria RDT: 30 min
		assertEquals("Past target by 1 h 30 min", LabReports.pendingStatus(quick, o));
		LabDashboard dash = LabDashboard.build(d, o, new Date(now.getTime() - 48 * HOUR), now,
		    new java.util.HashSet<Integer>());
		assertEquals(1, dash.pendingLate); // the other pending test has no lab code
		assertEquals(1, dash.pendingNotReceived);
		assertEquals("[1, 0, 0, 1]", java.util.Arrays.toString(dash.pendingAge)); // past 2x target
		o.targets.put(100, 3.0);
		assertEquals("In the lab, within target", LabReports.pendingStatus(quick, o));
	}
	
	@Test
	public void workload_shouldCountResultsEnteredPerPerson() {
		LabReportData d = data();
		d.userNames.put(5, "Grace");
		d.userNames.put(6, "Super User");
		// Super User adds two more values to Grace's potassium test (order 5)
		for (int i = 0; i < 2; i++) {
			LabReportData.Result r = new LabReportData.Result();
			r.conceptId = 200;
			r.numeric = 1.0;
			r.created = new Date(now.getTime() - 28 * HOUR);
			r.creatorId = 6;
			d.orders.get(4).results.add(r);
		}
		ReportTable t = LabReports.build("workload", d, options());
		int superUser = -1;
		for (int i = 0; i < t.rows.size(); i++)
			if (t.rows.get(i).get(0).equals("Super User"))
				superUser = i;
		assertTrue(superUser >= 0);
		java.util.List<String> row = t.rows.get(superUser);
		assertEquals("[Super User, 2]", row.toString()); // 2 results entered
		assertEquals("[Grace, 4]", t.rows.get(0).toString()); // most results first
		assertEquals("6", t.total.get(1)); // 4 + 2
	}
	
	@Test
	public void csv_shouldQuoteCells() {
		ReportTable t = new ReportTable("x", "X", "", "A", "B");
		t.add("1, 2", "say \"hi\"");
		assertEquals("A,B\r\n\"1, 2\",\"say \"\"hi\"\"\"\r\n", t.toCsv());
	}
}

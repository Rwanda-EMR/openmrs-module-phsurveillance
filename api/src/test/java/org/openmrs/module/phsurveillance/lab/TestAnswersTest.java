package org.openmrs.module.phsurveillance.lab;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;

import java.util.Date;

import org.junit.Test;

public class TestAnswersTest {
	
	private static final int STOOL = 100, PARASITES = 101, CONSISTENCY = 102, HB = 200, ASCARIS = 900, NEG = 901;
	
	private static LabReportData data() {
		LabReportData d = new LabReportData();
		d.conceptNames.put(STOOL, "Stool exam");
		d.conceptNames.put(PARASITES, "Parasites");
		d.conceptNames.put(CONSISTENCY, "Consistency");
		d.conceptNames.put(HB, "Hemoglobin");
		d.conceptNames.put(ASCARIS, "Ascaris lumbricoides");
		d.conceptNames.put(NEG, "NEGATIVE");
		d.patients.put(1, new String[] { "P1", "Alice", "Alice", "A", "3", "F" });
		d.patients.put(2, new String[] { "P2", "Bob", "Bob", "B", "30", "M" });
		d.patients.put(3, new String[] { "P3", "Carl" }); // no sex or age recorded
		d.orders.add(order(1, 1, STOOL, coded(PARASITES, ASCARIS, 10), text(CONSISTENCY, "  soft. ", 10)));
		d.orders.add(order(2, 2, STOOL, coded(PARASITES, NEG, 20), text(CONSISTENCY, "Soft", 20)));
		// Corrected result: the later "neg" replaces "Ascaris" for patient 3.
		d.orders.add(order(3, 3, STOOL, coded(PARASITES, ASCARIS, 30), text(PARASITES, "neg", 40)));
		return d;
	}
	
	private static LabReportData.Order order(int id, int patient, int test, LabReportData.Result... results) {
		LabReportData.Order o = new LabReportData.Order();
		o.orderId = id;
		o.patientId = patient;
		o.testConceptId = test;
		o.requested = new Date(0);
		for (LabReportData.Result r : results)
			o.results.add(r);
		return o;
	}
	
	private static LabReportData.Result coded(int concept, int answer, long time) {
		LabReportData.Result r = new LabReportData.Result();
		r.conceptId = concept;
		r.codedId = answer;
		r.created = new Date(time);
		return r;
	}
	
	private static LabReportData.Result text(int concept, String value, long time) {
		LabReportData.Result r = new LabReportData.Result();
		r.conceptId = concept;
		r.text = value;
		r.created = new Date(time);
		return r;
	}
	
	@Test
	public void clean_shouldMakeEqualAnswersEqual() {
		assertEquals("Negative", TestAnswers.standard(" Neg. "));
		assertEquals("Negative", TestAnswers.standard("Négatif"));
		assertEquals("Positive", TestAnswers.standard("+ve"));
		assertEquals("Soft", TestAnswers.clean(text(1, "  soft. ", 0), new LabReportData()).display);
		LabReportData d = new LabReportData();
		LabReportData.Range range = new LabReportData.Range();
		range.lowNormal = 12.0;
		range.units = "g/dL";
		d.ranges.put(HB, range);
		LabReportData.Result hb = new LabReportData.Result();
		hb.conceptId = HB;
		hb.numeric = 9.5;
		TestAnswers.Answer a = TestAnswers.clean(hb, d);
		assertEquals("9.5 g/dL (Low)", a.display);
		assertEquals("Low", a.group);
	}
	
	@Test
	public void build_shouldCountCleanAnswersAndFilterSamples() {
		LabReports.Options options = new LabReports.Options();
		options.testId = STOOL;
		ReportTable t = TestAnswers.build(data(), options);
		assertNotNull(t.summary);
		// Parasites: Negative 2 (coded NEGATIVE + corrected "neg"), Ascaris 1; Consistency: Soft 2.
		assertEquals("Negative", t.summary.rows.get(0).get(1));
		assertEquals("2", t.summary.rows.get(0).get(2));
		assertEquals("Ascaris lumbricoides", t.summary.rows.get(1).get(1));
		assertEquals("Soft", t.summary.rows.get(2).get(1));
		assertEquals("2", t.summary.rows.get(2).get(2));
		assertEquals(3, t.rows.size());
		
		options.answer = t.summary.rowKeys.get(1); // Ascaris only
		ReportTable filtered = TestAnswers.build(data(), options);
		assertEquals(1, filtered.rows.size());
		assertEquals("Alice", filtered.rows.get(0).get(2));
	}
	
	@Test
	public void build_shouldCountSexAndAgeOfEachAnswer() {
		LabReports.Options options = new LabReports.Options();
		options.testId = STOOL;
		ReportTable t = TestAnswers.build(data(), options);
		assertEquals("[Parameter, Answer, Samples, % of samples, Female, Male, Sex not recorded, Under 5 y, 5-14 y, "
		        + "15-49 y, 50 y +, Age not recorded]", t.summary.columns.toString());
		// Negative: Bob (M, 30) and Carl (unknown).
		assertEquals("[Parasites, Negative, 2, 66.7, 0, 1, 1, 0, 0, 1, 0, 1]", t.summary.rows.get(0).toString());
		// Ascaris: Alice (F, 3).
		assertEquals("[Parasites, Ascaris lumbricoides, 1, 33.3, 1, 0, 0, 1, 0, 0, 0, 0]", t.summary.rows.get(1).toString());
		assertEquals("[ALL SAMPLES TESTED, , 3, 100.0, 1, 1, 1, 1, 0, 1, 0, 1]", t.summary.total.toString());
		assertEquals("Sex", t.columns.get(3));
		assertEquals("Age", t.columns.get(4));
		
		ReportTable list = TestAnswers.build(data(), new LabReports.Options());
		assertEquals("1", list.rows.get(0).get(2)); // female
		assertEquals("1", list.rows.get(0).get(3)); // male
	}
	
	@Test
	public void build_withoutTest_shouldListTests() {
		ReportTable t = TestAnswers.build(data(), new LabReports.Options());
		assertEquals(1, t.rows.size());
		assertEquals("Stool exam", t.rows.get(0).get(0));
		assertEquals(String.valueOf(STOOL), t.rowKeys.get(0));
	}
}

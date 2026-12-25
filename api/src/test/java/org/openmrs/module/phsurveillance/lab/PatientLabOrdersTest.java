package org.openmrs.module.phsurveillance.lab;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import java.util.Arrays;
import java.util.Date;

import org.junit.Test;

public class PatientLabOrdersTest {
	
	private static final int FBC = 10, CRP = 11, GLUCOSE = 12, UNKNOWN = 13;
	
	private static LabReportData data() {
		LabReportData d = new LabReportData();
		d.conceptNames.put(FBC, "Full blood count");
		d.conceptNames.put(CRP, "C-reactive protein");
		d.conceptNames.put(GLUCOSE, "Serum glucose");
		d.conceptNames.put(UNKNOWN, "Special test");
		d.departments.put(FBC, "Hematology");
		d.departments.put(CRP, "Immunoserology");
		d.departments.put(GLUCOSE, "Blood chemistry");
		d.patients.put(1, new String[] { "3830U6HN-J", "Celestin USHIZIMPUMU", "Celestin", "USHIZIMPUMU", "37", "M" });
		d.patients.put(2, new String[] { "P2", "Bob B", "Bob", "B", "5", "F" });
		d.userNames.put(7, "Alice UWAMARIYA");
		d.userNames.put(8, "Lab Tech");
		d.orders.add(order(1, 1, CRP, 100, "2090/11/26"));
		d.orders.add(order(2, 1, FBC, 100, "2090/11/26"));
		d.orders.add(order(3, 1, UNKNOWN, 50, null));
		d.orders.add(order(4, 1, GLUCOSE, 100, "2090/11/26"));
		d.orders.add(order(5, 2, FBC, 200, null));
		LabReportData.Result r = new LabReportData.Result();
		r.conceptId = CRP;
		r.text = "Negative";
		r.created = new Date(300);
		r.creatorId = 8;
		d.orders.get(0).results.add(r);
		d.orders.get(3).cancelled = true;
		d.orders.get(3).cancelReason = "Duplicate";
		return d;
	}
	
	private static LabReportData.Order order(int id, int patient, int test, long requested, String labCode) {
		LabReportData.Order o = new LabReportData.Order();
		o.orderId = id;
		o.patientId = patient;
		o.testConceptId = test;
		o.requested = new Date(requested);
		o.orderer = "Dr Hoziana NIYOTWIRINGIYE";
		o.labCode = labCode;
		if (labCode != null) {
			o.codeGiverId = 7;
			o.received = new Date(requested + 60000);
		}
		return o;
	}
	
	@Test
	public void build_withoutPatient_shouldListPatientsNewestFirstAsLinks() {
		LabReports.Options options = new LabReports.Options();
		ReportTable t = LabReports.build("patientOrders", data(), options);
		assertEquals(2, t.rows.size());
		assertEquals(Arrays.asList("2", "1"), t.rowKeys);
		assertEquals("patient", t.linkParam);
		// Patient 1: 3 tests counted (cancelled one left out), 2 with lab code, 1 answered.
		assertEquals(Arrays.asList("3830U6HN-J", "Celestin USHIZIMPUMU", "-", "3", "2", "1"), t.rows.get(1).subList(0, 6));
		assertEquals("4", t.total.get(3));
	}
	
	@Test
	public void build_withPatient_shouldGroupByDepartmentWithSheetColumns() {
		LabReports.Options options = new LabReports.Options();
		options.patientId = 1;
		ReportTable t = LabReports.build("patientOrders", data(), options);
		assertEquals(Arrays.asList("3830U6HN-J", "Celestin", "USHIZIMPUMU", "37", "Male"), t.summary.rows.get(0));
		assertEquals(Arrays.asList(PatientLabOrders.ORDER_COLUMNS), t.columns);
		assertEquals(4, t.rows.size());
		// Departments by name, tests without a department last.
		assertEquals("Blood chemistry", t.rows.get(0).get(0));
		assertEquals("Hematology", t.rows.get(1).get(0));
		assertEquals("Immunoserology", t.rows.get(2).get(0));
		assertEquals(PatientLabOrders.OTHER_DEPARTMENT, t.rows.get(3).get(0));
		assertEquals("Cancelled: Duplicate", t.rows.get(0).get(9));
		assertEquals(Arrays.asList("Immunoserology", "C-reactive protein"), t.rows.get(2).subList(0, 2));
		assertEquals("Dr Hoziana NIYOTWIRINGIYE", t.rows.get(2).get(3));
		assertEquals("2090/11/26", t.rows.get(2).get(4));
		assertEquals("Alice UWAMARIYA", t.rows.get(2).get(5));
		assertEquals("Negative", t.rows.get(2).get(9));
		assertEquals(Arrays.asList("Lab Tech", LabReports.time(new Date(300))), t.rows.get(2).subList(7, 9));
		assertEquals(Arrays.asList("-", "-"), t.rows.get(3).subList(7, 9));
		assertEquals(Arrays.asList("-", "-", "-", "Pending"),
		    Arrays.asList(t.rows.get(3).get(4), t.rows.get(3).get(5), t.rows.get(3).get(6), t.rows.get(3).get(9)));
		assertNull(t.rowKeys);
	}
	
	@Test
	public void build_withPatient_shouldSayNotRecordedForLabCodeWithoutGiver() {
		LabReportData d = data();
		d.orders.get(1).codeGiverId = null;
		d.orders.get(1).received = null;
		LabReports.Options options = new LabReports.Options();
		options.patientId = 1;
		ReportTable t = LabReports.build("patientOrders", d, options);
		assertEquals(Arrays.asList("2090/11/26", "Not recorded", "Not recorded"), t.rows.get(1).subList(4, 7));
	}
	
	@Test
	public void build_withPatient_shouldShowNotPerformedAndSkipEmptyAnswers() {
		LabReportData d = data();
		d.orders.get(2).notPerformed = true;
		d.orders.get(2).notPerformedReason = "Reagent out of stock";
		LabReportData.Result junk = new LabReportData.Result();
		junk.conceptId = UNKNOWN;
		junk.text = "\" \" \"";
		d.orders.get(0).results.add(junk);
		LabReports.Options options = new LabReports.Options();
		options.patientId = 1;
		ReportTable t = LabReports.build("patientOrders", d, options);
		assertEquals("Not performed: Reagent out of stock", t.rows.get(3).get(9));
		assertEquals("C-reactive protein: Negative", t.rows.get(2).get(9));
	}
}

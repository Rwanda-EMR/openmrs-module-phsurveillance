package org.openmrs.module.phsurveillance.lab;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Report 14 "Patient lab orders": without a patient, the patients with lab orders in the period;
 * with one, that patient's laboratory orders the way the laboratory order sheet shows them (test by
 * department, ordered on, orderer, lab code, code giver, coded on) plus the result.
 */
public final class PatientLabOrders {
	
	public static final String CODE = "patientOrders";
	
	/** Department heading of tests that belong to no lab department set. */
	public static final String OTHER_DEPARTMENT = "Other tests";
	
	/** Shown for a lab code whose giver or time was never saved. */
	public static final String NOT_RECORDED = "Not recorded";
	
	/** Columns of the patient report; the PDF groups rows by the first one. */
	public static final String[] ORDER_COLUMNS = { "Department", "Test name", "Ordered on", "Orderer", "Lab code",
	        "Code giver", "Coded on", "Results entered by", "Results on", "Result" };
	
	private PatientLabOrders() {
	}
	
	public static ReportTable build(LabReportData data, LabReports.Options options) {
		return options.patientId == null ? patients(data, options) : orders(data, options.patientId);
	}
	
	static ReportTable patients(LabReportData data, LabReports.Options options) {
		ReportTable t = new ReportTable(CODE, LabReports.title(CODE),
		        "Patients with laboratory orders in the period. Click a patient to see and download their lab orders.",
		        "Patient ID", "Patient", "Ward / service", "Tests ordered", "With lab code", "Answered", "Last ordered");
		Map<Integer, List<LabReportData.Order>> byPatient = new LinkedHashMap<Integer, List<LabReportData.Order>>();
		for (LabReportData.Order o : data.orders) {
			if (o.patientId == null)
				continue;
			List<LabReportData.Order> list = byPatient.get(o.patientId);
			if (list == null)
				byPatient.put(o.patientId, list = new ArrayList<LabReportData.Order>());
			list.add(o);
		}
		List<Map.Entry<Integer, List<LabReportData.Order>>> entries = new ArrayList<Map.Entry<Integer, List<LabReportData.Order>>>(
		        byPatient.entrySet());
		Collections.sort(entries, new Comparator<Map.Entry<Integer, List<LabReportData.Order>>>() {
			
			public int compare(Map.Entry<Integer, List<LabReportData.Order>> a,
			        Map.Entry<Integer, List<LabReportData.Order>> b) {
				return compare(last(b.getValue()), last(a.getValue()));
			}
			
			private int compare(Date x, Date y) {
				if (x == null || y == null)
					return x == null ? (y == null ? 0 : -1) : 1;
				return x.compareTo(y);
			}
		});
		int ordered = 0, coded = 0, answered = 0;
		for (Map.Entry<Integer, List<LabReportData.Order>> e : entries) {
			int patientOrdered = 0, patientCoded = 0, patientAnswered = 0;
			Set<String> wards = new LinkedHashSet<String>();
			for (LabReportData.Order o : e.getValue()) {
				wards.add(data.ward(o.wardId));
				if (o.cancelled)
					continue;
				patientOrdered++;
				if (o.labCode != null)
					patientCoded++;
				if (o.answered())
					patientAnswered++;
			}
			ordered += patientOrdered;
			coded += patientCoded;
			answered += patientAnswered;
			if (!LabReports.room(t, options))
				continue;
			String[] p = data.patient(e.getKey());
			t.addLinked(String.valueOf(e.getKey()), p[0], p[1], join(wards), patientOrdered, patientCoded, patientAnswered,
			    LabReports.time(last(e.getValue())));
		}
		t.linkColumn = 1;
		t.linkParam = "patient";
		List<String> total = new ArrayList<String>();
		Collections.addAll(total, "TOTAL", entries.size() + " patient(s)", "", String.valueOf(ordered),
		    String.valueOf(coded), String.valueOf(answered), "");
		t.total = total;
		t.note = "Cancelled orders are not counted here; they are listed in the patient's report.";
		return t;
	}
	
	static ReportTable orders(final LabReportData data, Integer patientId) {
		String[] p = data.patient(patientId);
		ReportTable t = new ReportTable(CODE, "Laboratory orders of " + p[1] + " (" + p[0] + ")",
		        "Tests ordered in the period, by lab department.", ORDER_COLUMNS);
		t.summary = new ReportTable(CODE + "Patient", "Patient", null, "Patient ID", "Given name", "Family name", "Age",
		        "Gender");
		t.summary.add(p[0], part(p, 2), part(p, 3), part(p, 4), gender(part(p, 5)));
		
		List<LabReportData.Order> orders = new ArrayList<LabReportData.Order>();
		for (LabReportData.Order o : data.orders)
			if (patientId.equals(o.patientId))
				orders.add(o);
		final Map<String, Integer> departmentOrder = departmentOrder(data, orders);
		Collections.sort(orders, new Comparator<LabReportData.Order>() {
			
			public int compare(LabReportData.Order a, LabReportData.Order b) {
				int c = departmentOrder.get(department(data, a)) - departmentOrder.get(department(data, b));
				if (c != 0)
					return c;
				c = compareDates(a.requested, b.requested);
				return c != 0 ? c : data.concept(a.testConceptId).compareToIgnoreCase(data.concept(b.testConceptId));
			}
		});
		for (LabReportData.Order o : orders) {
			String result = o.cancelled ? "Cancelled" + (o.cancelReason == null ? "" : ": " + o.cancelReason)
			        : o.answered() ? LabReports.resultText(o, data) : o.notPerformed ? "Not performed"
			                + (o.notPerformedReason == null ? "" : ": " + o.notPerformedReason) : "Pending";
			// A lab code without giver / time: the code was written on the order only (older Laboratory
			// Management), so who gave it and when was never stored.
			String missing = o.labCode == null ? null : NOT_RECORDED;
			t.add(department(data, o), data.concept(o.testConceptId), LabReports.time(o.requested), o.orderer, o.labCode,
			    o.codeGiverId == null ? missing : data.user(o.codeGiverId),
			    o.received == null ? missing : LabReports.time(o.received), resultsEnteredBy(data, o),
			    LabReports.time(o.answeredAt()), result);
		}
		return t;
	}
	
	/** Users who saved the results of the order, first one first (usually one name). */
	static String resultsEnteredBy(LabReportData data, LabReportData.Order o) {
		List<LabReportData.Result> results = new ArrayList<LabReportData.Result>(o.results);
		Collections.sort(results, new Comparator<LabReportData.Result>() {
			
			public int compare(LabReportData.Result a, LabReportData.Result b) {
				return compareDates(a.created, b.created);
			}
		});
		Set<String> names = new LinkedHashSet<String>();
		for (LabReportData.Result r : results)
			if (r.creatorId != null)
				names.add(data.user(r.creatorId));
		return names.isEmpty() ? null : join(names);
	}
	
	/** The department of the test, or {@link #OTHER_DEPARTMENT}. */
	public static String department(LabReportData data, LabReportData.Order o) {
		String d = o.testConceptId == null ? null : data.departments.get(o.testConceptId);
		return d == null || d.trim().isEmpty() ? OTHER_DEPARTMENT : d;
	}
	
	/** Departments by name, "Other tests" last. */
	private static Map<String, Integer> departmentOrder(LabReportData data, List<LabReportData.Order> orders) {
		List<String> names = new ArrayList<String>();
		for (LabReportData.Order o : orders) {
			String d = department(data, o);
			if (!names.contains(d))
				names.add(d);
		}
		Collections.sort(names, new Comparator<String>() {
			
			public int compare(String a, String b) {
				if (a.equals(b))
					return 0;
				if (OTHER_DEPARTMENT.equals(a))
					return 1;
				if (OTHER_DEPARTMENT.equals(b))
					return -1;
				return a.compareToIgnoreCase(b);
			}
		});
		Map<String, Integer> order = new LinkedHashMap<String, Integer>();
		for (int i = 0; i < names.size(); i++)
			order.put(names.get(i), i);
		return order;
	}
	
	private static Date last(List<LabReportData.Order> orders) {
		Date last = null;
		for (LabReportData.Order o : orders)
			if (o.requested != null && (last == null || o.requested.after(last)))
				last = o.requested;
		return last;
	}
	
	private static int compareDates(Date a, Date b) {
		if (a == null || b == null)
			return a == null ? (b == null ? 0 : 1) : -1;
		return a.compareTo(b);
	}
	
	private static String part(String[] p, int index) {
		return p.length > index && p[index] != null ? p[index] : "-";
	}
	
	static String gender(String code) {
		if ("M".equalsIgnoreCase(code))
			return "Male";
		if ("F".equalsIgnoreCase(code))
			return "Female";
		return code == null ? "-" : code;
	}
	
	private static String join(Set<String> values) {
		StringBuilder out = new StringBuilder();
		for (String v : values) {
			if (out.length() > 0)
				out.append(", ");
			out.append(v);
		}
		return out.toString();
	}
}

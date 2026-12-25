package org.openmrs.module.phsurveillance.lab;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Summary numbers and chart series of the Laboratory Dashboard, computed from the same
 * {@link LabReportData} as the reports. Everything is plain lists and maps so the page can print it
 * and hand it to the chart script as JSON.
 */
public class LabDashboard {
	
	public int requested, answered, pending, cancelled, positive, negative, critical, abnormal, pendingLate,
	        pendingNotReceived;
	
	public int malariaTested, malariaPositive;
	
	public Double averageTat, medianTat;
	
	public String withinTarget = "-";
	
	public double targetHours;
	
	/** {label, requested, answered} per day of the period. */
	public final List<Object[]> daily = new ArrayList<Object[]>();
	
	/** {label, count}, largest first; the tail folded into "Other". */
	public final List<Object[]> byWard = new ArrayList<Object[]>();
	
	public final List<Object[]> byDepartment = new ArrayList<Object[]>();
	
	/** {label, requested, answered, pending}, top tests. */
	public final List<Object[]> topTests = new ArrayList<Object[]>();
	
	/** Requests per hour of day, 0-23. */
	public final int[] hourly = new int[24];
	
	/**
	 * Pending tests against their own test's target: sample not received yet, in the lab within
	 * target, past target, past twice the target.
	 */
	public final int[] pendingAge = new int[4];
	
	/** {label, answered, average TAT, target, % within target} for the most requested tests. */
	public final List<Object[]> tatByTest = new ArrayList<Object[]>();
	
	public static final int TOP = 10;
	
	public static LabDashboard build(LabReportData data, LabReports.Options options, Date from, Date toExclusive,
	        Set<Integer> malariaConcepts) {
		LabDashboard d = new LabDashboard();
		d.targetHours = options.defaultTargetHours;
		Map<String, Integer> wards = new HashMap<String, Integer>();
		Map<String, Integer> departments = new HashMap<String, Integer>();
		Map<String, int[]> tests = new HashMap<String, int[]>();
		Map<String, List<Double>> tatPerTest = new HashMap<String, List<Double>>();
		Map<String, Double> targetPerTest = new HashMap<String, Double>();
		Map<String, int[]> days = new LinkedHashMap<String, int[]>();
		SimpleDateFormat key = new SimpleDateFormat("yyyy-MM-dd");
		Calendar c = Calendar.getInstance();
		c.setTime(from);
		while (c.getTime().before(toExclusive) && days.size() < 400) {
			days.put(key.format(c.getTime()), new int[2]);
			c.add(Calendar.DAY_OF_MONTH, 1);
		}
		List<Double> tats = new ArrayList<Double>();
		int within = 0;
		for (LabReportData.Order o : data.orders) {
			d.requested++;
			String test = data.concept(o.testConceptId);
			int[] t = tests.get(test);
			if (t == null)
				tests.put(test, t = new int[3]);
			t[0]++;
			increment(wards, data.ward(o.wardId));
			String department = data.departments.get(o.testConceptId);
			increment(departments, department == null ? "Not classified" : department);
			if (o.requested != null) {
				c.setTime(o.requested);
				d.hourly[c.get(Calendar.HOUR_OF_DAY)]++;
				int[] day = days.get(key.format(o.requested));
				if (day != null)
					day[0]++;
			}
			if (o.cancelled) {
				d.cancelled++;
				continue;
			}
			if (!o.answered()) {
				d.pending++;
				t[2]++;
				if (o.received == null) {
					d.pendingAge[0]++;
					d.pendingNotReceived++;
				} else {
					double inLab = Math.max(0, (options.now.getTime() - o.received.getTime()) / 3600000.0);
					double target = LabReports.target(o, options);
					d.pendingAge[inLab <= target ? 1 : inLab <= 2 * target ? 2 : 3]++;
					if (inLab > target)
						d.pendingLate++;
				}
				continue;
			}
			d.answered++;
			t[1]++;
			Date answeredAt = o.answeredAt();
			if (answeredAt != null) {
				int[] day = days.get(key.format(answeredAt));
				if (day != null)
					day[1]++;
			}
			int outcome = LabReports.outcome(o, data);
			if (outcome > 0)
				d.positive++;
			else if (outcome < 0)
				d.negative++;
			if (malariaConcepts.contains(o.testConceptId) || LabReports.isMalariaTest(o, data)) {
				int malaria = LabReports.malariaOutcome(o, data);
				d.malariaTested++;
				if (malaria > 0)
					d.malariaPositive++;
			}
			for (LabReportData.Result r : o.results) {
				LabReportData.Range range = r.numeric == null ? null : data.ranges.get(r.conceptId);
				if (range == null)
					continue;
				double v = r.numeric;
				if ((range.lowCritical != null && v < range.lowCritical)
				        || (range.hiCritical != null && v > range.hiCritical))
					d.critical++;
				else if ((range.lowNormal != null && v < range.lowNormal) || (range.hiNormal != null && v > range.hiNormal))
					d.abnormal++;
			}
			Double h = LabReports.tatHours(o, options);
			if (h != null) {
				double target = LabReports.target(o, options);
				tats.add(h);
				if (h <= target)
					within++;
				List<Double> list = tatPerTest.get(test);
				if (list == null)
					tatPerTest.put(test, list = new ArrayList<Double>());
				list.add(h);
				targetPerTest.put(test, target);
			}
		}
		if (!tats.isEmpty()) {
			d.averageTat = LabReports.average(tats);
			d.medianTat = LabReports.median(tats);
			d.withinTarget = LabReports.percent(within, tats.size());
		}
		SimpleDateFormat label = new SimpleDateFormat("dd MMM");
		for (Map.Entry<String, int[]> day : days.entrySet()) {
			try {
				d.daily.add(new Object[] { label.format(key.parse(day.getKey())), day.getValue()[0], day.getValue()[1] });
			}
			catch (java.text.ParseException ignored) {}
		}
		ranked(wards, d.byWard, 8);
		ranked(departments, d.byDepartment, 8);
		List<Map.Entry<String, int[]>> testList = new ArrayList<Map.Entry<String, int[]>>(tests.entrySet());
		Collections.sort(testList, new Comparator<Map.Entry<String, int[]>>() {
			
			public int compare(Map.Entry<String, int[]> a, Map.Entry<String, int[]> b) {
				return b.getValue()[0] - a.getValue()[0];
			}
		});
		for (Map.Entry<String, int[]> e : testList.subList(0, Math.min(TOP, testList.size()))) {
			d.topTests.add(new Object[] { e.getKey(), e.getValue()[0], e.getValue()[1], e.getValue()[2] });
			List<Double> list = tatPerTest.get(e.getKey());
			if (list == null || list.isEmpty())
				continue;
			double target = targetPerTest.get(e.getKey());
			int ok = 0;
			for (Double h : list)
				if (h <= target)
					ok++;
			d.tatByTest.add(new Object[] { e.getKey(), list.size(), LabReports.average(list), target,
			        list.isEmpty() ? 0 : 100.0 * ok / list.size() });
		}
		return d;
	}
	
	private static void increment(Map<String, Integer> map, String key) {
		Integer value = map.get(key);
		map.put(key, value == null ? 1 : value + 1);
	}
	
	/** Largest first, keeping {@code keep} entries and folding the rest into "Other". */
	private static void ranked(Map<String, Integer> counts, List<Object[]> out, int keep) {
		List<Map.Entry<String, Integer>> list = new ArrayList<Map.Entry<String, Integer>>(counts.entrySet());
		Collections.sort(list, new Comparator<Map.Entry<String, Integer>>() {
			
			public int compare(Map.Entry<String, Integer> a, Map.Entry<String, Integer> b) {
				return b.getValue() - a.getValue();
			}
		});
		int other = 0;
		for (int i = 0; i < list.size(); i++) {
			if (i < keep)
				out.add(new Object[] { list.get(i).getKey(), list.get(i).getValue() });
			else
				other += list.get(i).getValue();
		}
		if (other > 0)
			out.add(new Object[] { "Other", other });
	}
	
	// ------------------------------------------------------------------ JSON for the chart script
	
	public String toJson() {
		StringBuilder out = new StringBuilder("{");
		out.append("\"daily\":").append(rows(daily));
		out.append(",\"byWard\":").append(rows(byWard));
		out.append(",\"byDepartment\":").append(rows(byDepartment));
		out.append(",\"topTests\":").append(rows(topTests));
		out.append(",\"tatByTest\":").append(rows(tatByTest));
		out.append(",\"hourly\":").append(ints(hourly));
		out.append(",\"pendingAge\":").append(ints(pendingAge));
		out.append(",\"status\":[").append(answered).append(',').append(pending).append(',').append(cancelled).append(']');
		return out.append('}').toString();
	}
	
	private static String rows(List<Object[]> rows) {
		StringBuilder out = new StringBuilder("[");
		for (int i = 0; i < rows.size(); i++) {
			if (i > 0)
				out.append(',');
			out.append('[');
			Object[] row = rows.get(i);
			for (int j = 0; j < row.length; j++) {
				if (j > 0)
					out.append(',');
				Object v = row[j];
				if (v instanceof Number)
					out.append(LabReports.number(((Number) v).doubleValue()));
				else
					out.append(org.openmrs.module.phsurveillance.flash.FlashReportTemplates.json(v == null ? "" : v
					        .toString()));
			}
			out.append(']');
		}
		return out.append(']').toString();
	}
	
	private static String ints(int[] values) {
		StringBuilder out = new StringBuilder("[");
		for (int i = 0; i < values.length; i++)
			out.append(i == 0 ? "" : ",").append(values[i]);
		return out.append(']').toString();
	}
	
	// getters for the page template
	public int getRequested() {
		return requested;
	}
	
	public int getAnswered() {
		return answered;
	}
	
	public int getPending() {
		return pending;
	}
	
	public int getCancelled() {
		return cancelled;
	}
	
	public int getPositive() {
		return positive;
	}
	
	public int getNegative() {
		return negative;
	}
	
	public int getCritical() {
		return critical;
	}
	
	public int getAbnormal() {
		return abnormal;
	}
	
	public int getPendingLate() {
		return pendingLate;
	}
	
	public int getPendingNotReceived() {
		return pendingNotReceived;
	}
	
	public int getMalariaTested() {
		return malariaTested;
	}
	
	public int getMalariaPositive() {
		return malariaPositive;
	}
	
	public String getAverageTat() {
		return averageTat == null ? "-" : LabReports.duration(averageTat);
	}
	
	public String getMedianTat() {
		return medianTat == null ? "-" : LabReports.duration(medianTat);
	}
	
	public String getWithinTarget() {
		return withinTarget;
	}
	
	public String getTargetHours() {
		return LabReports.duration(targetHours);
	}
	
	public String getAnsweredRate() {
		return LabReports.percent(answered, requested - cancelled);
	}
	
	public String getPositivityRate() {
		return LabReports.percent(positive, positive + negative);
	}
	
	public String getMalariaPositivity() {
		return LabReports.percent(malariaPositive, malariaTested);
	}
	
	public List<Object[]> getDaily() {
		return daily;
	}
	
	public List<Object[]> getByWard() {
		return byWard;
	}
	
	public List<Object[]> getByDepartment() {
		return byDepartment;
	}
	
	public List<Object[]> getTopTests() {
		return topTests;
	}
	
	public List<Object[]> getTatByTest() {
		return tatByTest;
	}
	
	/** {@link #tatByTest} with durations written out, for the table view. */
	public List<Object[]> getTatByTestView() {
		List<Object[]> rows = new ArrayList<Object[]>();
		for (Object[] r : tatByTest)
			rows.add(new Object[] { r[0], r[1], LabReports.duration((Double) r[2]), LabReports.duration((Double) r[3]), r[4] });
		return rows;
	}
	
	public int[] getHourly() {
		return hourly;
	}
	
	public int[] getPendingAge() {
		return pendingAge;
	}
}

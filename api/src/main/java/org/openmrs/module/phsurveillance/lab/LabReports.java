package org.openmrs.module.phsurveillance.lab;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/**
 * The laboratory reports, computed from orders and results already recorded by the laboratory
 * module. Reports whose data is not recorded anywhere (sample rejection, reasons for pending
 * results, clinician notification) say so instead of guessing.
 */
public final class LabReports {
	
	/** Report code, group and title, in menu order. */
	public static final String[][] CATALOG = { { "answered", "A. Test status", "1. Answered tests" },
	        { "unanswered", "A. Test status", "2. Unanswered tests (pending results)" },
	        { "cancelled", "A. Test status", "3. Cancelled tests" },
	        { "positive", "B. Result outcome", "4. Positive results" },
	        { "negative", "B. Result outcome", "5. Negative results" },
	        { "abnormal", "B. Result outcome", "6. Abnormal results" },
	        { "volumeTest", "C. Volume / workload", "7. Test volume by test" },
	        { "volumeWard", "C. Volume / workload", "8. Test volume by ward / service" },
	        { "volumeDepartment", "C. Volume / workload", "9. Test volume by lab department" },
	        { "workload", "C. Volume / workload", "10. Workload per lab staff" },
	        { "tat", "D. Quality / performance", "11. Turnaround time (TAT)" },
	        { "delayed", "D. Quality / performance", "12. Delayed results" },
	        { "testAnswers", "E. Test answers", "13. Answers by test (e.g. stool, urine)" },
	        { "patientOrders", "F. Patient", "14. Patient lab orders" } };
	
	/** Lists stop here so a month of a busy laboratory still opens quickly; CSV has everything. */
	public static final int DISPLAY_LIMIT = 1000;
	
	/** Options that change how reports are computed. */
	public static class Options {
		
		public double defaultTargetHours = 24;
		
		/** Test concept id -> target hours. */
		public Map<Integer, Double> targets = new LinkedHashMap<Integer, Double>();
		
		/** No display limit (CSV export). */
		public boolean unlimited;
		
		public Date now = new Date();
		
		/** Test of the "Answers by test" report; null lists the tests to choose from. */
		public Integer testId;
		
		/** Answer filter of that report, as "parameter concept id:answer key"; null shows all. */
		public String answer;
		
		/** Patient of the "Patient lab orders" report; null lists the patients. */
		public Integer patientId;
	}
	
	private LabReports() {
	}
	
	public static String title(String code) {
		for (String[] entry : CATALOG)
			if (entry[0].equals(code))
				return entry[2];
		return null;
	}
	
	public static ReportTable build(String code, LabReportData data, Options options) {
		if ("unanswered".equals(code))
			return unanswered(data, options);
		if ("cancelled".equals(code))
			return cancelled(data, options);
		if ("positive".equals(code))
			return outcome(data, true);
		if ("negative".equals(code))
			return outcome(data, false);
		if ("abnormal".equals(code))
			return outOfRange(data, options, false);
		if ("volumeTest".equals(code))
			return volumeByTest(data);
		if ("volumeWard".equals(code))
			return volumeBy(data, "volumeWard", "Ward / service", true);
		if ("volumeDepartment".equals(code))
			return volumeBy(data, "volumeDepartment", "Lab department", false);
		if ("workload".equals(code))
			return workload(data);
		if ("tat".equals(code))
			return tat(data, options);
		if ("delayed".equals(code))
			return delayed(data, options);
		if ("testAnswers".equals(code))
			return TestAnswers.build(data, options);
		if (PatientLabOrders.CODE.equals(code))
			return PatientLabOrders.build(data, options);
		return answered(data, options);
	}
	
	/** Who requested the exam (the ordering provider), or "-". */
	static String requester(LabReportData.Order o) {
		return o.orderer == null || o.orderer.trim().isEmpty() ? "-" : o.orderer.trim();
	}
	
	// ---------------------------------------------------------------- A. Test status
	
	static ReportTable answered(LabReportData data, Options options) {
		ReportTable t = new ReportTable("answered", title("answered"), "Tests with a result recorded.", "Patient ID",
		        "Patient", "Ward / service", "Test", "Requested by", "Requested", "Answered", "Result", "Entered by");
		for (LabReportData.Order o : sorted(data.orders, true)) {
			if (!o.answered() || o.cancelled)
				continue;
			String[] p = data.patient(o.patientId);
			LabReportData.Result first = firstResult(o);
			if (!room(t, options))
				continue;
			t.add(p[0], p[1], data.ward(o.wardId), data.concept(o.testConceptId), requester(o), time(o.requested),
			    time(o.answeredAt()), resultText(o, data), data.user(first.creatorId));
		}
		t.note = "\"Entered by\" is the user who saved the result; the laboratory module does not record a separate validation step.";
		return t;
	}
	
	static ReportTable unanswered(LabReportData data, Options options) {
		ReportTable t = new ReportTable("unanswered", title("unanswered"), "Tests requested but not answered yet.",
		        "Patient ID", "Patient", "Ward / service", "Test", "Requested by", "Requested", "Waiting since request",
		        "Lab code", "Received (lab code)", "Waiting in the lab", "Target", "Status");
		List<LabReportData.Order> pending = new ArrayList<LabReportData.Order>();
		for (LabReportData.Order o : data.orders)
			if (!o.answered() && !o.cancelled)
				pending.add(o);
		Collections.sort(pending, new Comparator<LabReportData.Order>() {
			
			public int compare(LabReportData.Order a, LabReportData.Order b) {
				return compareDates(a.requested, b.requested);
			}
		});
		for (LabReportData.Order o : pending) {
			if (!room(t, options))
				continue;
			String[] p = data.patient(o.patientId);
			double target = target(o, options);
			Double inLab = between(o.received, options.now);
			Double sinceRequest = between(o.requested, options.now);
			t.add(p[0], p[1], data.ward(o.wardId), data.concept(o.testConceptId), requester(o), time(o.requested),
			    sinceRequest == null ? "-" : duration(sinceRequest), o.labCode == null ? "-" : o.labCode, time(o.received),
			    inLab == null ? "-" : duration(inLab), duration(target), pendingStatus(o, options));
		}
		t.note = "The TAT clock starts when the lab code is generated, so a sample is late once it has waited in the lab "
		        + "longer than its test's own target. No lab code means the sample has not reached the laboratory.";
		return t;
	}
	
	/** Where a pending test stands against its own target. */
	public static String pendingStatus(LabReportData.Order o, Options options) {
		Double inLab = between(o.received, options.now);
		if (inLab == null)
			return "Sample not received in the lab";
		double target = target(o, options);
		return inLab <= target ? "In the lab, within target" : "Past target by " + duration(inLab - target);
	}
	
	static ReportTable cancelled(LabReportData data, Options options) {
		ReportTable t = new ReportTable("cancelled", title("cancelled"), "Requests withdrawn, with the reason.",
		        "Patient ID", "Patient", "Ward / service", "Test", "Requested by", "Requested", "Cancelled", "By", "Reason");
		for (LabReportData.Order o : sorted(data.orders, true)) {
			if (!o.cancelled || !room(t, options))
				continue;
			String[] p = data.patient(o.patientId);
			t.add(p[0], p[1], data.ward(o.wardId), data.concept(o.testConceptId), requester(o), time(o.requested),
			    time(o.cancelledAt), data.user(o.cancelledBy),
			    o.cancelReason == null || o.cancelReason.trim().isEmpty() ? "Not given" : o.cancelReason);
		}
		return t;
	}
	
	// ---------------------------------------------------------------- B. Result outcome
	
	/** +1 positive, -1 negative, 0 not a qualitative answer. */
	static int classify(String answerKey) {
		if (answerKey == null)
			return 0;
		String k = answerKey.toUpperCase(Locale.ENGLISH);
		if (k.contains("NEGATIVE") || k.contains("NON-REACTIVE") || k.contains("NON REACTIVE") || k.contains("NONREACTIVE")
		        || k.contains("NOT DETECTED") || k.contains("UNDETECTED") || k.contains("NOT SEEN") || k.contains("ABSENT"))
			return -1;
		if (k.contains("POSITIVE") || k.contains("REACTIVE") || k.contains("DETECTED") || k.contains("PRESENT"))
			return 1;
		return 0;
	}
	
	/**
	 * Whether the order is a malaria test by its name: malaria RDT / test, Plasmodium, thick or
	 * thin blood smear / film ("goutte épaisse", "frottis mince"), or a blood smear for malaria
	 * parasites. Other smears (Gram, AFB, Pap, vaginal, peripheral smear for cell morphology) are
	 * not malaria.
	 */
	public static boolean isMalariaTest(LabReportData.Order o, LabReportData data) {
		if (malariaName(data.concept(o.testConceptId)))
			return true;
		for (LabReportData.Result r : o.results) {
			String name = r.conceptId == null ? null : data.conceptNames.get(r.conceptId);
			String k = name == null ? "" : fold(name);
			if (k.contains("MALARIA") || k.contains("PLASMODIUM") || k.contains("HEMATOZOAIRE") || k.contains("HAEMATOZOA"))
				return true;
		}
		return false;
	}
	
	static boolean malariaName(String testName) {
		String k = fold(testName == null ? "" : testName);
		if (k.contains("MALARIA") || k.contains("PLASMODIUM") || k.contains("GOUTTE EPAISSE") || k.contains("PALUDISME")
		        || k.contains("HEMATOZOAIRE") || k.matches(".*\\b(MPS|BS FOR MP|GE)\\b.*"))
			return true;
		boolean smear = k.contains("SMEAR") || k.contains("FILM") || k.contains("FROTTIS");
		if (!smear || k.contains("PERIPHERAL") || k.contains("MORPHOLOGY"))
			return false;
		return k.contains("THICK") || k.contains("THIN") || k.contains("MINCE") || k.contains("BLOOD") || k.contains("SANG");
	}
	
	/** Upper case without accents, single spaces. */
	private static String fold(String text) {
		return java.text.Normalizer.normalize(text, java.text.Normalizer.Form.NFD).replaceAll("\\p{M}", "")
		        .toUpperCase(Locale.ENGLISH).replaceAll("\\s+", " ").trim();
	}
	
	/**
	 * Outcome of a malaria test (RDT or thick / thin blood smear), +1 positive, -1 negative, 0
	 * unknown. Besides Positive / Negative it reads what microscopy reports: species (P.
	 * falciparum, vivax, ovale, malariae), stages (trophozoites, schizonts, gametocytes), crosses
	 * (+, ++, +++) and a parasite density above 0 count as positive; "no parasites seen",
	 * "not seen", "absent", "none" or a density of 0 as negative. Coded and typed answers are both
	 * read.
	 */
	public static int malariaOutcome(LabReportData.Order o, LabReportData data) {
		boolean negative = false;
		for (LabReportData.Result r : o.results) {
			int c;
			if (r.numeric != null)
				c = r.numeric > 0 ? 1 : -1;
			else if (r.codedId != null)
				c = malariaAnswer(data.answerKeys.containsKey(r.codedId) ? data.answerKeys.get(r.codedId) : data
				        .concept(r.codedId));
			else
				c = malariaAnswer(r.text);
			if (c > 0)
				return 1;
			if (c < 0)
				negative = true;
		}
		return negative ? -1 : 0;
	}
	
	static int malariaAnswer(String answer) {
		if (answer == null || answer.trim().isEmpty())
			return 0;
		String k = fold(answer).replace('.', ' ').replaceAll("\\s+", " ").trim();
		String word = TestAnswers.standard(answer);
		if ("Negative".equals(word))
			return -1;
		if ("Positive".equals(word))
			return 1;
		if (k.startsWith("NO ") || k.contains(" NO ") || k.startsWith("NIL") || k.equals("NONE") || k.contains("NOT SEEN")
		        || k.contains("NOT FOUND") || k.contains("ABSENT") || k.contains("NEGATI") || k.contains("PAS DE ")
		        || k.contains("NON VU") || k.contains("NOT DETECTED") || k.matches("^0+( .*)?$"))
			return -1;
		if (k.contains("POSITI") || k.contains("PLASMODIUM") || k.contains("FALCIPARUM") || k.contains("VIVAX")
		        || k.contains("OVALE") || k.contains("MALARIAE") || k.contains("TROPHOZO") || k.contains("SCHIZON")
		        || k.contains("GAMETOCY") || k.contains("PRESENT") || k.contains("DETECTED") || k.contains("SEEN")
		        || k.matches("^P ?F\\b.*") || k.matches(".*\\+.*") || k.matches("^\\d+.*"))
			return 1;
		return 0;
	}
	
	static int outcome(LabReportData.Order o, LabReportData data) {
		if (isMalariaTest(o, data))
			return malariaOutcome(o, data);
		boolean negative = false;
		for (LabReportData.Result r : o.results) {
			int c = r.codedId == null ? 0 : classify(data.answerKeys.get(r.codedId));
			if (c > 0)
				return 1;
			if (c < 0)
				negative = true;
		}
		return negative ? -1 : 0;
	}
	
	static ReportTable outcome(LabReportData data, boolean positive) {
		String code = positive ? "positive" : "negative";
		ReportTable t = new ReportTable(code, title(code), "Tests with a positive/negative type answer.", "Test",
		        "Number tested", positive ? "Number positive" : "Number negative", positive ? "Positivity rate (%)"
		                : "Negativity rate (%)");
		Map<String, int[]> byTest = new TreeMap<String, int[]>();
		for (LabReportData.Order o : data.orders) {
			if (o.cancelled || !o.answered())
				continue;
			int c = outcome(o, data);
			if (c == 0)
				continue;
			int[] counts = counter(byTest, data.concept(o.testConceptId), 2);
			counts[0]++;
			if (positive ? c > 0 : c < 0)
				counts[1]++;
		}
		int tested = 0, matched = 0;
		for (Map.Entry<String, int[]> e : byTest.entrySet()) {
			t.add(e.getKey(), e.getValue()[0], e.getValue()[1], percent(e.getValue()[1], e.getValue()[0]));
			tested += e.getValue()[0];
			matched += e.getValue()[1];
		}
		t.total = Arrays.asList("TOTAL", String.valueOf(tested), String.valueOf(matched), percent(matched, tested));
		t.note = "Counted from coded answers named Positive / Reactive / Detected and Negative / Non-reactive / Not detected. "
		        + "Malaria tests (RDT, thick / thin blood smear) also read typed answers: species, stages, crosses (+) and "
		        + "parasite density count as positive; \"no parasites seen\" or a density of 0 as negative.";
		return t;
	}
	
	static ReportTable outOfRange(LabReportData data, Options options, boolean critical) {
		String code = critical ? "critical" : "abnormal";
		ReportTable t = critical ? new ReportTable(code, title(code), "Results beyond the critical limits of the test.",
		        "Patient ID", "Patient", "Ward / service", "Test", "Requested by", "Result", "Value", "Critical limits",
		        "Reported", "Entered by", "Clinician notified") : new ReportTable(code, title(code),
		        "Results outside the normal range that are not critical.", "Patient ID", "Patient", "Ward / service",
		        "Test", "Requested by", "Result", "Value", "Normal range", "Low / High", "Reported", "Entered by");
		for (LabReportData.Order o : sorted(data.orders, true)) {
			if (o.cancelled)
				continue;
			for (LabReportData.Result r : o.results) {
				LabReportData.Range range = r.numeric == null ? null : data.ranges.get(r.conceptId);
				if (range == null)
					continue;
				double v = r.numeric;
				boolean isCritical = (range.lowCritical != null && v < range.lowCritical)
				        || (range.hiCritical != null && v > range.hiCritical);
				boolean low = range.lowNormal != null && v < range.lowNormal;
				boolean high = range.hiNormal != null && v > range.hiNormal;
				if (critical ? !isCritical : (isCritical || !(low || high)))
					continue;
				if (!room(t, options))
					continue;
				String[] p = data.patient(o.patientId);
				String value = number(v) + (range.units == null ? "" : " " + range.units);
				if (critical)
					t.add(p[0], p[1], data.ward(o.wardId), data.concept(o.testConceptId), requester(o),
					    data.concept(r.conceptId), value, limits(range.lowCritical, range.hiCritical), time(r.created),
					    data.user(r.creatorId), "Not recorded");
				else
					t.add(p[0], p[1], data.ward(o.wardId), data.concept(o.testConceptId), requester(o),
					    data.concept(r.conceptId), value, normalRange(range.lowNormal, range.hiNormal),
					    low ? "Low" : "High", time(r.created), data.user(r.creatorId));
			}
		}
		t.note = critical ? "Uses the critical limits set on each numeric test concept (Hb, K+, glucose, ...). "
		        + "Clinician notification is not recorded by the laboratory module yet."
		        : "Uses the normal range set on each numeric test concept.";
		return t;
	}
	
	// ---------------------------------------------------------------- C. Volume / workload
	
	static ReportTable volumeByTest(LabReportData data) {
		ReportTable t = new ReportTable("volumeTest", title("volumeTest"), "Requested, answered and outcome per test.",
		        "Test", "Requested", "Answered", "Unanswered", "Cancelled", "Positive", "Negative");
		Map<String, int[]> byTest = new TreeMap<String, int[]>();
		for (LabReportData.Order o : data.orders) {
			int[] c = counter(byTest, data.concept(o.testConceptId), 6);
			count(c, o);
			if (!o.cancelled && o.answered()) {
				int outcome = outcome(o, data);
				if (outcome > 0)
					c[4]++;
				else if (outcome < 0)
					c[5]++;
			}
		}
		fill(t, sortByFirst(byTest), 6);
		return t;
	}
	
	static ReportTable volumeBy(LabReportData data, String code, String label, boolean ward) {
		ReportTable t = new ReportTable(code, title(code), ward ? "Tests requested by each ward or service."
		        : "Tests per laboratory department.", label, "Requested", "Answered", "Unanswered", "Cancelled");
		Map<String, int[]> groups = new TreeMap<String, int[]>();
		for (LabReportData.Order o : data.orders) {
			String key;
			if (ward)
				key = data.ward(o.wardId);
			else {
				key = data.departments.get(o.testConceptId);
				if (key == null)
					key = "Not classified";
			}
			count(counter(groups, key, 4), o);
		}
		fill(t, sortByFirst(groups), 4);
		if (!ward)
			t.note = "Departments come from the laboratory exam categories (laboratorymanagement.labExamCategory).";
		return t;
	}
	
	static ReportTable workload(LabReportData data) {
		ReportTable t = new ReportTable("workload", title("workload"), "How many results each lab staff member entered.",
		        "Lab staff", "Results entered");
		final Map<String, int[]> entered = new HashMap<String, int[]>();
		int total = 0;
		for (LabReportData.Order o : data.orders) {
			if (o.cancelled)
				continue;
			for (LabReportData.Result r : o.results) {
				counter(entered, data.user(r.creatorId), 1)[0]++;
				total++;
			}
		}
		List<String> staff = new ArrayList<String>(entered.keySet());
		Collections.sort(staff, new Comparator<String>() {
			
			@Override
			public int compare(String a, String b) {
				int c = entered.get(b)[0] - entered.get(a)[0]; // most results first
				return c != 0 ? c : a.compareToIgnoreCase(b);
			}
		});
		for (String name : staff)
			t.add(name, entered.get(name)[0]);
		t.total = Arrays.asList("TOTAL", String.valueOf(total));
		return t;
	}
	
	// ---------------------------------------------------------------- D. Quality / performance
	
	/**
	 * Laboratory TAT: from the moment the lab technician generates the lab code (sample received)
	 * to the moment the result is recorded. Null without a lab code or result.
	 */
	static Double tatHours(LabReportData.Order o, Options options) {
		return between(o.received, o.answeredAt());
	}
	
	/** Waiting time from the request to the sample reaching the lab (lab code). */
	static Double receiptHours(LabReportData.Order o) {
		return between(o.requested, o.received);
	}
	
	private static Double between(Date start, Date end) {
		if (start == null || end == null || end.before(start))
			return null;
		return (end.getTime() - start.getTime()) / 3600000.0;
	}
	
	static double target(LabReportData.Order o, Options options) {
		Double target = options.targets.get(o.testConceptId);
		return target == null ? options.defaultTargetHours : target;
	}
	
	private static final String TAT_NOTE_START = "TAT runs from lab code generation (sample received) to result recording. ";
	
	private static String targetNote(Options options) {
		return "Each test's target is set on the Lab TAT Targets page; tests without their own target use "
		        + duration(options.defaultTargetHours) + ".";
	}
	
	/** TAT summary of one test in the period, with its target. */
	public static final class TestTat {
		
		public Integer conceptId;
		
		public String name;
		
		/** Answered samples with a lab code (the ones TAT is measured on). */
		public int samples;
		
		public final List<Double> waits = new ArrayList<Double>();
		
		public final List<Double> tats = new ArrayList<Double>();
		
		public int within;
		
		public double target;
		
		public boolean ownTarget;
		
		public String getAverageWait() {
			return waits.isEmpty() ? "-" : duration(average(waits));
		}
		
		public String getAverageTat() {
			return tats.isEmpty() ? "-" : duration(average(tats));
		}
		
		public String getMedianTat() {
			return tats.isEmpty() ? "-" : duration(median(tats));
		}
		
		public String getWithinPercent() {
			return percent(within, tats.size());
		}
		
		public String getTargetText() {
			return duration(target);
		}
		
		public String getTargetValue() {
			return targetInput(target)[0];
		}
		
		public String getTargetUnit() {
			return targetInput(target)[1];
		}
	}
	
	/** One entry per test answered in the period (with or without lab code), by name. */
	public static List<TestTat> tatByTest(LabReportData data, Options options) {
		Map<String, TestTat> byName = new TreeMap<String, TestTat>(String.CASE_INSENSITIVE_ORDER);
		for (LabReportData.Order o : data.orders) {
			if (o.cancelled || o.answeredAt() == null)
				continue;
			String name = data.concept(o.testConceptId);
			TestTat test = byName.get(name);
			if (test == null) {
				test = new TestTat();
				test.conceptId = o.testConceptId;
				test.name = name;
				test.target = target(o, options);
				test.ownTarget = options.targets.containsKey(o.testConceptId);
				byName.put(name, test);
			}
			Double h = tatHours(o, options);
			if (h == null)
				continue;
			test.samples++;
			test.tats.add(h);
			if (h <= test.target)
				test.within++;
			Double wait = receiptHours(o);
			if (wait != null)
				test.waits.add(wait);
		}
		return new ArrayList<TestTat>(byName.values());
	}
	
	/**
	 * Every answered sample of the period, grouped by test: when it was requested, received in the
	 * lab (lab code) and its result recorded, the TAT and the test's own target.
	 */
	static ReportTable tat(final LabReportData data, Options options) {
		ReportTable t = new ReportTable("tat", title("tat"),
		        "Each answered sample with the time the test was ordered, received in the lab and its result recorded.",
		        "Test", "Lab code", "Patient ID", "Patient", "Ward / service", "Requested by", "Ordered",
		        "Received (lab code)", "Result recorded", "Order \u2192 received", "TAT", "Target", "Status");
		List<LabReportData.Order> orders = sorted(data.orders, false);
		Collections.sort(orders, new Comparator<LabReportData.Order>() {
			
			public int compare(LabReportData.Order a, LabReportData.Order b) {
				return data.concept(a.testConceptId).compareToIgnoreCase(data.concept(b.testConceptId));
			}
		});
		List<Double> waits = new ArrayList<Double>();
		List<Double> tats = new ArrayList<Double>();
		int within = 0, noLabCode = 0;
		for (LabReportData.Order o : orders) {
			if (o.cancelled || o.answeredAt() == null)
				continue;
			Double h = tatHours(o, options);
			Double wait = receiptHours(o);
			double target = target(o, options);
			if (h == null)
				noLabCode++;
			else {
				tats.add(h);
				if (h <= target)
					within++;
			}
			if (wait != null)
				waits.add(wait);
			if (!room(t, options))
				continue;
			String[] p = data.patient(o.patientId);
			t.add(data.concept(o.testConceptId), o.labCode == null ? "-" : o.labCode, p[0], p[1], data.ward(o.wardId),
			    requester(o), time(o.requested), time(o.received), time(o.answeredAt()),
			    wait == null ? "-" : duration(wait), h == null ? "-" : duration(h), duration(target),
			    h == null ? "No lab code" : h <= target ? "Within target" : "Late by " + duration(h - target));
		}
		t.total = Arrays.asList("TOTAL (average)", "", "", "", "", "", "", "", waits.isEmpty() ? "-"
		        : duration(average(waits)), tats.isEmpty() ? "-" : duration(average(tats)), "", tats.isEmpty() ? "-"
		        : percent(within, tats.size()) + "% within target");
		t.note = TAT_NOTE_START + targetNote(options)
		        + (noLabCode > 0 ? " " + noLabCode + " answered test(s) had no lab code, so no TAT." : "");
		return t;
	}
	
	static ReportTable delayed(LabReportData data, Options options) {
		ReportTable t = new ReportTable("delayed", title("delayed"),
		        "Tests whose result was recorded after their target TAT (counted from the lab code).", "Patient ID",
		        "Patient", "Ward / service", "Test", "Requested by", "Lab code", "Requested", "Received (lab code)",
		        "Result recorded", "TAT", "Target", "Late by");
		for (LabReportData.Order o : sorted(data.orders, true)) {
			Double h = o.cancelled ? null : tatHours(o, options);
			double target = target(o, options);
			if (h == null || h <= target || !room(t, options))
				continue;
			String[] p = data.patient(o.patientId);
			t.add(p[0], p[1], data.ward(o.wardId), data.concept(o.testConceptId), requester(o), o.labCode == null ? "-"
			        : o.labCode, time(o.requested), time(o.received), time(o.answeredAt()), duration(h), duration(target),
			    duration(h - target));
		}
		t.note = TAT_NOTE_START + targetNote(options);
		return t;
	}
	
	// ---------------------------------------------------------------- helpers
	
	static boolean room(ReportTable t, Options options) {
		if (options.unlimited || t.rows.size() < DISPLAY_LIMIT)
			return true;
		t.hiddenRows++;
		return false;
	}
	
	private static List<LabReportData.Order> sorted(List<LabReportData.Order> orders, final boolean newestFirst) {
		List<LabReportData.Order> copy = new ArrayList<LabReportData.Order>(orders);
		Collections.sort(copy, new Comparator<LabReportData.Order>() {
			
			public int compare(LabReportData.Order a, LabReportData.Order b) {
				int c = compareDates(a.requested, b.requested);
				return newestFirst ? -c : c;
			}
		});
		return copy;
	}
	
	private static int compareDates(Date a, Date b) {
		if (a == null || b == null)
			return a == null ? (b == null ? 0 : 1) : -1;
		return a.compareTo(b);
	}
	
	private static LabReportData.Result firstResult(LabReportData.Order o) {
		LabReportData.Result first = o.results.get(0);
		for (LabReportData.Result r : o.results)
			if (r.created != null && (first.created == null || r.created.before(first.created)))
				first = r;
		return first;
	}
	
	static String resultText(LabReportData.Order o, LabReportData data) {
		StringBuilder out = new StringBuilder();
		for (LabReportData.Result r : o.results) {
			String value;
			if (r.numeric != null) {
				LabReportData.Range range = data.ranges.get(r.conceptId);
				value = number(r.numeric) + (range != null && range.units != null ? " " + range.units : "");
			} else if (r.codedId != null)
				value = data.concept(r.codedId);
			else
				value = r.text;
			// Skip empty answers and leftovers such as '" " "' (no letter or digit).
			if (value == null || !value.matches("(?s).*[\\p{L}\\p{N}].*"))
				continue;
			if (out.length() > 0)
				out.append("; ");
			if (o.results.size() > 1 || (r.conceptId != null && !r.conceptId.equals(o.testConceptId)))
				out.append(data.concept(r.conceptId)).append(": ");
			out.append(value);
		}
		return out.length() == 0 ? "-" : out.toString();
	}
	
	private static int[] counter(Map<String, int[]> map, String key, int size) {
		int[] c = map.get(key);
		if (c == null) {
			c = new int[size];
			map.put(key, c);
		}
		return c;
	}
	
	/** requested, answered, unanswered, cancelled */
	private static void count(int[] c, LabReportData.Order o) {
		c[0]++;
		if (o.cancelled)
			c[3]++;
		else if (o.answered())
			c[1]++;
		else
			c[2]++;
	}
	
	private static List<Map.Entry<String, int[]>> sortByFirst(Map<String, int[]> map) {
		List<Map.Entry<String, int[]>> entries = new ArrayList<Map.Entry<String, int[]>>(map.entrySet());
		Collections.sort(entries, new Comparator<Map.Entry<String, int[]>>() {
			
			public int compare(Map.Entry<String, int[]> a, Map.Entry<String, int[]> b) {
				return b.getValue()[0] - a.getValue()[0];
			}
		});
		return entries;
	}
	
	private static void fill(ReportTable t, List<Map.Entry<String, int[]>> entries, int size) {
		int[] total = new int[size];
		for (Map.Entry<String, int[]> e : entries) {
			Object[] cells = new Object[size + 1];
			cells[0] = e.getKey();
			for (int i = 0; i < size; i++) {
				cells[i + 1] = e.getValue()[i];
				total[i] += e.getValue()[i];
			}
			t.add(cells);
		}
		List<String> totalRow = new ArrayList<String>();
		totalRow.add("TOTAL");
		for (int value : total)
			totalRow.add(String.valueOf(value));
		t.total = totalRow;
	}
	
	static String shift(Date date) {
		if (date == null)
			return "-";
		Calendar c = Calendar.getInstance();
		c.setTime(date);
		int hour = c.get(Calendar.HOUR_OF_DAY);
		return hour >= 7 && hour < 19 ? "Day" : "Night";
	}
	
	static String time(Date date) {
		return date == null ? "-" : new SimpleDateFormat("dd/MM/yyyy HH:mm").format(date);
	}
	
	/** A duration for people: "45 min", "2 h", "1 h 30 min" (minutes rounded). */
	public static String duration(double hours) {
		long minutes = Math.round(Math.abs(hours) * 60);
		String sign = hours < 0 && minutes > 0 ? "-" : "";
		if (minutes < 60)
			return sign + minutes + " min";
		long h = minutes / 60, m = minutes % 60;
		return sign + h + " h" + (m == 0 ? "" : " " + m + " min");
	}
	
	/** A target as form input: minutes below one hour, else hours. {value, "min" or "h"}. */
	public static String[] targetInput(double hours) {
		if (hours < 1) {
			long minutes = Math.round(hours * 60);
			return new String[] { String.valueOf(minutes), "min" };
		}
		return new String[] { plain(hours), "h" };
	}
	
	private static String plain(double value) {
		if (value == Math.rint(value))
			return String.valueOf((long) value);
		return new java.math.BigDecimal(String.valueOf(value)).stripTrailingZeros().toPlainString();
	}
	
	static String number(double value) {
		if (value == Math.rint(value) && Math.abs(value) < 1e9)
			return String.valueOf((long) value);
		return String.format(Locale.ENGLISH, "%.1f", value);
	}
	
	private static String limits(Double low, Double high) {
		if (low == null && high == null)
			return "-";
		return (low == null ? "" : "< " + number(low)) + (low != null && high != null ? " or " : "")
		        + (high == null ? "" : "> " + number(high));
	}
	
	private static String normalRange(Double low, Double high) {
		if (low == null && high == null)
			return "-";
		if (low == null)
			return "<= " + number(high);
		if (high == null)
			return ">= " + number(low);
		return number(low) + " - " + number(high);
	}
	
	static String percent(int part, int whole) {
		return whole == 0 ? "-" : String.format(Locale.ENGLISH, "%.1f", 100.0 * part / whole);
	}
	
	static double average(List<Double> values) {
		double sum = 0;
		for (Double v : values)
			sum += v;
		return values.isEmpty() ? 0 : sum / values.size();
	}
	
	static double median(List<Double> values) {
		if (values.isEmpty())
			return 0;
		List<Double> copy = new ArrayList<Double>(values);
		Collections.sort(copy);
		int mid = copy.size() / 2;
		return copy.size() % 2 == 1 ? copy.get(mid) : (copy.get(mid - 1) + copy.get(mid)) / 2;
	}
}

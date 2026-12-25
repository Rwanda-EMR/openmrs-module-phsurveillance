package org.openmrs.module.phsurveillance.lab;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * "Answers by test": what the laboratory answered for one test (e.g. stool exam), in clean words.
 * Without a test it lists the answered tests of the period to choose from. With a test it shows how
 * many samples got each answer for each parameter (summary), then one row per sample with one
 * column per parameter. Clicking an answer keeps only the samples with that answer.
 * <p>
 * Clean answers: coded answers by their concept name; typed answers trimmed, with spaces, case and
 * the usual short forms of negative / positive made the same ("neg", "-ve", "Négatif" -> Negative);
 * numbers with their unit and Low / High against the test's normal range. Counts group numbers as
 * Normal / Low / High, since every value is different.
 */
public final class TestAnswers {
	
	private TestAnswers() {
	}
	
	/** One clean answer: what is shown, and the key that groups equal answers. */
	static final class Answer {
		
		final String display;
		
		final String key;
		
		/** Shown in the summary: the same as display, except numbers are grouped (Normal/Low/High). */
		final String group;
		
		Answer(String display, String key, String group) {
			this.display = display;
			this.key = key;
			this.group = group;
		}
	}
	
	/** Age groups of the sex / age counts: lower bound in years and label. */
	static final int[] AGE_FROM = { 0, 5, 15, 50 };
	
	static final String[] AGE_LABEL = { "Under 5 y", "5-14 y", "15-49 y", "50 y +" };
	
	/** How many samples came from females, males and each age group. */
	static final class Who {
		
		int female, male, sexUnknown, ageUnknown;
		
		final int[] ages = new int[AGE_FROM.length];
		
		void add(String[] patient) {
			String sex = patient.length > 5 ? patient[5] : null;
			if ("F".equalsIgnoreCase(sex))
				female++;
			else if ("M".equalsIgnoreCase(sex))
				male++;
			else
				sexUnknown++;
			Integer age = age(patient);
			if (age == null) {
				ageUnknown++;
				return;
			}
			for (int i = AGE_FROM.length - 1; i >= 0; i--)
				if (age >= AGE_FROM[i]) {
					ages[i]++;
					break;
				}
		}
		
		/** Female, Male, [Sex not recorded], each age group, [Age not recorded]. */
		List<Object> cells(boolean withSexUnknown, boolean withAgeUnknown) {
			List<Object> cells = new ArrayList<Object>();
			cells.add(female);
			cells.add(male);
			if (withSexUnknown)
				cells.add(sexUnknown);
			for (int a : ages)
				cells.add(a);
			if (withAgeUnknown)
				cells.add(ageUnknown);
			return cells;
		}
		
		static List<String> columns(boolean withSexUnknown, boolean withAgeUnknown) {
			List<String> columns = new ArrayList<String>(java.util.Arrays.asList("Female", "Male"));
			if (withSexUnknown)
				columns.add("Sex not recorded");
			columns.addAll(java.util.Arrays.asList(AGE_LABEL));
			if (withAgeUnknown)
				columns.add("Age not recorded");
			return columns;
		}
	}
	
	/** Age in years of a patient label (see {@link LabReportData#patients}), or null. */
	static Integer age(String[] patient) {
		if (patient.length <= 4 || patient[4] == null)
			return null;
		try {
			return Integer.valueOf(patient[4].trim());
		}
		catch (NumberFormatException e) {
			return null;
		}
	}
	
	static String sexLabel(String[] patient) {
		String sex = patient.length > 5 ? patient[5] : null;
		return "F".equalsIgnoreCase(sex) ? "F" : "M".equalsIgnoreCase(sex) ? "M" : "-";
	}
	
	public static ReportTable build(LabReportData data, LabReports.Options options) {
		if (options.testId == null)
			return testList(data, options);
		return answersOf(data, options, options.testId);
	}
	
	/** The answered tests of the period, most samples first, each a link to its answers. */
	static ReportTable testList(final LabReportData data, LabReports.Options options) {
		ReportTable t = new ReportTable("testAnswers", LabReports.title("testAnswers"),
		        "Choose a test to see its answers. Tests answered in the period, most samples first.", "Test",
		        "Answered samples", "Female", "Male", "Parameters", "Most frequent answers");
		final Map<Integer, int[]> samples = new HashMap<Integer, int[]>();
		Map<Integer, Who> who = new HashMap<Integer, Who>();
		Who all = new Who();
		Map<Integer, Map<Integer, Boolean>> parameters = new HashMap<Integer, Map<Integer, Boolean>>();
		Map<Integer, Map<String, int[]>> answers = new HashMap<Integer, Map<String, int[]>>();
		Map<Integer, Map<String, String>> names = new HashMap<Integer, Map<String, String>>();
		for (LabReportData.Order o : data.orders) {
			if (o.cancelled || !o.answered())
				continue;
			Integer test = o.testConceptId;
			counter(samples, test)[0]++;
			Who w = who.get(test);
			if (w == null)
				who.put(test, w = new Who());
			w.add(data.patient(o.patientId));
			all.add(data.patient(o.patientId));
			Map<Integer, LabReportData.Result> latest = latestByParameter(o);
			Map<Integer, Boolean> params = parameters.get(test);
			if (params == null)
				parameters.put(test, params = new HashMap<Integer, Boolean>());
			Map<String, int[]> counts = answers.get(test);
			if (counts == null) {
				answers.put(test, counts = new HashMap<String, int[]>());
				names.put(test, new HashMap<String, String>());
			}
			for (LabReportData.Result r : latest.values()) {
				params.put(r.conceptId, Boolean.TRUE);
				Answer a = clean(r, data);
				if (a == null || r.numeric != null)
					continue;
				counter(counts, a.key)[0]++;
				if (!names.get(test).containsKey(a.key))
					names.get(test).put(a.key, a.display);
			}
		}
		List<Integer> tests = new ArrayList<Integer>(samples.keySet());
		Collections.sort(tests, new Comparator<Integer>() {
			
			public int compare(Integer a, Integer b) {
				int c = samples.get(b)[0] - samples.get(a)[0];
				return c != 0 ? c : data.concept(a).compareToIgnoreCase(data.concept(b));
			}
		});
		t.linkColumn = 0;
		t.linkParam = "test";
		int total = 0;
		for (Integer test : tests) {
			total += samples.get(test)[0];
			if (!LabReports.room(t, options))
				continue;
			t.addLinked(String.valueOf(test), data.concept(test), samples.get(test)[0], who.get(test).female,
			    who.get(test).male, parameters.get(test).size(), top(answers.get(test), names.get(test), 3));
		}
		t.total = java.util.Arrays.asList("TOTAL", String.valueOf(total), String.valueOf(all.female),
		    String.valueOf(all.male), "", "");
		t.note = "Most frequent answers counts coded and typed answers; numeric results are shown per test.";
		return t;
	}
	
	/** Summary of the answers of one test, and its samples with one column per parameter. */
	static ReportTable answersOf(LabReportData data, LabReports.Options options, Integer testId) {
		List<LabReportData.Order> orders = new ArrayList<LabReportData.Order>();
		for (LabReportData.Order o : data.orders)
			if (!o.cancelled && o.answered() && testId.equals(o.testConceptId))
				orders.add(o);
		Collections.sort(orders, new Comparator<LabReportData.Order>() {
			
			public int compare(LabReportData.Order a, LabReportData.Order b) {
				long x = a.answeredAt() == null ? 0 : a.answeredAt().getTime();
				long y = b.answeredAt() == null ? 0 : b.answeredAt().getTime();
				return x < y ? 1 : x > y ? -1 : 0; // newest first
			}
		});
		
		// Parameters in order of how often they are answered; per parameter, answer counts.
		final Map<Integer, int[]> paramCount = new LinkedHashMap<Integer, int[]>();
		Map<Integer, Map<String, int[]>> counts = new LinkedHashMap<Integer, Map<String, int[]>>();
		Map<Integer, Map<String, String>> groupNames = new HashMap<Integer, Map<String, String>>();
		Map<String, Who> whoByAnswer = new HashMap<String, Who>();
		Who all = new Who();
		List<Map<Integer, Answer>> perOrder = new ArrayList<Map<Integer, Answer>>();
		for (LabReportData.Order o : orders) {
			String[] patient = data.patient(o.patientId);
			all.add(patient);
			Map<Integer, Answer> row = new LinkedHashMap<Integer, Answer>();
			for (LabReportData.Result r : latestByParameter(o).values()) {
				Answer a = clean(r, data);
				if (a == null)
					continue;
				row.put(r.conceptId, a);
				counter(paramCount, r.conceptId)[0]++;
				Map<String, int[]> byAnswer = counts.get(r.conceptId);
				if (byAnswer == null) {
					counts.put(r.conceptId, byAnswer = new HashMap<String, int[]>());
					groupNames.put(r.conceptId, new HashMap<String, String>());
				}
				counter(byAnswer, a.key)[0]++;
				if (!groupNames.get(r.conceptId).containsKey(a.key))
					groupNames.get(r.conceptId).put(a.key, a.group);
				Who w = whoByAnswer.get(r.conceptId + ":" + a.key);
				if (w == null)
					whoByAnswer.put(r.conceptId + ":" + a.key, w = new Who());
				w.add(patient);
			}
			perOrder.add(row);
		}
		List<Integer> params = new ArrayList<Integer>(paramCount.keySet());
		Collections.sort(params, new Comparator<Integer>() {
			
			public int compare(Integer a, Integer b) {
				return paramCount.get(b)[0] - paramCount.get(a)[0];
			}
		});
		boolean single = params.size() == 1 && params.get(0).equals(testId);
		
		// Summary: parameter, answer, samples, share, then by sex and age group; each answer is a link
		// that filters the samples. Unknown sex / age columns only when some patient lacks them.
		boolean sexUnknown = all.sexUnknown > 0, ageUnknown = all.ageUnknown > 0;
		List<String> summaryColumns = new ArrayList<String>(java.util.Arrays.asList("Parameter", "Answer", "Samples",
		    "% of samples"));
		summaryColumns.addAll(Who.columns(sexUnknown, ageUnknown));
		ReportTable summary = new ReportTable("testAnswersSummary", "Answers of " + data.concept(testId),
		        "How many samples got each answer, by sex and age group.", summaryColumns.toArray(new String[summaryColumns
		                .size()]));
		summary.linkColumn = 1;
		summary.linkParam = "answer";
		for (Integer param : params) {
			final Map<String, int[]> byAnswer = counts.get(param);
			List<String> keys = new ArrayList<String>(byAnswer.keySet());
			Collections.sort(keys, new Comparator<String>() {
				
				public int compare(String a, String b) {
					int c = byAnswer.get(b)[0] - byAnswer.get(a)[0];
					return c != 0 ? c : a.compareTo(b);
				}
			});
			for (String key : keys) {
				List<Object> cells = new ArrayList<Object>(java.util.Arrays.<Object> asList(
				    single ? "-" : data.concept(param), groupNames.get(param).get(key), byAnswer.get(key)[0],
				    LabReports.percent(byAnswer.get(key)[0], orders.size())));
				cells.addAll(whoByAnswer.get(param + ":" + key).cells(sexUnknown, ageUnknown));
				summary.addLinked(param + ":" + key, cells.toArray());
			}
		}
		if (!orders.isEmpty()) {
			List<String> total = new ArrayList<String>(java.util.Arrays.asList("ALL SAMPLES TESTED", "",
			    String.valueOf(orders.size()), "100.0"));
			for (Object cell : all.cells(sexUnknown, ageUnknown))
				total.add(String.valueOf(cell));
			summary.total = total;
		}
		
		// Samples: one row per sample, one column per parameter.
		List<String> columns = new ArrayList<String>(java.util.Arrays.asList("Result date", "Patient ID", "Patient", "Sex",
		    "Age", "Ward / service", "Requested by", "Lab code"));
		if (single)
			columns.add("Answer");
		else
			for (Integer param : params)
				columns.add(data.concept(param));
		String filterText = filterText(options.answer, data, groupNames);
		ReportTable t = new ReportTable("testAnswers", LabReports.title("testAnswers") + ": " + data.concept(testId),
		        filterText == null ? "Each answered sample with its answers, newest first." : "Samples answered "
		                + filterText + ", newest first.", columns.toArray(new String[columns.size()]));
		t.summary = summary;
		for (int i = 0; i < orders.size(); i++) {
			LabReportData.Order o = orders.get(i);
			Map<Integer, Answer> row = perOrder.get(i);
			if (!keep(row, options.answer) || !LabReports.room(t, options))
				continue;
			String[] p = data.patient(o.patientId);
			List<Object> cells = new ArrayList<Object>(java.util.Arrays.<Object> asList(LabReports.time(o.answeredAt()),
			    p[0], p[1], sexLabel(p), age(p) == null ? "-" : String.valueOf(age(p)), data.ward(o.wardId),
			    LabReports.requester(o), o.labCode == null ? "-" : o.labCode));
			for (Integer param : params) {
				Answer a = row.get(param);
				cells.add(a == null ? "" : a.display);
			}
			t.add(cells.toArray());
		}
		t.note = "Sex and age come from the patient record; age is the age today, in years. Answers are cleaned: coded answers by name; typed answers with spaces, letter case and short forms "
		        + "of negative / positive made the same; numbers with their unit and Low / High against the normal range. "
		        + "When a result was corrected, the latest value is shown.";
		return t;
	}
	
	/** The latest result of each parameter of the order (a corrected result replaces the first). */
	static Map<Integer, LabReportData.Result> latestByParameter(LabReportData.Order o) {
		Map<Integer, LabReportData.Result> latest = new LinkedHashMap<Integer, LabReportData.Result>();
		for (LabReportData.Result r : o.results) {
			LabReportData.Result current = latest.get(r.conceptId);
			if (current == null || current.created == null || (r.created != null && !r.created.before(current.created)))
				latest.put(r.conceptId, r);
		}
		return latest;
	}
	
	/** The clean answer of a result, or null when it has no value. */
	static Answer clean(LabReportData.Result r, LabReportData data) {
		if (r.numeric != null) {
			LabReportData.Range range = data.ranges.get(r.conceptId);
			String value = LabReports.number(r.numeric) + (range != null && range.units != null ? " " + range.units : "");
			String flag = null;
			if (range != null && range.lowNormal != null && r.numeric < range.lowNormal)
				flag = "Low";
			else if (range != null && range.hiNormal != null && r.numeric > range.hiNormal)
				flag = "High";
			else if (range != null && (range.lowNormal != null || range.hiNormal != null))
				flag = "Normal";
			String group = flag == null ? "Number given (no normal range)" : flag;
			return new Answer(flag == null || "Normal".equals(flag) ? value : value + " (" + flag + ")", "#"
			        + group.toLowerCase(Locale.ENGLISH), group);
		}
		if (r.codedId != null) {
			String name = data.concept(r.codedId);
			String word = standard(name);
			return new Answer(word != null ? word : name, word != null ? word.toLowerCase(Locale.ENGLISH) : "c" + r.codedId,
			        word != null ? word : name);
		}
		String text = tidy(r.text);
		if (text == null)
			return null;
		String word = standard(text);
		String display = word != null ? word : capitalize(text);
		return new Answer(display, display.toLowerCase(Locale.ENGLISH), display);
	}
	
	/**
	 * Trimmed, single spaces, without leading dashes/colons and trailing dots or commas; null if
	 * empty.
	 */
	static String tidy(String text) {
		if (text == null)
			return null;
		String t = text.replace(' ', ' ').replaceAll("\\s+", " ").trim();
		t = t.replaceAll("^[:;,.\\s]+", "").replaceAll("[\\s.,;:]+$", "");
		return t.isEmpty() ? null : t;
	}
	
	/** Negative / Positive for their usual written forms, else null. */
	static String standard(String text) {
		if (text == null)
			return null;
		String k = text.trim().toLowerCase(Locale.ROOT).replace('é', 'e').replace('è', 'e').replaceAll("[\\s.]+", " ")
		        .trim();
		if (k.equals("neg") || k.equals("negative") || k.equals("-ve") || k.equals("- ve") || k.equals("-")
		        || k.equals("negatif") || k.equals("negatifs") || k.equals("negative (-)") || k.equals("nve"))
			return "Negative";
		if (k.equals("pos") || k.equals("positive") || k.equals("+ve") || k.equals("+ ve") || k.equals("+")
		        || k.equals("positif") || k.equals("positifs") || k.equals("positive (+)"))
			return "Positive";
		return null;
	}
	
	private static String capitalize(String text) {
		return Character.toUpperCase(text.charAt(0)) + text.substring(1);
	}
	
	/** Whether a sample has the chosen answer ("parameter id:answer key"); no filter keeps all. */
	static boolean keep(Map<Integer, Answer> row, String filter) {
		if (filter == null || filter.isEmpty())
			return true;
		int colon = filter.indexOf(':');
		if (colon <= 0)
			return true;
		Integer param;
		try {
			param = Integer.valueOf(filter.substring(0, colon));
		}
		catch (NumberFormatException e) {
			return true;
		}
		Answer a = row.get(param);
		return a != null && a.key.equals(filter.substring(colon + 1));
	}
	
	/** "with <parameter> = <answer>" for the page description, or null without a filter. */
	private static String filterText(String filter, LabReportData data, Map<Integer, Map<String, String>> names) {
		if (filter == null || filter.indexOf(':') <= 0)
			return null;
		try {
			Integer param = Integer.valueOf(filter.substring(0, filter.indexOf(':')));
			Map<String, String> byKey = names.get(param);
			String answer = byKey == null ? null : byKey.get(filter.substring(filter.indexOf(':') + 1));
			return answer == null ? null : "with " + data.concept(param) + " = " + answer;
		}
		catch (NumberFormatException e) {
			return null;
		}
	}
	
	private static String top(Map<String, int[]> counts, final Map<String, String> names, int limit) {
		if (counts == null || counts.isEmpty())
			return "Numbers only";
		final Map<String, int[]> c = counts;
		List<String> keys = new ArrayList<String>(counts.keySet());
		Collections.sort(keys, new Comparator<String>() {
			
			public int compare(String a, String b) {
				return c.get(b)[0] - c.get(a)[0];
			}
		});
		StringBuilder out = new StringBuilder();
		for (int i = 0; i < Math.min(limit, keys.size()); i++)
			out.append(i == 0 ? "" : ", ").append(names.get(keys.get(i))).append(" (").append(c.get(keys.get(i))[0])
			        .append(')');
		return out.toString();
	}
	
	private static <K> int[] counter(Map<K, int[]> map, K key) {
		int[] c = map.get(key);
		if (c == null)
			map.put(key, c = new int[1]);
		return c;
	}
}

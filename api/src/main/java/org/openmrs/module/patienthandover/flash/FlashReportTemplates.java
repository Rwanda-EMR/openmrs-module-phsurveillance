package org.openmrs.module.patienthandover.flash;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.openmrs.module.patienthandover.domain.FlashReport;

/**
 * Service templates of the Daily Hospital Flash Report: which counts each service (Maternity,
 * Pediatrics, ...) reports, and the WhatsApp-style text the hospital report is shared as. Every
 * value is typed by the ward; nothing is filled from records.
 */
public final class FlashReportTemplates {
	
	public static final class Field {
		
		public final String key;
		
		public final String label;
		
		/** "number" or "text". */
		public final String type;
		
		/** Shown as its own line after the section (none at the moment), not as a bullet. */
		public final String standaloneEmoji;
		
		Field(String key, String label, String type, String standaloneEmoji) {
			this.key = key;
			this.label = label;
			this.type = type;
			this.standaloneEmoji = standaloneEmoji;
		}
		
		public String getKey() {
			return key;
		}
		
		public String getLabel() {
			return label;
		}
		
		public String getType() {
			return type;
		}
	}
	
	public static final class Service {
		
		public final String code;
		
		public final String label;
		
		public final List<Field> fields;
		
		/** Lower-case words that suggest this service in a location name. */
		final List<String> nameHints;
		
		Service(String code, String label, List<String> nameHints, Field... fields) {
			this.code = code;
			this.label = label;
			this.nameHints = nameHints;
			this.fields = Collections.unmodifiableList(Arrays.asList(fields));
		}
		
		public String getCode() {
			return code;
		}
		
		public String getLabel() {
			return label;
		}
		
		public List<Field> getFields() {
			return fields;
		}
	}
	
	private static Field n(String key, String label) {
		return new Field(key, label, "number", null);
	}
	
	private static Field t(String key, String label) {
		return new Field(key, label, "text", null);
	}
	
	/*
	 * Keys are stored with each report, so a renamed label keeps its key (e.g. "mothers" now reads
	 * Clients, "infection_room" now reads Surgical site infection) and old reports still show.
	 */
	public static final List<Service> SERVICES = Collections.unmodifiableList(Arrays.asList(
	    new Service("MATERNITY", "Maternity", Arrays.asList("matern", "obst", "gyn", "labour", "labor", "delivery"), n(
	        "mothers", "Clients"), n("new_admitted", "New Admitted"), n("deliveries_svd", "Deliveries (SVD)"), n(
	        "deliveries_cs", "Deliveries (C/S)"), n("scheduled_cs", "Scheduled C/S"), n("iol", "IOL"), n("live_births",
	        "Live births"), n("stillbirths", "Stillbirths"), n("pph_cases", "PPH cases"), n("pre_eclampsia",
	        "Pre-eclampsia / Eclampsia"), n("infection_room", "Surgical site infection"), n("critical", "Critical cases"),
	            n("ppfp", "PPFP"), n("discharged", "Total Discharged"), n("referred_out", "Referred out"), n(
	                "referred_neonates", "Referred neonates"), n("counter_referred", "Counter-referred"), n("deaths",
	                "Maternal deaths")),
	    new Service("PEDIATRICS", "Pediatrics", Arrays.asList("pediat", "paediat", "child"), n("patients", "Children"), n(
	        "new_admitted", "New Admitted"), n("under_oxygen", "Under oxygen"), n("severe_malnutrition",
	        "Severe malnutrition"), n("critical", "Critical cases"), n("discharged", "Total Discharged"), n("referred_out",
	        "Referred out"), n("counter_referred", "Counter-referred"), n("deaths", "Deaths")),
	    new Service("INTERNAL_MEDICINE", "Internal Medicine", Arrays.asList("internal", "medicine", "medical"), n(
	        "patients", "Patients"), n("new_admitted", "New Admitted"), n("under_oxygen", "Under oxygen"), n("critical",
	        "Critical cases"), n("discharged", "Total Discharged"), n("referred_out", "Referred out"), n("counter_referred",
	        "Counter-referred"), n("deaths", "Deaths")),
	    new Service("SURGERY", "Surgery", Arrays.asList("surg"), n("patients", "Patients"),
	            n("new_admitted", "New Admitted"), n("under_oxygen", "Under oxygen"), n("post_operative",
	                "Post-operative patients"), n("critical", "Critical cases"), n("discharged", "Total Discharged"), n(
	                "referred_out", "Referred out"), n("counter_referred", "Counter-referred"), n("deaths", "Deaths")),
	    new Service("NEONATOLOGY", "Neonatology", Arrays.asList("neonat", "nicu", "newborn", "kangaroo"), n("patients",
	        "Neonates"), n("new_admitted", "New Admitted"), n("under_oxygen", "Under oxygen"), n("phototherapy",
	        "Under phototherapy"), n("preterm_lbw", "Preterm / VLBW"), n("hie", "HIE grade II/III"), n("infection_risk",
	        "Infection risk"), n("infection", "Infection"), n("kmc", "Kangaroo Mother Care (KMC)"), n("critical",
	        "Critical cases"), n("discharged", "Total Discharged"), n("referred_out", "Referred out"), n("counter_referred",
	        "Counter-referred"), n("deaths", "Neonatal deaths")),
	    new Service("THEATRE", "Operating Theatre", Arrays.asList("theatre", "theater", "operating", "bloc"), n("major",
	        "Major surgeries"), n("minor", "Minor surgeries"), n("emergency", "Emergency surgeries"), n("elective",
	        "Elective surgeries"), n("cancelled", "Cancelled surgeries"), n("critical", "Critical cases"), n(
	        "counter_referred", "Counter-referred")),
	    new Service("EMERGENCY_OPD", "Emergency / OPD", Arrays.asList("emergen", "opd", "urgence", "casualty", "outpatient",
	        "triage"), n("emergency_consultations", "Emergency consultations"), n("opd_consultations", "OPD consultations"),
	            n("admitted_from_emergency", "Admitted from Emergency"), n("critical", "Critical cases"), n(
	                "referrals_received", "Referrals received"), n("counter_referred", "Counter-referred"), n("deaths",
	                "Deaths in Emergency"))));
	
	private FlashReportTemplates() {
	}
	
	public static Service get(String code) {
		for (Service service : SERVICES)
			if (service.code.equals(code))
				return service;
		return null;
	}
	
	/** Best guess of the service from the location name, or null. */
	public static String guessService(String locationName) {
		if (locationName == null)
			return null;
		String name = locationName.toLowerCase(Locale.ENGLISH);
		for (Service service : SERVICES)
			for (String hint : service.nameHints)
				if (name.contains(hint))
					return service.code;
		return null;
	}
	
	/** Keeps only the template's fields, trimmed; numbers must be whole and not negative. */
	public static Map<String, String> clean(Service service, Map<String, String> values) {
		Map<String, String> clean = new LinkedHashMap<String, String>();
		for (Field field : service.fields) {
			String value = values.get(field.key);
			if (value == null)
				continue;
			value = value.trim();
			if (value.isEmpty())
				continue;
			if ("number".equals(field.type) && !value.matches("[0-9]{1,6}"))
				throw new IllegalArgumentException(field.label + " must be a whole number.");
			if (value.length() > 200)
				value = value.substring(0, 200);
			clean.put(field.key, value);
		}
		return clean;
	}
	
	/** JSON describing all templates, for the page script. */
	public static String toJson() {
		StringBuilder out = new StringBuilder("[");
		for (Service service : SERVICES) {
			if (out.length() > 1)
				out.append(',');
			out.append("{\"code\":").append(json(service.code)).append(",\"label\":").append(json(service.label))
			        .append(",\"fields\":[");
			for (int i = 0; i < service.fields.size(); i++) {
				Field field = service.fields.get(i);
				if (i > 0)
					out.append(',');
				out.append("{\"key\":").append(json(field.key)).append(",\"label\":").append(json(field.label))
				        .append(",\"type\":").append(json(field.type)).append('}');
			}
			out.append("]}");
		}
		return out.append(']').toString();
	}
	
	public static String json(String value) {
		if (value == null)
			return "null";
		StringBuilder out = new StringBuilder("\"");
		for (char c : value.toCharArray()) {
			if (c == '"' || c == '\\')
				out.append('\\').append(c);
			else if (c < 0x20 || c == '<' || c == '>' || c == '&' || c == '\'')
				out.append(String.format("\\u%04x", (int) c));
			else
				out.append(c);
		}
		return out.append('"').toString();
	}
	
	/** JSON object of a report's values. */
	public static String valuesJson(Map<String, String> values) {
		StringBuilder out = new StringBuilder("{");
		for (Map.Entry<String, String> entry : values.entrySet()) {
			if (out.length() > 1)
				out.append(',');
			out.append(json(entry.getKey())).append(':').append(json(entry.getValue()));
		}
		return out.append('}').toString();
	}
	
	/**
	 * The hospital report as text in the shared WhatsApp format. Services are in template order; a
	 * service reported by more than one ward gets the ward name in its heading; empty values print
	 * as "__"; services nobody reported are listed at the end as not submitted.
	 */
	public static String format(List<FlashReport> reports, Date date, Date time) {
		return format(reports, date, time, true);
	}
	
	/** One ward's report in the shared text format (no "Not submitted" line). */
	public static String format(FlashReport report) {
		Date when = report.getDateChanged() != null ? report.getDateChanged() : report.getDateCreated();
		return format(java.util.Collections.singletonList(report), report.getReportDate(), when, false);
	}
	
	/** Label and value of every template field of the report, "__" when empty. */
	public static List<String[]> rows(FlashReport report) {
		List<String[]> rows = new ArrayList<String[]>();
		Service service = get(report.getService());
		if (service == null)
			return rows;
		Map<String, String> values = report.getValues();
		for (Field field : service.fields) {
			String value = values.get(field.key);
			rows.add(new String[] { field.label, value == null ? "__" : value });
		}
		return rows;
	}
	
	public static String label(String serviceCode) {
		Service service = get(serviceCode);
		return service == null ? serviceCode : service.label;
	}
	
	public static int filled(FlashReport report) {
		Service service = get(report.getService());
		if (service == null)
			return 0;
		int count = 0;
		Map<String, String> values = report.getValues();
		for (Field field : service.fields)
			if (values.containsKey(field.key))
				count++;
		return count;
	}
	
	public static int total(String serviceCode) {
		Service service = get(serviceCode);
		return service == null ? 0 : service.fields.size();
	}
	
	public static String format(List<FlashReport> reports, Date date, Date time, boolean includeMissing) {
		StringBuilder out = new StringBuilder("Daily Hospital Flash Report\n");
		out.append("📅 Date: ").append(new SimpleDateFormat("dd/MM/yyyy").format(date));
		out.append(" | 🕗 Time: ").append(time == null ? "___" : new SimpleDateFormat("HH:mm").format(time)).append('\n');
		List<String> missing = new ArrayList<String>();
		for (Service service : SERVICES) {
			List<FlashReport> ofService = new ArrayList<FlashReport>();
			for (FlashReport report : reports)
				if (service.code.equals(report.getService()))
					ofService.add(report);
			if (ofService.isEmpty()) {
				missing.add(service.label);
				continue;
			}
			for (FlashReport report : ofService) {
				out.append("\n🔰 ").append(service.label);
				if (ofService.size() > 1 && report.getLocation() != null)
					out.append(" (").append(report.getLocation().getName()).append(')');
				out.append("\n\n");
				Map<String, String> values = report.getValues();
				StringBuilder standalone = new StringBuilder();
				for (Field field : service.fields) {
					String value = values.get(field.key);
					if (field.standaloneEmoji != null) {
						if (value != null)
							standalone.append('\n').append(field.standaloneEmoji).append(' ').append(field.label)
							        .append(": ").append(value).append('\n');
						continue;
					}
					out.append("▪️").append(field.label).append(": ").append(value == null ? "__" : value).append('\n');
				}
				out.append(standalone);
			}
		}
		if (includeMissing && !missing.isEmpty()) {
			out.append("\nNot submitted: ");
			for (int i = 0; i < missing.size(); i++)
				out.append(i == 0 ? "" : ", ").append(missing.get(i));
			out.append('\n');
		}
		return out.toString();
	}
}

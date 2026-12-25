package org.openmrs.module.phsurveillance.flash;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.openmrs.module.phsurveillance.domain.FlashReport;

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
		
		/**
		 * Code of the service this one is a sub-service of (e.g. MATERNITY for Post Partum C/S), or
		 * null for a top-level service. Sub-services are reported under their parent's heading.
		 */
		public final String parent;
		
		/** No longer offered to wards; kept so reports saved with it still show. */
		public final boolean retired;
		
		Service(String code, String label, List<String> nameHints, Field... fields) {
			this(code, label, null, nameHints, false, fields);
		}
		
		Service(String code, String label, String parent, List<String> nameHints, boolean retired, Field... fields) {
			this.code = code;
			this.label = label;
			this.parent = parent;
			this.nameHints = nameHints;
			this.retired = retired;
			this.fields = Collections.unmodifiableList(Arrays.asList(fields));
		}
		
		public boolean isRetired() {
			return retired;
		}
		
		public List<String> getNameHints() {
			return nameHints;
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
		
		public String getParent() {
			return parent;
		}
		
		/** Code of the top-level service: the parent of a sub-service, else its own code. */
		public String getGroup() {
			return parent == null ? code : parent;
		}
	}
	
	private static Field n(String key, String label) {
		return new Field(key, label, "number", null);
	}
	
	private static Field t(String key, String label) {
		return new Field(key, label, "text", null);
	}
	
	/*
	 * Maternity terms. One key per term, shared by the whole Maternity service and its sub-services,
	 * so the same count means the same thing wherever it is typed and can be compared or added up.
	 * Keys are stored with each report: a renamed label keeps its key (e.g. "mothers" reads Clients,
	 * "infection_room" reads Surgical site infection) and old reports still show.
	 */
	private static final Field M_CLIENTS = n("mothers", "Clients");
	
	private static final Field M_NEW_ADMITTED = n("new_admitted", "New Admitted");
	
	private static final Field M_NEW_CASES = n("new_cases", "New Cases");
	
	private static final Field M_NEW_CASES_OPD = n("new_cases_opd", "New cases OPD");
	
	private static final Field M_ADMITTED_IPD = n("admitted_ipd", "Admitted IPD");
	
	private static final Field M_PENDING_ADMISSION = n("pending_admission", "Pending on Admission");
	
	private static final Field M_SVD = n("deliveries_svd", "Deliveries (SVD)");
	
	private static final Field M_CS = n("deliveries_cs", "Deliveries (C/S)");
	
	private static final Field M_SCHEDULED_CS = n("scheduled_cs", "Scheduled C/S");
	
	private static final Field M_IOL = n("iol", "IOL");
	
	private static final Field M_SCHEDULED_IOL = n("scheduled_iol", "Scheduled IOL");
	
	private static final Field M_SCHEDULED_LAPAROTOMY = n("scheduled_laparotomy", "Scheduled Laparotomy");
	
	private static final Field M_SCHEDULED_MYOMECTOMY = n("scheduled_myomectomy", "Scheduled Myomectomy");
	
	private static final Field M_SCHEDULED_ASPIRATION = n("scheduled_aspiration", "Scheduled Aspiration");
	
	private static final Field M_SCHEDULED_SAFE_ABORTION = n("scheduled_safe_abortion", "Scheduled Safe Abortion");
	
	private static final Field M_SCHEDULED_WASHOUT = n("scheduled_washout", "Scheduled washout");
	
	private static final Field M_SCHEDULED_SECONDARY_SUTURE = n("scheduled_secondary_suture", "Scheduled Secondary suture");
	
	private static final Field M_SCHEDULED_NEXT_DAY = n("scheduled_next_day", "Scheduled Next Day");
	
	private static final Field M_ACTIVE_PHASE = n("active_phase", "Active Phase");
	
	private static final Field M_LATENT_PHASE = n("latent_phase", "Latent Phase");
	
	private static final Field M_TOCOLYSIS = n("tocolysis", "Tocolyse");
	
	private static final Field M_LIVE_BIRTHS = n("live_births", "Live births");
	
	private static final Field M_STILLBIRTHS = n("stillbirths", "Stillbirths");
	
	private static final Field M_PPH = n("pph_cases", "PPH cases");
	
	private static final Field M_PRE_ECLAMPSIA = n("pre_eclampsia", "Pre-eclampsia / Eclampsia");
	
	private static final Field M_SSI = n("infection_room", "Surgical site infection");
	
	private static final Field M_PATHOLOGY = n("pathology", "Pathology");
	
	private static final Field M_INCOMPLETE_ABORTION = n("incomplete_abortion", "Incomplete Abortion");
	
	private static final Field M_THREATENED_ABORTION = n("threatened_abortion", "Threatened Abortion");
	
	private static final Field M_UTI = n("uti", "Urinary Tract Infection");
	
	private static final Field M_PPROM = n("pprom", "PPROM");
	
	private static final Field M_PROM = n("prom", "PROM");
	
	private static final Field M_CRITICAL = n("critical", "Critical cases");
	
	private static final Field M_PPFP = n("ppfp", "PPFP");
	
	private static final Field M_PACU = n("pacu", "PACU");
	
	private static final Field M_POSTNATAL_TRANSFER = n("postnatal_transfer", "Post-natal Transfer");
	
	private static final Field M_DISCHARGED = n("discharged", "Total Discharged");
	
	private static final Field M_REFERRED_OUT = n("referred_out", "Referred out");
	
	private static final Field M_REFERRED_NEONATES = n("referred_neonates", "Referred neonates");
	
	private static final Field M_COUNTER_REFERRED = n("counter_referred", "Counter-referred");
	
	private static final Field M_DEATHS = n("deaths", "Maternal deaths");
	
	private static List<String> hints(String... words) {
		return Arrays.asList(words);
	}
	
	/** Sub-service of Maternity; its fields are in the order of the service's own paper form. */
	private static Service maternity(String code, String label, List<String> nameHints, Field... fields) {
		return new Service(code, label, "MATERNITY", nameHints, false, fields);
	}
	
	/*
	 * Sub-services come before the generic services so that a location named "Maternity - Post
	 * Partum C/S" is guessed as the sub-service, not the whole Maternity. "MATERNITY" itself stays
	 * as the whole-service form (all terms) for hospitals where one ward reports for all Maternity.
	 */
	static final List<Service> BUILT_IN = Collections.unmodifiableList(Arrays.asList(
	    new Service("MATERNITY", "Maternity", hints("matern", "obst", "gyn", "labour", "labor", "delivery"), M_CLIENTS,
	            M_NEW_ADMITTED, M_SVD, M_CS, M_SCHEDULED_CS, M_IOL, M_LIVE_BIRTHS, M_STILLBIRTHS, M_PPH, M_PRE_ECLAMPSIA,
	            M_SSI, M_PATHOLOGY, M_CRITICAL, M_PPFP, M_DISCHARGED, M_REFERRED_OUT, M_REFERRED_NEONATES,
	            M_COUNTER_REFERRED, M_DEATHS, M_SCHEDULED_LAPAROTOMY, M_SCHEDULED_MYOMECTOMY, M_SCHEDULED_ASPIRATION,
	            M_SCHEDULED_SAFE_ABORTION, M_PENDING_ADMISSION, M_ACTIVE_PHASE, M_LATENT_PHASE, M_TOCOLYSIS,
	            M_INCOMPLETE_ABORTION, M_SCHEDULED_IOL, M_THREATENED_ABORTION, M_UTI, M_PPROM, M_PROM, M_SCHEDULED_WASHOUT,
	            M_SCHEDULED_SECONDARY_SUTURE, M_SCHEDULED_NEXT_DAY, M_PACU, M_POSTNATAL_TRANSFER),
	    maternity(
	        "MATERNITY_PP_CS",
	        "Post Partum C/S",
	        hints("post partum c/s", "postpartum c/s", "post-partum c/s", "post partum cs", "postpartum cs", "cesar",
	            "caesar", "post op mat"), M_CLIENTS, M_NEW_CASES, M_PPFP, M_PPH, M_PRE_ECLAMPSIA, M_PATHOLOGY, M_CRITICAL,
	        M_REFERRED_NEONATES, M_REFERRED_OUT, M_DEATHS, M_DISCHARGED),
	    maternity(
	        "MATERNITY_PP_SVD",
	        "Post Partum SVD",
	        hints("post partum svd", "postpartum svd", "post-partum svd", "svd", "post partum", "postpartum", "post-partum",
	            "post natal", "postnatal"), M_CLIENTS, M_NEW_CASES, M_PPH, M_PPFP, M_PRE_ECLAMPSIA, M_PATHOLOGY, M_CRITICAL,
	        M_REFERRED_NEONATES, M_REFERRED_OUT, M_DEATHS, M_DISCHARGED),
	    maternity("MATERNITY_GYN_HOSP", "Gyneco Hospitalization",
	        hints("gyneco hosp", "gyn hosp", "gyneco ward", "gynecology ward", "gynaecology ward", "gyneco ipd", "gyn ipd"),
	        M_CLIENTS, M_NEW_CASES, M_SCHEDULED_LAPAROTOMY, M_SCHEDULED_MYOMECTOMY, M_SCHEDULED_ASPIRATION,
	        M_SCHEDULED_SAFE_ABORTION, M_INCOMPLETE_ABORTION, M_CRITICAL, M_PPFP, M_DEATHS, M_REFERRED_OUT, M_DISCHARGED),
	    maternity("MATERNITY_PRENATAL", "Prenatal", hints("prenatal", "pre-natal", "antenatal", "ante-natal", "anc"),
	        M_CLIENTS, M_NEW_CASES, M_SCHEDULED_CS, M_SCHEDULED_IOL, M_PRE_ECLAMPSIA, M_CRITICAL, M_THREATENED_ABORTION,
	        M_UTI, M_PPROM, M_PROM, M_DEATHS, M_REFERRED_OUT, M_DISCHARGED),
	    maternity("MATERNITY_SSI", "SSI", hints("ssi", "surgical site", "septic"), M_CLIENTS, M_NEW_CASES,
	        M_SCHEDULED_WASHOUT, M_SCHEDULED_SECONDARY_SUTURE, M_PRE_ECLAMPSIA, M_CRITICAL, M_DEATHS, M_REFERRED_OUT,
	        M_DISCHARGED),
	    maternity("MATERNITY_PRIVATE", "Private Room", hints("private room", "private ward", "vip", "prive"), M_CLIENTS,
	        M_NEW_CASES, M_CRITICAL, M_SCHEDULED_LAPAROTOMY, M_SCHEDULED_MYOMECTOMY, M_SCHEDULED_ASPIRATION,
	        M_SCHEDULED_SAFE_ABORTION, M_SCHEDULED_CS, M_SCHEDULED_IOL, M_DEATHS, M_REFERRED_OUT, M_DISCHARGED),
	    maternity("MATERNITY_GYN_SENIOR_OPD", "Gyneco Senior OPD", hints("senior opd", "gyneco senior", "gyn senior"),
	        M_NEW_CASES, M_SCHEDULED_CS, M_SCHEDULED_IOL, M_SCHEDULED_LAPAROTOMY, M_SCHEDULED_MYOMECTOMY,
	        M_SCHEDULED_ASPIRATION, M_SCHEDULED_SAFE_ABORTION, M_SCHEDULED_NEXT_DAY, M_CRITICAL, M_PRE_ECLAMPSIA,
	        M_REFERRED_OUT),
	    maternity("MATERNITY_GYN_OPD", "Gyneco OPD",
	        hints("gyneco opd", "gyn opd", "gynecology opd", "gynaecology opd", "maternity opd"), M_NEW_CASES,
	        M_SCHEDULED_CS, M_SCHEDULED_IOL, M_SCHEDULED_LAPAROTOMY, M_SCHEDULED_MYOMECTOMY, M_SCHEDULED_ASPIRATION,
	        M_SCHEDULED_SAFE_ABORTION, M_SCHEDULED_NEXT_DAY, M_CRITICAL, M_PRE_ECLAMPSIA, M_REFERRED_OUT),
	    maternity("MATERNITY_ADMISSION", "Admission",
	        hints("maternity admission", "admission mat", "mat admission", "admission"), M_CLIENTS, M_NEW_CASES_OPD,
	        M_ADMITTED_IPD, M_CRITICAL, M_PENDING_ADMISSION, M_DEATHS, M_PRE_ECLAMPSIA, M_PPH),
	    maternity("MATERNITY_LW_PP_IMMEDIATE", "Labor Ward Post Partum Immediate",
	        hints("immediate", "post partum immediat", "postpartum immediat"), M_LIVE_BIRTHS, M_STILLBIRTHS, M_PPH,
	        M_PRE_ECLAMPSIA, M_CRITICAL, M_PPFP, M_REFERRED_OUT, M_REFERRED_NEONATES, M_DEATHS, M_POSTNATAL_TRANSFER),
	    maternity("MATERNITY_RECOVERY", "Recovery", hints("recovery", "pacu", "reveil"), M_LIVE_BIRTHS, M_STILLBIRTHS,
	        M_PPH, M_PRE_ECLAMPSIA, M_PATHOLOGY, M_CRITICAL, M_PPFP, M_REFERRED_OUT, M_REFERRED_NEONATES, M_DEATHS, M_PACU),
	    maternity(
	        "MATERNITY_LW_WAITING",
	        "Labor Ward Waiting",
	        hints("labor ward waiting", "labour ward waiting", "waiting", "labor ward", "labour ward", "delivery room",
	            "salle d'accouchement"), M_NEW_CASES, M_SVD, M_REFERRED_NEONATES, M_ACTIVE_PHASE, M_LATENT_PHASE, M_IOL,
	        M_PRE_ECLAMPSIA, M_TOCOLYSIS, M_SCHEDULED_CS, M_CRITICAL, M_DEATHS),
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
	
	/**
	 * Setting holding the templates edited on the Flash Report Templates page, as JSON (see
	 * {@link FlashTemplateConfig}). Empty: the built-in templates above.
	 */
	public static final String GP_TEMPLATES = "phsurveillance.flash.templates";
	
	/**
	 * How long the setting is trusted before it is read again (other servers in a cluster,
	 * imports).
	 */
	private static final long REFRESH_MILLIS = 30 * 1000L;
	
	/** {time read, setting text, config, services}; null until first read. */
	private static volatile Object[] current;
	
	/** The services in use: from the setting when set and valid, else the built-in ones. */
	@SuppressWarnings("unchecked")
	public static List<Service> services() {
		return (List<Service>) state()[3];
	}
	
	/** A copy of the templates in use, to edit. */
	public static FlashTemplateConfig config() {
		return ((FlashTemplateConfig) state()[2]).copy();
	}
	
	/** The built-in templates as a configuration (to compare or to restore). */
	public static FlashTemplateConfig builtInConfig() {
		return FlashTemplateConfig.fromServices(BUILT_IN);
	}
	
	/** The setting text the current templates were read from ("" for built-in). */
	public static String settingText() {
		return (String) state()[1];
	}
	
	/** Forget the cached templates so the next call reads the setting again. */
	public static void reload() {
		current = null;
	}
	
	/** Use these templates (tests, or right after saving). Null goes back to the built-in ones. */
	public static void use(String settingText) {
		current = build(settingText == null ? "" : settingText);
	}
	
	/**
	 * The cached templates, read again from the setting after {@link #REFRESH_MILLIS}. Without an
	 * OpenMRS session (unit tests, start-up threads) the cache is kept as it is and the setting is
	 * tried again on the next call.
	 */
	private static Object[] state() {
		Object[] state = current;
		long now = System.currentTimeMillis();
		if (state != null && now - (Long) state[0] < REFRESH_MILLIS)
			return state;
		String text = readSetting();
		if (text == null)
			return state != null ? state : (current = build(""));
		state = state != null && text.equals(state[1]) ? new Object[] { now, state[1], state[2], state[3] } : build(text);
		current = state;
		return state;
	}
	
	private static Object[] build(String text) {
		FlashTemplateConfig config = null;
		if (!text.trim().isEmpty())
			try {
				config = FlashTemplateConfig.fromJson(text);
				config.validate();
			}
			catch (RuntimeException e) {
				org.apache.commons.logging.LogFactory.getLog(FlashReportTemplates.class).error(
				    "Flash report templates in " + GP_TEMPLATES + " are not valid, using the built-in ones: "
				            + e.getMessage());
				config = null;
			}
		List<Service> services = config == null ? BUILT_IN : Collections.unmodifiableList(config.compile());
		if (config == null)
			config = builtInConfig();
		return new Object[] { System.currentTimeMillis(), text, config, services };
	}
	
	/** The setting text, "" when not set, or null without an OpenMRS context. */
	private static String readSetting() {
		try {
			if (!org.openmrs.api.context.Context.isSessionOpen())
				return null;
			String value = org.openmrs.api.context.Context.getAdministrationService().getGlobalProperty(GP_TEMPLATES, "");
			return value == null ? "" : value;
		}
		catch (Throwable e) {
			return null;
		}
	}
	
	/** Service assigned to the location on Flash Report Templates (not its parents), or null. */
	public static String assignedService(String locationUuid) {
		return ((FlashTemplateConfig) state()[2]).assignedService(locationUuid);
	}
	
	/** Label of a term from the templates (also retired ones), or the key itself. */
	public static String termLabel(String key) {
		FlashTemplateConfig.Term term = ((FlashTemplateConfig) state()[2]).term(key);
		return term == null ? key : term.label;
	}
	
	public static Service get(String code) {
		for (Service service : services())
			if (service.code.equals(code))
				return service;
		return null;
	}
	
	/**
	 * Best guess of the service from the location name (give the names of its parent locations too,
	 * e.g. "Maternity Recovery"), or null. A sub-service is only guessed inside its own service,
	 * from its longest matching hint, so "Admission" alone is not taken for Maternity Admission.
	 */
	public static String guessService(String locationName) {
		if (locationName == null)
			return null;
		String name = locationName.toLowerCase(Locale.ENGLISH);
		Service top = null;
		for (Service service : services())
			if (service.parent == null && !service.retired && matches(service, name) > 0) {
				top = service;
				break;
			}
		if (top == null)
			return null;
		Service best = top;
		int bestLength = 0;
		for (Service sub : subServices(top.code)) {
			int length = sub.retired ? 0 : matches(sub, name);
			if (length > bestLength) {
				best = sub;
				bestLength = length;
			}
		}
		return best.code;
	}
	
	/** Length of the longest hint of the service found in the name, 0 when none. */
	private static int matches(Service service, String lowerCaseName) {
		int longest = 0;
		for (String hint : service.nameHints)
			if (hint.length() > longest && lowerCaseName.contains(hint))
				longest = hint.length();
		return longest;
	}
	
	/** Sub-services of a service, in template order (empty for most services). */
	public static List<Service> subServices(String parentCode) {
		List<Service> subs = new ArrayList<Service>();
		for (Service service : services())
			if (parentCode != null && parentCode.equals(service.parent))
				subs.add(service);
		return subs;
	}
	
	/** Code of the top-level service of a service or sub-service code. */
	public static String group(String serviceCode) {
		Service service = get(serviceCode);
		return service == null ? serviceCode : service.getGroup();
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
		for (Service service : services()) {
			if (out.length() > 1)
				out.append(',');
			out.append("{\"code\":").append(json(service.code)).append(",\"label\":").append(json(service.label))
			        .append(",\"parent\":").append(json(service.parent)).append(",\"retired\":").append(service.retired)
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
		java.util.Set<String> shown = new java.util.HashSet<String>();
		for (Field field : service.fields) {
			String value = values.get(field.key);
			rows.add(new String[] { field.label, value == null ? "__" : value });
			shown.add(field.key);
		}
		// Values of terms taken off the form since the report was saved are still shown.
		for (Map.Entry<String, String> entry : values.entrySet())
			if (!shown.contains(entry.getKey()))
				rows.add(new String[] { termLabel(entry.getKey()) + " (no longer on the form)", entry.getValue() });
		return rows;
	}
	
	/** Label of the service; a sub-service reads "Maternity - Post Partum C/S". */
	public static String label(String serviceCode) {
		Service service = get(serviceCode);
		if (service == null)
			return serviceCode;
		Service parent = service.parent == null ? null : get(service.parent);
		return parent == null ? service.label : parent.label + " - " + service.label;
	}
	
	/**
	 * Reports in the order of the hospital report: by service, a service's units right after it,
	 * then by ward name. Reports of unknown services come last.
	 */
	public static List<FlashReport> ordered(List<FlashReport> reports) {
		final Map<String, Integer> rank = new java.util.HashMap<String, Integer>();
		int i = 0;
		for (Service top : services())
			if (top.parent == null) {
				rank.put(top.code, i++);
				for (Service sub : subServices(top.code))
					rank.put(sub.code, i++);
			}
		List<FlashReport> sorted = new ArrayList<FlashReport>(reports);
		Collections.sort(sorted, new java.util.Comparator<FlashReport>() {
			
			public int compare(FlashReport a, FlashReport b) {
				Integer x = rank.get(a.getService()), y = rank.get(b.getService());
				int c = (x == null ? Integer.MAX_VALUE : x) - (y == null ? Integer.MAX_VALUE : y);
				if (c != 0)
					return c < 0 ? -1 : 1;
				String m = a.getLocation() == null ? "" : a.getLocation().getName();
				String n = b.getLocation() == null ? "" : b.getLocation().getName();
				return m.compareToIgnoreCase(n);
			}
		});
		return sorted;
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
	
	/**
	 * Services are printed in template order. A sub-service is printed under its service's heading
	 * (🔰 Maternity, then 🔹 Post Partum C/S ...). "Not submitted" lists top-level services with no
	 * report at all, neither their own nor one of a sub-service.
	 */
	public static String format(List<FlashReport> reports, Date date, Date time, boolean includeMissing) {
		StringBuilder out = new StringBuilder("Daily Hospital Flash Report\n");
		out.append("📅 Date: ").append(new SimpleDateFormat("dd/MM/yyyy").format(date));
		out.append(" | 🕗 Time: ").append(time == null ? "___" : new SimpleDateFormat("HH:mm").format(time)).append('\n');
		List<String> missing = new ArrayList<String>();
		for (Service top : services()) {
			if (top.parent != null)
				continue;
			boolean headed = false;
			List<Service> members = new ArrayList<Service>();
			members.add(top);
			members.addAll(subServices(top.code));
			for (Service service : members) {
				List<FlashReport> ofService = new ArrayList<FlashReport>();
				for (FlashReport report : reports)
					if (service.code.equals(report.getService()))
						ofService.add(report);
				for (FlashReport report : ofService) {
					if (service.parent == null)
						out.append("\n🔰 ").append(service.label);
					else {
						if (!headed)
							out.append("\n🔰 ").append(top.label).append('\n');
						out.append("\n🔹 ").append(service.label);
					}
					headed = true;
					if (ofService.size() > 1 && report.getLocation() != null)
						out.append(" (").append(report.getLocation().getName()).append(')');
					out.append("\n\n");
					appendValues(out, service, report.getValues());
				}
			}
			if (!headed && !top.retired)
				missing.add(top.label);
		}
		if (includeMissing && !missing.isEmpty()) {
			out.append("\nNot submitted: ");
			for (int i = 0; i < missing.size(); i++)
				out.append(i == 0 ? "" : ", ").append(missing.get(i));
			out.append('\n');
		}
		return out.toString();
	}
	
	private static void appendValues(StringBuilder out, Service service, Map<String, String> values) {
		StringBuilder standalone = new StringBuilder();
		for (Field field : service.fields) {
			String value = values.get(field.key);
			if (field.standaloneEmoji != null) {
				if (value != null)
					standalone.append('\n').append(field.standaloneEmoji).append(' ').append(field.label).append(": ")
					        .append(value).append('\n');
				continue;
			}
			out.append("▪️").append(field.label).append(": ").append(value == null ? "__" : value).append('\n');
		}
		out.append(standalone);
	}
}

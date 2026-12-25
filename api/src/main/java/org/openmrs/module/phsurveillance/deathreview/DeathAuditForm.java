package org.openmrs.module.phsurveillance.deathreview;

import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * A death review or notification form filled inside the Handover module: the Under 5 Death Review
 * Form (Child Death Audit Tool in Health Facilities, MCCH Division, final 2020), the Maternal Death
 * Review Form (MPCDSR Guideline, Annex 9) and the Notification and Identification Form for a
 * maternal death in a health facility (MPCDSR Annex 3). Answers are stored per review or
 * notification as question key → text. This class holds the questions, which ones show (e.g. "12.
 * If yes, CBHI or Other?" only after "11 = Yes"), which ones are required, and cleans what a page
 * submits. Pure logic: no database.
 */
public final class DeathAuditForm {
	
	public static final String TEXT = "text", TEXTAREA = "textarea", DATE = "date", NUMBER = "number", CHOICE = "choice",
	        SELECT = "select";
	
	/** Tick all that apply: the answer is the ticked options joined by {@link #MULTI_SEPARATOR}. */
	public static final String MULTI = "multi";
	
	/** A time of day, HH:mm (24 hours). */
	public static final String TIME = "time";
	
	/**
	 * A small table filled row by row (e.g. the response plan): rows joined by a new line, cells by
	 * a tab.
	 */
	public static final String ROWS = "rows";
	
	public static final String MULTI_SEPARATOR = "; ";
	
	/** Which paper form this is. */
	public static final String KIND_CHILD = "CHILD", KIND_MATERNAL = "MATERNAL",
	        KIND_MATERNAL_NOTIFICATION = "MATERNAL_NOTIFICATION";
	
	public static final String YES = "Yes", NO = "No";
	
	static final List<String> YES_NO = Collections.unmodifiableList(Arrays.asList(YES, NO));
	
	/** Final diagnoses offered by question 38 when the setting gives none; "Other" is always added. */
	public static final List<String> DEFAULT_DIAGNOSES = Collections.unmodifiableList(Arrays.asList("Pneumonia",
	    "Diarrhoea / dehydration", "Malaria", "Severe acute malnutrition", "Sepsis", "Meningitis", "HIV / AIDS related",
	    "Severe anaemia", "Tuberculosis", "Congenital malformation", "Heart disease", "Kidney disease", "Cancer",
	    "Injury / trauma", "Poisoning", "Burns", "Drowning"));
	
	public static final String OTHER = "Other";
	
	/** Answer keys used outside the form page (summary, PDF, list). */
	public static final String DATE_OF_DEATH = "date_of_death", AUDIT_NUMBER = "audit_number",
	        FINAL_DIAGNOSIS = "final_diagnosis", FINAL_DIAGNOSIS_OTHER = "final_diagnosis_other",
	        FACTORS_PRESENT = "factors_present", FACTOR_OTHER = "factor_other_specify", RECOMMENDATIONS = "recommendations",
	        OTHER_PARTICIPANTS = "other_participants";
	
	static final int MAX_TEXT = 255, MAX_TEXTAREA = 4000;
	
	/** One question. Consecutive questions with the same {@code grid} are shown as one table. */
	public static final class Question {
		
		public final String key, number, label, type;
		
		public final List<String> options;
		
		public final boolean required;
		
		/** Shown only when the answer to {@code showKey} is {@code showValue}; null: always. */
		public final String showKey, showValue;
		
		public String grid, hint;
		
		/** Filled from the EMR when the form is first opened (patient details). */
		public boolean prefilled;
		
		/**
		 * Width of the answer box: S (a few characters), M (a name or place), L (a sentence or
		 * more).
		 */
		public String width = "L";
		
		/** A number with decimals (e.g. temperature 37.5). */
		public boolean decimal;
		
		/** Smallest and largest number accepted. */
		public double min = 0, max = 999;
		
		/** ROWS: the column titles; a title ending with "|date" is a date column. */
		public List<String> columns = Collections.emptyList();
		
		/** ROWS: the most rows. */
		public int maxRows = 8;
		
		public String getWidth() {
			return width;
		}
		
		public boolean isDecimal() {
			return decimal;
		}
		
		public double getMin() {
			return min;
		}
		
		public double getMax() {
			return max;
		}
		
		public List<String> getColumns() {
			return columns;
		}
		
		public int getMaxRows() {
			return maxRows;
		}
		
		/** Column title without its type. */
		public static String columnTitle(String column) {
			return column.endsWith("|date") ? column.substring(0, column.length() - 5) : column;
		}
		
		public static boolean dateColumn(String column) {
			return column.endsWith("|date");
		}
		
		/** Shown only when the parent's answer is NOT the value (written "!value"). */
		public boolean isNegated() {
			return showValue != null && showValue.startsWith("!");
		}
		
		Question(String key, String number, String label, String type, List<String> options, boolean required,
		    String showKey, String showValue) {
			this.key = key;
			this.number = number;
			this.label = label;
			this.type = type;
			this.options = options == null ? Collections.<String> emptyList() : options;
			this.required = required;
			this.showKey = showKey;
			this.showValue = showValue;
		}
		
		public String getKey() {
			return key;
		}
		
		public String getNumber() {
			return number;
		}
		
		public String getLabel() {
			return label;
		}
		
		public String getType() {
			return type;
		}
		
		public List<String> getOptions() {
			return options;
		}
		
		public boolean isRequired() {
			return required;
		}
		
		public String getShowKey() {
			return showKey;
		}
		
		public String getShowValue() {
			return showValue;
		}
		
		public String getGrid() {
			return grid;
		}
		
		public String getHint() {
			return hint;
		}
		
		public boolean isPrefilled() {
			return prefilled;
		}
		
		/** "12. If yes, CBHI or Other?" or "(3) Vomiting". */
		public String getTitle() {
			return number == null ? label : number + (number.startsWith("(") ? " " : ". ") + label;
		}
	}
	
	public static final class Section {
		
		public final String code, title;
		
		public final List<Question> questions = new ArrayList<Question>();
		
		/** The committee (who attended and signs) is shown and added in this section. */
		public boolean team;
		
		/** A short explanation shown under the section title. */
		public String intro;
		
		public boolean isTeam() {
			return team;
		}
		
		public String getIntro() {
			return intro;
		}
		
		Section(String code, String title) {
			this.code = code;
			this.title = title;
		}
		
		public String getCode() {
			return code;
		}
		
		public String getTitle() {
			return title;
		}
		
		public List<Question> getQuestions() {
			return questions;
		}
	}
	
	private final List<Section> sections = new ArrayList<Section>();
	
	private final Map<String, Question> byKey = new LinkedHashMap<String, Question>();
	
	private Section current;
	
	private String grid;
	
	private final String kind;
	
	/** The Under 5 Death Review Form with the default list of final diagnoses. */
	public DeathAuditForm() {
		this(null);
	}
	
	/** The form of a review type (DeathReview.TYPE_CHILD or TYPE_MATERNAL). */
	public static DeathAuditForm forReview(String reviewType, List<String> childDiagnoses) {
		return KIND_MATERNAL.equals(reviewType) ? maternalReview() : new DeathAuditForm(childDiagnoses);
	}
	
	public String getKind() {
		return kind;
	}
	
	public boolean isMaternal() {
		return KIND_MATERNAL.equals(kind);
	}
	
	/**
	 * The form; {@code diagnoses} are the choices of question 38 (null or empty: the default list).
	 */
	public DeathAuditForm(List<String> diagnoses) {
		kind = KIND_CHILD;
		List<String> dx = new ArrayList<String>();
		for (String d : diagnoses == null || diagnoses.isEmpty() ? DEFAULT_DIAGNOSES : diagnoses)
			if (d != null && !d.trim().isEmpty() && !OTHER.equalsIgnoreCase(d.trim()) && !dx.contains(d.trim()))
				dx.add(d.trim());
		dx.add(OTHER);
		
		section("A", "General information");
		q("initials", "1", "Patient initials", TEXT, null, false).prefilled = true;
		q("age_months", "2", "Age at death (months)", NUMBER, null, false).prefilled = true;
		q("sex", "3", "Sex", CHOICE, list("Female", "Male"), true).prefilled = true;
		q("birth_order", "4", "Birth order", NUMBER, null, false).hint = "1 for the first-born child";
		q("hospital_number", "5", "Hospital patient number", TEXT, null, false).prefilled = true;
		q("province", "6", "Province", TEXT, null, false).prefilled = true;
		q("district", "7", "District", TEXT, null, false).prefilled = true;
		q("facility", "8", "Health facility", TEXT, null, false).prefilled = true;
		q("admission_date", "9", "Admission date", DATE, null, false);
		q(DATE_OF_DEATH, "10", "Date of death", DATE, null, true).prefilled = true;
		q("insurance", "11", "Did the child have a medical insurance?", CHOICE, YES_NO, true);
		q("insurance_type", "12", "If yes, CBHI or Other?", CHOICE, list("CBHI (Mutuelle de santé)", OTHER), false,
		    "insurance", YES);
		q("insurance_other", "12b", "If Other, specify", TEXT, null, false, "insurance_type", OTHER);
		q(AUDIT_NUMBER, "13", "Audit number", TEXT, null, false).hint = "number/Month/Year, e.g. 3/12/2026";
		q("facility_type",
		    "14",
		    "Type of health facility where the child died",
		    CHOICE,
		    list("Health post", "Health centre", "District hospital", "Provincial hospital", "Referral / teaching hospital",
		        "Private health facility"), true);
		
		section("B", "Pre-referral information");
		q("transferred", "15", "Was the child transferred from another health facility?", CHOICE, YES_NO, false);
		q("referred_from",
		    "16",
		    "If yes, from which health structure?",
		    CHOICE,
		    list("Community (CHW)", "Health post", "Health centre", "District hospital", "Provincial hospital",
		        "Private health facility", OTHER), false, "transferred", YES);
		q("prereferral_correct", "17", "Was the pre-referral management correct?", CHOICE, list(YES, NO, "Not known"),
		    false, "transferred", YES);
		
		section("C", "Patient history on admission");
		q("onset_duration", "18", "Duration between the beginning of symptoms and admission", CHOICE,
		    list("Less than 24 hours", "1 to 3 days", "4 to 7 days", "More than 7 days", "Not known"), true);
		grid("19. Which of the following symptoms were present at admission?");
		yesNo("sym_fever", "(1)", "Fever / antecedent");
		yesNo("sym_diarrhoea", "(2)", "Diarrhoea");
		yesNo("sym_vomiting", "(3)", "Vomiting");
		yesNo("sym_convulsions", "(4)", "Convulsions / antecedent");
		yesNo("sym_cough", "(5)", "Cough");
		yesNo("sym_breathing", "(6)", "Difficulty in breathing");
		yesNo("sym_abdominal_pain", "(7)", "Abdominal pain");
		yesNo("sym_stool_gas_arrest", "(8)", "Stool and gas arrest");
		yesNo("sym_trauma", "(9)", "Physical trauma signs");
		yesNo("sym_cannot_feed", "(10)", "Inability to breastfeed / eat / drink");
		yesNo("sym_other", "(11)", "Other symptoms not listed");
		endGrid();
		q("sym_other_specify", "20", "If other symptoms, specify", TEXTAREA, null, false, "sym_other", YES);
		
		section("D", "Physical examination at admission");
		grid("21. Which of the following signs were present at admission?");
		yesNo("sign_breathing_rate", "(1)", "Tachypnoea / bradypnoea");
		yesNo("sign_heart_rate", "(2)", "Tachycardia / bradycardia");
		yesNo("sign_temperature", "(3)", "Hyperthermia / hypothermia");
		yesNo("sign_oedema", "(4)", "Lower limbs oedema / generalised oedema");
		yesNo("sign_lethargy", "(5)", "Lethargy");
		yesNo("sign_unconscious", "(6)", "Unconscious state");
		yesNo("sign_shock", "(7)", "Shock");
		yesNo("sign_pallor", "(8)", "Conjunctival / palmoplantar pallor");
		yesNo("sign_jaundice", "(9)", "Jaundice");
		yesNo("sign_cyanosis", "(10)", "Peripheral / central cyanosis");
		yesNo("sign_staring_eyes", "(11)", "Staring eyes");
		yesNo("sign_fontanelle", "(12)", "Bulging fontanelle");
		yesNo("sign_neck_stiffness", "(13)", "Neck stiffness");
		yesNo("sign_dehydration", "(14)", "Dehydration signs");
		yesNo("sign_malnutrition", "(15)", "Signs of malnutrition");
		yesNo("sign_resp_distress", "(16)", "Signs of respiratory distress");
		yesNo("sign_wheezes", "(17)", "Wheezes on lung auscultation");
		yesNo("sign_crackles", "(18)", "Crackles on lung auscultation");
		yesNo("sign_murmurs", "(19)", "Heart murmurs");
		yesNo("sign_distension", "(20)", "Abdominal distension");
		yesNo("sign_tenderness", "(21)", "Abdominal tenderness / guarding");
		yesNo("sign_psychomotor", "(22)", "Signs of psychomotor retardation");
		yesNo("sign_malformation", "(23)", "Visible congenital malformations");
		yesNo("sign_other", "(24)", "Other signs not listed");
		endGrid();
		q("sign_other_specify", "22", "Which other sign was present at admission?", TEXTAREA, null, false, "sign_other", YES);
		
		section("E", "Requested investigations");
		q("missed_investigation", "23",
		    "Was any crucial investigation not requested at admission or during hospitalisation?", CHOICE, YES_NO, false);
		q("missed_investigation_specify", "23b", "If yes, mention the omitted exam", TEXTAREA, null, false,
		    "missed_investigation", YES);
		q("investigations_done", "24", "Were all requested investigations done?", CHOICE, YES_NO, false);
		grid("25. If no, why?");
		yesNo("inv_no_sample", "(24.1)", "Sample not taken", "investigations_done", NO);
		yesNo("inv_died_before", "(24.2)", "Child died before the sample was taken", "investigations_done", NO);
		yesNo("inv_stock_out", "(24.3)", "Stock-out of materials / reagents", "investigations_done", NO);
		yesNo("inv_child_status", "(24.4)", "Child's status", "investigations_done", NO);
		yesNo("inv_other", "(24.5)", "Other cause", "investigations_done", NO);
		endGrid();
		q("inv_other_specify", "26", "If other cause, specify", TEXTAREA, null, false, "inv_other", YES);
		q("results_in_file", "27", "Are all results available in the patient file?", CHOICE, YES_NO, false);
		q("hiv_known", "28", "Is the HIV status of the child known?", CHOICE, YES_NO, false);
		q("hiv_result", "29", "If yes, HIV result", CHOICE, list("Positive", "Negative"), false, "hiv_known", YES);
		q("on_art_ctz", "30", "If positive, is the child on ART and CTZ?", CHOICE, YES_NO, false, "hiv_result", "Positive");
		
		section("F", "Treatment and follow-up");
		q("protocol_followed", "31", "Did the prescribed treatment follow the protocol?", CHOICE, YES_NO, false);
		q("followup_correct", "32", "Was the follow-up correct?", CHOICE, YES_NO, false);
		q("meds_on_time", "33", "Were all prescribed medicines available and given on time?", CHOICE, YES_NO, false);
		grid("34. If no, what was the reason?");
		yesNo("med_money", "(33.1)", "Lack of money", "meds_on_time", NO);
		yesNo("med_stock_out", "(33.2)", "Stock-out", "meds_on_time", NO);
		yesNo("med_omission", "(33.3)", "Omission of giving the prescribed medicines", "meds_on_time", NO);
		yesNo("med_refusal", "(33.4)", "Refusal of treatment", "meds_on_time", NO);
		yesNo("med_died_before", "(33.5)", "Died before receiving the prescribed medicines", "meds_on_time", NO);
		yesNo("med_other", "(33.6)", "Other cause", "meds_on_time", NO);
		endGrid();
		q("med_other_specify", "35", "If other, specify", TEXTAREA, null, false, "med_other", YES);
		
		section("G", "Conclusion on the death");
		q("death_after", "36", "How long after hospitalisation did the death occur?", CHOICE,
		    list("Less than 24 hours", "24 to 48 hours", "3 to 7 days", "More than 7 days"), true);
		q("circumstances_in_file", "37", "Are the death circumstances written in the patient file?", CHOICE, YES_NO, false);
		q(FINAL_DIAGNOSIS, "38", "Final diagnosis (choose one)", SELECT, dx, true);
		q(FINAL_DIAGNOSIS_OTHER, "39", "If other, specify", TEXTAREA, null, true, FINAL_DIAGNOSIS, OTHER);
		q(FACTORS_PRESENT, "40", "Are there factors which contributed to this death?", CHOICE, YES_NO, true);
		grid("41. If yes, which of the following factors?");
		yesNo("factor_family_delay", "(40.1)", "Delay of the family to consult the health facility", FACTORS_PRESENT, YES);
		yesNo("factor_first_hf", "(40.2)", "Inadequate management at the first health facility", FACTORS_PRESENT, YES);
		yesNo("factor_transfer_delay", "(40.3)", "Delay to transfer the patient", FACTORS_PRESENT, YES);
		yesNo("factor_this_hf", "(40.4)", "Inadequate management at the health facility where the child died",
		    FACTORS_PRESENT, YES);
		yesNo("factor_followup", "(40.5)", "Inadequate follow-up / evaluation during hospitalisation", FACTORS_PRESENT, YES);
		yesNo("factor_investigations", "(40.6)", "Incomplete medical investigations", FACTORS_PRESENT, YES);
		yesNo("factor_human_error", "(40.7)", "Human error", FACTORS_PRESENT, YES);
		yesNo("factor_logistics", "(40.8)", "Lack of logistics", FACTORS_PRESENT, YES);
		yesNo("factor_other", "(40.9)", "Other factors", FACTORS_PRESENT, YES);
		endGrid();
		q(FACTOR_OTHER, "41b", "Other factors, specify", TEXTAREA, null, false, "factor_other", YES);
		q(RECOMMENDATIONS, "42", "Recommendations and key actions to be taken", TEXTAREA, null, true);
		
		section("H", "Team of participants");
		current.team = true;
		q(OTHER_PARTICIPANTS, null, "Other people present who do not sign", TEXTAREA, null, false).hint = "One name and title per line. Everyone who signs is added below as a participant (EMR user or not).";
		
		for (Question q : byKey.values())
			q.width = DATE.equals(q.type) || NUMBER.equals(q.type) ? "S" : SELECT.equals(q.type) ? "M" : q.width;
		for (String key : new String[] { "initials", "hospital_number", AUDIT_NUMBER })
			byKey.get(key).width = "S";
		for (String key : new String[] { "province", "district", "facility", "insurance_other" })
			byKey.get(key).width = "M";
	}
	
	private DeathAuditForm(String kind, boolean empty) {
		this.kind = kind;
	}
	
	// ------------------------------------------------------------------ maternal death review (Annex 9)
	
	/** Answer keys of the maternal forms used outside the form page. */
	public static final String M_DATE_OF_DEATH = "date_of_death", M_TIME_OF_DEATH = "time_of_death",
	        M_PERIOD = "period_of_death", M_ICD_MM = "icd_mm", M_COD_A = "cod_a", M_COD_B = "cod_b", M_COD_C = "cod_c",
	        M_COD_D = "cod_d", M_COD_PART2 = "cod_part2", M_WOMAN_WAS = "woman_was", M_DELAY1 = "delay1",
	        M_DELAY2 = "delay2", M_DELAY3 = "delay3", M_RESPONSE_PLAN = "response_plan", M_BROUGHT_DEAD = "brought_dead";
	
	static final List<String> FACILITY_LEVELS = list("Health post", "Health centre", "Medicalized health centre",
	    "District hospital", "Provincial hospital", "Level II teaching hospital", "Referral hospital", "Teaching hospital",
	    "Private hospital", "Private clinic / polyclinic");
	
	static final List<String> QUALIFICATIONS = list("Obstetrician / gynaecologist", "Resident doctor",
	    "Senior GP (3 years or more of experience)", "Junior GP (less than 3 years of experience)", "Intern doctor",
	    "Registered midwife", "Registered nurse", "Nurse A2");
	
	static final String DK = "Don't know", NONE = "None", ANTENATAL = "Antenatal period";
	
	/** The 16 emergency interventions of question 501. */
	static final String[][] INTERVENTIONS = { { "a", "transfusion", "Blood transfusion" },
	        { "b", "hysterectomy", "Hysterectomy / operative intervention" }, { "c", "evacuation", "Evacuation" },
	        { "d", "laparotomy", "Laparotomy" }, { "e", "icu", "ICU / advanced life support" }, { "f", "mgso4", "MgSO4" },
	        { "g", "oxytocin", "Oxytocin" }, { "h", "carbetocin", "Heat-stable carbetocin" },
	        { "i", "txa", "Tranexamic acid" }, { "j", "misoprostol", "Misoprostol" },
	        { "k", "ligation", "Artery ligation" }, { "l", "packing", "Abdominal packing" },
	        { "m", "anticonvulsants", "Anti-convulsants" }, { "n", "antibiotics", "Antibiotics" },
	        { "o", "thrombosis", "Treatment of thrombosis" }, { "p", "other", "Others" } };
	
	/** ICD-MM groups of Section 6. */
	public static final List<String> ICD_MM = list(
	    "ICD-MM 1: Pregnancy with abortive complications (direct maternal death)",
	    "ICD-MM 2: Hypertensive disorders of pregnancy (direct maternal death)",
	    "ICD-MM 3: Obstetric haemorrhage (direct maternal death)",
	    "ICD-MM 4: Pregnancy-related infections (direct maternal death)",
	    "ICD-MM 5: Other obstetric complications (direct maternal death)",
	    "ICD-MM 6: Unanticipated complications of management (direct maternal death)",
	    "ICD-MM 7: Non-obstetric complications (indirect maternal death)",
	    "ICD-MM 8: Unknown, undetermined cause (indirect maternal death)", "ICD-MM 9: Coincidental cause");
	
	/** The Maternal Death Review Form (MPCDSR Guideline and Tools, Annex 9). */
	public static DeathAuditForm maternalReview() {
		DeathAuditForm f = new DeathAuditForm(KIND_MATERNAL, true);
		f.buildMaternalReview();
		return f;
	}
	
	private void buildMaternalReview() {
		section("1", "Details of the deceased woman");
		q("facility", null, "Health facility name", TEXT, null, true).prefilled = true;
		q("initials", "101", "Initials of the name of the deceased", TEXT, null, true).prefilled = true;
		q("hospital_id", "101a", "Hospital ID", TEXT, null, false).prefilled = true;
		q("age_years", "102", "Age at death (completed years)", NUMBER, null, true).prefilled = true;
		q("province", "103", "Current address: province", CHOICE,
		    list("Northern", "Southern", "Eastern", "Western", "City of Kigali"), false).prefilled = true;
		q("district", "103b", "District where the facility is located", TEXT, null, false).prefilled = true;
		q("insurance", "104", "Medical insurance ownership", CHOICE, list(YES, NO, "Unknown"), true);
		q("marital_status", "105", "Marital status", CHOICE,
		    list("Single", "Married", "Divorced", "Cohabitant", "Widowed", "Unknown"), true);
		q("occupation", "106", "Maternal occupation", CHOICE,
		    list("Farmer", "Salaried", "Private sector", "Casual worker / part time", "Unemployed", "Unknown"), false);
		q("education", "107", "Maternal education level", CHOICE,
		    list("Primary", "Secondary", "Tertiary / university", "Unknown"), false);
		q("place_of_death", "108", "Place of death", CHOICE,
		    list("Within the health facility", "In the ambulance, on the route to the referral facility"), true);
		q("facility_level", "109", "If the death occurred in a health facility, facility level", SELECT, FACILITY_LEVELS,
		    true, "place_of_death", "Within the health facility");
		q("day_of_death", "110", "Day of death", CHOICE, list("Working day", "Weekend", "Public holiday"), true);
		q(M_DATE_OF_DEATH, "110b", "Date of death", DATE, null, true).prefilled = true;
		q(M_TIME_OF_DEATH, "111", "Time of death", TIME, null, true).prefilled = true;
		q("death_time_slot",
		    "111b",
		    "Time of death (period of the day)",
		    CHOICE,
		    list("08:00 to 12:00", "12:00 to 14:00 (break time)", "14:00 to 17:00", "17:00 to 19:00", "19:00 to midnight",
		        "Midnight to 08:00"), true).hint = "Filled from the time of death";
		q(M_PERIOD,
		    "112",
		    "Period of death",
		    SELECT,
		    list(ANTENATAL, "Intrapartum period (during labour)", "Postpartum, up to 24 hours after delivery",
		        "Postpartum, 24 to 48 hours after delivery", "Postpartum, 48 hours to 7 days after delivery",
		        "Postpartum, 8 to 42 days after delivery", "Abortion related (less than 28 weeks of pregnancy)"), true);
		byKey.get(M_PERIOD).hint = "Antenatal period: Section 4 (delivery) is skipped.";
		q(M_BROUGHT_DEAD, "113", "Was the patient BROUGHT DEAD to this facility?", CHOICE, YES_NO, true);
		q("senior_attendant", "114", "Qualification of the most senior attending health professional", SELECT,
		    QUALIFICATIONS, true);
		
		section("2", "Admission (at the institution where the death occurred)");
		current.intro = "Not asked when the woman was brought dead.";
		String alive = "!" + YES;
		q("admission_day", "201", "Day of admission", CHOICE, list("Working day", "Weekend", "Public holiday"), true,
		    M_BROUGHT_DEAD, alive);
		q("admission_date", "201b", "Date of admission", DATE, null, true, M_BROUGHT_DEAD, alive).prefilled = true;
		q("admission_time", "202", "Time of admission", TIME, null, false, M_BROUGHT_DEAD, alive).prefilled = true;
		q("admission_period",
		    "203",
		    "Period on admission",
		    SELECT,
		    list("Antepartum period", "Intrapartum period (during labour)", "Postpartum, up to 24 hours after delivery",
		        "Postpartum, 24 to 48 hours after delivery", "Postpartum, more than 48 hours after delivery",
		        "Abortion related (less than 28 weeks of pregnancy)"), true, M_BROUGHT_DEAD, alive);
		q("referred", "204", "Was the patient referred from another facility?", CHOICE, YES_NO, true, M_BROUGHT_DEAD, alive);
		q("referred_from_level", "204b", "If referred, from which level?", SELECT, FACILITY_LEVELS, true, "referred", YES);
		q("referred_from_name", "204c", "Name of the referring facility", TEXT, null, false, "referred", YES);
		q("prereferral_correct", "205", "Was the pre-referral management correct?", CHOICE, list(YES, NO, DK), true,
		    "referred", YES);
		q("ambulance_correct", "206", "Was the management in the ambulance correct?", CHOICE, YES_NO, false, "referred", YES);
		q("ambulance_missed", "207", "If the management in the ambulance was not correct, what was missed?", TEXTAREA, null,
		    true, "ambulance_correct", NO);
		q("complications_before", "208", "Had the woman already developed complications before admission?", CHOICE, YES_NO,
		    false, M_BROUGHT_DEAD, alive);
		q("referral_time", "209", "What time was she referred?", TIME, null, false, "referred", YES);
		Question pulse = q("vs_pulse", "210", "Condition at admission: pulse (/min)", NUMBER, null, false, M_BROUGHT_DEAD,
		    alive);
		pulse.max = 300;
		Question temp = q("vs_temp", "210b", "Temperature (°C)", NUMBER, null, false, M_BROUGHT_DEAD, alive);
		temp.decimal = true;
		temp.min = 25;
		temp.max = 45;
		q("vs_bp_sys", "210c", "Blood pressure, systolic (mmHg)", NUMBER, null, false, M_BROUGHT_DEAD, alive).max = 300;
		q("vs_bp_dia", "210d", "Blood pressure, diastolic (mmHg)", NUMBER, null, false, M_BROUGHT_DEAD, alive).max = 250;
		q("vs_resp", "210e", "Respiration (/min)", NUMBER, null, false, M_BROUGHT_DEAD, alive).max = 120;
		grid("Triage and initial assessment");
		yesNo("triage_done", "211", "Was triage done to categorize the woman at admission?", M_BROUGHT_DEAD, alive);
		yesNo("triage_correct", "212", "Was the woman correctly categorized according to the triage criteria?",
		    M_BROUGHT_DEAD, alive);
		yesNo("triage_high_risk", "213", "Was the woman categorized as high risk by triage?", M_BROUGHT_DEAD, alive);
		yesNo("doctor_on_time", "214", "Was the woman attended by a medical doctor on the expected time?", M_BROUGHT_DEAD,
		    alive);
		yesNo("assessment_correct", "215", "Was the initial assessment correctly done by the health care provider?",
		    M_BROUGHT_DEAD, alive);
		endGrid();
		q("provisional_diagnosis", "216", "Provisional diagnosis at the time of admission", TEXTAREA, null, true,
		    M_BROUGHT_DEAD, alive);
		
		section("3", "Current pregnancy");
		q("anc_visits", "301", "Antenatal care visits during this pregnancy", SELECT,
		    list("8 or more (as per the national protocol)", "6 to 7", "4 to 5", "3", "2", "1", "No visits", DK), true);
		q("first_anc", "302", "If she had ANC visits, when was her first ANC?", TEXT, null, false, "anc_visits",
		    "!No visits").hint = "Weeks or completed months of pregnancy, e.g. 12 weeks; or Don't know";
		q("last_anc", "303", "When was her last ANC?", TEXT, null, false, "anc_visits", "!No visits").hint = "Weeks or completed months of pregnancy, e.g. 36 weeks; or Don't know";
		multi(
		    "high_risk",
		    "304",
		    "Any high risk DURING this pregnancy? (tick all that apply)",
		    list("Previous C/S scar", "Antepartum haemorrhage", "Anaemia", "Malaria", "Gestational diabetes",
		        "Pregnancy-induced hypertension", "Cardiopathy", "Renal disease", "Abnormal lie / presentation",
		        "Multiple pregnancy", "Other high-risk pregnancy", NONE), true);
		q("high_risk_other", "304b", "Other high risk, specify", TEXT, null, true, "high_risk", "Other high-risk pregnancy");
		
		section("4", "Delivery and puerperium");
		current.intro = "Not asked when the woman died in the antenatal period.";
		String delivered = "!" + ANTENATAL;
		q("delivery_date", "401", "Date of delivery", DATE, null, false, M_PERIOD, delivered);
		q("delivery_time", "402", "Time of delivery", TIME, null, false, M_PERIOD, delivered);
		q("ga_weeks", "402a", "Gestational age at delivery (weeks)", NUMBER, null, false, M_PERIOD, delivered).max = 45;
		q("delivery_place",
		    "403",
		    "Where did she deliver?",
		    SELECT,
		    list("This health facility", "Other health facility", "In transit from one health facility to another",
		        "In transit from home to a health facility", "Home"), true, M_PERIOD, delivered);
		q("delivery_facility_type",
		    "403a",
		    "Type of facility where she delivered",
		    SELECT,
		    list("Health post", "Health centre", "Medicalized health centre", "District hospital", "Provincial hospital",
		        "Level II teaching hospital", "Referral hospital", "Private hospital", "Private clinic / polyclinic"),
		    false, "delivery_place", "!Home");
		q("emonc", "404", "Is this facility BEmONC or CEmONC?", CHOICE, list("BEmONC", "CEmONC", DK), false,
		    "delivery_place", "!Home");
		List<String> attendants = new ArrayList<String>(QUALIFICATIONS);
		attendants.add("No skilled attendant");
		q("delivery_attendant", "405", "Who was the main delivery attendant?", SELECT,
		    Collections.unmodifiableList(attendants), false, M_PERIOD, delivered);
		q("partograph", "406", "Was the partograph used during delivery?", CHOICE, list(YES, NO, DK), false, M_PERIOD,
		    delivered);
		q("pregnancy_count", "407", "Was the pregnancy single or multiple?", CHOICE, list("Single", "Multiple"), false,
		    M_PERIOD, delivered);
		q("labour_duration", "408", "What was the TOTAL duration of labour?", CHOICE,
		    list("Not in labour", "Less than 12 hours", "12 to 23 hours", "24 hours or more", DK), false, M_PERIOD,
		    delivered);
		q("presentation", "409", "Presentation of the fetus", CHOICE, list("Cephalic", "Breech", "Shoulder", OTHER), false,
		    M_PERIOD, delivered);
		q("presentation_other", "409b", "Other presentation, specify", TEXT, null, true, "presentation", OTHER);
		q("delivery_mode",
		    "410",
		    "What was the mode of delivery?",
		    SELECT,
		    list("Vaginal delivery", "Assisted vaginal delivery (breech, multiple)", "Instrumental delivery (vacuum)",
		        "Caesarean section", OTHER), true, M_PERIOD, delivered);
		q("delivery_mode_other", "410b", "Other mode of delivery, specify", TEXT, null, true, "delivery_mode", OTHER);
		q("assisted_reason", "411", "What was the reason for the assisted / instrumental delivery or caesarean section?",
		    CHOICE, list("Maternal", "Fetal", DK), false, "delivery_mode", "!Vaginal delivery");
		q("cs_type", "412", "Was the caesarean section an emergency or elective?", CHOICE,
		    list("Emergency", "Elective", DK), true, "delivery_mode", "Caesarean section");
		q("cs_indication",
		    "413",
		    "If delivery by caesarean section, what was the indication?",
		    SELECT,
		    list("Previous CS", "Fetal distress", "Abnormal presentation", "Failure to progress due to uterine inertia",
		        "Obstructed labour", "Obstetric haemorrhage", "Cord presentation / prolapse", "Other indication"), true,
		    "delivery_mode", "Caesarean section");
		q("cs_indication_other", "413b", "Other indication, specify", TEXT, null, true, "cs_indication", "Other indication");
		multi(
		    "complications_labour",
		    "414",
		    "Any apparent complications DURING LABOUR or DELIVERY? (tick all that apply)",
		    list("Haemorrhage", "Shock", "Eclampsia", "Pre-eclampsia", "Anaesthetic complications",
		        "Major uro-genital tract injury", "Obstructed / prolonged labour", "Seizures / unconsciousness",
		        "Retained placenta", "Cord prolapse", "Pregnancy-related infections", OTHER, NONE), false, M_PERIOD,
		    delivered);
		q("complications_labour_other", "414b", "Other complication during labour, specify", TEXT, null, true,
		    "complications_labour", OTHER);
		q("pregnancy_outcome",
		    "415",
		    "Outcome of this pregnancy",
		    SELECT,
		    list("Alive", "Induced / spontaneous abortion", "Macerated stillbirth", "Fresh stillbirth",
		        "Early neonatal death (up to 7 days)", "Late neonatal death (7 to 28 days)", "Infant death (28 to 42 days)",
		        DK), true);
		multi(
		    "complications_after",
		    "416",
		    "Any apparent complications AFTER delivery? (tick all that apply)",
		    list("Postpartum haemorrhage", "Puerperal sepsis", "Post-caesarean section infection", "Eclampsia",
		        "Thrombosis", "Anaemia", "Maternal depression", "Pulmonary embolism", "Heart disease", OTHER, NONE), false,
		    M_PERIOD, delivered);
		q("complications_after_other", "416b", "Other complication after delivery, specify", TEXT, null, true,
		    "complications_after", OTHER);
		
		section("5", "Interventions and case narrative");
		current.intro = "Were any of the following emergency interventions administered? One table per period. Then the case narrative (details for the medical cause of death assignment).";
		for (String[] period : new String[][] { { "ante", "Antenatal" }, { "intra", "Intrapartum" },
		        { "post", "Postpartum" } }) {
			grid("Emergency interventions: " + period[1].toLowerCase() + " period");
			for (String[] i : INTERVENTIONS)
				q("int_" + period[0] + "_" + i[1], "(" + i[0] + ")", i[2], CHOICE, list(YES, NO, DK), false);
			endGrid();
		}
		q("int_other_specify", "501p", "Other interventions, specify", TEXT, null, false);
		
		q("narrative_before",
		    "I.1",
		    "Part I. Case narrative: short history of what happened before admission; complications or significant findings during pregnancy",
		    TEXTAREA, null, true).hint = "Gravida, parity, ANC / intrapartum / postnatal history, sequence of events, treatment, timeline.";
		q("narrative_reason", "I.2", "Reason for hospital admission", TEXTAREA, null, true);
		q("narrative_findings", "II.1", "Part II. History of illness before death: findings during admission", TEXTAREA,
		    null, true);
		q("narrative_stay", "II.2", "Events during the hospital stay", TEXTAREA, null, false);
		q("narrative_before_death", "II.3", "Events that occurred before death", TEXTAREA, null, true);
		
		section("6", "ICD-MM classification");
		current.intro = "To be done by the hospital MPCDSR committee.";
		q(M_ICD_MM, "601", "ICD-MM classification", SELECT, ICD_MM, true);
		
		section("7", "Critical delays, modifiable factors and cause of death");
		multi(
		    M_DELAY1,
		    "701",
		    "First delay (seeking care)",
		    list("Harmful traditional practice", "Family poverty / financial constraints",
		        "Failure to recognise the problem", "Unable to take the decision to seek care",
		        "Delay in taking the decision to seek care", OTHER, NONE), true);
		q("delay1_other", "701b", "Other first delay, specify", TEXT, null, true, M_DELAY1, OTHER);
		multi(
		    M_DELAY2,
		    "702",
		    "Second delay (reaching the right facility)",
		    list("Lack of effective communication from the referring facility", "Lack of ambulance",
		        "Lack of other transportation means (money)", "Patient party's denial", OTHER, NONE), true);
		q("delay2_other", "702b", "Other second delay, specify", TEXT, null, true, M_DELAY2, OTHER);
		multi(
		    M_DELAY3,
		    "703",
		    "Third delay (receiving care / quality of care within the facility)",
		    list("Error in diagnosis", "Insufficient investigations / test missed", "Mismanagement",
		        "Taking the right decision (action delayed)", "Insufficient follow-up after admission",
		        "Delay in calling for assistance", "Lack of resuscitation equipment", "Lack of supplies and drugs",
		        "Lack of blood and blood products", "Lack of inter-department communication",
		        "Lack of intra-department communication", "Delayed decision to refer", "No space at the referral facility",
		        "High workload", OTHER, NONE), true);
		q("delay3_other", "703b", "Other third delay, specify", TEXT, null, true, M_DELAY3, OTHER);
		for (String[] w : new String[][] { { "workload_rn", "703c", "High workload: registered nurses per shift" },
		        { "workload_rm", "703d", "Registered midwives per shift" },
		        { "workload_md", "703e", "Medical doctors per shift" }, { "workload_labour", "703f", "Women in labour" },
		        { "workload_vd", "703g", "Vaginal deliveries" }, { "workload_cs", "703h", "Caesarean sections" } })
			q(w[0], w[1], w[2], NUMBER, null, false, M_DELAY3, "High workload").max = 200;
		q("workload_staff", "703i", "Workload: others", TEXT, null, false, M_DELAY3, "High workload");
		
		q(M_COD_A, "Ia",
		    "Cause of death assignment, Part I: disease or condition directly leading to death (final / immediate cause)",
		    TEXT, null, true).hint = "Not the mode of dying (e.g. heart failure, respiratory failure): the disease, injury or complication.";
		q("cod_a_interval", "Ia+", "Approximate interval between onset and death", TEXT, null, false).width = "M";
		q(M_COD_B, "Ib", "Due to (or as a consequence of)", TEXT, null, false);
		q("cod_b_interval", "Ib+", "Interval", TEXT, null, false).width = "M";
		q(M_COD_C, "Ic", "Due to (or as a consequence of)", TEXT, null, false);
		q("cod_c_interval", "Ic+", "Interval", TEXT, null, false).width = "M";
		q(M_COD_D, "Id", "Due to (or as a consequence of): underlying cause", TEXT, null, false);
		q("cod_d_interval", "Id+", "Interval", TEXT, null, false).width = "M";
		q(M_COD_PART2, "II", "Other significant conditions contributing to death (not related to the cause above)",
		    TEXTAREA, null, false);
		q(M_WOMAN_WAS,
		    "IIb",
		    "The woman was",
		    CHOICE,
		    list("Pregnant at the time of death", "In labour at the time of death", "Delivered within 42 days before death",
		        "Had an abortion within 42 days before death"), true);
		
		section("8", "Response plan, attendance and sign-off");
		current.team = true;
		current.intro = "To be done by the hospital MPCDSR committee. A request for action at community level is sent formally through the local level. The attendance list is the committee below: members can be EMR users or not; people without an EMR account sign with a link sent to their phone.";
		Question plan = q(M_RESPONSE_PLAN, "801", "Avoidable factors and the actions to take", ROWS, null, true);
		plan.columns = list("Avoidable factor identified", "Action to be taken", "Responsible person / dept / org",
		    "To be monitored by", "Timeline|date", "Remarks");
		plan.maxRows = 8;
		
		q("form_filled_date", "802", "Date the form was filled by the case attending staff", DATE, null, false).prefilled = true;
		q("staff_name", "803", "Staff who completed this review form: name", TEXT, null, true).prefilled = true;
		q("staff_designation", "803b", "Designation", TEXT, null, false);
		q("staff_phone", "803c", "Phone number", TEXT, null, false);
		byKey.get(M_RESPONSE_PLAN).hint = "One row per avoidable factor (the paper form has 6 rows).";
		
		for (Question q : byKey.values())
			q.width = DATE.equals(q.type) || NUMBER.equals(q.type) || TIME.equals(q.type) ? "S"
			        : SELECT.equals(q.type) ? "M" : q.width;
		for (String key : new String[] { "initials", "hospital_id", "first_anc", "last_anc", "cod_a_interval",
		        "cod_b_interval", "cod_c_interval", "cod_d_interval", "staff_phone" })
			byKey.get(key).width = "S";
		for (String key : new String[] { "facility", "district", "referred_from_name", "staff_name", "staff_designation",
		        "high_risk_other", "presentation_other", "delivery_mode_other", "cs_indication_other" })
			byKey.get(key).width = "M";
	}
	
	// ------------------------------------------------------------------ maternal death notification (Annex 3)
	
	public static final String N_NAME = "name", N_AGE = "age", N_DEATH_DATE = "death_date", N_DEATH_TIME = "death_time",
	        N_PERIOD = "death_period", N_CAUSE = "probable_cause", N_PLACE = "place_of_death", N_PLACE_NAME = "place_name",
	        N_NOTIFIER = "notifier_name", N_PHONE = "surveillance_phone";
	
	/**
	 * The Notification and Identification Form for a maternal death in a health facility (MPCDSR
	 * Annex 3).
	 */
	public static DeathAuditForm maternalNotification() {
		DeathAuditForm f = new DeathAuditForm(KIND_MATERNAL_NOTIFICATION, true);
		f.buildMaternalNotification();
		return f;
	}
	
	private void buildMaternalNotification() {
		section("A", "Identification of the deceased");
		q(N_NAME, "1", "Name of the deceased", TEXT, null, true).prefilled = true;
		q(N_AGE, "2", "Age (years)", NUMBER, null, true).prefilled = true;
		q("marital_status", "3", "Status", CHOICE, list("Married", "Single", "Divorced", "Widow"), true);
		q("province", "4", "Residence: province", TEXT, null, true).prefilled = true;
		q("district", "4b", "District", TEXT, null, true).prefilled = true;
		q("sector", "4c", "Sector", TEXT, null, false).prefilled = true;
		q("cell", "4d", "Cell", TEXT, null, false).prefilled = true;
		q("village", "4e", "Village", TEXT, null, false).prefilled = true;
		
		section("B", "The death");
		q(N_PLACE,
		    "5",
		    "Place of death",
		    CHOICE,
		    list("Hospital", "Health centre", "SGHP / health post", "In transit (ambulance) of a hospital or health centre"),
		    true);
		q(N_PLACE_NAME, "5b", "Name of the hospital or health facility", TEXT, null, true).prefilled = true;
		q("origin_facility", "6", "Health facility of origin (transferred from)", TEXT, null, false).hint = "Leave empty when she was not transferred";
		q("admission_date", "7", "Date of admission", DATE, null, false).prefilled = true;
		q("admission_time", "7b", "Time of admission", TIME, null, false).prefilled = true;
		q("gravida", "8", "Obstetrical formula: gravida (G)", NUMBER, null, true).max = 30;
		q("para", "8b", "Parity (P)", NUMBER, null, true).max = 30;
		q("living_children", "8c", "Living children (LC)", NUMBER, null, false).max = 30;
		q("abortions", "8d", "Abortions (Ab)", NUMBER, null, false).max = 30;
		q(N_DEATH_DATE, "9", "Date of death", DATE, null, true).prefilled = true;
		q(N_DEATH_TIME, "9b", "Time of death", TIME, null, true).prefilled = true;
		q(N_PERIOD, "10", "In which period did the death occur?", CHOICE,
		    list("Antepartum", "Intrapartum", "Immediate postpartum", "Late postpartum", "Post abortion"), true);
		q("delivery_mode", "11", "Mode of delivery", CHOICE,
		    list("Vaginal delivery", "C-section", "Vacuum extraction", "Not delivered"), true);
		q(N_CAUSE, "12", "Probable cause of death", TEXTAREA, null, true);
		
		section("C", "Notifier");
		current.intro = "The date and time of notification are recorded when the notification is sent (DD/MM/YYYY HH:MM).";
		q(N_NOTIFIER, "14", "Name of the medical doctor (hospital) or head of health centre notifying the death", TEXT,
		    null, true).prefilled = true;
		q("notifier_function", "14b", "Function", CHOICE, list("Medical doctor (hospital)", "Head of health centre", OTHER),
		    true);
		q(N_PHONE, "15", "Telephone number of the surveillance officer", TEXT, null, true).hint = "e.g. 0788 000 000";
		
		for (Question q : byKey.values())
			q.width = DATE.equals(q.type) || NUMBER.equals(q.type) || TIME.equals(q.type) ? "S" : q.width;
		for (String key : new String[] { N_NAME, "province", "district", "sector", "cell", "village", N_PLACE_NAME,
		        "origin_facility", N_NOTIFIER, N_PHONE })
			byKey.get(key).width = "M";
	}
	
	// ------------------------------------------------------------------ building
	
	private void section(String code, String title) {
		current = new Section(code, title);
		sections.add(current);
		grid = null;
	}
	
	private Question q(String key, String number, String label, String type, List<String> options, boolean required) {
		return q(key, number, label, type, options, required, null, null);
	}
	
	private Question q(String key, String number, String label, String type, List<String> options, boolean required,
	        String showKey, String showValue) {
		if (byKey.containsKey(key))
			throw new IllegalStateException("Duplicate question " + key);
		if (showKey != null && !byKey.containsKey(showKey))
			throw new IllegalStateException(key + " depends on a later question " + showKey);
		// The maternal forms are shown without the numbering column of the paper forms.
		Question q = new Question(key, KIND_CHILD.equals(kind) ? number : null, label, type, options, required, showKey,
		        showValue);
		q.grid = grid;
		current.questions.add(q);
		byKey.put(key, q);
		return q;
	}
	
	private void grid(String title) {
		grid = title;
	}
	
	private void endGrid() {
		grid = null;
	}
	
	private Question multi(String key, String number, String label, List<String> options, boolean required) {
		return q(key, number, label, MULTI, options, required);
	}
	
	private Question multi(String key, String number, String label, List<String> options, boolean required, String showKey,
	        String showValue) {
		return q(key, number, label, MULTI, options, required, showKey, showValue);
	}
	
	private void yesNo(String key, String number, String label) {
		q(key, number, label, CHOICE, YES_NO, false);
	}
	
	private void yesNo(String key, String number, String label, String showKey, String showValue) {
		q(key, number, label, CHOICE, YES_NO, false, showKey, showValue);
	}
	
	private static List<String> list(String... values) {
		return Collections.unmodifiableList(Arrays.asList(values));
	}
	
	// ------------------------------------------------------------------ reading
	
	public List<Section> getSections() {
		return sections;
	}
	
	public Question question(String key) {
		return byKey.get(key);
	}
	
	public List<Question> questions() {
		return new ArrayList<Question>(byKey.values());
	}
	
	/** Whether the question shows with these answers (its condition, and its parent's, hold). */
	public boolean visible(Question q, Map<String, String> answers) {
		while (q != null && q.showKey != null) {
			String parent = answers == null ? null : answers.get(q.showKey);
			if (!matches(byKey.get(q.showKey), parent, q.showValue))
				return false;
			q = byKey.get(q.showKey);
		}
		return true;
	}
	
	/**
	 * Whether a parent's answer opens a dependent question: the same answer, one of the ticked
	 * options of a tick-all question, or (written "!value") any answer but that one, unanswered
	 * included.
	 */
	static boolean matches(Question parent, String answer, String expected) {
		if (expected == null)
			return true;
		boolean negated = expected.startsWith("!");
		String want = negated ? expected.substring(1) : expected;
		boolean has = answer != null
		        && (answer.equals(want) || parent != null && MULTI.equals(parent.type) && split(answer).contains(want));
		return negated != has;
	}
	
	/** The ticked options of a tick-all answer. */
	public static List<String> split(String multiAnswer) {
		List<String> out = new ArrayList<String>();
		if (multiAnswer != null)
			for (String part : multiAnswer.split(java.util.regex.Pattern.quote(MULTI_SEPARATOR.trim())))
				if (!part.trim().isEmpty())
					out.add(part.trim());
		return out;
	}
	
	/** The rows of a table answer, each a list of its cells. */
	public static List<List<String>> rows(String rowsAnswer) {
		List<List<String>> out = new ArrayList<List<String>>();
		if (rowsAnswer != null)
			for (String line : rowsAnswer.split("\n")) {
				if (line.trim().isEmpty())
					continue;
				List<String> cells = new ArrayList<String>();
				for (String cell : line.split("\t", -1))
					cells.add(cell.trim());
				out.add(cells);
			}
		return out;
	}
	
	/** A table answer from its cells: empty rows dropped, tabs and new lines in cells removed. */
	public static String joinRows(List<List<String>> rows) {
		StringBuilder out = new StringBuilder();
		for (List<String> row : rows) {
			boolean any = false;
			StringBuilder line = new StringBuilder();
			for (int i = 0; i < row.size(); i++) {
				String cell = row.get(i) == null ? "" : row.get(i).replaceAll("[\\t\\r\\n]+", " ").trim();
				any |= !cell.isEmpty();
				line.append(i == 0 ? "" : "\t").append(cell);
			}
			if (any)
				out.append(out.length() == 0 ? "" : "\n").append(line);
		}
		return out.toString();
	}
	
	/** Required questions that show and have no answer, in form order. */
	public List<Question> missing(Map<String, String> answers) {
		List<Question> out = new ArrayList<Question>();
		for (Question q : byKey.values())
			if (q.required && visible(q, answers) && blank(answers == null ? null : answers.get(q.key)))
				out.add(q);
		return out;
	}
	
	/** The form is complete when every required question that shows is answered. */
	public boolean complete(Map<String, String> answers) {
		return answers != null && !answers.isEmpty() && missing(answers).isEmpty();
	}
	
	/** Questions that show / of those, how many are answered: {answered, shown}. */
	public int[] progress(Map<String, String> answers) {
		int shown = 0, answered = 0;
		for (Question q : byKey.values())
			if (visible(q, answers)) {
				shown++;
				if (answers != null && !blank(answers.get(q.key)))
					answered++;
			}
		return new int[] { answered, shown };
	}
	
	/**
	 * Cleans submitted values: trims, keeps only known questions, checks choices, dates
	 * (yyyy-MM-dd, not in the future) and numbers, and drops answers of questions that do not show.
	 * Invalid values are dropped and reported in {@code problems}.
	 */
	public Map<String, String> clean(Map<String, String> submitted, List<String> problems, Date today) {
		Map<String, String> out = new LinkedHashMap<String, String>();
		for (Question q : byKey.values()) {
			String value = submitted == null ? null : submitted.get(q.key);
			if (blank(value))
				continue;
			value = normalize(q, value.trim());
			String problem = invalid(q, value, today);
			if (problem != null) {
				if (problems != null)
					problems.add(q.getTitle() + ": " + problem);
				continue;
			}
			out.put(q.key, value);
		}
		// Hidden questions keep no answer (e.g. "12. CBHI or Other" after 11 became No).
		for (Question q : byKey.values())
			if (out.containsKey(q.key) && !visible(q, out))
				out.remove(q.key);
		return out;
	}
	
	private static String invalid(Question q, String value, Date today) {
		if (CHOICE.equals(q.type) || SELECT.equals(q.type))
			return q.options.contains(value) ? null : "choose one of the answers given";
		if (MULTI.equals(q.type)) {
			List<String> ticked = split(value);
			if (ticked.isEmpty() || !q.options.containsAll(ticked))
				return "choose among the answers given";
			return ticked.size() > 1 && ticked.contains("None") ? "\"None\" cannot be ticked with other answers" : null;
		}
		if (TIME.equals(q.type))
			return value.matches("([01]\\d|2[0-3]):[0-5]\\d") ? null : "not a time (HH:MM)";
		if (ROWS.equals(q.type)) {
			List<List<String>> rows = rows(value);
			if (rows.size() > q.maxRows)
				return "at most " + q.maxRows + " rows";
			for (List<String> row : rows) {
				if (row.size() > q.columns.size())
					return "a row has too many cells";
				for (int c = 0; c < row.size(); c++) {
					if (row.get(c).length() > MAX_TEXT)
						return "a cell is too long (at most " + MAX_TEXT + " characters)";
					if (Question.dateColumn(q.columns.get(c)) && !row.get(c).isEmpty() && parseDate(row.get(c)) == null)
						return "\"" + Question.columnTitle(q.columns.get(c)) + "\" is not a date";
				}
			}
			return value.length() > MAX_TEXTAREA * 2 ? "too long" : null;
		}
		if (DATE.equals(q.type)) {
			Date d = parseDate(value);
			if (d == null)
				return "not a date";
			return today != null && d.after(today) ? "the date is in the future" : null;
		}
		if (NUMBER.equals(q.type)) {
			try {
				double n = q.decimal ? Double.parseDouble(value.replace(',', '.')) : Integer.parseInt(value);
				return n < q.min || n > q.max ? "must be between " + number(q.min) + " and " + number(q.max) : null;
			}
			catch (NumberFormatException e) {
				return q.decimal ? "not a number" : "not a whole number";
			}
		}
		int max = TEXTAREA.equals(q.type) ? MAX_TEXTAREA : MAX_TEXT;
		return value.length() > max ? "too long (at most " + max + " characters)" : null;
	}
	
	/** Tick-all answers in the order of the options; decimals with a point. */
	static String normalize(Question q, String value) {
		if (MULTI.equals(q.type)) {
			List<String> ticked = split(value), ordered = new ArrayList<String>();
			for (String o : q.options)
				if (ticked.contains(o))
					ordered.add(o);
			if (ordered.size() != new java.util.HashSet<String>(ticked).size())
				return value; // an unknown option: reported by invalid()
			StringBuilder out = new StringBuilder();
			for (String o : ordered)
				out.append(out.length() == 0 ? "" : MULTI_SEPARATOR).append(o);
			return out.toString();
		}
		if (NUMBER.equals(q.type) && q.decimal)
			return value.replace(',', '.');
		return value;
	}
	
	private static String number(double n) {
		return n == Math.rint(n) ? String.valueOf((long) n) : String.valueOf(n);
	}
	
	/** Parses a stored date answer (yyyy-MM-dd), or null. */
	public static Date parseDate(String value) {
		if (value == null)
			return null;
		SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd");
		f.setLenient(false);
		try {
			return f.parse(value.trim());
		}
		catch (ParseException e) {
			return null;
		}
	}
	
	/** An answer as shown to people: dates as "05 Dec 2026", other answers as stored. */
	public String display(Question q, String value) {
		if (value == null)
			return null;
		if (DATE.equals(q.type)) {
			Date d = parseDate(value);
			return d == null ? value : new SimpleDateFormat("dd MMM yyyy", java.util.Locale.ENGLISH).format(d);
		}
		if (ROWS.equals(q.type)) {
			StringBuilder out = new StringBuilder();
			for (List<String> row : rows(value)) {
				StringBuilder line = new StringBuilder();
				for (int c = 0; c < row.size() && c < q.columns.size(); c++)
					if (!row.get(c).isEmpty())
						line.append(line.length() == 0 ? "" : " | ")
						        .append(Question.columnTitle(q.columns.get(c)))
						        .append(": ")
						        .append(
						            Question.dateColumn(q.columns.get(c)) ? display(dateQuestion(), row.get(c)) : row.get(c));
				out.append(out.length() == 0 ? "" : "\n").append("- ").append(line);
			}
			return out.toString();
		}
		return value;
	}
	
	private static Question dateQuestion() {
		return new Question("date", null, "date", DATE, null, false, null, null);
	}
	
	/** Labels of the contributing factors (question 41) answered Yes, then the "other" text. */
	public List<String> factors(Map<String, String> answers) {
		List<String> out = new ArrayList<String>();
		if (answers == null)
			return out;
		for (Question q : byKey.values())
			if (q.key.startsWith("factor_") && CHOICE.equals(q.type) && YES.equals(answers.get(q.key))
			        && visible(q, answers))
				out.add(q.label);
		String other = answers.get(FACTOR_OTHER);
		if (!blank(other))
			out.add(other.trim());
		return out;
	}
	
	/** Final diagnosis, with the "other, specify" text. */
	public static String diagnosis(Map<String, String> answers) {
		if (answers == null)
			return null;
		String dx = answers.get(FINAL_DIAGNOSIS), other = answers.get(FINAL_DIAGNOSIS_OTHER);
		if (blank(dx))
			return null;
		return OTHER.equals(dx) && !blank(other) ? other.trim() : dx;
	}
	
	/** The diagnoses of a setting: one per line or comma-separated; empty means the default list. */
	public static List<String> parseDiagnoses(String setting) {
		List<String> out = new ArrayList<String>();
		if (setting != null)
			for (String d : setting.split("[\\r\\n,;]+"))
				if (!d.trim().isEmpty())
					out.add(d.trim());
		return out;
	}
	
	static boolean blank(String s) {
		return s == null || s.trim().isEmpty();
	}
}

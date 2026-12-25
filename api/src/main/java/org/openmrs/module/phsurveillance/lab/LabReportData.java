package org.openmrs.module.phsurveillance.lab;

import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Laboratory orders of a period with their results, plus the names needed to show them. Loaded once
 * per report request; the reports in {@link LabReports} are computed from it.
 */
public class LabReportData {
	
	public static class Result {
		
		public Integer conceptId;
		
		public Double numeric;
		
		public Integer codedId;
		
		public String text;
		
		public Date created;
		
		public Integer creatorId;
	}
	
	public static class Order {
		
		public Integer orderId;
		
		public Integer patientId;
		
		public Integer testConceptId;
		
		public Date requested;
		
		public Integer wardId;
		
		/**
		 * Lab code: order accession number, else Laboratory Management lab code, else pihapps Lab
		 * ID.
		 */
		public String labCode;
		
		/**
		 * When the lab code was given: Laboratory Management, else pihapps received / collection
		 * date.
		 */
		public Date received;
		
		/** Name of the provider who ordered the test, or null. */
		public String orderer;
		
		/**
		 * User who gave the lab code (Laboratory Management), else who saved the pihapps specimen
		 * collection.
		 */
		public Integer codeGiverId;
		
		/** Date of the specimen collection encounter, or null. */
		public Date collected;
		
		/** pihapps "Did not perform" (fulfiller status EXCEPTION) and its comment. */
		public boolean notPerformed;
		
		public String notPerformedReason;
		
		public boolean cancelled;
		
		public Date cancelledAt;
		
		public String cancelReason;
		
		public Integer cancelledBy;
		
		public final List<Result> results = new ArrayList<Result>();
		
		public boolean answered() {
			return !results.isEmpty();
		}
		
		public Date answeredAt() {
			Date first = null;
			for (Result r : results)
				if (r.created != null && (first == null || r.created.before(first)))
					first = r.created;
			return first;
		}
	}
	
	/** Normal and critical limits of a numeric concept; null when not set. */
	public static class Range {
		
		public Double lowNormal, hiNormal, lowCritical, hiCritical;
		
		public String units;
	}
	
	public final List<Order> orders = new ArrayList<Order>();
	
	public final Map<Integer, String> conceptNames = new HashMap<Integer, String>();
	
	/** English names of coded answers, upper case, used to classify positive/negative. */
	public final Map<Integer, String> answerKeys = new HashMap<Integer, String>();
	
	public final Map<Integer, Range> ranges = new HashMap<Integer, Range>();
	
	/** Test concept id -> lab department name (Hematology, ...). */
	public final Map<Integer, String> departments = new HashMap<Integer, String>();
	
	public final Map<Integer, String> wardNames = new HashMap<Integer, String>();
	
	/** Patient id -> {identifier, name, given name, family name, age, gender}. */
	public final Map<Integer, String[]> patients = new HashMap<Integer, String[]>();
	
	public final Map<Integer, String> userNames = new HashMap<Integer, String>();
	
	public String concept(Integer id) {
		String name = id == null ? null : conceptNames.get(id);
		return name == null ? (id == null ? "-" : "Concept " + id) : name;
	}
	
	public String ward(Integer id) {
		String name = id == null ? null : wardNames.get(id);
		return name == null ? "-" : name;
	}
	
	public String user(Integer id) {
		String name = id == null ? null : userNames.get(id);
		return name == null ? "-" : name;
	}
	
	public String[] patient(Integer id) {
		String[] p = id == null ? null : patients.get(id);
		return p == null ? new String[] { "-", "-" } : p;
	}
}

package org.openmrs.module.phsurveillance.api.dao;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.hibernate.SQLQuery;
import org.openmrs.api.db.hibernate.DbSession;
import org.openmrs.api.db.hibernate.DbSessionFactory;
import org.openmrs.module.phsurveillance.lab.LabReportData;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Repository;

/**
 * Read-only queries behind the laboratory reports, following the RwandaEMR / pihapps lab workflow
 * and, where it is installed too, the Laboratory Management lab codes: lab orders (orders of the
 * laboratory order type) placed at the given wards, their discontinuation, their specimen
 * collection (lab code, code giver, sample receipt) and the result observations linked to each
 * order.
 */
@Repository("phsurveillance.LabReportDao")
public class LabReportDao {
	
	private static final org.apache.commons.logging.Log log = org.apache.commons.logging.LogFactory
	        .getLog(LabReportDao.class);
	
	@Autowired
	private DbSessionFactory sessionFactory;
	
	private DbSession getSession() {
		return sessionFactory.getCurrentSession();
	}
	
	/** Lab orders requested in [from, to) at the given encounter locations. */
	@SuppressWarnings("unchecked")
	public Map<Integer, LabReportData.Order> getOrders(Integer orderTypeId, List<Integer> locationIds, Date from, Date to) {
		Map<Integer, LabReportData.Order> orders = new LinkedHashMap<Integer, LabReportData.Order>();
		if (orderTypeId == null || locationIds == null || locationIds.isEmpty())
			return orders;
		String sql = "select o.order_id, o.patient_id, o.concept_id, coalesce(o.date_activated, o.date_created), "
		        + "e.location_id, o.voided, o.void_reason, o.accession_number, o.fulfiller_status, "
		        + "d.date_activated, coalesce(d.order_reason_non_coded, (select cn.name from concept_name cn "
		        + "    where cn.concept_id = d.order_reason and cn.voided = 0 order by cn.locale_preferred desc limit 1)), "
		        + "d.creator, o.date_voided, o.voided_by, "
		        + "(select coalesce((select concat_ws(' ', n.given_name, n.family_name) from person_name n "
		        + "    where n.person_id = pr.person_id and n.voided = 0 order by n.preferred desc, n.person_name_id limit 1), "
		        + "    pr.name) from provider pr where pr.provider_id = o.orderer), o.fulfiller_comment "
		        + "from orders o join encounter e on e.encounter_id = o.encounter_id "
		        + "join patient p on p.patient_id = o.patient_id and p.voided = 0 "
		        + "left join orders d on d.previous_order_id = o.order_id and d.order_action = 'DISCONTINUE' and d.voided = 0 "
		        + "where o.order_type_id = :orderType and o.order_action <> 'DISCONTINUE' "
		        + "and e.location_id in (:locations) and o.date_activated >= :from and o.date_activated < :to "
		        + "and (o.voided = 0 or d.order_id is null)";
		SQLQuery q = getSession().createSQLQuery(sql);
		q.setInteger("orderType", orderTypeId);
		q.setParameterList("locations", locationIds);
		q.setTimestamp("from", from);
		q.setTimestamp("to", to);
		for (Object[] row : (List<Object[]>) q.list()) {
			LabReportData.Order o = new LabReportData.Order();
			o.orderId = num(row[0]);
			o.patientId = num(row[1]);
			o.testConceptId = num(row[2]);
			o.requested = (Date) row[3];
			o.wardId = num(row[4]);
			boolean voided = row[5] != null && (row[5] instanceof Boolean ? (Boolean) row[5] : num(row[5]) == 1);
			o.labCode = blankToNull(row[7]);
			// pihapps "Did not perform" sets the fulfiller status to EXCEPTION.
			o.notPerformed = "EXCEPTION".equals(blankToNull(row[8]));
			o.notPerformedReason = blankToNull(row[15]);
			if (row[9] != null) {
				o.cancelled = true;
				o.cancelledAt = (Date) row[9];
				o.cancelReason = row[10] == null ? null : String.valueOf(row[10]);
				o.cancelledBy = num(row[11]);
			} else if (voided) {
				o.cancelled = true;
				o.cancelledAt = (Date) row[12];
				o.cancelReason = row[6] == null ? null : String.valueOf(row[6]);
				o.cancelledBy = num(row[13]);
			}
			o.orderer = blankToNull(row[14]);
			orders.put(o.orderId, o);
		}
		return orders;
	}
	
	/**
	 * Specimen collection of each order, found the way pihapps finds an order's fulfiller
	 * encounter: the encounter of the latest non-voided obs saved against the order (only obs of
	 * the {@code pihapps.labs.fulfillerEncounterLinkingConcepts} when that setting is filled in),
	 * leaving out obs saved in the ordering encounter itself. From it, for the Lab ID answer: the
	 * lab code (when the order has no accession number), the code giver (the user who saved the Lab
	 * ID) and coded on (when the Lab ID was saved). Without a Lab ID answer: the user who saved the
	 * specimen collection, and the specimen received date, else when the collection was saved. Only
	 * fills what the Laboratory Management lab code (see {@link #addLabCodeAssignments}) left
	 * empty.
	 */
	@SuppressWarnings("unchecked")
	public void addSpecimenCollections(Map<Integer, LabReportData.Order> orders, Collection<Integer> linkingConceptIds,
	        Integer labIdConceptId, Integer receivedDateConceptId) {
		boolean linking = linkingConceptIds != null && !linkingConceptIds.isEmpty();
		List<Integer> ids = new ArrayList<Integer>(orders.keySet());
		for (int start = 0; start < ids.size(); start += 1000) {
			SQLQuery q = getSession()
			        .createSQLQuery(
			            "select link.order_id, e.creator, e.encounter_datetime, "
			                    + (receivedDateConceptId == null ? "cast(null as datetime), "
			                            : "(select max(rd.value_datetime) from obs rd where rd.encounter_id = e.encounter_id "
			                                    + "and rd.voided = 0 and rd.concept_id = :receivedDate), ")
			                    + (labIdConceptId == null ? "cast(null as char), cast(null as datetime), cast(null as signed), "
			                            : "(select max(li.value_text) from obs li where li.encounter_id = e.encounter_id "
			                                    + "and li.voided = 0 and li.concept_id = :labId), "
			                                    // When the Lab ID was saved, and by whom (the first Lab ID answer).
			                                    + "(select min(li.date_created) from obs li where li.encounter_id = e.encounter_id "
			                                    + "and li.voided = 0 and li.concept_id = :labId), "
			                                    + "(select li.creator from obs li where li.encounter_id = e.encounter_id "
			                                    + "and li.voided = 0 and li.concept_id = :labId order by li.date_created, li.obs_id limit 1), ")
			                    + "e.date_created " + "from obs link join orders ord on ord.order_id = link.order_id "
			                    + "join encounter e on e.encounter_id = link.encounter_id and e.voided = 0 "
			                    + "and e.encounter_id <> ord.encounter_id "
			                    + "where link.voided = 0 and link.order_id in (:orders) "
			                    + (linking ? "and link.concept_id in (:linking) " : "")
			                    + "order by link.order_id, link.obs_datetime desc, link.obs_id desc");
			q.setParameterList("orders", ids.subList(start, Math.min(ids.size(), start + 1000)));
			if (receivedDateConceptId != null)
				q.setInteger("receivedDate", receivedDateConceptId);
			if (labIdConceptId != null)
				q.setInteger("labId", labIdConceptId);
			if (linking)
				q.setParameterList("linking", linkingConceptIds);
			java.util.Set<Integer> done = new java.util.HashSet<Integer>();
			for (Object[] row : (List<Object[]>) q.list()) {
				Integer orderId = num(row[0]);
				// Rows come newest first per order: the first one is the fulfiller encounter.
				if (!done.add(orderId))
					continue;
				LabReportData.Order o = orders.get(orderId);
				if (o == null)
					continue;
				o.collected = (Date) row[2];
				Date labIdSaved = row[5] instanceof Date ? (Date) row[5] : null;
				if (o.codeGiverId == null)
					o.codeGiverId = labIdSaved != null && row[6] != null ? num(row[6]) : num(row[1]);
				if (o.received == null)
					o.received = labIdSaved != null ? labIdSaved : row[3] instanceof Date ? (Date) row[3] : (Date) row[7];
				if (o.labCode == null)
					o.labCode = blankToNull(row[4]);
			}
		}
	}
	
	/**
	 * Laboratory Management lab codes, for sites that use that module (alone or with pihapps): lab
	 * code, the user who gave it and when. Does nothing on servers without its table.
	 */
	@SuppressWarnings("unchecked")
	public void addLabCodeAssignments(Map<Integer, LabReportData.Order> orders) {
		List<Integer> ids = new ArrayList<Integer>(orders.keySet());
		try {
			for (int start = 0; start < ids.size(); start += 1000) {
				List<Object[]> rows = getSession()
				        .createSQLQuery(
				            "select lca.order_id, lca.lab_code, lca.assigned_by, lca.assigned_on "
				                    + "from laboratorymanagement_lab_code_assignment lca where lca.order_id in (:orders)")
				        .setParameterList("orders", ids.subList(start, Math.min(ids.size(), start + 1000))).list();
				for (Object[] row : rows) {
					LabReportData.Order o = orders.get(num(row[0]));
					if (o == null)
						continue;
					if (o.labCode == null)
						o.labCode = blankToNull(row[1]);
					o.codeGiverId = num(row[2]);
					o.received = (Date) row[3];
				}
			}
		}
		catch (RuntimeException e) {
			// Laboratory Management is not installed here: pihapps alone gives the lab codes.
			log.warn("Lab reports: laboratorymanagement_lab_code_assignment not readable (code giver from pihapps only): "
			        + e.getMessage());
		}
	}
	
	private static String blankToNull(Object value) {
		String s = value == null ? null : String.valueOf(value).trim();
		return s == null || s.isEmpty() ? null : s;
	}
	
	/** Test concept id -> number of lab orders since the date (any location), most ordered first. */
	@SuppressWarnings("unchecked")
	public Map<Integer, Integer> getOrderedTests(Integer orderTypeId, Date since) {
		Map<Integer, Integer> tests = new LinkedHashMap<Integer, Integer>();
		if (orderTypeId == null)
			return tests;
		List<Object[]> rows = getSession()
		        .createSQLQuery(
		            "select o.concept_id, count(*) from orders o where o.order_type_id = :orderType "
		                    + "and o.order_action <> 'DISCONTINUE' and o.voided = 0 and o.date_activated >= :since "
		                    + "group by o.concept_id order by count(*) desc").setInteger("orderType", orderTypeId)
		        .setTimestamp("since", since).list();
		for (Object[] row : rows)
			tests.put(num(row[0]), num(row[1]));
		return tests;
	}
	
	/** Adds the non-voided result observations of the orders (obs groups themselves excluded). */
	@SuppressWarnings("unchecked")
	public void addResults(Map<Integer, LabReportData.Order> orders, Collection<Integer> nonResultConceptIds) {
		boolean ignore = nonResultConceptIds != null && !nonResultConceptIds.isEmpty();
		List<Integer> ids = new ArrayList<Integer>(orders.keySet());
		for (int start = 0; start < ids.size(); start += 1000) {
			List<Integer> chunk = ids.subList(start, Math.min(ids.size(), start + 1000));
			SQLQuery q = getSession().createSQLQuery(
			    "select r.order_id, r.concept_id, r.value_numeric, r.value_coded, r.value_text, r.date_created, r.creator "
			            + "from obs r where r.voided = 0 and r.order_id in (:orders) "
			            + (ignore ? "and r.concept_id not in (:ignored) " : "")
			            + "and (r.value_numeric is not null or r.value_coded is not null "
			            + "     or (r.value_text is not null and trim(r.value_text) <> '')) " + "order by r.date_created");
			q.setParameterList("orders", chunk);
			if (ignore)
				q.setParameterList("ignored", nonResultConceptIds);
			List<Object[]> rows = q.list();
			for (Object[] row : rows) {
				LabReportData.Order o = orders.get(num(row[0]));
				if (o == null)
					continue;
				LabReportData.Result r = new LabReportData.Result();
				r.conceptId = num(row[1]);
				r.numeric = row[2] == null ? null : ((Number) row[2]).doubleValue();
				r.codedId = num(row[3]);
				r.text = row[4] == null ? null : String.valueOf(row[4]);
				r.created = (Date) row[5];
				r.creatorId = num(row[6]);
				o.results.add(r);
			}
		}
	}
	
	/** Normal / critical limits and units of numeric concepts. */
	@SuppressWarnings("unchecked")
	public Map<Integer, LabReportData.Range> getRanges(Collection<Integer> conceptIds) {
		Map<Integer, LabReportData.Range> ranges = new HashMap<Integer, LabReportData.Range>();
		List<Integer> ids = new ArrayList<Integer>(conceptIds);
		for (int start = 0; start < ids.size(); start += 1000) {
			List<Object[]> rows = getSession()
			        .createSQLQuery(
			            "select concept_id, low_normal, hi_normal, low_critical, hi_critical, units from concept_numeric "
			                    + "where concept_id in (:ids)")
			        .setParameterList("ids", ids.subList(start, Math.min(ids.size(), start + 1000))).list();
			for (Object[] row : rows) {
				LabReportData.Range r = new LabReportData.Range();
				r.lowNormal = dbl(row[1]);
				r.hiNormal = dbl(row[2]);
				r.lowCritical = dbl(row[3]);
				r.hiCritical = dbl(row[4]);
				r.units = row[5] == null || String.valueOf(row[5]).trim().isEmpty() ? null : String.valueOf(row[5]).trim();
				ranges.put(num(row[0]), r);
			}
		}
		return ranges;
	}
	
	/**
	 * Lab department of each test: concepts that are members of a department set, directly or
	 * through one panel level. Returns test concept id -> department concept id.
	 */
	@SuppressWarnings("unchecked")
	public Map<Integer, Integer> getDepartmentMembers(List<Integer> departmentConceptIds) {
		Map<Integer, Integer> result = new HashMap<Integer, Integer>();
		if (departmentConceptIds == null || departmentConceptIds.isEmpty())
			return result;
		List<Object[]> nested = getSession()
		        .createSQLQuery(
		            "select parent.concept_set, cs.concept_id from concept_set cs "
		                    + "join concept_set parent on parent.concept_id = cs.concept_set where parent.concept_set in (:depts)")
		        .setParameterList("depts", departmentConceptIds).list();
		for (Object[] row : nested)
			result.put(num(row[1]), num(row[0]));
		List<Object[]> direct = getSession()
		        .createSQLQuery("select concept_set, concept_id from concept_set where concept_set in (:depts)")
		        .setParameterList("depts", departmentConceptIds).list();
		for (Object[] row : direct)
			result.put(num(row[1]), num(row[0]));
		return result;
	}
	
	/**
	 * Display names of concepts in one query: the preferred name in {@code locale}, else in
	 * English, else any fully specified name. Returns id -> {display name, English name}.
	 */
	@SuppressWarnings("unchecked")
	public Map<Integer, String[]> getConceptNames(Collection<Integer> conceptIds, String locale) {
		Map<Integer, String[]> names = new HashMap<Integer, String[]>();
		Map<Integer, Integer> displayScore = new HashMap<Integer, Integer>();
		Map<Integer, Integer> englishScore = new HashMap<Integer, Integer>();
		List<Integer> ids = new ArrayList<Integer>();
		for (Integer id : conceptIds)
			if (id != null)
				ids.add(id);
		String language = locale == null ? "en" : locale.split("_")[0];
		for (int start = 0; start < ids.size(); start += 1000) {
			List<Object[]> rows = getSession()
			        .createSQLQuery(
			            "select concept_id, name, locale, locale_preferred, concept_name_type from concept_name "
			                    + "where voided = 0 and concept_id in (:ids)")
			        .setParameterList("ids", ids.subList(start, Math.min(ids.size(), start + 1000))).list();
			for (Object[] row : rows) {
				Integer id = num(row[0]);
				String name = String.valueOf(row[1]);
				String loc = row[2] == null ? "" : String.valueOf(row[2]);
				boolean preferred = row[3] != null && (row[3] instanceof Boolean ? (Boolean) row[3] : num(row[3]) == 1);
				boolean full = "FULLY_SPECIFIED".equals(row[4] == null ? null : String.valueOf(row[4]));
				boolean shortName = "SHORT".equals(row[4] == null ? null : String.valueOf(row[4]));
				int quality = (preferred ? 4 : 0) + (full ? 2 : 0) + (shortName ? -1 : 1);
				int score = (loc.equals(locale) ? 30 : loc.startsWith(language) ? 20 : loc.startsWith("en") ? 10 : 0)
				        + quality;
				String[] entry = names.get(id);
				if (entry == null) {
					entry = new String[2];
					names.put(id, entry);
				}
				if (!displayScore.containsKey(id) || score > displayScore.get(id)) {
					displayScore.put(id, score);
					entry[0] = name;
				}
				if (loc.startsWith("en") && (!englishScore.containsKey(id) || quality > englishScore.get(id))) {
					englishScore.put(id, quality);
					entry[1] = name;
				}
			}
		}
		return names;
	}
	
	/**
	 * Patient id -> {preferred identifier, full name, given name, family name, age in years,
	 * gender}, in bulk.
	 */
	@SuppressWarnings("unchecked")
	public Map<Integer, String[]> getPatientLabels(Collection<Integer> patientIds) {
		Map<Integer, String[]> labels = new HashMap<Integer, String[]>();
		List<Integer> ids = new ArrayList<Integer>(patientIds);
		Date today = new Date();
		for (int start = 0; start < ids.size(); start += 1000) {
			List<Object[]> rows = getSession()
			        .createSQLQuery(
			            "select p.patient_id, "
			                    + "(select i.identifier from patient_identifier i where i.patient_id = p.patient_id and i.voided = 0 "
			                    + "   order by i.preferred desc, i.patient_identifier_id limit 1), "
			                    + "(select concat_ws(' ', n.given_name, n.middle_name, n.family_name, n.family_name2) from person_name n "
			                    + "   where n.person_id = p.patient_id and n.voided = 0 order by n.preferred desc, n.person_name_id limit 1), "
			                    + "(select concat_ws(' ', n.given_name, n.middle_name) from person_name n "
			                    + "   where n.person_id = p.patient_id and n.voided = 0 order by n.preferred desc, n.person_name_id limit 1), "
			                    + "(select concat_ws(' ', n.family_name, n.family_name2) from person_name n "
			                    + "   where n.person_id = p.patient_id and n.voided = 0 order by n.preferred desc, n.person_name_id limit 1), "
			                    + "pe.birthdate, pe.gender "
			                    + "from patient p join person pe on pe.person_id = p.patient_id where p.patient_id in (:ids)")
			        .setParameterList("ids", ids.subList(start, Math.min(ids.size(), start + 1000))).list();
			for (Object[] row : rows)
				labels.put(num(row[0]), new String[] { text(row[1]), text(row[2]), text(row[3]), text(row[4]),
				        row[5] instanceof Date ? String.valueOf(ageInYears((Date) row[5], today)) : "-", text(row[6]) });
		}
		return labels;
	}
	
	/** Completed years between the birth date and the day. */
	static int ageInYears(Date birthdate, Date day) {
		java.util.Calendar birth = java.util.Calendar.getInstance();
		birth.setTime(birthdate);
		java.util.Calendar now = java.util.Calendar.getInstance();
		now.setTime(day);
		int age = now.get(java.util.Calendar.YEAR) - birth.get(java.util.Calendar.YEAR);
		int nowDay = now.get(java.util.Calendar.MONTH) * 100 + now.get(java.util.Calendar.DAY_OF_MONTH);
		int birthDay = birth.get(java.util.Calendar.MONTH) * 100 + birth.get(java.util.Calendar.DAY_OF_MONTH);
		if (nowDay < birthDay)
			age--;
		return Math.max(age, 0);
	}
	
	private static String text(Object value) {
		String s = value == null ? "" : String.valueOf(value).trim();
		return s.isEmpty() ? "-" : s;
	}
	
	/** User id -> person name (or username), in bulk. */
	@SuppressWarnings("unchecked")
	public Map<Integer, String> getUserNames(Collection<Integer> userIds) {
		Map<Integer, String> names = new HashMap<Integer, String>();
		List<Integer> ids = new ArrayList<Integer>();
		for (Integer id : userIds)
			if (id != null)
				ids.add(id);
		for (int start = 0; start < ids.size(); start += 1000) {
			List<Object[]> rows = getSession()
			        .createSQLQuery(
			            "select u.user_id, (select concat_ws(' ', n.given_name, n.family_name) from person_name n "
			                    + "   where n.person_id = u.person_id and n.voided = 0 order by n.preferred desc limit 1), u.username "
			                    + "from users u where u.user_id in (:ids)")
			        .setParameterList("ids", ids.subList(start, Math.min(ids.size(), start + 1000))).list();
			for (Object[] row : rows)
				names.put(num(row[0]),
				    row[1] != null ? String.valueOf(row[1]) : row[2] == null ? "-" : String.valueOf(row[2]));
		}
		return names;
	}
	
	private static Integer num(Object value) {
		return value == null ? null : ((Number) value).intValue();
	}
	
	private static Double dbl(Object value) {
		return value == null ? null : ((Number) value).doubleValue();
	}
}

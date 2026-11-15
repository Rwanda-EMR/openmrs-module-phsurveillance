package org.openmrs.module.patienthandover.api.dao;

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
import org.openmrs.module.patienthandover.lab.LabReportData;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Repository;

/**
 * Read-only queries behind the laboratory reports: lab orders (orders of the laboratory order type)
 * placed at the given wards, their discontinuation, the lab code assignment of the laboratory
 * module (sample receipt) and the result observations linked to each order.
 */
@Repository("patienthandover.LabReportDao")
public class LabReportDao {
	
	private static final org.apache.commons.logging.Log log = org.apache.commons.logging.LogFactory
	        .getLog(LabReportDao.class);
	
	@Autowired
	private DbSessionFactory sessionFactory;
	
	private DbSession getSession() {
		return sessionFactory.getCurrentSession();
	}
	
	/** Orders requested in [from, to) at the given encounter locations, without results yet. */
	@SuppressWarnings("unchecked")
	public Map<Integer, LabReportData.Order> getOrders(Integer orderTypeId, List<Integer> locationIds, Date from, Date to) {
		Map<Integer, LabReportData.Order> orders = new LinkedHashMap<Integer, LabReportData.Order>();
		if (orderTypeId == null || locationIds == null || locationIds.isEmpty())
			return orders;
		List<Object[]> rows;
		try {
			rows = ordersQuery(true, orderTypeId, locationIds, from, to).list();
		}
		catch (RuntimeException e) {
			// The laboratory module's lab code table is missing: report without sample receipt times.
			log.warn("Lab reports: laboratorymanagement_lab_code_assignment not readable, sample receipt times unavailable: "
			        + e.getMessage());
			rows = ordersQuery(false, orderTypeId, locationIds, from, to).list();
		}
		for (Object[] row : rows) {
			LabReportData.Order o = new LabReportData.Order();
			o.orderId = num(row[0]);
			o.patientId = num(row[1]);
			o.testConceptId = num(row[2]);
			o.requested = (Date) row[3];
			o.wardId = num(row[4]);
			boolean voided = row[5] != null && (row[5] instanceof Boolean ? (Boolean) row[5] : num(row[5]) == 1);
			String labCode = row[7] == null ? null : String.valueOf(row[7]).trim();
			o.labCode = labCode == null || labCode.isEmpty() ? null : labCode;
			o.received = (Date) row[8];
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
			orders.put(o.orderId, o);
		}
		return orders;
	}
	
	private SQLQuery ordersQuery(boolean withLabCodes, Integer orderTypeId, List<Integer> locationIds, Date from, Date to) {
		String sql = "select o.order_id, o.patient_id, o.concept_id, coalesce(o.date_activated, o.date_created), "
		        + "e.location_id, o.voided, o.void_reason, o.accession_number, "
		        + (withLabCodes ? "lca.assigned_on, " : "null, ")
		        + "d.date_activated, coalesce(d.order_reason_non_coded, (select cn.name from concept_name cn "
		        + "    where cn.concept_id = d.order_reason and cn.voided = 0 order by cn.locale_preferred desc limit 1)), "
		        + "d.creator, o.date_voided, o.voided_by "
		        + "from orders o join encounter e on e.encounter_id = o.encounter_id "
		        + "join patient p on p.patient_id = o.patient_id and p.voided = 0 "
		        + (withLabCodes ? "left join laboratorymanagement_lab_code_assignment lca on lca.order_id = o.order_id "
		                : "")
		        + "left join orders d on d.previous_order_id = o.order_id and d.order_action = 'DISCONTINUE' and d.voided = 0 "
		        + "where o.order_type_id = :orderType and o.order_action <> 'DISCONTINUE' "
		        + "and e.location_id in (:locations) " + "and o.date_activated >= :from and o.date_activated < :to "
		        + "and (o.voided = 0 or d.order_id is null)";
		SQLQuery q = getSession().createSQLQuery(sql);
		q.setInteger("orderType", orderTypeId);
		q.setParameterList("locations", locationIds);
		q.setTimestamp("from", from);
		q.setTimestamp("to", to);
		return q;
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
	public void addResults(Map<Integer, LabReportData.Order> orders) {
		List<Integer> ids = new ArrayList<Integer>(orders.keySet());
		for (int start = 0; start < ids.size(); start += 1000) {
			List<Integer> chunk = ids.subList(start, Math.min(ids.size(), start + 1000));
			List<Object[]> rows = getSession()
			        .createSQLQuery(
			            "select r.order_id, r.concept_id, r.value_numeric, r.value_coded, r.value_text, r.date_created, r.creator "
			                    + "from obs r where r.voided = 0 and r.order_id in (:orders) "
			                    + "and (r.value_numeric is not null or r.value_coded is not null "
			                    + "     or (r.value_text is not null and trim(r.value_text) <> '')) "
			                    + "order by r.date_created").setParameterList("orders", chunk).list();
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
	
	/** Patient id -> {preferred identifier, full name}, in bulk. */
	@SuppressWarnings("unchecked")
	public Map<Integer, String[]> getPatientLabels(Collection<Integer> patientIds) {
		Map<Integer, String[]> labels = new HashMap<Integer, String[]>();
		List<Integer> ids = new ArrayList<Integer>(patientIds);
		for (int start = 0; start < ids.size(); start += 1000) {
			List<Object[]> rows = getSession()
			        .createSQLQuery(
			            "select p.patient_id, "
			                    + "(select i.identifier from patient_identifier i where i.patient_id = p.patient_id and i.voided = 0 "
			                    + "   order by i.preferred desc, i.patient_identifier_id limit 1), "
			                    + "(select concat_ws(' ', n.given_name, n.middle_name, n.family_name, n.family_name2) from person_name n "
			                    + "   where n.person_id = p.patient_id and n.voided = 0 order by n.preferred desc, n.person_name_id limit 1) "
			                    + "from patient p where p.patient_id in (:ids)")
			        .setParameterList("ids", ids.subList(start, Math.min(ids.size(), start + 1000))).list();
			for (Object[] row : rows)
				labels.put(num(row[0]), new String[] { row[1] == null ? "-" : String.valueOf(row[1]),
				        row[2] == null ? "-" : String.valueOf(row[2]) });
		}
		return labels;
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

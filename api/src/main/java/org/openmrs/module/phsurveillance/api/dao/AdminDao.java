package org.openmrs.module.phsurveillance.api.dao;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.hibernate.Query;
import org.hibernate.SQLQuery;
import org.openmrs.BaseOpenmrsData;
import org.openmrs.api.db.hibernate.DbSession;
import org.openmrs.api.db.hibernate.DbSessionFactory;
import org.openmrs.module.phsurveillance.admin.AdminQuery;
import org.openmrs.module.phsurveillance.admin.AdminRecord;
import org.openmrs.module.phsurveillance.domain.EmergencyTrolleyHandover;
import org.openmrs.module.phsurveillance.domain.EquipmentHandover;
import org.openmrs.module.phsurveillance.domain.FlashReport;
import org.openmrs.module.phsurveillance.domain.LaboratoryHandover;
import org.openmrs.module.phsurveillance.domain.PatientHandover;
import org.openmrs.module.phsurveillance.domain.PatientHandoverDraft;
import org.openmrs.module.phsurveillance.domain.PharmacyHandover;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Repository;

/**
 * Queries of the module administration page: record counts, the filtered record list across all
 * handover types, drafts, the audit log, and permanent removal of voided records.
 */
@Repository("phsurveillance.AdminDao")
public class AdminDao {
	
	public static final List<String> TYPES = Arrays.asList("PATIENT", "PHARMACY", "TROLLEY", "EQUIPMENT", "LABORATORY",
	    "FLASH");
	
	@Autowired
	private DbSessionFactory sessionFactory;
	
	private DbSession session() {
		return sessionFactory.getCurrentSession();
	}
	
	static String entity(String type) {
		if ("PATIENT".equals(type))
			return "PatientHandover";
		if ("PHARMACY".equals(type))
			return "PharmacyHandover";
		if ("TROLLEY".equals(type))
			return "EmergencyTrolleyHandover";
		if ("EQUIPMENT".equals(type))
			return "EquipmentHandover";
		if ("LABORATORY".equals(type))
			return "LaboratoryHandover";
		if ("FLASH".equals(type))
			return "FlashReport";
		throw new IllegalArgumentException("Unknown record type " + type);
	}
	
	/**
	 * Table, primary key, date column, item table and its key, and SQL for detail and status, per
	 * type.
	 */
	static final class Table {
		
		final String table, pk, date, itemTable, itemFk, detail, status;
		
		final boolean provider;
		
		Table(String table, String pk, String date, String itemTable, String itemFk, boolean provider, String detail,
		    String status) {
			this.table = table;
			this.pk = pk;
			this.date = date;
			this.itemTable = itemTable;
			this.itemFk = itemFk;
			this.provider = provider;
			this.detail = detail;
			this.status = status;
		}
	}
	
	static final Map<String, Table> TABLES = new LinkedHashMap<String, Table>();
	static {
		TABLES.put(
		    "PHARMACY",
		    new Table("pharmacy_handover", "pharmacy_handover_id", "date_submitted", "pharmacy_handover_item",
		            "pharmacy_handover_id", true, "h.pharmacy_name",
		            "case when h.date_cancelled is not null then 'CANCELLED' when h.acknowledged = 1 then 'RECEIVED' else 'PENDING' end"));
		TABLES.put("TROLLEY", new Table("emergency_trolley_handover", "handover_id", "date_submitted",
		        "emergency_trolley_handover_item", "handover_id", true,
		        "(select t.trolley_name from emergency_trolley_unit t where t.trolley_id = h.trolley_id)",
		        "case when h.date_cancelled is not null then 'CANCELLED' else h.status end"));
		TABLES.put("EQUIPMENT", new Table("equipment_handover", "equipment_handover_id", "date_submitted",
		        "equipment_handover_line", "equipment_handover_id", false, "cast(null as char)", "h.status"));
		TABLES.put("LABORATORY", new Table("laboratory_handover", "laboratory_handover_id", "date_submitted",
		        "laboratory_handover_item", "laboratory_handover_id", false, "cast(null as char)", "h.status"));
		TABLES.put("FLASH", new Table("handover_flash_report", "flash_report_id", "report_date", null, null, false,
		        "h.service", "case when h.batch_uuid is null then 'SAVED' else 'ATTACHED' end"));
	}
	
	/** SQL condition for a status, on alias h of the type's table. */
	static String statusCondition(String type, String status) {
		if (status == null || "FLASH".equals(type))
			return null;
		if ("PATIENT".equals(type)) {
			if ("CANCELLED".equals(status))
				return "h.cancelled = 1";
			return "h.cancelled = 0 and h.acknowledged = " + ("RECEIVED".equals(status) ? "1" : "0");
		}
		if ("PHARMACY".equals(type)) {
			if ("CANCELLED".equals(status))
				return "h.date_cancelled is not null";
			return "h.date_cancelled is null and h.acknowledged = " + ("RECEIVED".equals(status) ? "1" : "0");
		}
		if ("TROLLEY".equals(type)) {
			if ("CANCELLED".equals(status))
				return "(h.status = 'CANCELLED' or h.date_cancelled is not null)";
			return "h.date_cancelled is null and h.status = '" + ("RECEIVED".equals(status) ? "RECEIVED" : "PENDING") + "'";
		}
		return "h.status = '"
		        + ("RECEIVED".equals(status) ? "RECEIVED" : "CANCELLED".equals(status) ? "CANCELLED" : "PENDING") + "'";
	}
	
	/** A user's display name (preferred person name, else username), as a correlated subquery. */
	static String userName(String column) {
		return "coalesce((select concat_ws(' ', pn.given_name, pn.family_name) from users u join person_name pn "
		        + "on pn.person_id = u.person_id and pn.voided = 0 where u.user_id = " + column
		        + " order by pn.preferred desc limit 1), (select u.username from users u where u.user_id = " + column + "))";
	}
	
	/** A provider's display name (provider name, else person name, else identifier). */
	static String providerName(String column) {
		return "(select coalesce(nullif(pr.name, ''), (select concat_ws(' ', pn.given_name, pn.family_name) "
		        + "from person_name pn where pn.person_id = pr.person_id and pn.voided = 0 order by pn.preferred desc "
		        + "limit 1), pr.identifier) from provider pr where pr.provider_id = " + column + ")";
	}
	
	/** Where clause (starting with " where ") and its parameters, on alias h. */
	private static String where(AdminQuery q, String key, Map<String, Object> params) {
		List<String> conditions = new ArrayList<String>();
		boolean patient = "PATIENT".equals(q.type);
		String date = "h." + (patient ? "date_created" : TABLES.get(q.type).date);
		String uuid = patient ? "coalesce(h.batch_uuid, h.uuid)" : "h.uuid";
		if (key != null) {
			conditions.add(uuid + " = :key");
			params.put("key", key);
		} else {
			if (q.from != null) {
				conditions.add(date + " >= :from");
				params.put("from", q.from);
			}
			if (q.to != null) {
				conditions.add(date + " < :to");
				params.put("to", q.to);
			}
			if (q.locationId != null) {
				conditions.add(patient ? "(h.location_id = :loc or h.destination_location_id = :loc)"
				        : "h.location_id = :loc");
				params.put("loc", q.locationId);
			}
			String status = statusCondition(q.type, q.status);
			if (status != null)
				conditions.add(status);
			if ("voided".equals(q.voided))
				conditions.add("h.voided = 1");
			else if (!"all".equals(q.voided))
				conditions.add("h.voided = 0");
			String prefix = q.uuidPrefix();
			if (prefix != null) {
				// uuids are stored lower case: a plain prefix match can use the uuid index
				conditions.add(uuid + " like :ref");
				params.put("ref", prefix + "%");
			}
		}
		StringBuilder out = new StringBuilder();
		for (String c : conditions)
			out.append(out.length() == 0 ? " where " : " and ").append(c);
		return out.toString();
	}
	
	private static void bind(SQLQuery query, Map<String, Object> params) {
		for (Map.Entry<String, Object> e : params.entrySet()) {
			if (e.getValue() instanceof Date)
				query.setTimestamp(e.getKey(), (Date) e.getValue());
			else
				query.setParameter(e.getKey(), e.getValue());
		}
	}
	
	/** One page of records, each built from one row of one query; and the total. */
	public Object[] findRecords(AdminQuery q) {
		if (!"PATIENT".equals(q.type) && !TABLES.containsKey(q.type))
			throw new IllegalArgumentException("Unknown record type " + q.type);
		Map<String, Object> params = new LinkedHashMap<String, Object>();
		String where = where(q, null, params);
		String countSql = "PATIENT".equals(q.type) ? "select count(distinct coalesce(h.batch_uuid, h.uuid)) from patient_handover h"
		        + where
		        : "select count(*) from " + TABLES.get(q.type).table + " h" + where;
		SQLQuery count = session().createSQLQuery(countSql);
		bind(count, params);
		int total = ((Number) count.uniqueResult()).intValue();
		List<AdminRecord> records = total == 0 ? new ArrayList<AdminRecord>() : rows(q.type, where, params, q.first, q.max);
		return new Object[] { records, total };
	}
	
	public AdminRecord describe(String type, String key) {
		AdminQuery q = new AdminQuery();
		q.type = type;
		Map<String, Object> params = new LinkedHashMap<String, Object>();
		List<AdminRecord> rows = rows(type, where(q, key, params), params, 0, 1);
		return rows.isEmpty() ? null : rows.get(0);
	}
	
	@SuppressWarnings("unchecked")
	private List<AdminRecord> rows(String type, String where, Map<String, Object> params, int first, int max) {
		String sql;
		if ("PATIENT".equals(type)) {
			// one row per batch; names looked up only for the batches of this page
			sql = "select g.k, g.d, (select l.name from location l where l.location_id = g.loc), "
			        + "(select l.name from location l where l.location_id = g.dest), g.shift, "
			        + "case when g.canc = 1 then 'CANCELLED' when g.ack = 1 then 'RECEIVED' else 'PENDING' end, g.n, "
			        + userName("g.creator")
			        + ", g.prov, "
			        + providerName("g.prov")
			        + ", g.care, g.voided, g.vreason, "
			        + "g.dvoided, "
			        + userName("g.vby")
			        + " from (select coalesce(h.batch_uuid, h.uuid) k, "
			        + "min(h.date_created) d, count(*) n, min(h.location_id) loc, min(h.destination_location_id) dest, "
			        + "min(h.shift) shift, min(h.care_setting) care, max(case when h.cancelled = 1 then 1 else 0 end) canc, "
			        + "max(case when h.acknowledged = 1 then 1 else 0 end) ack, min(h.receiving_provider_id) prov, "
			        + "min(h.creator) creator, max(case when h.voided = 1 then 1 else 0 end) voided, "
			        + "max(h.void_reason) vreason, max(h.date_voided) dvoided, max(h.voided_by) vby "
			        + "from patient_handover h" + where + " group by coalesce(h.batch_uuid, h.uuid) "
			        + "order by min(h.date_created) desc limit " + max + " offset " + first + ") g order by g.d desc";
		} else {
			Table t = TABLES.get(type);
			String items = t.itemTable == null ? "h.report_values" : "(select count(*) from " + t.itemTable + " i where i."
			        + t.itemFk + " = h." + t.pk + ")";
			sql = "select h.uuid, h."
			        + t.date
			        + ", (select l.name from location l where l.location_id = h.location_id), "
			        + "cast(null as char), h.shift, "
			        + t.status
			        + ", "
			        + items
			        + ", "
			        + userName("h.creator")
			        + ", "
			        + (t.provider ? "h.receiving_provider_id, " + providerName("h.receiving_provider_id")
			                : "cast(null as signed), cast(null as char)") + ", " + t.detail
			        + ", h.voided, h.void_reason, h.date_voided, " + userName("h.voided_by") + " from " + t.table + " h"
			        + where + " order by h." + t.date + " desc, h." + t.pk + " desc limit " + max + " offset " + first;
		}
		SQLQuery query = session().createSQLQuery(sql);
		bind(query, params);
		List<AdminRecord> out = new ArrayList<AdminRecord>();
		for (Object[] row : (List<Object[]>) query.list())
			out.add(record(type, row));
		return out;
	}
	
	/** Builds a record from a row of {@link #rows}. */
	static AdminRecord record(String type, Object[] row) {
		AdminRecord r = new AdminRecord();
		r.type = type;
		r.key = (String) row[0];
		r.date = (Date) row[1];
		r.location = (String) row[2];
		if (row[3] != null && !row[3].equals(row[2]))
			r.location = (r.location == null ? "" : r.location) + " → " + row[3];
		r.shift = (String) row[4];
		r.status = row[5] == null ? null : String.valueOf(row[5]);
		if ("FLASH".equals(type)) {
			FlashReport f = new FlashReport();
			f.setReportValues(row[6] == null ? null : String.valueOf(row[6]));
			r.items = f.getValues().size();
		} else
			r.items = row[6] == null ? 0 : ((Number) row[6]).intValue();
		r.createdBy = (String) row[7];
		r.receiverId = row[8] == null ? null : ((Number) row[8]).intValue();
		r.receiver = (String) row[9];
		r.detail = row[10] == null ? null : String.valueOf(row[10]);
		r.voided = flag(row[11]);
		r.voidReason = (String) row[12];
		r.dateVoided = (Date) row[13];
		r.voidedBy = (String) row[14];
		r.reference = reference(type, r.key);
		return r;
	}
	
	/** The reference people see, from the record's uuid (patient: its batch uuid). */
	static String reference(String type, String uuid) {
		String prefix = "PATIENT".equals(type) ? "HX-" : "PHARMACY".equals(type) ? "PH-" : "TROLLEY".equals(type) ? "ET-"
		        : "EQUIPMENT".equals(type) ? "EQ-" : "LABORATORY".equals(type) ? "LAB-" : "FR-";
		return prefix + shortUuid(uuid);
	}
	
	static boolean flag(Object value) {
		if (value instanceof Boolean)
			return (Boolean) value;
		if (value instanceof Number)
			return ((Number) value).intValue() != 0;
		if (value instanceof byte[])
			return ((byte[]) value).length > 0 && ((byte[]) value)[0] != 0;
		return value != null && ("1".equals(value.toString()) || "true".equalsIgnoreCase(value.toString()));
	}
	
	@SuppressWarnings("unchecked")
	public List<PatientHandover> patientRows(String key) {
		return session()
		        .createQuery(
		            "from PatientHandover h where h.batchUuid = :key or (h.batchUuid is null and h.uuid = :key) order by h.id")
		        .setParameter("key", key).list();
	}
	
	/** The record behind a type and key (a patient handover batch: its first row), or null. */
	public Object load(String type, String key) {
		if ("PATIENT".equals(type)) {
			List<PatientHandover> rows = patientRows(key);
			return rows.isEmpty() ? null : rows.get(0);
		}
		return session().createQuery("from " + entity(type) + " h where h.uuid = :key").setParameter("key", key)
		        .uniqueResult();
	}
	
	static String shortUuid(String uuid) {
		return uuid == null ? "PENDING" : uuid.replace("-", "").substring(0, Math.min(8, uuid.replace("-", "").length()))
		        .toUpperCase();
	}
	
	/** Per type: {active, pending, voided}, all in one query. */
	@SuppressWarnings("unchecked")
	public Map<String, long[]> counts() {
		String batch = "coalesce(h.batch_uuid, h.uuid)";
		StringBuilder sql = new StringBuilder("select 'PATIENT', count(distinct case when h.voided = 0 then " + batch
		        + " end), count(distinct case when h.voided = 0 and h.cancelled = 0 and h.acknowledged = 0 then " + batch
		        + " end), count(distinct case when h.voided = 1 then " + batch + " end) from patient_handover h");
		for (Map.Entry<String, Table> e : TABLES.entrySet()) {
			String pending = statusCondition(e.getKey(), "PENDING");
			sql.append(" union all select '")
			        .append(e.getKey())
			        .append("', coalesce(sum(case when h.voided = 0 then 1 else 0 end), 0), ")
			        .append(
			            pending == null ? "0" : "coalesce(sum(case when h.voided = 0 and " + pending
			                    + " then 1 else 0 end), 0)")
			        .append(", coalesce(sum(case when h.voided = 1 then 1 else 0 end), 0) from ").append(e.getValue().table)
			        .append(" h");
		}
		Map<String, long[]> counts = new LinkedHashMap<String, long[]>();
		for (String type : TYPES)
			counts.put(type, new long[3]);
		for (Object[] row : (List<Object[]>) session().createSQLQuery(sql.toString()).list())
			counts.put(String.valueOf(row[0]), new long[] { ((Number) row[1]).longValue(), ((Number) row[2]).longValue(),
			        ((Number) row[3]).longValue() });
		return counts;
	}
	
	public void save(Object entity) {
		session().saveOrUpdate(entity);
	}
	
	/**
	 * Removes a voided record for good, with its items, tasks and team; flash reports that pointed
	 * at a removed patient batch are kept but no longer attached. Returns the rows removed.
	 */
	public int purge(String type, String key) {
		List<Object> rows = new ArrayList<Object>();
		List<String> teamKeys = new ArrayList<String>();
		teamKeys.add(key);
		if ("PATIENT".equals(type)) {
			for (PatientHandover h : patientRows(key)) {
				if (!Boolean.TRUE.equals(h.getVoided()))
					throw new IllegalStateException("Void the handover before removing it permanently.");
				rows.add(h);
				teamKeys.add(h.getUuid());
			}
			if (!rows.isEmpty()) {
				teamKeys.add(((PatientHandover) rows.get(0)).getTransactionReference());
				session().createQuery("delete from EmergencyTrolleyItem i where i.batchUuid = :key")
				        .setParameter("key", key).executeUpdate();
				session().createQuery("update FlashReport f set f.batchUuid = null where f.batchUuid = :key")
				        .setParameter("key", key).executeUpdate();
			}
		} else {
			Object row = load(type, key);
			if (row == null)
				return 0;
			if (!Boolean.TRUE.equals(((BaseOpenmrsData) row).getVoided()))
				throw new IllegalStateException("Void the record before removing it permanently.");
			rows.add(row);
			if (row instanceof EmergencyTrolleyHandover)
				teamKeys.add(((EmergencyTrolleyHandover) row).getTransactionReference());
		}
		if (!"FLASH".equals(type))
			session()
			        .createQuery(
			            "delete from HandoverTeamMember m where m.handoverType = :type and m.transactionKey in (:keys)")
			        .setParameter("type", type).setParameterList("keys", teamKeys).executeUpdate();
		for (Object row : rows)
			session().delete(row);
		return rows.size();
	}
	
	/**
	 * Unsent drafts, newest change first: uuid, user, location, care setting, started, changed,
	 * size in bytes.
	 */
	@SuppressWarnings("unchecked")
	public List<Map<String, Object>> drafts() {
		List<Object[]> rows = session().createSQLQuery(
		    "select d.uuid, " + userName("d.user_id")
		            + ", (select l.name from location l where l.location_id = d.location_id), "
		            + "d.care_setting, d.date_created, coalesce(d.date_changed, d.date_created), length(d.draft_data) "
		            + "from patient_handover_draft d order by coalesce(d.date_changed, d.date_created) desc").list();
		List<Map<String, Object>> out = new ArrayList<Map<String, Object>>();
		for (Object[] r : rows) {
			Map<String, Object> m = new LinkedHashMap<String, Object>();
			m.put("uuid", r[0]);
			m.put("user", r[1]);
			m.put("location", r[2]);
			m.put("careSetting", r[3]);
			m.put("dateCreated", r[4]);
			m.put("dateChanged", r[5]);
			m.put("sizeKb", r[6] == null ? 0 : Math.max(1, Math.round(((Number) r[6]).longValue() / 1024.0)));
			out.add(m);
		}
		return out;
	}
	
	public PatientHandoverDraft draft(String uuid) {
		return (PatientHandoverDraft) session().createQuery("from PatientHandoverDraft d where d.uuid = :uuid")
		        .setParameter("uuid", uuid).uniqueResult();
	}
	
	public void delete(Object entity) {
		session().delete(entity);
	}
	
	public int deleteDraftsOlderThan(Date cutoff) {
		return session()
		        .createQuery("delete from PatientHandoverDraft d where coalesce(d.dateChanged, d.dateCreated) < :cutoff")
		        .setTimestamp("cutoff", cutoff).executeUpdate();
	}
	
	/**
	 * Audit events, newest first, optionally of one type and from a date: {one page as rows,
	 * total}.
	 */
	@SuppressWarnings("unchecked")
	public Object[] auditEvents(String eventType, Date from, Date to, int first, int max) {
		StringBuilder where = new StringBuilder();
		Map<String, Object> params = new LinkedHashMap<String, Object>();
		if (eventType != null) {
			where.append(" and e.event_type = :type");
			params.put("type", eventType);
		}
		if (from != null) {
			where.append(" and e.event_date >= :from");
			params.put("from", from);
		}
		if (to != null) {
			where.append(" and e.event_date < :to");
			params.put("to", to);
		}
		String w = where.length() == 0 ? "" : " where " + where.substring(5);
		SQLQuery count = session().createSQLQuery("select count(*) from patient_handover_audit_event e" + w);
		bind(count, params);
		SQLQuery list = session().createSQLQuery(
		    "select e.event_date, e.event_type, " + userName("e.user_id") + ", (select l.name from location l "
		            + "where l.location_id = e.location_id), coalesce(e.batch_key, e.handover_uuid), e.successful, "
		            + "e.details from patient_handover_audit_event e" + w
		            + " order by e.event_date desc, e.patient_handover_audit_event_id desc limit " + max + " offset "
		            + first);
		bind(list, params);
		List<Map<String, Object>> events = new ArrayList<Map<String, Object>>();
		for (Object[] r : (List<Object[]>) list.list()) {
			Map<String, Object> m = new LinkedHashMap<String, Object>();
			m.put("eventDate", r[0]);
			m.put("eventType", r[1]);
			m.put("user", r[2]);
			m.put("location", r[3]);
			m.put("record", r[4]);
			m.put("successful", flag(r[5]));
			m.put("details", r[6]);
			events.add(m);
		}
		return new Object[] { events, ((Number) count.uniqueResult()).intValue() };
	}
	
	@SuppressWarnings("unchecked")
	public List<String> auditEventTypes() {
		return session().createSQLQuery(
		    "select distinct e.event_type from patient_handover_audit_event e order by e.event_type").list();
	}
	
	/** Whether a table can be read (e.g. the laboratory module's lab code table). */
	public boolean tableReadable(String table) {
		try {
			session().createSQLQuery("select 1 from " + table + " where 1 = 0").list();
			return true;
		}
		catch (RuntimeException e) {
			return false;
		}
	}
	
	public long countDraftsOlderThan(Date cutoff) {
		Object value = session()
		        .createQuery(
		            "select count(d.id) from PatientHandoverDraft d where coalesce(d.dateChanged, d.dateCreated) < :cutoff")
		        .setTimestamp("cutoff", cutoff).uniqueResult();
		return value == null ? 0 : ((Number) value).longValue();
	}
}

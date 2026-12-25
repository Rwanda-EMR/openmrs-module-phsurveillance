package org.openmrs.module.phsurveillance.api.impl;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.HashMap;
import java.util.Locale;
import java.util.Collection;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.openmrs.Concept;
import org.openmrs.ConceptName;
import org.openmrs.ConceptNumeric;
import org.openmrs.Location;
import org.openmrs.Obs;
import org.openmrs.Person;
import org.openmrs.Patient;
import org.openmrs.User;
import org.openmrs.api.context.Context;
import org.openmrs.api.APIException;
import org.openmrs.api.impl.BaseOpenmrsService;
import org.openmrs.module.phsurveillance.api.PatienthandoverService;
import org.openmrs.module.phsurveillance.api.dao.PatienthandoverDao;
import org.openmrs.module.phsurveillance.domain.PatientHandover;
import org.openmrs.module.phsurveillance.domain.PharmacyHandover;
import org.openmrs.module.phsurveillance.domain.EmergencyTrolleyItem;
import org.openmrs.module.phsurveillance.domain.EmergencyTrolleyCatalogItem;
import org.openmrs.module.phsurveillance.domain.EmergencyTrolleyHandover;
import org.openmrs.module.phsurveillance.domain.EmergencyTrolleyHandoverItem;
import org.openmrs.module.phsurveillance.domain.EmergencyTrolleyImport;
import org.openmrs.module.phsurveillance.domain.EmergencyTrolleyUnit;
import org.openmrs.module.phsurveillance.domain.PatientHandoverAuditEvent;
import org.openmrs.module.phsurveillance.domain.HandoverTeamMember;
import org.openmrs.module.phsurveillance.domain.EquipmentItem;
import org.openmrs.module.phsurveillance.domain.EquipmentHandover;
import org.openmrs.module.phsurveillance.domain.LaboratoryHandover;
import org.openmrs.module.phsurveillance.domain.PendingLaboratoryPatient;
import org.openmrs.module.phsurveillance.domain.PatientHandoverDraft;
import org.openmrs.module.phsurveillance.sbar.SbarSuggestionBuilder;
import org.springframework.transaction.annotation.Transactional;

public class PatienthandoverServiceImpl extends BaseOpenmrsService implements PatienthandoverService {
	
	static final String STATUS_PENDING = "PENDING";
	
	static final String STATUS_RECEIVED = "RECEIVED";
	
	static final String ROLE_OUTGOING = "OUTGOING";
	
	static final String ROLE_RECEIVING = "RECEIVING";
	
	private PatienthandoverDao dao;
	
	/**
	 * Injected in moduleApplicationContext.xml
	 */
	public void setDao(PatienthandoverDao dao) {
		this.dao = dao;
	}
	
	@Override
	@Transactional
	public HandoverTeamMember saveHandoverTeamMember(HandoverTeamMember member) {
		return dao.saveHandoverTeamMember(member);
	}
	
	@Override
	@Transactional(readOnly = true)
	public List<HandoverTeamMember> getHandoverTeam(String type, String key) {
		return dao.getHandoverTeam(type, key);
	}
	
	@Override
	@Transactional(readOnly = true)
	public Map<String, List<HandoverTeamMember>> getHandoverTeams(String type, Collection<String> keys) {
		Map<String, List<HandoverTeamMember>> teams = new LinkedHashMap<String, List<HandoverTeamMember>>();
		if (keys == null || keys.isEmpty())
			return teams;
		for (String key : keys)
			teams.put(key, new ArrayList<HandoverTeamMember>());
		for (HandoverTeamMember member : dao.getHandoverTeams(type, new ArrayList<String>(teams.keySet()))) {
			List<HandoverTeamMember> team = teams.get(member.getTransactionKey());
			if (team != null)
				team.add(member);
		}
		return teams;
	}
	
	@Override
	@Transactional
	public boolean signHandoverTeamMember(HandoverTeamMember member) {
		if (member == null || member.getId() == null)
			throw new APIException("Only a saved handover team member can sign.");
		// Locking read: returns the latest committed state of every member and blocks concurrent signers of this team.
		List<Object[]> rows = dao.lockHandoverTeam(member.getHandoverType(), member.getTransactionKey());
		boolean found = false, outgoingSeen = false, receivingSeen = false, outgoingDone = true, receivingDone = true;
		for (Object[] row : rows) {
			Integer id = ((Number) row[0]).intValue();
			String role = (String) row[1];
			boolean signed = truthy(row[2]);
			if (id.equals(member.getId())) {
				if (signed)
					throw new APIException("This handover signature has already been recorded.");
				found = true;
				signed = true;
			}
			if (ROLE_OUTGOING.equals(role)) {
				outgoingSeen = true;
				outgoingDone &= signed;
			} else if (ROLE_RECEIVING.equals(role)) {
				receivingSeen = true;
				receivingDone &= signed;
			}
		}
		if (!found)
			throw new APIException("This handover team assignment is no longer active.");
		User user = Context.getAuthenticatedUser();
		Date now = new Date();
		member.setSigned(true);
		member.setSignedBy(user);
		member.setDateSigned(now);
		member.setChangedBy(user);
		member.setDateChanged(now);
		dao.saveHandoverTeamMember(member);
		return outgoingSeen && receivingSeen && outgoingDone && receivingDone;
	}
	
	private static boolean truthy(Object value) {
		if (value instanceof Boolean)
			return (Boolean) value;
		return value instanceof Number && ((Number) value).intValue() != 0;
	}
	
	private void saveTeam(List<HandoverTeamMember> team) {
		if (team != null)
			for (HandoverTeamMember member : team)
				dao.saveHandoverTeamMember(member);
	}
	
	@Override
	@Transactional
	public PatientHandoverAuditEvent saveAuditEvent(PatientHandoverAuditEvent event) throws APIException {
		return dao.saveAuditEvent(event);
	}
	
	@Override
	@Transactional(readOnly = true)
	public List<PatientHandoverAuditEvent> getAuditEventsByLocationAndDateRange(Location location, Date fromDate, Date toDate)
	        throws APIException {
		return dao.getAuditEventsByLocationAndDateRange(location, fromDate, toDate);
	}
	
	@Override
	@Transactional(readOnly = true)
	public PatientHandover getPatientHandoverByUuid(String uuid) throws APIException {
		return dao.getPatientHandoverByUuid(uuid);
	}
	
	@Override
	@Transactional
	public PatientHandover savePatientHandover(PatientHandover handover) throws APIException {
		return dao.savePatientHandover(handover);
	}
	
	@Override
	@Transactional
	public List<PatientHandover> savePatientHandovers(List<PatientHandover> handovers) throws APIException {
		return dao.savePatientHandovers(handovers);
	}
	
	@Override
	@Transactional
	public List<PatientHandover> savePatientHandovers(List<PatientHandover> handovers,
	        List<EmergencyTrolleyItem> trolleyItems) throws APIException {
		for (PatientHandover handover : handovers)
			dao.savePatientHandover(handover);
		for (EmergencyTrolleyItem item : trolleyItems)
			dao.saveTrolleyItem(item);
		return handovers;
	}
	
	@Override
	@Transactional(readOnly = true)
	public List<EmergencyTrolleyItem> getTrolleyItemsByBatchUuid(String batchUuid) throws APIException {
		return dao.getTrolleyItemsByBatchUuid(batchUuid);
	}
	
	@Override
	@Transactional(readOnly = true)
	public List<PatientHandover> getHandoversByBatchUuid(String batchUuid) throws APIException {
		return dao.getHandoversByBatchUuid(batchUuid);
	}
	
	@Override
	@Transactional(readOnly = true)
	public List<PatientHandover> getPatientHandoversByPatient(Patient patient) throws APIException {
		return dao.getPatientHandoversByPatient(patient);
	}
	
	// ------------------------------------------------------------------ administration
	
	private org.openmrs.module.phsurveillance.api.dao.AdminDao adminDao() {
		return Context.getRegisteredComponent("phsurveillance.AdminDao",
		    org.openmrs.module.phsurveillance.api.dao.AdminDao.class);
	}
	
	@Override
	@Transactional(readOnly = true)
	public Map<String, long[]> getAdminCounts() {
		return adminDao().counts();
	}
	
	@Override
	@Transactional(readOnly = true)
	public Object[] getAdminRecords(org.openmrs.module.phsurveillance.admin.AdminQuery query) {
		return adminDao().findRecords(query);
	}
	
	@Override
	@Transactional(readOnly = true)
	public org.openmrs.module.phsurveillance.admin.AdminRecord getAdminRecord(String type, String key) {
		return adminDao().describe(type, key);
	}
	
	@Override
	@Transactional(readOnly = true)
	public List<Object> getAdminRows(String type, String key) {
		if (type == null || key == null || key.trim().isEmpty())
			return new ArrayList<Object>();
		try {
			return adminRows(type, key.startsWith("single:") ? key.substring(7) : key);
		}
		catch (APIException notFound) {
			return new ArrayList<Object>();
		}
	}
	
	/** The rows behind a record: all rows of a patient batch, else the one record. */
	private List<Object> adminRows(String type, String key) {
		List<Object> rows = new ArrayList<Object>();
		if ("PATIENT".equals(type))
			rows.addAll(adminDao().patientRows(key));
		else {
			Object row = adminDao().load(type, key);
			if (row != null)
				rows.add(row);
		}
		if (rows.isEmpty())
			throw new APIException("Record not found.");
		return rows;
	}
	
	private void adminAudit(String eventType, String type, String key, String details) {
		PatientHandoverAuditEvent event = new PatientHandoverAuditEvent();
		event.setUuid(java.util.UUID.randomUUID().toString());
		event.setEventType(eventType);
		event.setBatchKey(type + ":" + key);
		event.setUser(Context.getAuthenticatedUser());
		event.setLocation(Context.getUserContext() == null ? null : Context.getUserContext().getLocation());
		event.setEventDate(new Date());
		event.setSuccessful(true);
		event.setDetails(details == null ? null : details.substring(0, Math.min(1000, details.length())));
		dao.saveAuditEvent(event);
	}
	
	@Override
	@Transactional
	public void updateAdminRecord(String type, String key, String shift, Integer receivingProviderId, String status,
	        String reason) {
		if (reason == null || reason.trim().isEmpty())
			throw new APIException("Give a reason for the change.");
		org.openmrs.Provider provider = null;
		if (receivingProviderId != null) {
			provider = Context.getProviderService().getProvider(receivingProviderId);
			if (provider == null)
				throw new APIException("Receiving provider not found.");
		}
		if (status != null && !Arrays.asList("PENDING", "RECEIVED", "CANCELLED").contains(status))
			throw new APIException("Unknown status " + status);
		org.openmrs.User me = Context.getAuthenticatedUser();
		Date now = new Date();
		StringBuilder changes = new StringBuilder();
		for (Object row : adminRows(type, key)) {
			if (row instanceof PatientHandover) {
				PatientHandover h = (PatientHandover) row;
				if (shift != null && !shift.equals(h.getShift()))
					h.setShift(shift);
				if (provider != null)
					h.setReceivingProvider(provider);
				if (status != null) {
					h.setCancelled("CANCELLED".equals(status));
					h.setAcknowledged("RECEIVED".equals(status));
					if ("CANCELLED".equals(status) && h.getDateCancelled() == null) {
						h.setDateCancelled(now);
						h.setCancelledBy(me);
						h.setCancellationReason(reason);
					}
					if ("RECEIVED".equals(status) && h.getDateAcknowledged() == null) {
						h.setDateAcknowledged(now);
						h.setAcknowledgedBy(me);
					}
					if ("PENDING".equals(status)) {
						h.setDateCancelled(null);
						h.setCancelledBy(null);
						h.setCancellationReason(null);
						h.setDateAcknowledged(null);
						h.setAcknowledgedBy(null);
					}
				}
			} else if (row instanceof PharmacyHandover) {
				PharmacyHandover h = (PharmacyHandover) row;
				if (shift != null)
					h.setShift(shift);
				if (provider != null)
					h.setReceivingProvider(provider);
				if (status != null) {
					h.setAcknowledged("RECEIVED".equals(status));
					h.setDateAcknowledged("RECEIVED".equals(status) ? (h.getDateAcknowledged() == null ? now : h
					        .getDateAcknowledged()) : null);
					h.setAcknowledgedBy("RECEIVED".equals(status) ? (h.getAcknowledgedBy() == null ? me : h
					        .getAcknowledgedBy()) : null);
					h.setDateCancelled("CANCELLED".equals(status) ? now : null);
					h.setCancelledBy("CANCELLED".equals(status) ? me : null);
					h.setCancellationReason("CANCELLED".equals(status) ? reason : null);
				}
			} else if (row instanceof EmergencyTrolleyHandover) {
				EmergencyTrolleyHandover h = (EmergencyTrolleyHandover) row;
				if (shift != null)
					h.setShift(shift);
				if (provider != null)
					h.setReceivingProvider(provider);
				if (status != null) {
					h.setStatus(status);
					h.setDateReceived("RECEIVED".equals(status) ? (h.getDateReceived() == null ? now : h.getDateReceived())
					        : null);
					h.setReceivedBy("RECEIVED".equals(status) ? (h.getReceivedBy() == null ? me : h.getReceivedBy()) : null);
					h.setDateCancelled("CANCELLED".equals(status) ? now : null);
					h.setCancelledBy("CANCELLED".equals(status) ? me : null);
					h.setCancellationReason("CANCELLED".equals(status) ? reason : null);
				}
			} else if (row instanceof EquipmentHandover) {
				EquipmentHandover h = (EquipmentHandover) row;
				if (shift != null)
					h.setShift(shift);
				if (status != null) {
					h.setStatus(status);
					h.setDateReceived("RECEIVED".equals(status) ? (h.getDateReceived() == null ? now : h.getDateReceived())
					        : null);
					h.setReceivedBy("RECEIVED".equals(status) ? (h.getReceivedBy() == null ? me : h.getReceivedBy()) : null);
				}
			} else if (row instanceof LaboratoryHandover) {
				LaboratoryHandover h = (LaboratoryHandover) row;
				if (shift != null)
					h.setShift(shift);
				if (status != null) {
					h.setStatus(status);
					h.setDateReceived("RECEIVED".equals(status) ? (h.getDateReceived() == null ? now : h.getDateReceived())
					        : null);
					h.setReceivedBy("RECEIVED".equals(status) ? (h.getReceivedBy() == null ? me : h.getReceivedBy()) : null);
				}
			} else if (row instanceof org.openmrs.module.phsurveillance.domain.FlashReport) {
				org.openmrs.module.phsurveillance.domain.FlashReport f = (org.openmrs.module.phsurveillance.domain.FlashReport) row;
				if (shift != null)
					f.setShift(shift);
			}
			org.openmrs.BaseOpenmrsData data = (org.openmrs.BaseOpenmrsData) row;
			data.setChangedBy(me);
			data.setDateChanged(now);
			adminDao().save(row);
		}
		if (shift != null)
			changes.append("shift=").append(shift).append("; ");
		if (provider != null)
			changes.append("receiver=").append(provider.getName() != null ? provider.getName() : provider.getProviderId())
			        .append("; ");
		if (status != null)
			changes.append("status=").append(status).append("; ");
		adminAudit("ADMIN_EDIT", type, key, changes + "reason: " + reason.trim());
	}
	
	@Override
	@Transactional
	public void voidAdminRecord(String type, String key, String reason) {
		if (reason == null || reason.trim().isEmpty())
			throw new APIException("Give a reason for voiding.");
		org.openmrs.User me = Context.getAuthenticatedUser();
		Date now = new Date();
		for (Object row : adminRows(type, key)) {
			org.openmrs.BaseOpenmrsData data = (org.openmrs.BaseOpenmrsData) row;
			data.setVoided(true);
			data.setVoidedBy(me);
			data.setDateVoided(now);
			data.setVoidReason(reason.trim().substring(0, Math.min(255, reason.trim().length())));
			adminDao().save(row);
		}
		adminAudit("ADMIN_VOID", type, key, "reason: " + reason.trim());
	}
	
	@Override
	@Transactional
	public void restoreAdminRecord(String type, String key) {
		for (Object row : adminRows(type, key)) {
			org.openmrs.BaseOpenmrsData data = (org.openmrs.BaseOpenmrsData) row;
			data.setVoided(false);
			data.setVoidedBy(null);
			data.setDateVoided(null);
			data.setVoidReason(null);
			adminDao().save(row);
		}
		adminAudit("ADMIN_RESTORE", type, key, null);
	}
	
	@Override
	@Transactional
	public int purgeAdminRecord(String type, String key) {
		org.openmrs.module.phsurveillance.admin.AdminRecord record = adminDao().describe(type, key);
		int removed;
		try {
			removed = adminDao().purge(type, key);
		}
		catch (IllegalStateException e) {
			throw new APIException(e.getMessage());
		}
		adminAudit("ADMIN_PURGE", type, key, record == null ? null : record.reference + ", " + record.items
		        + " item(s), voided because: " + record.voidReason);
		return removed;
	}
	
	@Override
	@Transactional(readOnly = true)
	public List<Map<String, Object>> getAllHandoverDrafts() {
		return adminDao().drafts();
	}
	
	@Override
	@Transactional
	public void deleteHandoverDraft(String uuid) {
		org.openmrs.module.phsurveillance.domain.PatientHandoverDraft draft = adminDao().draft(uuid);
		if (draft != null) {
			adminDao().delete(draft);
			adminAudit("ADMIN_DRAFT_DELETE", "DRAFT", uuid, "user "
			        + (draft.getUser() == null ? "?" : draft.getUser().getUsername()));
		}
	}
	
	@Override
	@Transactional
	public int deleteHandoverDraftsOlderThan(Date cutoff) {
		int removed = adminDao().deleteDraftsOlderThan(cutoff);
		adminAudit("ADMIN_DRAFT_DELETE", "DRAFT", "older-than", removed + " draft(s) older than " + cutoff);
		return removed;
	}
	
	@Override
	@Transactional(readOnly = true)
	public long countHandoverDraftsOlderThan(Date cutoff) {
		return adminDao().countDraftsOlderThan(cutoff);
	}
	
	@Override
	@Transactional(readOnly = true)
	public Object[] getAuditEvents(String eventType, Date from, Date to, int first, int max) {
		return adminDao().auditEvents(eventType, from, to, first, max);
	}
	
	@Override
	@Transactional(readOnly = true)
	public List<String> getAuditEventTypes() {
		return adminDao().auditEventTypes();
	}
	
	@Override
	@Transactional(readOnly = true)
	public boolean isTableReadable(String table) {
		return adminDao().tableReadable(table);
	}
	
	static final String GP_LAB_CATEGORIES = "laboratorymanagement.labExamCategory";
	
	@Override
	@Transactional(readOnly = true)
	public Map<Integer, Integer> getOrderedLabTests(Date since) {
		Integer orderType = org.openmrs.module.phsurveillance.lab.LabOrderSettings.orderTypeId();
		if (orderType == null)
			return new java.util.LinkedHashMap<Integer, Integer>();
		return Context.getRegisteredComponent("phsurveillance.LabReportDao",
		    org.openmrs.module.phsurveillance.api.dao.LabReportDao.class).getOrderedTests(orderType, since);
	}
	
	@Override
	@Transactional(readOnly = true)
	public org.openmrs.module.phsurveillance.lab.LabReportData getLabReportData(Date from, Date to, List<Integer> locationIds) {
		org.openmrs.module.phsurveillance.lab.LabReportData data = new org.openmrs.module.phsurveillance.lab.LabReportData();
		Integer orderType = org.openmrs.module.phsurveillance.lab.LabOrderSettings.orderTypeId();
		if (orderType == null) {
			log.warn("Lab reports: no laboratory order type is configured");
			return data;
		}
		org.openmrs.module.phsurveillance.api.dao.LabReportDao labDao = Context.getRegisteredComponent(
		    "phsurveillance.LabReportDao", org.openmrs.module.phsurveillance.api.dao.LabReportDao.class);
		Map<Integer, org.openmrs.module.phsurveillance.lab.LabReportData.Order> orders = labDao.getOrders(orderType,
		    locationIds, from, to);
		labDao.addLabCodeAssignments(orders);
		labDao.addSpecimenCollections(orders, org.openmrs.module.phsurveillance.lab.LabOrderSettings.linkingConceptIds(),
		    org.openmrs.module.phsurveillance.lab.LabOrderSettings.labIdConceptId(),
		    org.openmrs.module.phsurveillance.lab.LabOrderSettings.receivedDateConceptId());
		labDao.addResults(orders, org.openmrs.module.phsurveillance.lab.LabOrderSettings.nonResultConceptIds());
		data.orders.addAll(orders.values());
		
		java.util.Set<Integer> concepts = new java.util.HashSet<Integer>();
		java.util.Set<Integer> answers = new java.util.HashSet<Integer>();
		java.util.Set<Integer> numericConcepts = new java.util.HashSet<Integer>();
		java.util.Set<Integer> patientIds = new java.util.LinkedHashSet<Integer>();
		java.util.Set<Integer> users = new java.util.HashSet<Integer>();
		java.util.Set<Integer> wards = new java.util.HashSet<Integer>();
		for (org.openmrs.module.phsurveillance.lab.LabReportData.Order o : data.orders) {
			concepts.add(o.testConceptId);
			patientIds.add(o.patientId);
			wards.add(o.wardId);
			users.add(o.cancelledBy);
			users.add(o.codeGiverId);
			for (org.openmrs.module.phsurveillance.lab.LabReportData.Result r : o.results) {
				concepts.add(r.conceptId);
				users.add(r.creatorId);
				if (r.codedId != null)
					answers.add(r.codedId);
				if (r.numeric != null)
					numericConcepts.add(r.conceptId);
			}
		}
		if (!numericConcepts.isEmpty())
			data.ranges.putAll(labDao.getRanges(numericConcepts));
		
		List<Integer> departments = new ArrayList<Integer>();
		for (String id : Context.getAdministrationService().getGlobalProperty(GP_LAB_CATEGORIES, "").split(","))
			try {
				departments.add(Integer.valueOf(id.trim()));
			}
			catch (NumberFormatException ignored) {}
		Map<Integer, Integer> members = labDao.getDepartmentMembers(departments);
		concepts.addAll(departments);
		concepts.addAll(answers);
		
		// Names in bulk (a few queries) instead of loading every concept, patient and user one by one.
		Map<Integer, String[]> names = labDao.getConceptNames(concepts, Context.getLocale().toString());
		for (Map.Entry<Integer, String[]> name : names.entrySet()) {
			String display = name.getValue()[0] != null ? name.getValue()[0] : name.getValue()[1];
			if (display != null)
				data.conceptNames.put(name.getKey(), display);
			if (answers.contains(name.getKey())) {
				String english = name.getValue()[1] != null ? name.getValue()[1] : display;
				data.answerKeys.put(name.getKey(), english == null ? "" : english.toUpperCase(Locale.ENGLISH));
			}
		}
		for (Map.Entry<Integer, Integer> member : members.entrySet()) {
			String department = data.conceptNames.get(member.getValue());
			if (department != null)
				data.departments.put(member.getKey(), department);
		}
		for (Integer id : wards) {
			Location location = id == null ? null : Context.getLocationService().getLocation(id);
			if (location != null)
				data.wardNames.put(id, location.getName());
		}
		data.patients.putAll(labDao.getPatientLabels(patientIds));
		data.userNames.putAll(labDao.getUserNames(users));
		return data;
	}
	
	@Override
	@Transactional(readOnly = true)
	public org.openmrs.module.phsurveillance.domain.FlashReport getFlashReport(Location location, Date reportDate,
	        String shift) {
		if (location == null || reportDate == null || shift == null)
			return null;
		return dao.getFlashReport(location, reportDate, shift);
	}
	
	@Override
	@Transactional(readOnly = true)
	public org.openmrs.module.phsurveillance.domain.FlashReport getLatestFlashReport(Location location) {
		return location == null ? null : dao.getLatestFlashReport(location);
	}
	
	@Override
	@Transactional(readOnly = true)
	public org.openmrs.module.phsurveillance.domain.FlashReport getFlashReportByBatch(String batchUuid) {
		return batchUuid == null || batchUuid.trim().isEmpty() ? null : dao.getFlashReportByBatch(batchUuid);
	}
	
	@Override
	@Transactional(readOnly = true)
	public List<org.openmrs.module.phsurveillance.domain.FlashReport> getFlashReports(Date reportDate) {
		return dao.getFlashReports(reportDate);
	}
	
	@Override
	@Transactional
	public org.openmrs.module.phsurveillance.domain.FlashReport saveFlashReport(
	        org.openmrs.module.phsurveillance.domain.FlashReport report) {
		return dao.saveFlashReport(report);
	}
	
	@Override
	@Transactional(readOnly = true)
	public PatientHandoverDraft getPatientHandoverDraft(User user, Location location, String careSetting) {
		if (user == null || location == null || careSetting == null)
			return null;
		return dao.getPatientHandoverDraft(user, location, careSetting);
	}
	
	@Override
	@Transactional
	public PatientHandoverDraft savePatientHandoverDraft(PatientHandoverDraft draft) {
		return dao.savePatientHandoverDraft(draft);
	}
	
	@Override
	@Transactional
	public void deletePatientHandoverDraft(User user, Location location, String careSetting) {
		PatientHandoverDraft draft = getPatientHandoverDraft(user, location, careSetting);
		if (draft != null)
			dao.deletePatientHandoverDraft(draft);
	}
	
	static final String GP_SBAR_PREFILL = "phsurveillance.sbar.prefillEnabled";
	
	/**
	 * 0 (default) = use the latest saved value of each concept whatever its age; N = only values
	 * from the last N days.
	 */
	static final String GP_SBAR_MAX_AGE = "phsurveillance.sbar.maxAgeDays";
	
	private static final org.apache.commons.logging.Log log = org.apache.commons.logging.LogFactory
	        .getLog(PatienthandoverServiceImpl.class);
	
	/** Previous handovers older than this are not offered as SBAR text. */
	static final int PREVIOUS_HANDOVER_DAYS = 30;
	
	@Override
	@Transactional(readOnly = true)
	public Map<Integer, Map<String, SbarSuggestionBuilder.Suggestion>> getSbarSuggestions(List<Patient> patients) {
		return getSbarSuggestions(patients, null);
	}
	
	@Override
	@Transactional(readOnly = true)
	public Map<Integer, Map<String, SbarSuggestionBuilder.Suggestion>> getSbarSuggestions(List<Patient> patients,
	        java.util.Collection<Integer> anyTimePatientIds) {
		Map<Integer, Map<String, SbarSuggestionBuilder.Suggestion>> none = new HashMap<Integer, Map<String, SbarSuggestionBuilder.Suggestion>>();
		if (patients == null || patients.isEmpty())
			return none;
		String enabled = Context.getAdministrationService().getGlobalProperty(GP_SBAR_PREFILL, "true");
		if (!"true".equalsIgnoreCase(enabled.trim()))
			return none;
		int maxAgeDays = 0;
		try {
			maxAgeDays = Integer.parseInt(Context.getAdministrationService().getGlobalProperty(GP_SBAR_MAX_AGE, "0").trim());
		}
		catch (NumberFormatException ignored) {}
		Date since = maxAgeDays > 0 ? daysAgo(maxAgeDays) : null;
		
		List<Integer> patientIds = new ArrayList<Integer>();
		for (Patient patient : patients)
			if (patient != null && patient.getPatientId() != null)
				patientIds.add(patient.getPatientId());
		// Only values created after the current admission (start of the active visit) are used. Patients
		// without an active visit fall back to the optional maximum age.
		Map<Integer, Date> realAdmissions = admissionTimes(patientIds);
		// Patients in anyTimePatientIds use their latest values whatever the admission (only the
		// optional maximum age applies); the source then says "Recent records".
		Map<Integer, Date> admissions = new HashMap<Integer, Date>(realAdmissions);
		Map<Integer, Date> sourceAdmissions = new HashMap<Integer, Date>(realAdmissions);
		if (anyTimePatientIds != null)
			for (Integer id : anyTimePatientIds) {
				admissions.put(id, new Date(0));
				sourceAdmissions.remove(id);
			}
		
		// concept -> {field, position * 1000, alternative}. Positions are comma-separated; alternatives of
		// one position are joined with "|" and compete for a single line. ABNORMAL_LABS marks where
		// abnormal laboratory results are listed.
		Map<Concept, Object[]> mapping = new LinkedHashMap<Concept, Object[]>();
		String labField = null;
		int labOrder = 0;
		String diagnosisField = null;
		int diagnosisOrder = 0;
		for (String field : SbarSuggestionBuilder.FIELDS) {
			String configured = Context.getAdministrationService().getGlobalProperty(
			    "phsurveillance.sbar." + field + "Concepts", "");
			int position = 0;
			for (String entry : configured.split(",")) {
				if (entry.trim().isEmpty())
					continue;
				int alternative = 0;
				for (String reference : entry.split("\\|")) {
					reference = reference.trim();
					if (ABNORMAL_LABS.equalsIgnoreCase(reference)) {
						labField = field;
						labOrder = position * 1000;
						continue;
					}
					if (DIAGNOSES.equalsIgnoreCase(reference)) {
						diagnosisField = field;
						diagnosisOrder = position * 1000;
						continue;
					}
					Concept concept = resolveConcept(reference);
					if (concept == null && !reference.isEmpty())
						log.warn("SBAR pre-fill: concept '" + reference + "' configured for " + field
						        + " was not found and is ignored");
					if (concept != null && !mapping.containsKey(concept))
						mapping.put(concept, new Object[] { field, position * 1000, alternative });
					alternative++;
				}
				position++;
			}
		}
		
		Locale locale = Context.getLocale();
		List<SbarSuggestionBuilder.Observation> observations = new ArrayList<SbarSuggestionBuilder.Observation>();
		if (!mapping.isEmpty())
			for (Obs obs : dao.getLatestObs(patientIds, new ArrayList<Concept>(mapping.keySet()), since)) {
				Object[] target = mapping.get(obs.getConcept());
				if (target == null || obs.isObsGrouping()
				        || !createdAfter(obs.getDateCreated(), cutoff(admissions.get(obs.getPersonId()), since)))
					continue;
				String value;
				try {
					value = obs.getValueAsString(locale);
				}
				catch (RuntimeException e) {
					continue;
				}
				observations.add(new SbarSuggestionBuilder.Observation(obs.getPersonId(), (String) target[0],
				        (Integer) target[1], (Integer) target[2], label(obs.getConcept(), locale), value, obs
				                .getDateCreated()));
			}
		if (labField != null)
			observations.addAll(abnormalLabResults(patientIds, admissions, since, labField, labOrder, locale));
		if (diagnosisField != null)
			observations.addAll(diagnosisData(patientIds, admissions, since, mapping.keySet(), diagnosisField,
			    diagnosisOrder, locale));
		
		Map<Integer, Map<String, SbarSuggestionBuilder.PreviousText>> previous = new HashMap<Integer, Map<String, SbarSuggestionBuilder.PreviousText>>();
		for (PatientHandover h : dao.getRecentHandoversByPatients(patientIds, daysAgo(PREVIOUS_HANDOVER_DAYS))) {
			Integer patientId = h.getPatient().getPatientId();
			if (previous.containsKey(patientId))
				continue; // newest first: keep only the latest handover
			if (!createdAfter(h.getDateCreated(), cutoff(admissions.get(patientId), since)))
				continue; // a handover from before this admission is not carried forward
			Map<String, SbarSuggestionBuilder.PreviousText> fields = new HashMap<String, SbarSuggestionBuilder.PreviousText>();
			fields.put(SbarSuggestionBuilder.SITUATION,
			    new SbarSuggestionBuilder.PreviousText(h.getSituation(), h.getDateCreated()));
			fields.put(SbarSuggestionBuilder.BACKGROUND,
			    new SbarSuggestionBuilder.PreviousText(h.getBackground(), h.getDateCreated()));
			fields.put(SbarSuggestionBuilder.ASSESSMENT,
			    new SbarSuggestionBuilder.PreviousText(h.getAssessment(), h.getDateCreated()));
			fields.put(SbarSuggestionBuilder.RECOMMENDATION,
			    new SbarSuggestionBuilder.PreviousText(h.getRecommendation(), h.getDateCreated()));
			previous.put(patientId, fields);
		}
		return new SbarSuggestionBuilder().build(observations, previous, sourceAdmissions);
	}
	
	static final String GP_ADMISSION_ENCOUNTER_TYPES = "phsurveillance.sbar.admissionEncounterTypes";
	
	static final String GP_EPISODE_GAP_HOURS = "phsurveillance.sbar.episodeGapHours";
	
	/** How far back encounters are read when looking for the start of the current stretch of care. */
	static final int EPISODE_SEARCH_DAYS = 365;
	
	/**
	 * Admission time of each patient, used as the cut-off for SBAR values. See
	 * {@link #admissionAnchor(Date, Date, List, long)}. Patients with no encounters and no active
	 * visit are absent.
	 */
	private List<String> admissionEncounterTypes() {
		List<String> types = new ArrayList<String>();
		for (String uuid : Context.getAdministrationService().getGlobalProperty(GP_ADMISSION_ENCOUNTER_TYPES, "").split(","))
			if (!uuid.trim().isEmpty())
				types.add(uuid.trim());
		return types;
	}
	
	private long episodeGapMillis() {
		int gapHours = 72;
		try {
			gapHours = Integer.parseInt(Context.getAdministrationService().getGlobalProperty(GP_EPISODE_GAP_HOURS, "72")
			        .trim());
		}
		catch (NumberFormatException ignored) {}
		return Math.max(1, gapHours) * 3600L * 1000L;
	}
	
	private Map<Integer, Date> admissionTimes(List<Integer> patientIds) {
		List<String> types = admissionEncounterTypes();
		long gap = episodeGapMillis();
		Map<Integer, Date> visits = dao.getActiveVisitStarts(patientIds);
		Map<Integer, Date> admissionsByForm = dao.getLatestEncounterDatetimes(patientIds, types);
		Map<Integer, List<Date>> encounters = dao.getEncounterDatetimes(patientIds, daysAgo(EPISODE_SEARCH_DAYS));
		Map<Integer, Date> result = new HashMap<Integer, Date>();
		for (Integer patientId : patientIds) {
			Date anchor = admissionAnchor(visits.get(patientId), admissionsByForm.get(patientId), encounters.get(patientId),
			    gap);
			if (anchor != null)
				result.put(patientId, anchor);
		}
		return result;
	}
	
	/**
	 * The admission time used as the cut-off, robust against visits that are never closed: the
	 * latest of
	 * <ul>
	 * <li>the start of the active visit,</li>
	 * <li>the latest admission encounter (admission form), and</li>
	 * <li>the start of the current stretch of care: walking back from the latest encounter, the
	 * stretch ends at the first gap longer than {@code gapMillis} without encounters (the patient
	 * left and came back).</li>
	 * </ul>
	 * The time elapsed since then (today's date) plays no role: values entered after the last
	 * admission are always used, however long ago it was. Returns null only when nothing is known
	 * about the patient.
	 * 
	 * @param encountersNewestFirst encounter date-times, newest first (may be null)
	 */
	static Date admissionAnchor(Date visitStart, Date admissionEncounter, List<Date> encountersNewestFirst, long gapMillis) {
		Date episodeStart = null;
		if (encountersNewestFirst != null && !encountersNewestFirst.isEmpty()) {
			episodeStart = encountersNewestFirst.get(0);
			for (int i = 1; i < encountersNewestFirst.size(); i++) {
				Date earlier = encountersNewestFirst.get(i);
				if (episodeStart.getTime() - earlier.getTime() > gapMillis)
					break;
				episodeStart = earlier;
			}
		}
		Date anchor = null;
		for (Date candidate : new Date[] { visitStart, admissionEncounter, episodeStart })
			if (candidate != null && (anchor == null || candidate.after(anchor)))
				anchor = candidate;
		return anchor;
	}
	
	@Override
	@Transactional(readOnly = true)
	public Map<String, Boolean> getSbarTitles() {
		Map<String, Boolean> titles = new LinkedHashMap<String, Boolean>();
		Locale locale = Context.getLocale();
		for (String field : SbarSuggestionBuilder.FIELDS) {
			String configured = Context.getAdministrationService().getGlobalProperty(
			    "phsurveillance.sbar." + field + "Concepts", "");
			for (String reference : configured.split("[,|]")) {
				reference = reference.trim();
				if (reference.isEmpty() || ABNORMAL_LABS.equalsIgnoreCase(reference)
				        || DIAGNOSES.equalsIgnoreCase(reference))
					continue;
				Concept concept = resolveConcept(reference);
				if (concept != null) {
					String title = label(concept, locale);
					boolean removable = !concept.isNumeric(); // "Pulse: 68.0" must keep "Pulse"
					titles.put(title, titles.containsKey(title) ? titles.get(title) && removable : removable);
				}
			}
		}
		return titles;
	}
	
	@Override
	@Transactional(readOnly = true)
	public List<String> explainSbarSuggestions(Patient patient) {
		List<String> out = new ArrayList<String>();
		if (patient == null || patient.getPatientId() == null)
			return out;
		Integer patientId = patient.getPatientId();
		List<Integer> ids = java.util.Collections.singletonList(patientId);
		long gap = episodeGapMillis();
		Date visit = dao.getActiveVisitStarts(ids).get(patientId);
		Date form = dao.getLatestEncounterDatetimes(ids, admissionEncounterTypes()).get(patientId);
		List<Date> encounters = dao.getEncounterDatetimes(ids, daysAgo(EPISODE_SEARCH_DAYS)).get(patientId);
		Date anchor = admissionAnchor(visit, form, encounters, gap);
		int maxAgeDays = 0;
		try {
			maxAgeDays = Integer.parseInt(Context.getAdministrationService().getGlobalProperty(GP_SBAR_MAX_AGE, "0").trim());
		}
		catch (NumberFormatException ignored) {}
		Date cutoff = cutoff(anchor, maxAgeDays > 0 ? daysAgo(maxAgeDays) : null);
		
		out.add("# Admission time");
		out.add("Open visit started: " + describe(visit));
		out.add("Latest admission form: " + describe(form));
		out.add("Latest encounter: "
		        + (encounters == null || encounters.isEmpty() ? "none in the last " + EPISODE_SEARCH_DAYS + " days"
		                : describe(encounters.get(0))));
		out.add(anchor == null ? "Admission time used: none. No open visit, admission form or encounter is known, "
		        + "so nothing is filled in from records." : "Admission time used: " + describe(anchor)
		        + ". Values saved at or after this time (including those saved together with the admission) are used.");
		if (maxAgeDays > 0)
			out.add("Maximum age (phsurveillance.sbar.maxAgeDays): " + maxAgeDays + " days");
		
		Locale locale = Context.getLocale();
		for (String field : SbarSuggestionBuilder.FIELDS) {
			String property = "phsurveillance.sbar." + field + "Concepts";
			String configured = Context.getAdministrationService().getGlobalProperty(property, "");
			out.add("# " + Character.toUpperCase(field.charAt(0)) + field.substring(1));
			out.add("Setting " + property + " = " + (configured.trim().isEmpty() ? "(empty)" : configured));
			if (org.openmrs.module.phsurveillance.sbar.ConceptReferenceConverter.hasNumericIds(configured))
				out.add("Same setting with UUIDs (valid on every server): "
				        + org.openmrs.module.phsurveillance.sbar.ConceptReferenceConverter.toUuids(configured,
				            new org.openmrs.module.phsurveillance.sbar.ConceptReferenceConverter.Lookup() {
					            
					            @Override
					            public String uuidOf(int conceptId) {
						            Concept concept = Context.getConceptService().getConcept(conceptId);
						            return concept == null ? null : concept.getUuid();
					            }
				            }));
			for (String entry : configured.split(",")) {
				if (entry.trim().isEmpty())
					continue;
				String[] alternatives = entry.split("\\|");
				String prefix = alternatives.length > 1 ? "Either/or (newest wins): " : "";
				for (String reference : alternatives) {
					reference = reference.trim();
					if (ABNORMAL_LABS.equalsIgnoreCase(reference)) {
						Integer type = org.openmrs.module.phsurveillance.lab.LabOrderSettings.orderTypeId();
						out.add(prefix
						        + "ABNORMAL_LABS: "
						        + (type == null ? "not available, no laboratory order type is configured"
						                : "results of order type " + type + " outside the reference range"));
						continue;
					}
					if (DIAGNOSES.equalsIgnoreCase(reference)) {
						out.add(prefix + "DIAGNOSES: coded diagnoses and text in diagnosis fields saved after admission");
						continue;
					}
					Concept concept = resolveConcept(reference);
					if (concept == null) {
						out.add(prefix + "'" + reference + "': NOT FOUND in the concept dictionary, ignored");
						continue;
					}
					String name = label(concept, locale) + " [" + concept.getUuid() + "]";
					List<Obs> latest = dao.getLatestObs(ids, java.util.Collections.singletonList(concept), null);
					if (latest.isEmpty()) {
						out.add(prefix + name + " (" + reference + "): nothing recorded for this patient "
						        + "(entries such as '.' or '-' are ignored)");
						continue;
					}
					Obs obs = latest.get(0);
					Date created = obs.getDateCreated();
					String status;
					if (cutoff == null)
						status = "not used: no current admission";
					else if (created != null && Math.abs(created.getTime() - cutoff.getTime()) <= SAME_SAVE_TOLERANCE_MILLIS)
						status = "used (saved together with the admission)";
					else if (createdAfter(created, cutoff))
						status = "used (saved after admission)";
					else
						status = "NOT USED: saved before the admission time";
					String value;
					try {
						value = obs.getValueAsString(locale);
					}
					catch (RuntimeException e) {
						value = "?";
					}
					if (value != null && value.length() > 80)
						value = value.substring(0, 79) + "...";
					out.add(prefix + name + ": latest saved " + describe(created) + ", value '" + value + "' -> " + status);
				}
			}
		}
		return out;
	}
	
	private static String describe(Date date) {
		return date == null ? "none" : new java.text.SimpleDateFormat("dd MMM yyyy HH:mm:ss").format(date);
	}
	
	/** Marker in an SBAR concept list for the position of all other diagnosis data. */
	static final String DIAGNOSES = "DIAGNOSES";
	
	static final int MAX_DIAGNOSIS_LINES = 8;
	
	/**
	 * Diagnosis data recorded after each patient's admission time, one line per diagnosis field
	 * (its latest value; several diagnoses saved together are joined). Fields already configured
	 * explicitly are skipped so they are not shown twice.
	 */
	private List<SbarSuggestionBuilder.Observation> diagnosisData(List<Integer> patientIds, Map<Integer, Date> admissions,
	        Date since, Set<Concept> explicit, String field, int order, Locale locale) {
		List<SbarSuggestionBuilder.Observation> out = new ArrayList<SbarSuggestionBuilder.Observation>();
		Date earliest = null;
		List<Integer> admitted = new ArrayList<Integer>();
		for (Integer patientId : patientIds) {
			Date admission = admissions.get(patientId);
			if (admission == null)
				continue;
			admitted.add(patientId);
			if (earliest == null || admission.before(earliest))
				earliest = admission;
		}
		if (admitted.isEmpty())
			return out;
		// patient -> question concept -> {line position, date of the latest recording}
		Map<String, Object[]> lines = new HashMap<String, Object[]>();
		Map<Integer, Integer> counts = new HashMap<Integer, Integer>();
		for (Obs obs : dao.getDiagnosisObs(admitted, queryBound(earliest))) {
			Integer patientId = obs.getPersonId();
			if (explicit.contains(obs.getConcept()) || obs.isObsGrouping()
			        || !createdAfter(obs.getDateCreated(), cutoff(admissions.get(patientId), since)))
				continue;
			String key = patientId + "|" + obs.getConcept().getConceptId();
			Object[] line = lines.get(key);
			if (line == null) {
				int count = counts.containsKey(patientId) ? counts.get(patientId) : 0;
				if (count >= MAX_DIAGNOSIS_LINES)
					continue;
				counts.put(patientId, count + 1);
				line = new Object[] { order + count + 1, obs.getDateCreated() };
				lines.put(key, line);
			} else if (!line[1].equals(obs.getDateCreated())) {
				continue; // newest first: only the latest recording of this field (answers saved together are kept)
			}
			String value;
			try {
				value = obs.getValueAsString(locale);
			}
			catch (RuntimeException e) {
				continue;
			}
			out.add(new SbarSuggestionBuilder.Observation(patientId, field, (Integer) line[0], 0, label(obs.getConcept(),
			    locale), value, obs.getDateCreated()));
		}
		return out;
	}
	
	/** Marker in an SBAR concept list for the position of abnormal laboratory results. */
	static final String ABNORMAL_LABS = "ABNORMAL_LABS";
	
	static final int MAX_LAB_LINES = 10;
	
	/**
	 * The later of the admission time and the optional maximum-age limit. Null when the patient has
	 * no active visit: then nothing from the records is used, because every value must belong to
	 * the current admission.
	 */
	static Date cutoff(Date admission, Date since) {
		if (admission == null)
			return null;
		return since != null && since.after(admission) ? since : admission;
	}
	
	/**
	 * Values saved together with the admission count as part of it: the admission form (clinical
	 * summary, final diagnosis, investigation summary) is saved in the same second as the admission
	 * time. One second of tolerance covers database time rounding.
	 */
	static final long SAME_SAVE_TOLERANCE_MILLIS = 1000L;
	
	/** True when the value was created at or after the cut-off (the current admission), see above. */
	static boolean createdAfter(Date created, Date cutoff) {
		return cutoff != null && created != null && created.getTime() >= cutoff.getTime() - SAME_SAVE_TOLERANCE_MILLIS;
	}
	
	/** Lower bound for database queries, matching {@link #createdAfter(Date, Date)}. */
	static Date queryBound(Date cutoff) {
		return cutoff == null ? null : new Date(cutoff.getTime() - SAME_SAVE_TOLERANCE_MILLIS - 1);
	}
	
	/**
	 * Latest result of each laboratory test (results attached to orders of the configured
	 * laboratory order type) created after the patient's admission, kept only when abnormal.
	 * Patients without an active visit are skipped.
	 */
	private List<SbarSuggestionBuilder.Observation> abnormalLabResults(List<Integer> patientIds,
	        Map<Integer, Date> admissions, Date since, String field, int order, Locale locale) {
		List<SbarSuggestionBuilder.Observation> out = new ArrayList<SbarSuggestionBuilder.Observation>();
		Integer orderTypeId = org.openmrs.module.phsurveillance.lab.LabOrderSettings.orderTypeId();
		if (orderTypeId == null || admissions.isEmpty())
			return out;
		Date earliest = null;
		List<Integer> admitted = new ArrayList<Integer>();
		for (Integer patientId : patientIds) {
			Date admission = admissions.get(patientId);
			if (admission == null)
				continue;
			admitted.add(patientId);
			if (earliest == null || admission.before(earliest))
				earliest = admission;
		}
		Set<String> seen = new java.util.HashSet<String>();
		Map<Integer, Integer> lines = new HashMap<Integer, Integer>();
		for (Obs obs : dao.getLabResultObs(admitted, orderTypeId, queryBound(earliest))) {
			Integer patientId = obs.getPersonId();
			if (!seen.add(patientId + "|" + obs.getConcept().getConceptId()))
				continue; // newest first: only the latest result of each test
			if (!createdAfter(obs.getDateCreated(), cutoff(admissions.get(patientId), since)))
				continue;
			String flag = abnormalFlag(obs, locale);
			if (flag == null)
				continue;
			int count = lines.containsKey(patientId) ? lines.get(patientId) : 0;
			if (count >= MAX_LAB_LINES)
				continue;
			lines.put(patientId, count + 1);
			String value = obs.getValueAsString(locale);
			ConceptNumeric numeric = obs.getValueNumeric() == null ? null : Context.getConceptService().getConceptNumeric(
			    obs.getConcept().getConceptId());
			if (numeric != null && numeric.getUnits() != null && !numeric.getUnits().trim().isEmpty())
				value += " " + numeric.getUnits().trim();
			out.add(new SbarSuggestionBuilder.Observation(patientId, field, order + count + 1, 0, "Abnormal lab - "
			        + label(obs.getConcept(), locale), value + " " + flagMarker(flag), obs.getDateCreated()));
		}
		return out;
	}
	
	/**
	 * Visible marker of an abnormal result, e.g. "[\u2193 LOW]". The page highlights lines that
	 * contain it, and it survives removing titles and dates.
	 */
	static String flagMarker(String flag) {
		if ("critical high".equals(flag))
			return "[\u2191\u2191 CRITICAL HIGH]";
		if ("critical low".equals(flag))
			return "[\u2193\u2193 CRITICAL LOW]";
		if ("high".equals(flag))
			return "[\u2191 HIGH]";
		if ("low".equals(flag))
			return "[\u2193 LOW]";
		return "[" + flag.toUpperCase() + "]";
	}
	
	/**
	 * "critical high", "high", "low", "critical low" or "abnormal" when a result is outside the
	 * test's reference range or coded Positive/Abnormal/Reactive/Detected; null when normal or
	 * unknown.
	 */
	static String abnormalFlag(Obs obs, Locale locale) {
		if (obs.getValueNumeric() != null) {
			ConceptNumeric range = Context.getConceptService().getConceptNumeric(obs.getConcept().getConceptId());
			return range == null ? null : numericFlag(obs.getValueNumeric(), range.getLowCritical(), range.getLowNormal(),
			    range.getHiNormal(), range.getHiCritical());
		}
		if (obs.getValueCoded() != null) {
			ConceptName name = obs.getValueCoded().getName(locale);
			if (name == null)
				name = obs.getValueCoded().getName();
			return name != null && isAbnormalAnswer(name.getName()) ? "abnormal" : null;
		}
		return null;
	}
	
	static String numericFlag(double value, Double lowCritical, Double lowNormal, Double hiNormal, Double hiCritical) {
		if (hiCritical != null && value >= hiCritical)
			return "critical high";
		if (lowCritical != null && value <= lowCritical)
			return "critical low";
		if (hiNormal != null && value > hiNormal)
			return "high";
		if (lowNormal != null && value < lowNormal)
			return "low";
		return null;
	}
	
	static boolean isAbnormalAnswer(String answer) {
		if (answer == null)
			return false;
		String a = answer.trim().toUpperCase();
		return a.equals("POSITIVE") || a.startsWith("POSITIVE ") || a.equals("ABNORMAL") || a.equals("REACTIVE")
		        || a.equals("DETECTED");
	}
	
	/**
	 * Accepts a concept UUID, a numeric concept ID, a SOURCE:CODE mapping or a fully specified
	 * name.
	 */
	private Concept resolveConcept(String reference) {
		if (reference == null || reference.isEmpty())
			return null;
		try {
			if (reference.matches("\\d+"))
				return Context.getConceptService().getConcept(Integer.valueOf(reference));
			int colon = reference.indexOf(':');
			if (colon > 0)
				return Context.getConceptService().getConceptByMapping(reference.substring(colon + 1).trim(),
				    reference.substring(0, colon).trim());
			Concept concept = Context.getConceptService().getConceptByUuid(reference);
			return concept != null ? concept : Context.getConceptService().getConcept(reference);
		}
		catch (RuntimeException e) {
			return null;
		}
	}
	
	private static String label(Concept concept, Locale locale) {
		ConceptName name = concept.getName(locale);
		if (name == null)
			name = concept.getName();
		return name == null ? "Concept " + concept.getConceptId() : SbarSuggestionBuilder.readableLabel(name.getName());
	}
	
	private static Date daysAgo(int days) {
		Calendar calendar = Calendar.getInstance();
		calendar.add(Calendar.DAY_OF_MONTH, -days);
		return calendar.getTime();
	}
	
	@Override
	@Transactional(readOnly = true)
	public List<PatientHandover> getRecentHandoversByLocation(Location location, String careSetting, int limit)
	        throws APIException {
		return dao.getRecentHandoversByLocation(location, careSetting, limit);
	}
	
	@Override
	@Transactional(readOnly = true)
	public List<PatientHandover> getHandoversByLocationAndDateRange(Location location, Date fromDate, Date toDate)
	        throws APIException {
		return dao.getHandoversByLocationAndDateRange(location, fromDate, toDate);
	}
	
	@Override
	@Transactional(readOnly = true)
	public List<Integer> getActivePatientIdsByEncounterLocations(List<Integer> locationIds, Date minimumEncounterDate)
	        throws APIException {
		return dao.getActivePatientIdsByEncounterLocations(locationIds, minimumEncounterDate, null);
	}
	
	@Override
	@Transactional(readOnly = true)
	public List<Integer> getActivePatientIdsByEncounterLocations(List<Integer> locationIds, Date from, Date toExclusive) {
		return dao.getActivePatientIdsByEncounterLocations(locationIds, from, toExclusive);
	}
	
	@Override
	@Transactional(readOnly = true)
	public List<Integer> getActivePatientIdsWithRecentEncounters(List<Integer> locationIds, Date encounterSince,
	        Date admittedFrom, Date admittedBefore) throws APIException {
		Set<Integer> admissionTypes = encounterTypeIds(GP_WARD_ADMISSION_ENCOUNTER_TYPES);
		if (admittedFrom != null || admittedBefore != null || admissionTypes.isEmpty() || locationIds == null
		        || locationIds.isEmpty() || encounterSince == null)
			return dao.getActivePatientIdsWithRecentEncounters(locationIds, encounterSince, admittedFrom, admittedBefore);
		Set<Integer> dischargeTypes = encounterTypeIds(GP_WARD_DISCHARGE_ENCOUNTER_TYPES);
		Set<Integer> adtTypes = new java.util.HashSet<Integer>(admissionTypes);
		adtTypes.addAll(dischargeTypes);
		Set<Integer> wanted = new java.util.HashSet<Integer>(locationIds);
		Set<Integer> parents = ancestorLocationIds(wanted);
		List<Integer> result = new ArrayList<Integer>();
		for (Object[] row : dao.getRecentPatientPlaces(encounterSince, adtTypes)) {
			Integer place = currentPlace(toInteger(row[1]), toInteger(row[2]), toInteger(row[3]), toInteger(row[4]),
			    toInteger(row[5]), admissionTypes, dischargeTypes, parents);
			if (place != null && wanted.contains(place))
				result.add(toInteger(row[0]));
		}
		return result;
	}
	
	static final String GP_WARD_ADMISSION_ENCOUNTER_TYPES = "phsurveillance.ward.admissionEncounterTypes";
	
	static final String GP_WARD_DISCHARGE_ENCOUNTER_TYPES = "phsurveillance.ward.dischargeEncounterTypes";
	
	/**
	 * The one place a patient is listed in, so a patient never shows in two wards:
	 * <ul>
	 * <li>admitted or transferred into a ward (latest admission/transfer/discharge of the open
	 * visit is an admission or transfer) - that ward, wherever the latest encounter was saved (a
	 * progress note saved at the hospital, a prescription saved in another ward or the theatre);</li>
	 * <li>discharged - nowhere if the latest encounter is the discharge itself or was saved where
	 * the discharge was, otherwise where the latest encounter was saved;</li>
	 * <li>admitted at a parent location (the hospital) or never admitted - where the latest
	 * encounter was saved (emergency, OPD).</li>
	 * </ul>
	 * Null means not listed anywhere.
	 */
	static Integer currentPlace(Integer latestEncounterId, Integer latestLocationId, Integer adtEncounterId,
	        Integer adtTypeId, Integer adtLocationId, Set<Integer> admissionTypes, Set<Integer> dischargeTypes,
	        Set<Integer> parentLocationIds) {
		if (adtTypeId != null && adtLocationId != null) {
			if (admissionTypes.contains(adtTypeId) && !parentLocationIds.contains(adtLocationId))
				return adtLocationId;
			if (dischargeTypes.contains(adtTypeId)
			        && (adtEncounterId != null && adtEncounterId.equals(latestEncounterId) || adtLocationId
			                .equals(latestLocationId)))
				return null;
		}
		return latestLocationId;
	}
	
	/** Ids of the locations above the given ones (parents, grand-parents...), not the given ones. */
	private Set<Integer> ancestorLocationIds(Set<Integer> locationIds) {
		Set<Integer> ancestors = new java.util.HashSet<Integer>();
		for (Integer id : locationIds) {
			Location location = Context.getLocationService().getLocation(id);
			for (Location parent = location == null ? null : location.getParentLocation(); parent != null; parent = parent
			        .getParentLocation())
				if (!locationIds.contains(parent.getLocationId()) && !ancestors.add(parent.getLocationId()))
					break;
		}
		return ancestors;
	}
	
	private Set<Integer> encounterTypeIds(String globalProperty) {
		Set<Integer> ids = new java.util.HashSet<Integer>();
		for (String uuid : Context.getAdministrationService().getGlobalProperty(globalProperty, "").split(",")) {
			if (uuid.trim().isEmpty())
				continue;
			org.openmrs.EncounterType type = Context.getEncounterService().getEncounterTypeByUuid(uuid.trim());
			if (type != null)
				ids.add(type.getEncounterTypeId());
		}
		return ids;
	}
	
	private static Integer toInteger(Object value) {
		return value == null ? null : ((Number) value).intValue();
	}
	
	@Override
	@Transactional(readOnly = true)
	public Map<Integer, Date> getAdmissionDates(List<Integer> patientIds) throws APIException {
		Map<Integer, Date> result = new HashMap<Integer, Date>();
		if (patientIds == null || patientIds.isEmpty())
			return result;
		long gap = episodeGapMillis();
		Map<Integer, Date> admissionsByForm = dao.getLatestEncounterDatetimes(patientIds, admissionEncounterTypes());
		Map<Integer, List<Date>> encounters = dao.getEncounterDatetimes(patientIds, daysAgo(EPISODE_SEARCH_DAYS));
		for (Integer patientId : patientIds) {
			Date anchor = admissionAnchor(null, admissionsByForm.get(patientId), encounters.get(patientId), gap);
			if (anchor != null)
				result.put(patientId, anchor);
		}
		return result;
	}
	
	@Override
	@Transactional(readOnly = true)
	public List<Patient> getPatientsByIds(List<Integer> patientIds) throws APIException {
		return dao.getPatientsByIds(patientIds);
	}
	
	@Override
	@Transactional(readOnly = true)
	public List<Integer> searchActivePatientIds(String query, int limit) throws APIException {
		return dao.searchActivePatientIds(query, limit);
	}
	
	@Override
	@Transactional(readOnly = true)
	public List<EmergencyTrolleyCatalogItem> getActiveTrolleyCatalog(Location location) {
		return dao.getActiveTrolleyCatalog(location);
	}
	
	@Override
	@Transactional(readOnly = true)
	public List<EmergencyTrolleyUnit> getActiveTrolleyUnits(Location location) {
		return dao.getActiveTrolleyUnits(location);
	}
	
	@Transactional(readOnly = true)
	public EmergencyTrolleyUnit getTrolleyUnit(Integer id) {
		return dao.getTrolleyUnit(id);
	}
	
	@Override
	@Transactional
	public EmergencyTrolleyUnit saveTrolleyUnit(EmergencyTrolleyUnit trolley) {
		return dao.saveTrolleyUnit(trolley);
	}
	
	@Transactional(readOnly = true)
	public List<EmergencyTrolleyCatalogItem> getActiveTrolleyCatalog(EmergencyTrolleyUnit trolley) {
		return dao.getActiveTrolleyCatalog(trolley);
	}
	
	@Override
	@Transactional(readOnly = true)
	public EmergencyTrolleyCatalogItem getTrolleyCatalogItem(Integer id) {
		return dao.getTrolleyCatalogItem(id);
	}
	
	@Override
	@Transactional
	public EmergencyTrolleyCatalogItem saveTrolleyCatalogItem(EmergencyTrolleyCatalogItem item) {
		return dao.saveTrolleyCatalogItem(item);
	}
	
	@Override
	@Transactional(readOnly = true)
	public EmergencyTrolleyCatalogItem findTrolleyCatalogItem(Location location, String name) {
		return dao.findTrolleyCatalogItem(location, name);
	}
	
	@Override
	@Transactional(readOnly = true)
	public List<EmergencyTrolleyHandover> getTrolleyHandovers(Location location, int limit) {
		return dao.getTrolleyHandovers(location, limit);
	}
	
	@Override
	@Transactional(readOnly = true)
	public EmergencyTrolleyHandover getTrolleyHandoverByUuid(String uuid) {
		return dao.getTrolleyHandoverByUuid(uuid);
	}
	
	@Override
	@Transactional
	public EmergencyTrolleyHandover saveTrolleyHandover(EmergencyTrolleyHandover handover) {
		return dao.saveTrolleyHandover(handover);
	}
	
	@Override
	@Transactional
	public EmergencyTrolleyHandover saveTrolleyHandover(EmergencyTrolleyHandover handover, List<HandoverTeamMember> team) {
		dao.saveTrolleyHandover(handover);
		saveTeam(team);
		return handover;
	}
	
	@Override
	@Transactional
	public EmergencyTrolleyHandover receiveTrolleyHandover(EmergencyTrolleyHandover handover) {
		if (handover == null || handover.getId() == null)
			throw new APIException("Only a saved trolley handover can be received.");
		String currentStatus = dao.lockTrolleyHandoverStatus(handover.getId());
		if (!STATUS_PENDING.equals(currentStatus))
			throw new APIException("This trolley handover is no longer pending and cannot be received.");
		User user = Context.getAuthenticatedUser();
		Date now = new Date();
		handover.setStatus(STATUS_RECEIVED);
		handover.setDateReceived(now);
		handover.setReceivedBy(user);
		handover.setChangedBy(user);
		handover.setDateChanged(now);
		for (EmergencyTrolleyHandoverItem snapshot : handover.getItems()) {
			EmergencyTrolleyCatalogItem item = snapshot.getCatalogItem();
			item.setCurrentQuantity(snapshot.getHandedQuantity());
			dao.saveTrolleyCatalogItem(item);
		}
		return dao.saveTrolleyHandover(handover);
	}
	
	@Override
	@Transactional
	public EmergencyTrolleyImport saveTrolleyImport(EmergencyTrolleyImport value) {
		return dao.saveTrolleyImport(value);
	}
	
	@Override
	@Transactional
	public PharmacyHandover savePharmacyHandover(PharmacyHandover h) {
		return dao.savePharmacyHandover(h);
	}
	
	@Override
	@Transactional(readOnly = true)
	public List<PharmacyHandover> getPharmacyHandovers(Location l, int limit) {
		return dao.getPharmacyHandovers(l, limit);
	}
	
	@Override
	@Transactional(readOnly = true)
	public List<PharmacyHandover> getPendingPharmacyHandovers(Location location, Person receivingPerson, int limit) {
		return dao.getPendingPharmacyHandovers(location, receivingPerson, limit);
	}
	
	@Override
	@Transactional(readOnly = true)
	public List<PharmacyHandover> getPendingPharmacyTeamHandovers(Location location, Person person, int limit) {
		return dao.getPendingPharmacyTeamHandovers(location, person, limit);
	}
	
	@Override
	@Transactional(readOnly = true)
	public PharmacyHandover getPharmacyHandoverByUuid(String u) {
		return dao.getPharmacyHandoverByUuid(u);
	}
	
	@Override
	@Transactional(readOnly = true)
	public List<EquipmentItem> getActiveEquipment(Location location) {
		return dao.getActiveEquipment(location);
	}
	
	@Override
	@Transactional
	public EquipmentItem saveEquipmentItem(EquipmentItem item) {
		return dao.saveEquipmentItem(item);
	}
	
	@Override
	@Transactional(readOnly = true)
	public EquipmentHandover getEquipmentHandoverByUuid(String uuid) {
		return dao.getEquipmentHandoverByUuid(uuid);
	}
	
	@Override
	@Transactional(readOnly = true)
	public List<EquipmentHandover> getEquipmentHandovers(Location location, int limit) {
		return dao.getEquipmentHandovers(location, limit);
	}
	
	@Override
	@Transactional
	public EquipmentHandover saveEquipmentHandover(EquipmentHandover handover) {
		return dao.saveEquipmentHandover(handover);
	}
	
	@Override
	@Transactional
	public EquipmentHandover saveEquipmentHandover(EquipmentHandover handover, List<HandoverTeamMember> team) {
		dao.saveEquipmentHandover(handover);
		saveTeam(team);
		return handover;
	}
	
	@Override
	@Transactional(readOnly = true)
	public List<PendingLaboratoryPatient> getPendingLaboratoryPatients(List<Integer> locationIds, Integer orderTypeId,
	        Integer patientId, String search, Date fromDate, Date toDate, int limit) {
		return dao.getPendingLaboratoryPatients(locationIds, orderTypeId, patientId, search, fromDate, toDate, limit,
		    org.openmrs.module.phsurveillance.lab.LabOrderSettings.nonResultConceptIds());
	}
	
	@Override
	@Transactional
	public LaboratoryHandover saveLaboratoryHandover(LaboratoryHandover handover) {
		return dao.saveLaboratoryHandover(handover);
	}
	
	@Override
	@Transactional
	public LaboratoryHandover saveLaboratoryHandover(LaboratoryHandover handover, List<HandoverTeamMember> team) {
		dao.saveLaboratoryHandover(handover);
		saveTeam(team);
		return handover;
	}
	
	@Override
	@Transactional(readOnly = true)
	public LaboratoryHandover getLaboratoryHandoverByUuid(String uuid) {
		return dao.getLaboratoryHandoverByUuid(uuid);
	}
	
	@Override
	@Transactional(readOnly = true)
	public List<LaboratoryHandover> getLaboratoryHandovers(Location location, int limit) {
		return dao.getLaboratoryHandovers(location, limit);
	}
	
	// ------------------------------------------------------------------ Child death review
	
	private org.openmrs.module.phsurveillance.api.dao.DeathReviewDao deathReviewDao() {
		return Context.getRegisteredComponent("phsurveillance.DeathReviewDao",
		    org.openmrs.module.phsurveillance.api.dao.DeathReviewDao.class);
	}
	
	@Override
	@Transactional(readOnly = true)
	public List<Object[]> findChildDeaths(Date from, Date toExclusive, List<String> notificationTypeUuids,
	        List<String> reviewTypeUuids) {
		return deathReviewDao().findDeaths(from, toExclusive, notificationTypeUuids, reviewTypeUuids);
	}
	
	@Override
	@Transactional(readOnly = true)
	public Integer getDeathLocationId(Integer patientId, Date death) {
		return patientId == null || death == null ? null : deathReviewDao().deathLocation(patientId, death);
	}
	
	@Override
	@Transactional(readOnly = true)
	public org.openmrs.module.phsurveillance.domain.DeathReview getDeathReviewByUuid(String uuid) {
		return uuid == null || uuid.trim().isEmpty() ? null : deathReviewDao().getByUuid(uuid.trim());
	}
	
	@Override
	@Transactional(readOnly = true)
	public org.openmrs.module.phsurveillance.domain.DeathReview getActiveDeathReview(Patient patient) {
		return getActiveDeathReview(patient, org.openmrs.module.phsurveillance.domain.DeathReview.TYPE_CHILD);
	}
	
	@Override
	@Transactional(readOnly = true)
	public org.openmrs.module.phsurveillance.domain.DeathReview getActiveDeathReview(Patient patient, String reviewType) {
		return patient == null ? null : deathReviewDao().getActive(patient, reviewType);
	}
	
	@Override
	@Transactional(readOnly = true)
	public List<org.openmrs.module.phsurveillance.domain.DeathReview> getDeathReviews(Date from, Date toExclusive) {
		return getDeathReviews(from, toExclusive, org.openmrs.module.phsurveillance.domain.DeathReview.TYPE_CHILD);
	}
	
	@Override
	@Transactional(readOnly = true)
	public List<org.openmrs.module.phsurveillance.domain.DeathReview> getDeathReviews(Date from, Date toExclusive,
	        String reviewType) {
		return deathReviewDao().getReviews(from, toExclusive, reviewType);
	}
	
	@Override
	@Transactional(readOnly = true)
	public List<org.openmrs.module.phsurveillance.domain.DeathReview> getDeathReviewsAwaitingSignature(Person person) {
		return person == null || person.getPersonId() == null ? new ArrayList<org.openmrs.module.phsurveillance.domain.DeathReview>()
		        : deathReviewDao().getAwaitingSignature(person);
	}
	
	@Override
	@Transactional
	public org.openmrs.module.phsurveillance.domain.DeathReview saveDeathReview(
	        org.openmrs.module.phsurveillance.domain.DeathReview review, List<HandoverTeamMember> newMembers) {
		if (review.getId() == null && !Boolean.TRUE.equals(review.getVoided())) {
			org.openmrs.module.phsurveillance.domain.DeathReview existing = deathReviewDao().getActive(review.getPatient(),
			    review.getReviewType());
			if (existing != null)
				throw new APIException(review.isMaternal() ? "A maternal death review of this woman already exists."
				        : "A death review of this child already exists.");
		}
		if (review.getId() != null && !"OPEN".equals(deathReviewDao().lockStatus(review.getId())) && newMembers != null
		        && !newMembers.isEmpty())
			throw new APIException("This review is completed or voided; its committee can no longer change.");
		deathReviewDao().save(review);
		saveTeam(newMembers);
		return review;
	}
	
	@Override
	@Transactional(readOnly = true)
	public List<org.openmrs.module.phsurveillance.domain.DeathReview> getDeathReviewsCreated(Date from, Date toExclusive) {
		return deathReviewDao().getCreated(from, toExclusive,
		    org.openmrs.module.phsurveillance.domain.DeathReview.TYPE_CHILD);
	}
	
	@Override
	@Transactional
	public boolean saveDeathReviewForm(org.openmrs.module.phsurveillance.domain.DeathReview review,
	        Map<String, String> answers) {
		if (review == null || review.getId() == null)
			throw new APIException("Start the review before filling the form.");
		String status = deathReviewDao().lockStatus(review.getId());
		if (!org.openmrs.module.phsurveillance.domain.DeathReview.STATUS_OPEN.equals(status))
			throw new APIException("This review is completed or voided; its form can no longer change.");
		Map<String, String> next = answers == null ? new HashMap<String, String>() : answers;
		if (new HashMap<String, String>(review.getAnswers()).equals(new HashMap<String, String>(next)))
			return false;
		review.getAnswers().clear();
		review.getAnswers().putAll(next);
		User user = Context.getAuthenticatedUser();
		Date now = new Date();
		review.setFormSaved(now);
		review.setFormSavedBy(user);
		review.setChangedBy(user);
		review.setDateChanged(now);
		deathReviewDao().save(review);
		return true;
	}
	
	@Override
	@Transactional
	public boolean signDeathReview(org.openmrs.module.phsurveillance.domain.DeathReview review, HandoverTeamMember member,
	        boolean formComplete, String closeNote, String ipAddress, String userAgent) {
		if (review == null || review.getId() == null || member == null || member.getId() == null)
			throw new APIException("Only a saved review and committee member can sign.");
		String status = deathReviewDao().lockStatus(review.getId());
		if (!org.openmrs.module.phsurveillance.domain.DeathReview.STATUS_OPEN.equals(status))
			throw new APIException("This review is already completed or was voided.");
		// Latest committed state of the committee; also blocks a concurrent signer.
		List<Object[]> committed = dao.lockHandoverTeam(
		    org.openmrs.module.phsurveillance.deathreview.DeathReviewRules.TEAM_TYPE, review.getUuid());
		Map<Integer, Boolean> signedNow = new HashMap<Integer, Boolean>();
		for (Object[] row : committed)
			signedNow.put(((Number) row[0]).intValue(), truthy(row[2]));
		List<HandoverTeamMember> team = dao.getHandoverTeam(
		    org.openmrs.module.phsurveillance.deathreview.DeathReviewRules.TEAM_TYPE, review.getUuid());
		HandoverTeamMember current = null;
		for (HandoverTeamMember m : team) {
			if (signedNow.containsKey(m.getId()) && signedNow.get(m.getId()) && !m.isSigned())
				m.setSigned(true); // signed by another request since this session read it
			if (m.getId().equals(member.getId()))
				current = m;
		}
		User user = Context.getAuthenticatedUser();
		if (current == null || user == null || user.getPerson() == null
		        || !user.getPerson().getPersonId().equals(current.getPerson().getPersonId()))
			throw new APIException("Only the committee member themselves can sign, logged in with their own account.");
		boolean complete = formComplete && formOf(review).complete(review.getAnswers());
		String why = org.openmrs.module.phsurveillance.deathreview.DeathReviewRules.cannotSign(current, false, complete,
		    team, closeNote);
		if (why != null)
			throw new APIException(why);
		Date now = new Date();
		current.setSigned(true);
		current.setSignedBy(user);
		current.setDateSigned(now);
		current.setChangedBy(user);
		current.setDateChanged(now);
		dao.saveHandoverTeamMember(current);
		deathReviewDao().cancelPendingLinks(current.getId());
		org.openmrs.module.phsurveillance.domain.DeathReviewSignature record = new org.openmrs.module.phsurveillance.domain.DeathReviewSignature();
		record.setMember(current);
		record.setMethod(org.openmrs.module.phsurveillance.domain.DeathReviewSignature.METHOD_LOGIN);
		record.setCreatedBy(user);
		record.setDateCreated(now);
		record.setDateSigned(now);
		record.setSignedName(user.getPersonName() == null ? user.getUsername() : user.getPersonName().getFullName());
		record.setIpAddress(cut(ipAddress, 64));
		record.setUserAgent(cut(userAgent, 255));
		deathReviewDao().saveSignature(record);
		if (!org.openmrs.module.phsurveillance.deathreview.DeathReviewRules.ROLE_CHAIR.equals(current.getRole()))
			return false;
		review.setStatus(org.openmrs.module.phsurveillance.domain.DeathReview.STATUS_CLOSED);
		review.setClosedBy(user);
		review.setDateClosed(now);
		review.setCloseNote(closeNote == null || closeNote.trim().isEmpty() ? null : closeNote.trim());
		review.setChangedBy(user);
		review.setDateChanged(now);
		deathReviewDao().save(review);
		return true;
	}
	
	// ------------------------------------------------------------------ smart-device signing
	
	@Override
	@Transactional
	public String createDeathReviewSigningLink(org.openmrs.module.phsurveillance.domain.DeathReview review,
	        HandoverTeamMember member, int validHours) {
		if (review == null || review.getId() == null || member == null || member.getId() == null)
			throw new APIException("Only a saved review and committee member can get a signing link.");
		if (!org.openmrs.module.phsurveillance.domain.DeathReview.STATUS_OPEN.equals(deathReviewDao().lockStatus(
		    review.getId())))
			throw new APIException("This review is already completed or was voided.");
		if (!review.getUuid().equals(member.getTransactionKey()) || Boolean.TRUE.equals(member.getVoided()))
			throw new APIException("This person is not on the committee of this review.");
		if (member.isSigned())
			throw new APIException("This person has already signed.");
		deathReviewDao().cancelPendingLinks(member.getId());
		byte[] random = new byte[24];
		new java.security.SecureRandom().nextBytes(random);
		StringBuilder token = new StringBuilder();
		for (byte b : random)
			token.append(String.format("%02x", b));
		Date now = new Date();
		org.openmrs.module.phsurveillance.domain.DeathReviewSignature link = new org.openmrs.module.phsurveillance.domain.DeathReviewSignature();
		link.setMember(member);
		link.setMethod(org.openmrs.module.phsurveillance.domain.DeathReviewSignature.METHOD_DEVICE);
		link.setTokenHash(tokenHash(token.toString()));
		link.setExpires(new Date(now.getTime() + Math.max(1, Math.min(72, validHours)) * 3600L * 1000));
		link.setCreatedBy(Context.getAuthenticatedUser());
		link.setDateCreated(now);
		deathReviewDao().saveSignature(link);
		return token.toString();
	}
	
	@Override
	@Transactional(readOnly = true)
	public Map<String, Object> getDeathReviewSigningRequest(String token) {
		org.openmrs.module.phsurveillance.domain.DeathReviewSignature link = validLink(token, false);
		if (link == null)
			return null;
		Map<String, Object> out = new HashMap<String, Object>();
		out.put("link", link);
		out.put("member", link.getMember());
		out.put("review", deathReviewDao().getByUuid(link.getMember().getTransactionKey()));
		out.put("team", dao.getHandoverTeam(org.openmrs.module.phsurveillance.deathreview.DeathReviewRules.TEAM_TYPE, link
		        .getMember().getTransactionKey()));
		Integer personId = link.getMember().getPerson().getPersonId();
		out.put("userId", deathReviewDao().userOfPerson(personId));
		out.put("login", deathReviewDao().loginOfPerson(personId));
		Object[] details = deathReviewDao().memberDetails(link.getMember().getTransactionKey())
		        .get(link.getMember().getId());
		out.put("external", details != null && Boolean.TRUE.equals(details[3]));
		out.put("phone", details == null ? null : details[2]);
		out.put("designation", details == null ? null : details[0]);
		return out;
	}
	
	@Override
	@Transactional(readOnly = true)
	public boolean hasUserAccount(Integer personId) {
		return personId != null && deathReviewDao().loginOfPerson(personId) != null;
	}
	
	@Override
	@Transactional(readOnly = true)
	public Person getSigningPerson(Person person) {
		if (person == null || person.getPersonId() == null)
			return person;
		Integer id = deathReviewDao().accountPersonOf(person.getPersonId());
		if (id == null || id.equals(person.getPersonId()))
			return person;
		Person account = Context.getPersonService().getPerson(id);
		return account == null ? person : account;
	}
	
	@Override
	@Transactional(readOnly = true)
	public boolean hasDisabledUserAccount(Integer personId) {
		return deathReviewDao().hasDisabledAccount(personId);
	}
	
	@Override
	@Transactional
	public int linkHandoverTeamToAccounts(String handoverType, String transactionKey) {
		if (handoverType == null || transactionKey == null)
			return 0;
		int moved = 0;
		User me = Context.getAuthenticatedUser();
		Date now = new Date();
		if ("PHARMACY".equals(handoverType)) {
			PharmacyHandover h = dao.getPharmacyHandoverByUuid(transactionKey);
			if (h == null || h.getParticipants() == null)
				return 0;
			for (org.openmrs.module.phsurveillance.domain.PharmacyHandoverParticipant m : h.getParticipants()) {
				if (m.isSigned() || Boolean.TRUE.equals(m.getVoided()) || m.getPerson() == null)
					continue;
				Person account = getSigningPerson(m.getPerson());
				if (account != m.getPerson() && !pharmacySeat(h, account, m.getRole())) {
					m.setPerson(account);
					m.setChangedBy(me);
					m.setDateChanged(now);
					moved++;
				}
			}
			if (moved > 0)
				dao.savePharmacyHandover(h);
			return moved;
		}
		List<HandoverTeamMember> team = dao.getHandoverTeam(handoverType, transactionKey);
		for (HandoverTeamMember m : team) {
			if (m.isSigned() || Boolean.TRUE.equals(m.getVoided()) || m.getPerson() == null)
				continue;
			Person account = getSigningPerson(m.getPerson());
			if (account == m.getPerson() || teamSeat(team, account, m.getRole()))
				continue;
			m.setPerson(account);
			m.setChangedBy(me);
			m.setDateChanged(now);
			dao.saveHandoverTeamMember(m);
			moved++;
		}
		return moved;
	}
	
	private static boolean teamSeat(List<HandoverTeamMember> team, Person person, String role) {
		for (HandoverTeamMember m : team)
			if (!Boolean.TRUE.equals(m.getVoided()) && role.equals(m.getRole()) && m.getPerson() != null
			        && m.getPerson().getPersonId().equals(person.getPersonId()))
				return true;
		return false;
	}
	
	private static boolean pharmacySeat(PharmacyHandover h, Person person, String role) {
		for (org.openmrs.module.phsurveillance.domain.PharmacyHandoverParticipant m : h.getParticipants())
			if (!Boolean.TRUE.equals(m.getVoided()) && role.equals(m.getRole()) && m.getPerson() != null
			        && m.getPerson().getPersonId().equals(person.getPersonId()))
				return true;
		return false;
	}
	
	@Override
	@Transactional(readOnly = true)
	public java.util.Set<Integer> getPersonIdsWithUserAccount() {
		return deathReviewDao().personIdsWithAccount();
	}
	
	@Override
	@Transactional
	public String createHandoverSignLink(String handoverType, String transactionKey, Person person, int validHours) {
		if (handoverType == null || transactionKey == null || person == null || person.getPersonId() == null)
			throw new APIException("Unknown handover or person.");
		byte[] random = new byte[24];
		new java.security.SecureRandom().nextBytes(random);
		StringBuilder token = new StringBuilder();
		for (byte b : random)
			token.append(String.format("%02x", b));
		deathReviewDao().cancelSignLinks(handoverType, transactionKey, person.getPersonId());
		deathReviewDao().createSignLink(handoverType, transactionKey, person.getPersonId(), tokenHash(token.toString()),
		    new Date(System.currentTimeMillis() + Math.max(1, validHours) * 3600L * 1000),
		    Context.getAuthenticatedUser().getUserId());
		return token.toString();
	}
	
	@Override
	@Transactional(readOnly = true)
	public Map<String, Object> getHandoverSignLink(String token) {
		if (token == null || token.trim().length() < 20 || token.length() > 100)
			return null;
		Object[] row = deathReviewDao().signLink(tokenHash(token.trim()), false);
		if (row == null)
			return null;
		Map<String, Object> out = new HashMap<String, Object>();
		Integer personId = ((Number) row[3]).intValue();
		out.put("type", row[1]);
		out.put("key", row[2]);
		out.put("personId", personId);
		out.put("expires", row[4]);
		out.put("userId", deathReviewDao().userOfPerson(personId));
		out.put("login", deathReviewDao().loginOfPerson(personId));
		return out;
	}
	
	@Override
	@Transactional
	public boolean useHandoverSignLink(String token, String signatureImage, String ipAddress, String userAgent) {
		if (token == null || signatureImage == null || !signatureImage.startsWith("data:image/png;base64,")
		        || signatureImage.length() > 400000)
			return false;
		Object[] row = deathReviewDao().signLink(tokenHash(token.trim()), true);
		org.openmrs.User me = Context.getAuthenticatedUser();
		if (row == null || me == null || me.getPerson() == null
		        || !me.getPerson().getPersonId().equals(((Number) row[3]).intValue()))
			return false;
		return deathReviewDao().useSignLink(((Number) row[0]).intValue(), signatureImage, cut(ipAddress, 64),
		    cut(userAgent, 255));
	}
	
	@Override
	@Transactional(readOnly = true)
	public Map<String, Map<Integer, String>> getHandoverSignImagesFor(String handoverType, java.util.Collection<String> keys) {
		return handoverType == null ? new HashMap<String, Map<Integer, String>>() : deathReviewDao().signImagesFor(
		    handoverType, keys);
	}
	
	@Override
	@Transactional(readOnly = true)
	public Map<Integer, String> getHandoverSignImages(String handoverType, String transactionKey) {
		return handoverType == null || transactionKey == null ? new HashMap<Integer, String>() : deathReviewDao()
		        .signImages(handoverType, transactionKey);
	}
	
	@Override
	@Transactional(readOnly = true)
	public List<Object[]> getDeathReviewCommitteeAccounts() {
		return deathReviewDao().committeeAccounts();
	}
	
	@Override
	@Transactional(readOnly = true)
	public org.openmrs.Person getDeathReviewAccountPerson(Integer userId) {
		return deathReviewDao().personOfUser(userId);
	}
	
	@Override
	@Transactional
	public boolean signDeathReviewOnDevice(String token, String signedName, String signatureImage, String closeNote,
	        String ipAddress, String userAgent) {
		org.openmrs.module.phsurveillance.domain.DeathReviewSignature link = validLink(token, true);
		if (link == null)
			throw new APIException("This signing link is not valid any more: it was used, replaced or has expired. "
			        + "Ask for a new one.");
		if (signatureImage == null || !signatureImage.startsWith("data:image/png;base64,")
		        || signatureImage.length() > 400000)
			throw new APIException("Draw your signature in the box.");
		HandoverTeamMember member = link.getMember();
		org.openmrs.module.phsurveillance.domain.DeathReview review = deathReviewDao().getByUuid(member.getTransactionKey());
		if (review == null
		        || !org.openmrs.module.phsurveillance.domain.DeathReview.STATUS_OPEN.equals(deathReviewDao().lockStatus(
		            review.getId())))
			throw new APIException("This review is already completed or was voided.");
		boolean complete = formOf(review).complete(review.getAnswers());
		// Latest committed committee; entities are detached so nothing here is flushed by Hibernate.
		List<Object[]> committed = dao.lockHandoverTeam(
		    org.openmrs.module.phsurveillance.deathreview.DeathReviewRules.TEAM_TYPE, review.getUuid());
		Map<Integer, Boolean> signedNow = new HashMap<Integer, Boolean>();
		for (Object[] row : committed)
			signedNow.put(((Number) row[0]).intValue(), truthy(row[2]));
		List<HandoverTeamMember> team = dao.getHandoverTeam(
		    org.openmrs.module.phsurveillance.deathreview.DeathReviewRules.TEAM_TYPE, review.getUuid());
		HandoverTeamMember current = null;
		for (HandoverTeamMember m : team) {
			deathReviewDao().evict(m);
			m.setSigned(Boolean.TRUE.equals(signedNow.get(m.getId())));
			if (m.getId().equals(member.getId()))
				current = m;
		}
		if (current == null || Boolean.TRUE.equals(current.getVoided()))
			throw new APIException("This person is no longer on the committee of this review.");
		String why = org.openmrs.module.phsurveillance.deathreview.DeathReviewRules.cannotSign(current, false, complete,
		    team, closeNote);
		if (why != null)
			throw new APIException(why);
		// An EMR user signs as themselves, logged in (on this device) to their own account. A participant
		// without an EMR account signs with the link itself, typing their name.
		boolean external = deathReviewDao().isExternalMember(current.getId());
		Integer signerUser = external ? null : deathReviewDao().userOfPerson(current.getPerson().getPersonId());
		org.openmrs.User me = Context.getAuthenticatedUser();
		if (external) {
			if (signedName == null || signedName.trim().length() < 3)
				throw new APIException("Type your full name.");
		} else {
			if (signerUser == null)
				throw new APIException("This person has no EMR account, so they cannot sign with a password. Remove them "
				        + "and add them again as a participant who is not an EMR user.");
			if (me == null || !signerUser.equals(me.getUserId()))
				throw new APIException("Only " + current.getPerson().getPersonName() + " can sign here, with their own EMR "
				        + "account and password.");
			signedName = current.getPerson().getPersonName() == null ? me.getUsername() : current.getPerson()
			        .getPersonName().getFullName();
		}
		Date now = new Date();
		Integer facilitator = link.getCreatedBy().getUserId();
		if (!deathReviewDao().markMemberSigned(current.getId(), now, signerUser, facilitator))
			throw new APIException("This person has already signed.");
		link.setDateSigned(now);
		link.setSignedName(cut(signedName.trim(), 255));
		link.setSignatureImage(signatureImage);
		link.setIpAddress(cut(ipAddress, 64));
		link.setUserAgent(cut(userAgent, 255));
		deathReviewDao().saveSignature(link);
		boolean chair = org.openmrs.module.phsurveillance.deathreview.DeathReviewRules.ROLE_CHAIR.equals(current.getRole());
		if (chair)
			deathReviewDao().closeReview(review.getId(), now, facilitator,
			    closeNote == null || closeNote.trim().isEmpty() ? null : closeNote.trim());
		PatientHandoverAuditEvent event = new PatientHandoverAuditEvent();
		event.setUuid(java.util.UUID.randomUUID().toString());
		event.setEventType(chair ? "DEATH_REVIEW_CLOSED" : "DEATH_REVIEW_SIGNED");
		event.setBatchKey(review.getUuid());
		event.setUser(link.getCreatedBy());
		event.setLocation(review.getLocation());
		event.setEventDate(now);
		event.setSuccessful(true);
		event.setDetails(cut(
		    (chair ? "Chair " : "Member ")
		            + (current.getPerson().getPersonName() == null ? "" : current.getPerson().getPersonName().getFullName())
		            + " signed " + (external ? "with a link (no EMR account)" : "on a smart device") + " as \""
		            + signedName.trim() + "\" (IP " + ipAddress + ", link created by " + link.getCreatedBy().getUsername()
		            + ")." + (chair && closeNote != null && !closeNote.trim().isEmpty() ? " Note: " + closeNote.trim() : ""),
		    1000));
		dao.saveAuditEvent(event);
		return chair;
	}
	
	// ------------------------------------------------------------------ committee participants
	
	/** The form of a review's type (completeness does not depend on the diagnosis list). */
	private static org.openmrs.module.phsurveillance.deathreview.DeathAuditForm formOf(
	        org.openmrs.module.phsurveillance.domain.DeathReview review) {
		return org.openmrs.module.phsurveillance.deathreview.DeathAuditForm.forReview(review.getReviewType(), null);
	}
	
	@Override
	@Transactional
	public org.openmrs.module.phsurveillance.domain.DeathReview startDeathReview(
	        org.openmrs.module.phsurveillance.domain.DeathReview review,
	        org.openmrs.module.phsurveillance.deathreview.Participant chair,
	        List<org.openmrs.module.phsurveillance.deathreview.Participant> members) {
		if (review == null || review.getId() != null)
			throw new APIException("Only a new review can be started.");
		if (chair == null)
			throw new APIException("Choose the chair of the review committee.");
		if (members == null || members.isEmpty())
			throw new APIException("Add at least one committee member besides the chair.");
		saveDeathReview(review, null);
		List<org.openmrs.module.phsurveillance.deathreview.Participant> chairs = new ArrayList<org.openmrs.module.phsurveillance.deathreview.Participant>();
		chairs.add(chair);
		if (addParticipants(review, chairs, org.openmrs.module.phsurveillance.deathreview.DeathReviewRules.ROLE_CHAIR)
		        .isEmpty())
			throw new APIException("The chair could not be added.");
		if (addParticipants(review, members, org.openmrs.module.phsurveillance.deathreview.DeathReviewRules.ROLE_MEMBER)
		        .isEmpty())
			throw new APIException("Add at least one committee member besides the chair (the chair counts once).");
		return review;
	}
	
	@Override
	@Transactional
	public List<HandoverTeamMember> addDeathReviewParticipants(org.openmrs.module.phsurveillance.domain.DeathReview review,
	        List<org.openmrs.module.phsurveillance.deathreview.Participant> people, String role) {
		if (review == null || review.getId() == null)
			throw new APIException("Start the review first.");
		if (!org.openmrs.module.phsurveillance.domain.DeathReview.STATUS_OPEN.equals(deathReviewDao().lockStatus(
		    review.getId())))
			throw new APIException("This review is completed or voided; its committee can no longer change.");
		return addParticipants(review, people, role);
	}
	
	private List<HandoverTeamMember> addParticipants(org.openmrs.module.phsurveillance.domain.DeathReview review,
	        List<org.openmrs.module.phsurveillance.deathreview.Participant> people, String role) {
		List<HandoverTeamMember> added = new ArrayList<HandoverTeamMember>();
		if (people == null)
			return added;
		List<HandoverTeamMember> team = dao.getHandoverTeam(
		    org.openmrs.module.phsurveillance.deathreview.DeathReviewRules.TEAM_TYPE, review.getUuid());
		Map<Integer, HandoverTeamMember> seatOf = new HashMap<Integer, HandoverTeamMember>();
		for (HandoverTeamMember m : team)
			if (!Boolean.TRUE.equals(m.getVoided()))
				seatOf.put(m.getPerson().getPersonId(), m);
		User me = Context.getAuthenticatedUser();
		for (org.openmrs.module.phsurveillance.deathreview.Participant p : people) {
			if (p == null)
				continue;
			p.clean();
			String invalid = p.invalid();
			if (invalid != null)
				throw new APIException(invalid);
			Person person = p.external ? externalPerson(p) : deathReviewDao().personOfUser(p.userId);
			if (person == null)
				throw new APIException("This EMR account was not found or is disabled.");
			HandoverTeamMember seat = seatOf.get(person.getPersonId());
			if (seat != null) {
				// Already on the committee: keep the seat, update what was typed.
				if (!seat.isSigned())
					deathReviewDao().saveMemberDetails(seat.getId(), p.designation, p.institution, p.phone, p.external);
				continue;
			}
			HandoverTeamMember m = new HandoverTeamMember();
			m.setHandoverType(org.openmrs.module.phsurveillance.deathreview.DeathReviewRules.TEAM_TYPE);
			m.setTransactionKey(review.getUuid());
			m.setPerson(person);
			m.setRole(role);
			m.setSigned(false);
			m.setCreator(me);
			m.setDateCreated(new Date());
			m.setVoided(false);
			m.setUuid(java.util.UUID.randomUUID().toString());
			dao.saveHandoverTeamMember(m);
			deathReviewDao().saveMemberDetails(m.getId(), p.designation, p.institution, p.phone, p.external);
			seatOf.put(person.getPersonId(), m);
			added.add(m);
		}
		return added;
	}
	
	/**
	 * The person of a participant without an EMR account: an earlier outside participant when
	 * chosen again, else a new person record (no patient, no account) with the typed name.
	 */
	private Person externalPerson(org.openmrs.module.phsurveillance.deathreview.Participant p) {
		if (p.personId != null && deathReviewDao().isExternalPerson(p.personId)) {
			Person earlier = Context.getPersonService().getPerson(p.personId);
			if (earlier != null && !Boolean.TRUE.equals(earlier.getVoided()))
				return earlier;
		}
		String[] parts = p.name.split(" ");
		String given = parts[0], family = parts[parts.length - 1];
		String middle = null;
		if (parts.length > 2) {
			StringBuilder b = new StringBuilder();
			for (int i = 1; i < parts.length - 1; i++)
				b.append(b.length() == 0 ? "" : " ").append(parts[i]);
			middle = b.toString();
		}
		Person person = new Person();
		person.setGender("U");
		org.openmrs.PersonName name = new org.openmrs.PersonName(given, middle, family);
		name.setPreferred(true);
		person.addName(name);
		String[] privileges = { "Add People", "Edit People", "Get People" };
		for (String privilege : privileges)
			Context.addProxyPrivilege(privilege);
		try {
			return Context.getPersonService().savePerson(person);
		}
		finally {
			for (String privilege : privileges)
				Context.removeProxyPrivilege(privilege);
		}
	}
	
	@Override
	@Transactional
	public void saveDeathReviewMemberDetails(org.openmrs.module.phsurveillance.domain.DeathReview review, Integer memberId,
	        org.openmrs.module.phsurveillance.deathreview.Participant details) {
		if (review == null || review.getId() == null || memberId == null || details == null)
			throw new APIException("Unknown committee member.");
		if (!org.openmrs.module.phsurveillance.domain.DeathReview.STATUS_OPEN.equals(deathReviewDao().lockStatus(
		    review.getId())))
			throw new APIException("This review is completed or voided; its committee can no longer change.");
		for (HandoverTeamMember m : dao.getHandoverTeam(
		    org.openmrs.module.phsurveillance.deathreview.DeathReviewRules.TEAM_TYPE, review.getUuid()))
			if (m.getId().equals(memberId) && !Boolean.TRUE.equals(m.getVoided())) {
				details.clean();
				if (details.phone != null && !details.phone.matches("[+0-9 ()./-]{6,40}"))
					throw new APIException("The phone number is not valid: " + details.phone);
				deathReviewDao().saveMemberDetails(memberId, details.designation, details.institution, details.phone,
				    deathReviewDao().isExternalMember(memberId));
				return;
			}
		throw new APIException("This person is not on the committee of this review.");
	}
	
	@Override
	@Transactional(readOnly = true)
	public Map<Integer, org.openmrs.module.phsurveillance.deathreview.Participant> getDeathReviewMemberDetails(
	        org.openmrs.module.phsurveillance.domain.DeathReview review) {
		Map<Integer, org.openmrs.module.phsurveillance.deathreview.Participant> out = new HashMap<Integer, org.openmrs.module.phsurveillance.deathreview.Participant>();
		if (review == null)
			return out;
		for (Map.Entry<Integer, Object[]> e : deathReviewDao().memberDetails(review.getUuid()).entrySet()) {
			org.openmrs.module.phsurveillance.deathreview.Participant p = new org.openmrs.module.phsurveillance.deathreview.Participant();
			p.memberId = e.getKey();
			p.designation = (String) e.getValue()[0];
			p.institution = (String) e.getValue()[1];
			p.phone = (String) e.getValue()[2];
			p.external = Boolean.TRUE.equals(e.getValue()[3]);
			out.put(e.getKey(), p);
		}
		return out;
	}
	
	@Override
	@Transactional(readOnly = true)
	public List<org.openmrs.module.phsurveillance.deathreview.Participant> getDeathReviewExternalPeople() {
		List<org.openmrs.module.phsurveillance.deathreview.Participant> out = new ArrayList<org.openmrs.module.phsurveillance.deathreview.Participant>();
		java.util.Set<Integer> seen = new java.util.HashSet<Integer>();
		for (Object[] row : deathReviewDao().externalPeople()) {
			Integer personId = ((Number) row[0]).intValue();
			if (!seen.add(personId))
				continue;
			org.openmrs.module.phsurveillance.deathreview.Participant p = new org.openmrs.module.phsurveillance.deathreview.Participant();
			p.personId = personId;
			StringBuilder name = new StringBuilder();
			for (int k = 1; k <= 3; k++)
				if (row[k] != null && !row[k].toString().trim().isEmpty())
					name.append(name.length() == 0 ? "" : " ").append(row[k].toString().trim());
			p.name = name.toString();
			p.designation = (String) row[4];
			p.institution = (String) row[5];
			p.phone = (String) row[6];
			p.external = true;
			out.add(p);
		}
		return out;
	}
	
	// ------------------------------------------------------------------ maternal death notification
	
	@Override
	@Transactional(readOnly = true)
	public org.openmrs.module.phsurveillance.domain.DeathNotification getDeathNotificationByUuid(String uuid) {
		return uuid == null || uuid.trim().isEmpty() ? null : deathReviewDao().getNotificationByUuid(uuid.trim());
	}
	
	@Override
	@Transactional(readOnly = true)
	public org.openmrs.module.phsurveillance.domain.DeathNotification getActiveDeathNotification(Patient patient, String type) {
		return patient == null ? null : deathReviewDao().getActiveNotification(patient, type);
	}
	
	@Override
	@Transactional(readOnly = true)
	public List<org.openmrs.module.phsurveillance.domain.DeathNotification> getDeathNotifications(Date from,
	        Date toExclusive, String type) {
		return deathReviewDao().getNotifications(from, toExclusive, type);
	}
	
	@Override
	@Transactional
	public org.openmrs.module.phsurveillance.domain.DeathNotification saveDeathNotificationDraft(
	        org.openmrs.module.phsurveillance.domain.DeathNotification n, Map<String, String> answers) {
		checkNotificationOpen(n);
		applyNotificationAnswers(n, answers);
		deathReviewDao().saveNotification(n);
		return n;
	}
	
	@Override
	@Transactional
	public org.openmrs.module.phsurveillance.domain.DeathNotification signDeathNotification(
	        org.openmrs.module.phsurveillance.domain.DeathNotification n, Map<String, String> answers, String signatureImage) {
		checkNotificationOpen(n);
		if (signatureImage == null || !signatureImage.startsWith("data:image/png;base64,")
		        || signatureImage.length() > 400000)
			throw new APIException("Draw your signature in the box.");
		org.openmrs.module.phsurveillance.deathreview.DeathAuditForm form = org.openmrs.module.phsurveillance.deathreview.DeathAuditForm
		        .maternalNotification();
		if (!form.complete(answers))
			throw new APIException("Answer every required question before signing the notification.");
		applyNotificationAnswers(n, answers);
		Date now = new Date();
		n.setStatus(org.openmrs.module.phsurveillance.domain.DeathNotification.STATUS_NOTIFIED);
		n.setNotifiedBy(Context.getAuthenticatedUser());
		n.setDateNotified(now);
		n.setSignatureImage(signatureImage);
		deathReviewDao().saveNotification(n);
		return n;
	}
	
	private void checkNotificationOpen(org.openmrs.module.phsurveillance.domain.DeathNotification n) {
		if (n == null || n.getPatient() == null)
			throw new APIException("Unknown notification.");
		if (n.getId() == null) {
			org.openmrs.module.phsurveillance.domain.DeathNotification existing = deathReviewDao().getActiveNotification(
			    n.getPatient(), n.getNotificationType());
			if (existing != null)
				throw new APIException("A maternal death notification of this woman already exists.");
			return;
		}
		String status = deathReviewDao().lockNotificationStatus(n.getId());
		if (!org.openmrs.module.phsurveillance.domain.DeathNotification.STATUS_DRAFT.equals(status))
			throw new APIException("This notification was already sent or was voided; it can no longer change.");
	}
	
	private static void applyNotificationAnswers(org.openmrs.module.phsurveillance.domain.DeathNotification n,
	        Map<String, String> answers) {
		User me = Context.getAuthenticatedUser();
		Date now = new Date();
		n.getAnswers().clear();
		if (answers != null)
			n.getAnswers().putAll(answers);
		Date death = org.openmrs.module.phsurveillance.deathreview.DeathAuditForm.parseDate(n.getAnswers().get(
		    org.openmrs.module.phsurveillance.deathreview.DeathAuditForm.N_DEATH_DATE));
		if (death != null) {
			String time = n.getAnswers().get(org.openmrs.module.phsurveillance.deathreview.DeathAuditForm.N_DEATH_TIME);
			if (time != null && time.matches("\\d{2}:\\d{2}"))
				death = new Date(death.getTime()
				        + (Integer.parseInt(time.substring(0, 2)) * 60L + Integer.parseInt(time.substring(3))) * 60000L);
			n.setDeathDate(death);
		}
		if (n.getId() == null) {
			n.setCreator(me);
			n.setDateCreated(now);
			if (n.getUuid() == null)
				n.setUuid(java.util.UUID.randomUUID().toString());
		} else {
			n.setChangedBy(me);
			n.setDateChanged(now);
		}
	}
	
	@Override
	@Transactional
	public void recordDeathNotificationEmail(org.openmrs.module.phsurveillance.domain.DeathNotification n, String to,
	        Date sent, String error) {
		if (n == null || n.getId() == null)
			return;
		n.setEmailTo(cut(to, 500));
		if (sent != null)
			n.setEmailSent(sent);
		n.setEmailError(error == null ? null : cut(error, 4000));
		deathReviewDao().saveNotification(n);
	}
	
	@Override
	@Transactional
	public void voidDeathNotification(org.openmrs.module.phsurveillance.domain.DeathNotification n, String reason) {
		if (n == null || n.getId() == null)
			throw new APIException("Unknown notification.");
		if (reason == null || reason.trim().isEmpty())
			throw new APIException("Write why the notification is voided.");
		n.setVoided(true);
		n.setVoidedBy(Context.getAuthenticatedUser());
		n.setDateVoided(new Date());
		n.setVoidReason(cut(reason.trim(), 255));
		deathReviewDao().saveNotification(n);
	}
	
	@Override
	@Transactional(readOnly = true)
	public List<org.openmrs.module.phsurveillance.domain.DeathReviewSignature> getDeathReviewSignatures(
	        org.openmrs.module.phsurveillance.domain.DeathReview review) {
		return review == null ? new ArrayList<org.openmrs.module.phsurveillance.domain.DeathReviewSignature>()
		        : deathReviewDao().getSignatures(review.getUuid());
	}
	
	private org.openmrs.module.phsurveillance.domain.DeathReviewSignature validLink(String token, boolean lock) {
		if (token == null || token.trim().length() < 20 || token.length() > 100)
			return null;
		String hash = tokenHash(token.trim());
		org.openmrs.module.phsurveillance.domain.DeathReviewSignature link = lock ? deathReviewDao()
		        .lockSignatureByTokenHash(hash) : deathReviewDao().getSignatureByTokenHash(hash);
		if (link == null || !link.isPending() || link.getExpires() == null || link.getExpires().before(new Date()))
			return null;
		return link;
	}
	
	static String tokenHash(String token) {
		try {
			byte[] digest = java.security.MessageDigest.getInstance("SHA-256").digest(token.getBytes("UTF-8"));
			StringBuilder hex = new StringBuilder();
			for (byte b : digest)
				hex.append(String.format("%02x", b));
			return hex.toString();
		}
		catch (Exception e) {
			throw new APIException("SHA-256 is not available", e);
		}
	}
	
	private static String cut(String value, int max) {
		return value == null ? null : value.length() > max ? value.substring(0, max) : value;
	}
	
	// ------------------------------------------------------------------ form workspaces
	
	private org.openmrs.module.phsurveillance.api.dao.FormWorkspaceDao formWorkspaceDao() {
		return Context.getRegisteredComponent("phsurveillance.FormWorkspaceDao",
		    org.openmrs.module.phsurveillance.api.dao.FormWorkspaceDao.class);
	}
	
	@Override
	@Transactional(readOnly = true)
	public List<org.openmrs.module.phsurveillance.domain.FormWorkspace> getFormWorkspaces(boolean includeRetired) {
		return formWorkspaceDao().getAll(includeRetired);
	}
	
	@Override
	@Transactional(readOnly = true)
	public org.openmrs.module.phsurveillance.domain.FormWorkspace getFormWorkspaceByUuid(String uuid) {
		return uuid == null || uuid.trim().isEmpty() ? null : formWorkspaceDao().getByUuid(uuid.trim());
	}
	
	@Override
	@Transactional
	public org.openmrs.module.phsurveillance.domain.FormWorkspace saveFormWorkspace(
	        org.openmrs.module.phsurveillance.domain.FormWorkspace w) {
		if (w == null)
			throw new APIException("No workspace to save.");
		String name = w.getName() == null ? "" : w.getName().trim();
		if (name.isEmpty())
			throw new APIException("Give the workspace a name.");
		if (name.length() > 255)
			throw new APIException("The workspace name is too long.");
		w.setName(name);
		if (!Boolean.TRUE.equals(w.getRetired()))
			for (org.openmrs.module.phsurveillance.domain.FormWorkspace other : formWorkspaceDao().getAll(false))
				if (other != w && !other.getUuid().equals(w.getUuid()) && other.getName().equalsIgnoreCase(name))
					throw new APIException("Another workspace is already named \"" + name + "\".");
		org.openmrs.module.phsurveillance.formworkspace.FormWorkspaceDefinition d;
		try {
			d = org.openmrs.module.phsurveillance.formworkspace.FormWorkspaceDefinition.parse(w.getDefinition());
		}
		catch (IllegalArgumentException e) {
			throw new APIException(e.getMessage());
		}
		w.setDefinition(d.toJson());
		String privilege = w.getRequiredPrivilege() == null ? "" : w.getRequiredPrivilege().trim();
		if (!privilege.isEmpty() && Context.getUserService().getPrivilege(privilege) == null)
			throw new APIException("The privilege \"" + privilege + "\" does not exist on this server.");
		w.setRequiredPrivilege(privilege.isEmpty() ? null : privilege);
		java.util.List<String> locations = w.getLocationUuidList();
		w.setLocationUuids(locations.isEmpty() ? null : String.join(",", locations));
		if (w.getDescription() != null && w.getDescription().trim().length() > 1000)
			w.setDescription(w.getDescription().trim().substring(0, 1000));
		return formWorkspaceDao().save(w);
	}
	
	@Override
	@Transactional(readOnly = true)
	public List<Object[]> getFormWorkspaceFormChoices() {
		return formWorkspaceDao().getFormChoices();
	}
	
	static final String GENERAL_WORKSPACE_NAME = "General Actions and Forms";
	
	@Override
	@Transactional
	public org.openmrs.module.phsurveillance.domain.FormWorkspace ensureGeneralFormsWorkspace() {
		String uuid = org.openmrs.module.phsurveillance.formworkspace.FormWorkspaceDefinition.GENERAL_FORMS_UUID;
		org.openmrs.module.phsurveillance.domain.FormWorkspace w = formWorkspaceDao().getByUuid(uuid);
		if (w != null)
			return w;
		w = new org.openmrs.module.phsurveillance.domain.FormWorkspace();
		w.setUuid(uuid);
		String name = GENERAL_WORKSPACE_NAME;
		for (org.openmrs.module.phsurveillance.domain.FormWorkspace other : formWorkspaceDao().getAll(false))
			if (other.getName().equalsIgnoreCase(name))
				name = GENERAL_WORKSPACE_NAME + " (dashboard)";
		w.setName(name);
		w.setDescription("The links and forms of the patient dashboard's General Actions. Add or remove forms as needed.");
		w.setDefinition(org.openmrs.module.phsurveillance.formworkspace.FormWorkspaceDefinition.generalForms(
		    formWorkspaceDao().getGeneralActionForms()).toJson());
		return saveFormWorkspace(w);
	}
	
	// ---- Form import and export ----
	
	@Override
	@Transactional(readOnly = true)
	public List<Object[]> getFormTransferChoices() {
		return formWorkspaceDao().getHtmlFormList();
	}
	
	@Override
	@Transactional(readOnly = true)
	public String exportForms(List<String> formUuids, String serverName, List<String> warnings) {
		org.openmrs.module.phsurveillance.formworkspace.FormPackageInstaller.withPrivileges(true);
		try {
			org.openmrs.module.phsurveillance.formworkspace.FormPackageExporter e = new org.openmrs.module.phsurveillance.formworkspace.FormPackageExporter(
			        formWorkspaceDao());
			String json = e.export(formUuids, serverName);
			if (warnings != null)
				warnings.addAll(e.getWarnings());
			return json;
		}
		finally {
			org.openmrs.module.phsurveillance.formworkspace.FormPackageInstaller.withPrivileges(false);
		}
	}
	
	@Override
	@Transactional(readOnly = true)
	public org.openmrs.module.phsurveillance.formworkspace.FormPackageImport analyseFormPackage(String text,
	        String fileName, String hospitalUuid) {
		org.openmrs.module.phsurveillance.formworkspace.FormPackageInstaller.withPrivileges(true);
		try {
			return org.openmrs.module.phsurveillance.formworkspace.FormPackageImport.analyse(formWorkspaceDao(), text,
			    fileName, hospitalUuid);
		}
		finally {
			org.openmrs.module.phsurveillance.formworkspace.FormPackageInstaller.withPrivileges(false);
		}
	}
	
	@Override
	@Transactional
	public org.openmrs.module.phsurveillance.domain.FormImport installFormPackage(
	        org.openmrs.module.phsurveillance.formworkspace.FormPackageImport plan, java.util.Map<String, String> choices,
	        Object httpSession, boolean testOnly) {
		org.openmrs.module.phsurveillance.formworkspace.FormPackageInstaller.withPrivileges(true);
		try {
			return new org.openmrs.module.phsurveillance.formworkspace.FormPackageInstaller(formWorkspaceDao()).install(
			    plan, choices, httpSession, testOnly);
		}
		finally {
			org.openmrs.module.phsurveillance.formworkspace.FormPackageInstaller.withPrivileges(false);
		}
	}
	
	@Override
	@Transactional(readOnly = true)
	public List<org.openmrs.module.phsurveillance.domain.FormImport> getFormImports(int max) {
		return formWorkspaceDao().getFormImports(max);
	}
	
	@Override
	@Transactional(readOnly = true)
	public org.openmrs.module.phsurveillance.domain.FormImport getFormImportByUuid(String uuid) {
		return formWorkspaceDao().getFormImportByUuid(uuid);
	}
	
	@Override
	@Transactional
	public org.openmrs.module.phsurveillance.domain.FormImport undoFormImport(
	        org.openmrs.module.phsurveillance.domain.FormImport record) {
		org.openmrs.module.phsurveillance.formworkspace.FormPackageInstaller.withPrivileges(true);
		try {
			return new org.openmrs.module.phsurveillance.formworkspace.FormPackageInstaller(formWorkspaceDao()).undo(record);
		}
		finally {
			org.openmrs.module.phsurveillance.formworkspace.FormPackageInstaller.withPrivileges(false);
		}
	}
}

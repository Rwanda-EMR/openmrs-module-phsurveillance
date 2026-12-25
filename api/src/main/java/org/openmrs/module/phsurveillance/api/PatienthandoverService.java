package org.openmrs.module.phsurveillance.api;

import java.util.Collection;
import java.util.Date;
import java.util.List;
import java.util.Map;

import org.openmrs.Location;
import org.openmrs.User;
import org.openmrs.Person;
import org.openmrs.Patient;
import org.openmrs.annotation.Authorized;
import org.openmrs.api.APIException;
import org.openmrs.api.OpenmrsService;
import org.openmrs.module.phsurveillance.PatienthandoverConfig;
import org.openmrs.module.phsurveillance.domain.PatientHandover;
import org.openmrs.module.phsurveillance.domain.PharmacyHandover;
import org.openmrs.module.phsurveillance.domain.EmergencyTrolleyItem;
import org.openmrs.module.phsurveillance.domain.EmergencyTrolleyCatalogItem;
import org.openmrs.module.phsurveillance.domain.EmergencyTrolleyHandover;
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

public interface PatienthandoverService extends OpenmrsService {
	
	@Authorized(PatienthandoverConfig.MODULE_PRIVILEGE)
	HandoverTeamMember saveHandoverTeamMember(HandoverTeamMember member) throws APIException;
	
	@Authorized()
	List<HandoverTeamMember> getHandoverTeam(String handoverType, String transactionKey) throws APIException;
	
	/**
	 * Loads the teams of several transactions in one query.
	 * 
	 * @return a map from transaction key to its non-voided members; every requested key is present
	 */
	@Authorized()
	Map<String, List<HandoverTeamMember>> getHandoverTeams(String handoverType, Collection<String> transactionKeys)
	        throws APIException;
	
	/**
	 * Records the signature of an unsigned team member. The team rows are locked for the duration
	 * of the transaction so that concurrent signers are serialized and exactly one of them observes
	 * the completed team.
	 * 
	 * @return true when, after this signature, every outgoing and every receiving member has signed
	 * @throws APIException if the member is unknown, voided or already signed
	 */
	@Authorized()
	boolean signHandoverTeamMember(HandoverTeamMember member) throws APIException;
	
	@Authorized()
	PatientHandoverAuditEvent saveAuditEvent(PatientHandoverAuditEvent event) throws APIException;
	
	@Authorized()
	List<PatientHandoverAuditEvent> getAuditEventsByLocationAndDateRange(Location location, Date fromDate, Date toDate)
	        throws APIException;
	
	@Authorized()
	PatientHandover getPatientHandoverByUuid(String uuid) throws APIException;
	
	@Authorized(PatienthandoverConfig.MODULE_PRIVILEGE)
	PatientHandover savePatientHandover(PatientHandover handover) throws APIException;
	
	@Authorized(PatienthandoverConfig.MODULE_PRIVILEGE)
	List<PatientHandover> savePatientHandovers(List<PatientHandover> handovers) throws APIException;
	
	@Authorized(PatienthandoverConfig.MODULE_PRIVILEGE)
	List<PatientHandover> savePatientHandovers(List<PatientHandover> handovers, List<EmergencyTrolleyItem> trolleyItems)
	        throws APIException;
	
	@Authorized()
	List<EmergencyTrolleyItem> getTrolleyItemsByBatchUuid(String batchUuid) throws APIException;
	
	@Authorized()
	List<PatientHandover> getHandoversByBatchUuid(String batchUuid) throws APIException;
	
	@Authorized()
	List<PatientHandover> getPatientHandoversByPatient(Patient patient) throws APIException;
	
	/**
	 * Laboratory orders requested in [from, to) at the given locations (encounter location of the
	 * order), with results, cancellations, sample receipt and the names to display them.
	 */
	@Authorized(PatienthandoverConfig.PRIVILEGE_VIEW_REPORTS)
	org.openmrs.module.phsurveillance.lab.LabReportData getLabReportData(Date from, Date to, List<Integer> locationIds)
	        throws APIException;
	
	/**
	 * Laboratory tests ordered since the date, as test concept id -> number of orders, most ordered
	 * first. Empty when the lab order type is not configured.
	 */
	@Authorized(PatienthandoverConfig.PRIVILEGE_VIEW_REPORTS)
	Map<Integer, Integer> getOrderedLabTests(Date since) throws APIException;
	
	// ------------------------------------------------------------------ administration
	
	/**
	 * Per record type (PATIENT, PHARMACY, TROLLEY, EQUIPMENT, LABORATORY, FLASH): {active, pending,
	 * voided}.
	 */
	@Authorized(PatienthandoverConfig.PRIVILEGE_ADMINISTER)
	Map<String, long[]> getAdminCounts() throws APIException;
	
	/** One page of records matching the query: {List of AdminRecord, Integer total}. */
	@Authorized(PatienthandoverConfig.PRIVILEGE_ADMINISTER)
	Object[] getAdminRecords(org.openmrs.module.phsurveillance.admin.AdminQuery query) throws APIException;
	
	@Authorized(PatienthandoverConfig.PRIVILEGE_ADMINISTER)
	org.openmrs.module.phsurveillance.admin.AdminRecord getAdminRecord(String type, String key) throws APIException;
	
	/**
	 * The stored rows behind an administration record, voided ones included: every patient handover
	 * of a batch (key = batch uuid, or the handover uuid when it has no batch), otherwise the one
	 * pharmacy, trolley, equipment, laboratory handover or flash report. Empty when not found.
	 */
	@Authorized(PatienthandoverConfig.PRIVILEGE_ADMINISTER)
	List<Object> getAdminRows(String type, String key) throws APIException;
	
	/**
	 * Changes the shift, receiving provider and/or status of a record (all rows of a patient
	 * batch). Null leaves a value as it is. The reason is kept in the audit log.
	 */
	@Authorized(PatienthandoverConfig.PRIVILEGE_ADMINISTER)
	void updateAdminRecord(String type, String key, String shift, Integer receivingProviderId, String status, String reason)
	        throws APIException;
	
	/** Voids (hides everywhere, restorable) a record, or every row of a patient batch. */
	@Authorized(PatienthandoverConfig.PRIVILEGE_ADMINISTER)
	void voidAdminRecord(String type, String key, String reason) throws APIException;
	
	@Authorized(PatienthandoverConfig.PRIVILEGE_ADMINISTER)
	void restoreAdminRecord(String type, String key) throws APIException;
	
	/** Permanently deletes a voided record with its items and team; returns the rows removed. */
	@Authorized(PatienthandoverConfig.PRIVILEGE_ADMINISTER)
	int purgeAdminRecord(String type, String key) throws APIException;
	
	@Authorized(PatienthandoverConfig.PRIVILEGE_ADMINISTER)
	List<Map<String, Object>> getAllHandoverDrafts() throws APIException;
	
	@Authorized(PatienthandoverConfig.PRIVILEGE_ADMINISTER)
	void deleteHandoverDraft(String uuid) throws APIException;
	
	@Authorized(PatienthandoverConfig.PRIVILEGE_ADMINISTER)
	int deleteHandoverDraftsOlderThan(Date cutoff) throws APIException;
	
	@Authorized(PatienthandoverConfig.PRIVILEGE_ADMINISTER)
	long countHandoverDraftsOlderThan(Date cutoff) throws APIException;
	
	/**
	 * Audit events, newest first: {List of rows (eventDate, eventType, user, location, record,
	 * successful, details), Integer total}.
	 */
	@Authorized(PatienthandoverConfig.PRIVILEGE_ADMINISTER)
	Object[] getAuditEvents(String eventType, Date from, Date to, int first, int max) throws APIException;
	
	@Authorized(PatienthandoverConfig.PRIVILEGE_ADMINISTER)
	List<String> getAuditEventTypes() throws APIException;
	
	/** Whether a database table can be read, for the configuration check. */
	@Authorized(PatienthandoverConfig.PRIVILEGE_ADMINISTER)
	boolean isTableReadable(String table) throws APIException;
	
	/** The flash report of a ward for a date and shift, or null. */
	@Authorized(PatienthandoverConfig.PRIVILEGE_CREATE)
	org.openmrs.module.phsurveillance.domain.FlashReport getFlashReport(Location location, Date reportDate, String shift)
	        throws APIException;
	
	/** The ward's most recent flash report (used to remember its service), or null. */
	@Authorized(PatienthandoverConfig.PRIVILEGE_CREATE)
	org.openmrs.module.phsurveillance.domain.FlashReport getLatestFlashReport(Location location) throws APIException;
	
	/** The flash report attached to a patient handover batch, or null. */
	@Authorized(PatienthandoverConfig.PRIVILEGE_VIEW)
	org.openmrs.module.phsurveillance.domain.FlashReport getFlashReportByBatch(String batchUuid) throws APIException;
	
	/** All wards' flash reports of a date, both shifts, oldest first. */
	@Authorized(PatienthandoverConfig.PRIVILEGE_VIEW)
	List<org.openmrs.module.phsurveillance.domain.FlashReport> getFlashReports(Date reportDate) throws APIException;
	
	@Authorized(PatienthandoverConfig.PRIVILEGE_CREATE)
	org.openmrs.module.phsurveillance.domain.FlashReport saveFlashReport(
	        org.openmrs.module.phsurveillance.domain.FlashReport report) throws APIException;
	
	/** The unsubmitted Make Handover form of a user at a location and care setting, or null. */
	@Authorized(PatienthandoverConfig.PRIVILEGE_CREATE)
	PatientHandoverDraft getPatientHandoverDraft(User user, Location location, String careSetting) throws APIException;
	
	@Authorized(PatienthandoverConfig.PRIVILEGE_CREATE)
	PatientHandoverDraft savePatientHandoverDraft(PatientHandoverDraft draft) throws APIException;
	
	/** Removes the user's draft for a location and care setting, if any (after submit or discard). */
	@Authorized(PatienthandoverConfig.PRIVILEGE_CREATE)
	void deletePatientHandoverDraft(User user, Location location, String careSetting) throws APIException;
	
	/**
	 * Suggested Situation/Background/Assessment/Recommendation text for each patient, built from
	 * the concepts configured in the phsurveillance.sbar.* global properties (latest value of each
	 * within the look-back window), falling back to the patient's previous handover. Returns an
	 * empty map when pre-filling is disabled.
	 * 
	 * @return patientId -> field name (situation, background, assessment, recommendation) ->
	 *         suggestion
	 */
	@Authorized(PatienthandoverConfig.PRIVILEGE_CREATE)
	Map<Integer, Map<String, SbarSuggestionBuilder.Suggestion>> getSbarSuggestions(List<Patient> patients)
	        throws APIException;
	
	/**
	 * As {@link #getSbarSuggestions(List)}, but patients in {@code anyTimePatientIds} use their
	 * latest values even when saved before their current admission (used for manually added
	 * patients whose admission-limited text is empty).
	 */
	@Authorized()
	Map<Integer, Map<String, SbarSuggestionBuilder.Suggestion>> getSbarSuggestions(List<Patient> patients,
	        java.util.Collection<Integer> anyTimePatientIds) throws APIException;
	
	/**
	 * Plain-text explanation of the SBAR pre-fill for one patient: the admission time and, for
	 * every configured concept, its latest value, when it was saved and whether it is used. Lines
	 * starting with "# " are headings.
	 */
	@Authorized(PatienthandoverConfig.PRIVILEGE_CREATE)
	List<String> explainSbarSuggestions(Patient patient) throws APIException;
	
	/**
	 * The titles that SBAR pre-fill puts in front of values: the display names of every concept
	 * configured for Situation, Background, Assessment and Recommendation (all alternatives). Used
	 * by "Remove titles" on the Make Patient Handover page.
	 * 
	 * @return title -> true when it may be removed; false for titles that must stay because the
	 *         value means nothing without them (numeric concepts such as vital signs)
	 */
	@Authorized(PatienthandoverConfig.PRIVILEGE_CREATE)
	Map<String, Boolean> getSbarTitles() throws APIException;
	
	@Authorized()
	List<PatientHandover> getRecentHandoversByLocation(Location location, String careSetting, int limit) throws APIException;
	
	@Authorized()
	List<PatientHandover> getHandoversByLocationAndDateRange(Location location, Date fromDate, Date toDate)
	        throws APIException;
	
	@Authorized()
	List<Integer> getActivePatientIdsByEncounterLocations(List<Integer> locationIds, Date minimumEncounterDate)
	        throws APIException;
	
	/**
	 * Patients with an active visit at the given locations whose visit started in [from,
	 * toExclusive). Either bound may be null.
	 */
	@Authorized()
	List<Integer> getActivePatientIdsByEncounterLocations(List<Integer> locationIds, Date from, Date toExclusive)
	        throws APIException;
	
	/**
	 * Patients currently at the given locations who have an encounter on or after
	 * {@code encounterSince}, most recently seen first. Each patient is in one place only: the ward
	 * they were admitted or transferred into (open visit, not discharged, as the O3 ward app reads
	 * it), whatever location their latest encounter was saved at; otherwise (never admitted, or
	 * admitted at a parent location such as the hospital) where their latest encounter was saved.
	 * Admission types come from phsurveillance.ward.admissionEncounterTypes; when it is empty, or
	 * when admission bounds are given, only the latest encounter location is used and the bounds
	 * additionally require an encounter at one of the locations in [admittedFrom, admittedBefore).
	 */
	@Authorized()
	List<Integer> getActivePatientIdsWithRecentEncounters(List<Integer> locationIds, Date encounterSince, Date admittedFrom,
	        Date admittedBefore) throws APIException;
	
	/**
	 * Current admission date of each patient, from encounters only (visits are ignored because they
	 * are often left open): the later of the latest admission-form encounter and the start of the
	 * current stretch of care (encounters with no gap longer than the episode gap). Patients
	 * without encounters are absent.
	 */
	@Authorized()
	Map<Integer, Date> getAdmissionDates(List<Integer> patientIds) throws APIException;
	
	/** Non-voided patients for the given ids, loaded in bulk, in the order of the ids. */
	@Authorized()
	List<Patient> getPatientsByIds(List<Integer> patientIds) throws APIException;
	
	@Authorized()
	List<Integer> searchActivePatientIds(String query, int limit) throws APIException;
	
	@Authorized()
	List<EmergencyTrolleyCatalogItem> getActiveTrolleyCatalog(Location location) throws APIException;
	
	@Authorized()
	List<EmergencyTrolleyUnit> getActiveTrolleyUnits(Location location) throws APIException;
	
	@Authorized()
	EmergencyTrolleyUnit getTrolleyUnit(Integer id) throws APIException;
	
	@Authorized(PatienthandoverConfig.PRIVILEGE_MANAGE)
	EmergencyTrolleyUnit saveTrolleyUnit(EmergencyTrolleyUnit trolley) throws APIException;
	
	@Authorized()
	List<EmergencyTrolleyCatalogItem> getActiveTrolleyCatalog(EmergencyTrolleyUnit trolley) throws APIException;
	
	@Authorized()
	EmergencyTrolleyCatalogItem getTrolleyCatalogItem(Integer id) throws APIException;
	
	@Authorized(PatienthandoverConfig.PRIVILEGE_MANAGE)
	EmergencyTrolleyCatalogItem saveTrolleyCatalogItem(EmergencyTrolleyCatalogItem item) throws APIException;
	
	@Authorized()
	EmergencyTrolleyCatalogItem findTrolleyCatalogItem(Location location, String itemName) throws APIException;
	
	@Authorized()
	List<EmergencyTrolleyHandover> getTrolleyHandovers(Location location, int limit) throws APIException;
	
	@Authorized()
	EmergencyTrolleyHandover getTrolleyHandoverByUuid(String uuid) throws APIException;
	
	@Authorized(PatienthandoverConfig.PRIVILEGE_CREATE)
	EmergencyTrolleyHandover saveTrolleyHandover(EmergencyTrolleyHandover handover) throws APIException;
	
	/** Saves a new trolley handover together with its team in a single transaction. */
	@Authorized(PatienthandoverConfig.PRIVILEGE_CREATE)
	EmergencyTrolleyHandover saveTrolleyHandover(EmergencyTrolleyHandover handover, List<HandoverTeamMember> team)
	        throws APIException;
	
	/**
	 * Marks a pending trolley handover as received and copies the handed quantities to the trolley
	 * catalogue. The handover row is locked first; a handover that is no longer pending (already
	 * received or cancelled) is rejected.
	 * 
	 * @throws APIException if the handover is not pending
	 */
	@Authorized(PatienthandoverConfig.PRIVILEGE_RECEIVE)
	EmergencyTrolleyHandover receiveTrolleyHandover(EmergencyTrolleyHandover handover) throws APIException;
	
	@Authorized(PatienthandoverConfig.PRIVILEGE_MANAGE)
	EmergencyTrolleyImport saveTrolleyImport(EmergencyTrolleyImport trolleyImport) throws APIException;
	
	@Authorized(PatienthandoverConfig.PRIVILEGE_CREATE)
	PharmacyHandover savePharmacyHandover(PharmacyHandover handover) throws APIException;
	
	@Authorized()
	List<PharmacyHandover> getPharmacyHandovers(Location location, int limit) throws APIException;
	
	@Authorized()
	List<PharmacyHandover> getPendingPharmacyHandovers(Location location, Person receivingPerson, int limit)
	        throws APIException;
	
	@Authorized()
	List<PharmacyHandover> getPendingPharmacyTeamHandovers(Location location, Person person, int limit) throws APIException;
	
	@Authorized()
	PharmacyHandover getPharmacyHandoverByUuid(String uuid) throws APIException;
	
	@Authorized()
	List<EquipmentItem> getActiveEquipment(Location location) throws APIException;
	
	@Authorized(PatienthandoverConfig.PRIVILEGE_CREATE)
	EquipmentItem saveEquipmentItem(EquipmentItem item) throws APIException;
	
	@Authorized()
	EquipmentHandover getEquipmentHandoverByUuid(String uuid) throws APIException;
	
	@Authorized()
	List<EquipmentHandover> getEquipmentHandovers(Location location, int limit) throws APIException;
	
	@Authorized(PatienthandoverConfig.PRIVILEGE_CREATE)
	EquipmentHandover saveEquipmentHandover(EquipmentHandover handover) throws APIException;
	
	/** Saves a new equipment handover together with its team in a single transaction. */
	@Authorized(PatienthandoverConfig.PRIVILEGE_CREATE)
	EquipmentHandover saveEquipmentHandover(EquipmentHandover handover, List<HandoverTeamMember> team) throws APIException;
	
	@Authorized()
	List<PendingLaboratoryPatient> getPendingLaboratoryPatients(List<Integer> locationIds, Integer orderTypeId,
	        Integer patientId, String search, Date fromDate, Date toDate, int limit) throws APIException;
	
	@Authorized(PatienthandoverConfig.PRIVILEGE_CREATE)
	LaboratoryHandover saveLaboratoryHandover(LaboratoryHandover handover) throws APIException;
	
	/** Saves a new laboratory handover together with its team in a single transaction. */
	@Authorized(PatienthandoverConfig.PRIVILEGE_CREATE)
	LaboratoryHandover saveLaboratoryHandover(LaboratoryHandover handover, List<HandoverTeamMember> team)
	        throws APIException;
	
	@Authorized()
	LaboratoryHandover getLaboratoryHandoverByUuid(String uuid) throws APIException;
	
	@Authorized()
	List<LaboratoryHandover> getLaboratoryHandovers(Location location, int limit) throws APIException;
	
	// ------------------------------------------------------------------ Child death review
	
	/**
	 * Children who died in the period, as rows {patient id, death date or null, birthdate or null,
	 * gender, latest child death notification date or null, latest death review form date or null}
	 * (see DeathReviewDao#findDeaths).
	 */
	@Authorized(PatienthandoverConfig.PRIVILEGE_DEATH_REVIEW)
	List<Object[]> findChildDeaths(Date from, Date toExclusive, List<String> notificationTypeUuids,
	        List<String> reviewTypeUuids) throws APIException;
	
	/** Location of the patient's latest encounter up to a day after the death, or null. */
	@Authorized(PatienthandoverConfig.PRIVILEGE_DEATH_REVIEW)
	Integer getDeathLocationId(Integer patientId, Date death) throws APIException;
	
	@Authorized(PatienthandoverConfig.PRIVILEGE_DEATH_REVIEW)
	org.openmrs.module.phsurveillance.domain.DeathReview getDeathReviewByUuid(String uuid) throws APIException;
	
	/** The patient's child death review that is not voided, or null. */
	@Authorized(PatienthandoverConfig.PRIVILEGE_DEATH_REVIEW)
	org.openmrs.module.phsurveillance.domain.DeathReview getActiveDeathReview(Patient patient) throws APIException;
	
	/** The patient's review of this type (DeathReview.TYPE_*) that is not voided, or null. */
	@Authorized(PatienthandoverConfig.PRIVILEGE_DEATH_REVIEW)
	org.openmrs.module.phsurveillance.domain.DeathReview getActiveDeathReview(Patient patient, String reviewType)
	        throws APIException;
	
	/** Child reviews started in the period, voided ones included (to number the audits of a month). */
	@Authorized(PatienthandoverConfig.PRIVILEGE_DEATH_REVIEW)
	List<org.openmrs.module.phsurveillance.domain.DeathReview> getDeathReviewsCreated(Date from, Date toExclusive)
	        throws APIException;
	
	/** Child reviews of deaths in the period, most recent death first. */
	@Authorized(PatienthandoverConfig.PRIVILEGE_DEATH_REVIEW)
	List<org.openmrs.module.phsurveillance.domain.DeathReview> getDeathReviews(Date from, Date toExclusive)
	        throws APIException;
	
	/** Reviews of this type of deaths in the period, most recent death first. */
	@Authorized(PatienthandoverConfig.PRIVILEGE_DEATH_REVIEW)
	List<org.openmrs.module.phsurveillance.domain.DeathReview> getDeathReviews(Date from, Date toExclusive, String reviewType)
	        throws APIException;
	
	/**
	 * Starts a review with its chair and members in one transaction: EMR users sit as their
	 * account's person; for people without an EMR account a person record is made (or an earlier
	 * one reused). Refuses a second active review of the same patient and type.
	 */
	@Authorized(PatienthandoverConfig.PRIVILEGE_DEATH_REVIEW)
	org.openmrs.module.phsurveillance.domain.DeathReview startDeathReview(
	        org.openmrs.module.phsurveillance.domain.DeathReview review,
	        org.openmrs.module.phsurveillance.deathreview.Participant chair,
	        List<org.openmrs.module.phsurveillance.deathreview.Participant> members) throws APIException;
	
	/**
	 * Adds participants to an open review's committee in the role (CHAIR or MEMBER), with their
	 * details. People already on the committee are skipped (their details are updated).
	 * 
	 * @return the seats added
	 */
	@Authorized(PatienthandoverConfig.PRIVILEGE_DEATH_REVIEW)
	List<HandoverTeamMember> addDeathReviewParticipants(org.openmrs.module.phsurveillance.domain.DeathReview review,
	        List<org.openmrs.module.phsurveillance.deathreview.Participant> people, String role) throws APIException;
	
	/** Saves the designation, institution and phone of a committee seat of an open review. */
	@Authorized(PatienthandoverConfig.PRIVILEGE_DEATH_REVIEW)
	void saveDeathReviewMemberDetails(org.openmrs.module.phsurveillance.domain.DeathReview review, Integer memberId,
	        org.openmrs.module.phsurveillance.deathreview.Participant details) throws APIException;
	
	/** Details of a review's committee: team member id -> details (external, designation...). */
	@Authorized(PatienthandoverConfig.PRIVILEGE_DEATH_REVIEW)
	Map<Integer, org.openmrs.module.phsurveillance.deathreview.Participant> getDeathReviewMemberDetails(
	        org.openmrs.module.phsurveillance.domain.DeathReview review) throws APIException;
	
	/** Outside participants of earlier reviews (one per person, latest details), to add again. */
	@Authorized(PatienthandoverConfig.PRIVILEGE_DEATH_REVIEW)
	List<org.openmrs.module.phsurveillance.deathreview.Participant> getDeathReviewExternalPeople() throws APIException;
	
	// ------------------------------------------------------------------ maternal death notification
	
	@Authorized(PatienthandoverConfig.PRIVILEGE_DEATH_REVIEW)
	org.openmrs.module.phsurveillance.domain.DeathNotification getDeathNotificationByUuid(String uuid) throws APIException;
	
	/** The patient's notification of this type that is not voided, or null. */
	@Authorized(PatienthandoverConfig.PRIVILEGE_DEATH_REVIEW)
	org.openmrs.module.phsurveillance.domain.DeathNotification getActiveDeathNotification(Patient patient, String type)
	        throws APIException;
	
	/** Notifications of deaths in the period (drafts without a date: started in the period). */
	@Authorized(PatienthandoverConfig.PRIVILEGE_DEATH_REVIEW)
	List<org.openmrs.module.phsurveillance.domain.DeathNotification> getDeathNotifications(Date from, Date toExclusive,
	        String type) throws APIException;
	
	/**
	 * Saves a draft notification with its answers (already cleaned). Refuses a second active
	 * notification of the patient, and changes to a notification already sent.
	 */
	@Authorized(PatienthandoverConfig.PRIVILEGE_DEATH_REVIEW)
	org.openmrs.module.phsurveillance.domain.DeathNotification saveDeathNotificationDraft(
	        org.openmrs.module.phsurveillance.domain.DeathNotification notification, Map<String, String> answers)
	        throws APIException;
	
	/**
	 * Signs and closes the notification: the logged-in user is the notifier, now is the date and
	 * time of notification, the drawn signature (PNG data URL) is kept. The answers must be
	 * complete. After this the notification can no longer change.
	 */
	@Authorized(PatienthandoverConfig.PRIVILEGE_DEATH_REVIEW)
	org.openmrs.module.phsurveillance.domain.DeathNotification signDeathNotification(
	        org.openmrs.module.phsurveillance.domain.DeathNotification notification, Map<String, String> answers,
	        String signatureImage) throws APIException;
	
	/** Records an e-mail attempt of the notification: to whom, when it went, or the error. */
	@Authorized(PatienthandoverConfig.PRIVILEGE_DEATH_REVIEW)
	void recordDeathNotificationEmail(org.openmrs.module.phsurveillance.domain.DeathNotification notification, String to,
	        Date sent, String error) throws APIException;
	
	/** Voids a notification (administrators), with the reason. */
	@Authorized(PatienthandoverConfig.PRIVILEGE_ADMINISTER)
	void voidDeathNotification(org.openmrs.module.phsurveillance.domain.DeathNotification notification, String reason)
	        throws APIException;
	
	/** Open reviews where the person still has to sign. */
	@Authorized(PatienthandoverConfig.PRIVILEGE_DEATH_REVIEW)
	List<org.openmrs.module.phsurveillance.domain.DeathReview> getDeathReviewsAwaitingSignature(Person person)
	        throws APIException;
	
	/**
	 * Saves a review and its new committee members in one transaction. Refuses a second active
	 * review of the same patient.
	 */
	@Authorized(PatienthandoverConfig.PRIVILEGE_DEATH_REVIEW)
	org.openmrs.module.phsurveillance.domain.DeathReview saveDeathReview(
	        org.openmrs.module.phsurveillance.domain.DeathReview review, List<HandoverTeamMember> newMembers)
	        throws APIException;
	
	/**
	 * Saves the answers of the review's death review form (already cleaned by DeathAuditForm).
	 * Refuses when the review is completed or voided. Records when and by whom the answers changed.
	 * 
	 * @return true when the answers changed
	 */
	@Authorized(PatienthandoverConfig.PRIVILEGE_DEATH_REVIEW)
	boolean saveDeathReviewForm(org.openmrs.module.phsurveillance.domain.DeathReview review,
	        java.util.Map<String, String> answers) throws APIException;
	
	/**
	 * Records the signature of the logged-in member. The review row and its committee are locked so
	 * that two signatures never race. The death review form must be complete. When the member is
	 * the chair the review is closed, with the chair's note.
	 * 
	 * @param formComplete whether every required question of the form is answered
	 * @return true when this signature closed the review
	 */
	@Authorized(PatienthandoverConfig.PRIVILEGE_DEATH_REVIEW)
	boolean signDeathReview(org.openmrs.module.phsurveillance.domain.DeathReview review, HandoverTeamMember member,
	        boolean formComplete, String closeNote, String ipAddress, String userAgent) throws APIException;
	
	/**
	 * Creates a one-time link for a committee member to sign on a smart device (phone or tablet)
	 * without logging in. Any earlier unused link of the member stops working. Only the SHA-256 of
	 * the token is stored.
	 * 
	 * @return the token to put in the link (shown once)
	 */
	@Authorized(PatienthandoverConfig.PRIVILEGE_DEATH_REVIEW)
	String createDeathReviewSigningLink(org.openmrs.module.phsurveillance.domain.DeathReview review,
	        HandoverTeamMember member, int validHours) throws APIException;
	
	/**
	 * What a smart-device signing link shows: keys "link", "review", "member", "team". Null when
	 * the token is unknown, used, cancelled or expired. No privilege: the token is the permission.
	 */
	Map<String, Object> getDeathReviewSigningRequest(String token);
	
	/**
	 * Creates a one-time link (24 h) for a person of a handover team to sign by hand, on this
	 * computer (their own session) or on their phone (their own password). Returns the code.
	 */
	@Authorized()
	String createHandoverSignLink(String handoverType, String transactionKey, Person person, int validHours);
	
	/**
	 * A usable handover signing link: keys "type", "key", "personId", "expires", "userId", "login";
	 * null when unknown, used, cancelled or expired. No privilege: the code is the permission to
	 * see the page; signing needs the person's own login.
	 */
	Map<String, Object> getHandoverSignLink(String token);
	
	/**
	 * Marks the link used with the drawn signature, after the logged-in person signed the handover.
	 * False if the link was used meanwhile or belongs to someone else.
	 */
	@Authorized()
	boolean useHandoverSignLink(String token, String signatureImage, String ipAddress, String userAgent);
	
	/** Handwritten signatures of a handover's team: person id -> PNG data URL. */
	@Authorized()
	Map<Integer, String> getHandoverSignImages(String handoverType, String transactionKey);
	
	/** Handwritten signatures of many handovers in one query: key -> (person id -> PNG data URL). */
	@Authorized()
	Map<String, Map<Integer, String>> getHandoverSignImagesFor(String handoverType,
	        java.util.Collection<String> transactionKeys);
	
	/** Persons with an active EMR account: only they can be on a death review committee. */
	@Authorized()
	java.util.Set<Integer> getPersonIdsWithUserAccount();
	
	/** True when the person has an active EMR user account (one small query). */
	@Authorized()
	boolean hasUserAccount(Integer personId);
	
	/**
	 * The person who signs for this team member: the person itself when it has an active EMR
	 * account, else the person of the staff member's account (a provider registered with a separate
	 * person record, matched by provider identifier = login, or by one exact name match).
	 */
	@Authorized()
	org.openmrs.Person getSigningPerson(org.openmrs.Person person);
	
	/** True when the person's EMR account exists but is disabled. */
	@Authorized()
	boolean hasDisabledUserAccount(Integer personId);
	
	/**
	 * Moves the unsigned seats of a handover whose person has no EMR account to the person of the
	 * matching account (see {@link #getSigningPerson}), so that staff member can sign.
	 * 
	 * @return how many seats were moved
	 */
	@Authorized()
	int linkHandoverTeamToAccounts(String handoverType, String transactionKey);
	
	/** Active EMR accounts for the committee pickers: user id, login, person id and names. */
	@Authorized(PatienthandoverConfig.PRIVILEGE_DEATH_REVIEW)
	List<Object[]> getDeathReviewCommitteeAccounts();
	
	/** The person of an active EMR account (a committee seat is the account's own person), or null. */
	@Authorized(PatienthandoverConfig.PRIVILEGE_DEATH_REVIEW)
	org.openmrs.Person getDeathReviewAccountPerson(Integer userId);
	
	/**
	 * Signs with a smart-device link: checks the link (unused, not expired), that the review is
	 * open and its form complete, and the signing order (the chair last, or with a note); records
	 * the typed name, the handwritten signature (PNG data URL), the IP address and the device. No
	 * privilege: the token is the permission.
	 * 
	 * @return true when this signature (the chair's) closed the review
	 */
	boolean signDeathReviewOnDevice(String token, String signedName, String signatureImage, String closeNote,
	        String ipAddress, String userAgent) throws APIException;
	
	/** How the review's committee signed (and pending device links), oldest first. */
	@Authorized(PatienthandoverConfig.PRIVILEGE_DEATH_REVIEW)
	List<org.openmrs.module.phsurveillance.domain.DeathReviewSignature> getDeathReviewSignatures(
	        org.openmrs.module.phsurveillance.domain.DeathReview review) throws APIException;
	
	// ------------------------------------------------------------------ form workspaces
	
	/** Form workspaces, by name (retired ones last when included). */
	@Authorized(value = { org.openmrs.module.phsurveillance.domain.FormWorkspace.PRIVILEGE_USE,
	        org.openmrs.module.phsurveillance.domain.FormWorkspace.PRIVILEGE_MANAGE }, requireAll = false)
	List<org.openmrs.module.phsurveillance.domain.FormWorkspace> getFormWorkspaces(boolean includeRetired)
	        throws APIException;
	
	@Authorized(value = { org.openmrs.module.phsurveillance.domain.FormWorkspace.PRIVILEGE_USE,
	        org.openmrs.module.phsurveillance.domain.FormWorkspace.PRIVILEGE_MANAGE }, requireAll = false)
	org.openmrs.module.phsurveillance.domain.FormWorkspace getFormWorkspaceByUuid(String uuid) throws APIException;
	
	/**
	 * Saves a workspace after checking it: a name not used by another workspace that is not
	 * retired, a valid definition (stored cleaned), and a required privilege that exists.
	 */
	@Authorized(org.openmrs.module.phsurveillance.domain.FormWorkspace.PRIVILEGE_MANAGE)
	org.openmrs.module.phsurveillance.domain.FormWorkspace saveFormWorkspace(
	        org.openmrs.module.phsurveillance.domain.FormWorkspace workspace) throws APIException;
	
	/**
	 * Forms that can be put in a workspace: rows {form id, uuid, name, version, encounter type,
	 * published}.
	 */
	@Authorized(org.openmrs.module.phsurveillance.domain.FormWorkspace.PRIVILEGE_MANAGE)
	List<Object[]> getFormWorkspaceFormChoices() throws APIException;
	
	/**
	 * Makes the General Forms workspace (forms of the dashboard's General Actions) when it does not
	 * exist yet, retired or not; returns it.
	 */
	@Authorized(org.openmrs.module.phsurveillance.domain.FormWorkspace.PRIVILEGE_MANAGE)
	org.openmrs.module.phsurveillance.domain.FormWorkspace ensureGeneralFormsWorkspace() throws APIException;
	
	// ---- Form import and export (Form Workspaces) ----
	
	/**
	 * Forms with an HTML form: {uuid, name, version, encounter type, published, retired, changed,
	 * description}.
	 */
	@Authorized(org.openmrs.module.phsurveillance.domain.FormImport.PRIVILEGE)
	List<Object[]> getFormTransferChoices() throws APIException;
	
	/**
	 * A package (JSON) of the forms, with the concepts, encounter types, locations and other
	 * metadata they use; warnings found are added to the given list.
	 */
	@Authorized(org.openmrs.module.phsurveillance.domain.FormImport.PRIVILEGE)
	String exportForms(List<String> formUuids, String serverName, List<String> warnings) throws APIException;
	
	/** Checks a package against this server; changes nothing. */
	@Authorized(org.openmrs.module.phsurveillance.domain.FormImport.PRIVILEGE)
	org.openmrs.module.phsurveillance.formworkspace.FormPackageImport analyseFormPackage(String text, String fileName,
	        String hospitalUuid) throws APIException;
	
	/**
	 * Installs a checked package, all or nothing. With testOnly everything is done, the forms are
	 * test-opened, then all is rolled back ({@code FormPackageInstaller.TestOnly} is thrown).
	 */
	@Authorized(org.openmrs.module.phsurveillance.domain.FormImport.PRIVILEGE)
	org.openmrs.module.phsurveillance.domain.FormImport installFormPackage(
	        org.openmrs.module.phsurveillance.formworkspace.FormPackageImport plan, java.util.Map<String, String> choices,
	        Object httpSession, boolean testOnly) throws APIException;
	
	@Authorized(org.openmrs.module.phsurveillance.domain.FormImport.PRIVILEGE)
	List<org.openmrs.module.phsurveillance.domain.FormImport> getFormImports(int max) throws APIException;
	
	@Authorized(org.openmrs.module.phsurveillance.domain.FormImport.PRIVILEGE)
	org.openmrs.module.phsurveillance.domain.FormImport getFormImportByUuid(String uuid) throws APIException;
	
	/** Puts back the forms replaced by an import, retires the forms it created. */
	@Authorized(org.openmrs.module.phsurveillance.domain.FormImport.PRIVILEGE)
	org.openmrs.module.phsurveillance.domain.FormImport undoFormImport(
	        org.openmrs.module.phsurveillance.domain.FormImport record) throws APIException;
}

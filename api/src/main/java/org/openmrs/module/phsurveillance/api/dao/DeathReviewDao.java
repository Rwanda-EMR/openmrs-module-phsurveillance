package org.openmrs.module.phsurveillance.api.dao;

import java.util.ArrayList;
import java.util.Date;
import java.util.List;

import org.hibernate.criterion.Order;
import org.hibernate.criterion.Restrictions;
import org.openmrs.Patient;
import org.openmrs.Person;
import org.openmrs.api.db.hibernate.DbSession;
import org.openmrs.api.db.hibernate.DbSessionFactory;
import org.openmrs.module.phsurveillance.deathreview.DeathReviewRules;
import org.openmrs.module.phsurveillance.domain.DeathReview;
import org.openmrs.module.phsurveillance.domain.DeathReviewSignature;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Repository;

/** Data access of the child death review (see {@link DeathReview}). */
@Repository("phsurveillance.DeathReviewDao")
public class DeathReviewDao {
	
	@Autowired
	private DbSessionFactory sessionFactory;
	
	private DbSession session() {
		return sessionFactory.getCurrentSession();
	}
	
	/**
	 * Children who died in the period: patients recorded as dead with a death date in the period,
	 * plus patients with a child death notification or a filled death review form (encounter type
	 * uuids) in the period. Rows {patient id, death date or null, birthdate or null, gender, latest
	 * notification date or null, latest review form date or null}; the age range is checked by the
	 * caller.
	 */
	@SuppressWarnings("unchecked")
	public List<Object[]> findDeaths(Date from, Date toExclusive, List<String> notificationTypeUuids,
	        List<String> reviewTypeUuids) {
		boolean notification = notificationTypeUuids != null && !notificationTypeUuids.isEmpty();
		boolean reviewed = reviewTypeUuids != null && !reviewTypeUuids.isEmpty();
		String sql = "select p.person_id, p.death_date, p.birthdate, p.gender, "
		        + (notification ? latest(":notification") : "cast(null as datetime)") + " as notified, "
		        + (reviewed ? latest(":reviewed") : "cast(null as datetime)") + " as reviewed "
		        + "from person p join patient pa on pa.patient_id = p.person_id and pa.voided = 0 where p.voided = 0 and ("
		        + "(p.dead = 1 and p.death_date >= :from and p.death_date < :to)";
		if (notification)
			sql += " or p.person_id in " + inPeriod(":notification");
		if (reviewed)
			sql += " or p.person_id in " + inPeriod(":reviewed");
		sql += ") order by coalesce(p.death_date, p.date_changed, p.date_created) desc";
		org.hibernate.SQLQuery query = session().createSQLQuery(sql);
		query.setTimestamp("from", from).setTimestamp("to", toExclusive);
		if (notification)
			query.setParameterList("notification", notificationTypeUuids);
		if (reviewed)
			query.setParameterList("reviewed", reviewTypeUuids);
		return query.list();
	}
	
	private static String latest(String types) {
		return "(select max(e.encounter_datetime) from encounter e join encounter_type et on et.encounter_type_id = "
		        + "e.encounter_type where e.patient_id = p.person_id and e.voided = 0 and et.uuid in (" + types + "))";
	}
	
	private static String inPeriod(String types) {
		return "(select e.patient_id from encounter e join encounter_type et on et.encounter_type_id = e.encounter_type "
		        + "where e.voided = 0 and et.uuid in (" + types + ") and e.encounter_datetime >= :from "
		        + "and e.encounter_datetime < :to)";
	}
	
	/** Location of the patient's latest encounter up to a day after the death, or null. */
	public Integer deathLocation(Integer patientId, Date death) {
		List<?> rows = session()
		        .createSQLQuery(
		            "select location_id from encounter where patient_id = :patient and voided = 0 "
		                    + "and location_id is not null and encounter_datetime <= :until "
		                    + "order by encounter_datetime desc, encounter_id desc").setInteger("patient", patientId)
		        .setTimestamp("until", new Date(death.getTime() + 24L * 3600 * 1000)).setMaxResults(1).list();
		return rows.isEmpty() || rows.get(0) == null ? null : ((Number) rows.get(0)).intValue();
	}
	
	public DeathReview getByUuid(String uuid) {
		return (DeathReview) session().createCriteria(DeathReview.class).add(Restrictions.eq("uuid", uuid)).uniqueResult();
	}
	
	/** The patient's review of this type that is not voided, or null. */
	public DeathReview getActive(Patient patient, String reviewType) {
		List<?> rows = session().createCriteria(DeathReview.class).add(Restrictions.eq("patient", patient))
		        .add(Restrictions.eq("reviewType", reviewType)).add(Restrictions.eq("voided", false))
		        .addOrder(Order.desc("id")).setMaxResults(1).list();
		return rows.isEmpty() ? null : (DeathReview) rows.get(0);
	}
	
	/** Reviews of this type (not voided) of deaths in the period, most recent death first. */
	@SuppressWarnings("unchecked")
	public List<DeathReview> getReviews(Date from, Date toExclusive, String reviewType) {
		return session().createCriteria(DeathReview.class).add(Restrictions.eq("voided", false))
		        .add(Restrictions.eq("reviewType", reviewType)).add(Restrictions.ge("deathDate", from))
		        .add(Restrictions.lt("deathDate", toExclusive)).addOrder(Order.desc("deathDate")).list();
	}
	
	/** Reviews of this type started in the period (voided ones too: they used an audit number). */
	@SuppressWarnings("unchecked")
	public List<DeathReview> getCreated(Date from, Date toExclusive, String reviewType) {
		return session().createCriteria(DeathReview.class).add(Restrictions.eq("reviewType", reviewType))
		        .add(Restrictions.ge("dateCreated", from)).add(Restrictions.lt("dateCreated", toExclusive)).list();
	}
	
	/** Open reviews (any death date) where the person still has to sign. */
	@SuppressWarnings("unchecked")
	public List<DeathReview> getAwaitingSignature(Person person) {
		List<String> keys = session()
		        .createSQLQuery(
		            "select transaction_key from handover_team_member where handover_type = :type and voided = 0 "
		                    + "and signed = 0 and person_id = :person").setString("type", DeathReviewRules.TEAM_TYPE)
		        .setInteger("person", person.getPersonId()).list();
		if (keys.isEmpty())
			return new ArrayList<DeathReview>();
		return session().createCriteria(DeathReview.class).add(Restrictions.in("uuid", keys))
		        .add(Restrictions.eq("voided", false)).add(Restrictions.eq("status", DeathReview.STATUS_OPEN))
		        .addOrder(Order.asc("deathDate")).list();
	}
	
	/** Locks the review row (SELECT ... FOR UPDATE) and returns its committed status, or null. */
	public String lockStatus(Integer reviewId) {
		List<?> rows = session()
		        .createSQLQuery("select status, voided from handover_death_review where death_review_id = :id for update")
		        .setInteger("id", reviewId).list();
		if (rows.isEmpty())
			return null;
		Object[] row = (Object[]) rows.get(0);
		Object voided = row[1];
		boolean isVoided = voided instanceof Boolean ? (Boolean) voided : voided instanceof Number
		        && ((Number) voided).intValue() != 0;
		return isVoided ? "VOIDED" : (String) row[0];
	}
	
	public DeathReview save(DeathReview review) {
		session().saveOrUpdate(review);
		return review;
	}
	
	// ------------------------------------------------------------------ signatures
	
	public DeathReviewSignature saveSignature(DeathReviewSignature signature) {
		session().saveOrUpdate(signature);
		return signature;
	}
	
	/** The signing link with this token hash, locked (SELECT ... FOR UPDATE), or null. */
	public DeathReviewSignature lockSignatureByTokenHash(String tokenHash) {
		List<?> ids = session()
		        .createSQLQuery("select signature_id from handover_death_review_signature where token_hash = :h for update")
		        .setString("h", tokenHash).list();
		if (ids.isEmpty())
			return null;
		DeathReviewSignature s = (DeathReviewSignature) session().get(DeathReviewSignature.class,
		    ((Number) ids.get(0)).intValue());
		if (s != null)
			session().refresh(s);
		return s;
	}
	
	public DeathReviewSignature getSignatureByTokenHash(String tokenHash) {
		return (DeathReviewSignature) session().createCriteria(DeathReviewSignature.class)
		        .add(Restrictions.eq("tokenHash", tokenHash)).uniqueResult();
	}
	
	/** Signatures and links of a review's committee (by the review uuid), oldest first. */
	@SuppressWarnings("unchecked")
	public List<DeathReviewSignature> getSignatures(String reviewUuid) {
		return session().createCriteria(DeathReviewSignature.class).createAlias("member", "m")
		        .add(Restrictions.eq("m.handoverType", DeathReviewRules.TEAM_TYPE))
		        .add(Restrictions.eq("m.transactionKey", reviewUuid)).addOrder(Order.asc("id")).list();
	}
	
	/** Cancels the member's unused signing links. */
	public int cancelPendingLinks(Integer memberId) {
		return session()
		        .createSQLQuery(
		            "update handover_death_review_signature set cancelled = 1 where team_member_id = :m "
		                    + "and date_signed is null and cancelled = 0").setInteger("m", memberId).executeUpdate();
	}
	
	/**
	 * Marks a member as signed without an EMR session (smart device). Plain SQL, so no Hibernate
	 * interceptor needs a logged-in user. Returns false when the member was already signed.
	 */
	public boolean markMemberSigned(Integer memberId, Date when, Integer signedBy, Integer changedBy) {
		return session()
		        .createSQLQuery(
		            "update handover_team_member set signed = 1, signed_by = :s, date_signed = :w, changed_by = :u, "
		                    + "date_changed = :w where handover_team_member_id = :m and signed = 0 and voided = 0")
		        .setParameter("s", signedBy, org.hibernate.type.StandardBasicTypes.INTEGER).setTimestamp("w", when)
		        .setInteger("u", changedBy).setInteger("m", memberId).executeUpdate() == 1;
	}
	
	/** Closes a review after the chair signed on a smart device (plain SQL, as above). */
	public void closeReview(Integer reviewId, Date when, Integer changedBy, String closeNote) {
		session()
		        .createSQLQuery(
		            "update handover_death_review set status = 'CLOSED', date_closed = :w, close_note = :n, "
		                    + "changed_by = :u, date_changed = :w where death_review_id = :r and status = 'OPEN'")
		        .setTimestamp("w", when).setString("n", closeNote).setInteger("u", changedBy).setInteger("r", reviewId)
		        .executeUpdate();
	}
	
	/** The EMR user account of a person, or null (to record who signed on a device when known). */
	public Integer userOfPerson(Integer personId) {
		List<?> ids = session()
		        .createSQLQuery("select user_id from users where person_id = :p and retired = 0 order by user_id")
		        .setInteger("p", personId).setMaxResults(1).list();
		return ids.isEmpty() ? null : ((Number) ids.get(0)).intValue();
	}
	
	/** The login of a person's active account (username, else system id), or null. */
	public String loginOfPerson(Integer personId) {
		List<?> rows = session()
		        .createSQLQuery(
		            "select coalesce(nullif(username, ''), system_id) from users where person_id = :p and retired = 0 "
		                    + "order by user_id").setInteger("p", personId).setMaxResults(1).list();
		return rows.isEmpty() || rows.get(0) == null ? null : rows.get(0).toString();
	}
	
	/**
	 * Active EMR accounts that can sit on a committee: {user id, login, person id, given, middle,
	 * family}, by name. The daemon account is left out.
	 */
	public List<Object[]> committeeAccounts() {
		return session()
		        .createSQLQuery(
		            "select u.user_id, coalesce(nullif(u.username, ''), u.system_id), u.person_id, pn.given_name, "
		                    + "pn.middle_name, pn.family_name from users u join person p on p.person_id = u.person_id and p.voided = 0 "
		                    + "left join person_name pn on pn.person_id = u.person_id and pn.voided = 0 and pn.preferred = 1 "
		                    + "where u.retired = 0 and u.uuid <> 'A4F30A1B-5EB9-11DF-A648-37A07F9C90FB' "
		                    + "order by pn.given_name, pn.family_name, u.user_id").list();
	}
	
	/** The person of an active account, or null. */
	public org.openmrs.Person personOfUser(Integer userId) {
		if (userId == null)
			return null;
		org.openmrs.User u = (org.openmrs.User) session().get(org.openmrs.User.class, userId);
		return u == null || Boolean.TRUE.equals(u.getRetired()) ? null : u.getPerson();
	}
	
	/**
	 * The person whose active EMR account signs for this person. A provider is often registered
	 * with a person record of its own, separate from the person of the staff member's user account:
	 * then the account is found by the provider identifier (equal to the username or system id), or
	 * else by the same given and family name on exactly one active account. Null when none is
	 * found.
	 */
	public Integer accountPersonOf(Integer personId) {
		if (personId == null)
			return null;
		if (userOfPerson(personId) != null)
			return personId;
		Integer byIdentifier = single(session()
		        .createSQLQuery(
		            "select distinct u.person_id from provider pr join users u on u.retired = 0 and "
		                    + "(lower(u.username) = lower(trim(pr.identifier)) or lower(u.system_id) = lower(trim(pr.identifier))) "
		                    + "where pr.person_id = :p and pr.retired = 0 and pr.identifier is not null and trim(pr.identifier) <> ''")
		        .setInteger("p", personId).setMaxResults(2).list());
		if (byIdentifier != null)
			return byIdentifier;
		return single(session()
		        .createSQLQuery(
		            "select distinct u.person_id from person_name me join person_name pn on pn.voided = 0 "
		                    + "and lower(trim(pn.given_name)) = lower(trim(me.given_name)) "
		                    + "and lower(trim(pn.family_name)) = lower(trim(me.family_name)) "
		                    + "join users u on u.person_id = pn.person_id and u.retired = 0 "
		                    + "join person p on p.person_id = u.person_id and p.voided = 0 "
		                    + "where me.person_id = :p and me.voided = 0 and me.given_name is not null and me.family_name is not null "
		                    + "and u.uuid <> 'A4F30A1B-5EB9-11DF-A648-37A07F9C90FB'").setInteger("p", personId)
		        .setMaxResults(2).list());
	}
	
	/** True when the person has an account that is disabled (retired). */
	public boolean hasDisabledAccount(Integer personId) {
		return personId != null
		        && !session().createSQLQuery("select user_id from users where person_id = :p and retired = 1")
		                .setInteger("p", personId).setMaxResults(1).list().isEmpty();
	}
	
	private static Integer single(List<?> ids) {
		return ids.size() == 1 && ids.get(0) != null ? ((Number) ids.get(0)).intValue() : null;
	}
	
	/** Persons who have an active EMR account (only they can sit on a death review committee). */
	public java.util.Set<Integer> personIdsWithAccount() {
		java.util.Set<Integer> out = new java.util.HashSet<Integer>();
		for (Object id : session().createSQLQuery("select distinct person_id from users where retired = 0").list())
			if (id != null)
				out.add(((Number) id).intValue());
		return out;
	}
	
	// ------------------------------------------------ handover team signing links (all handover types)
	
	/** Cancels the person's unused links on a handover (a new link replaces them). */
	public void cancelSignLinks(String type, String key, Integer personId) {
		session()
		        .createSQLQuery(
		            "update handover_sign_link set cancelled = 1 where handover_type = :t and transaction_key = :k "
		                    + "and person_id = :p and date_signed is null and cancelled = 0").setString("t", type)
		        .setString("k", key).setInteger("p", personId).executeUpdate();
	}
	
	public void createSignLink(String type, String key, Integer personId, String tokenHash, Date expires, Integer creator) {
		session()
		        .createSQLQuery(
		            "insert into handover_sign_link (handover_type, transaction_key, person_id, token_hash, expires, cancelled, "
		                    + "created_by, date_created) values (:t, :k, :p, :h, :e, 0, :c, :d)").setString("t", type)
		        .setString("k", key).setInteger("p", personId).setString("h", tokenHash).setTimestamp("e", expires)
		        .setInteger("c", creator).setTimestamp("d", new Date()).executeUpdate();
	}
	
	/**
	 * A usable link (not used, cancelled or expired): {id, type, key, person id, expires}; locked
	 * (SELECT ... FOR UPDATE) when asked. Null otherwise.
	 */
	public Object[] signLink(String tokenHash, boolean lock) {
		List<?> rows = session()
		        .createSQLQuery(
		            "select sign_link_id, handover_type, transaction_key, person_id, expires from handover_sign_link "
		                    + "where token_hash = :h and cancelled = 0 and date_signed is null and expires > :now"
		                    + (lock ? " for update" : "")).setString("h", tokenHash).setTimestamp("now", new Date()).list();
		return rows.isEmpty() ? null : (Object[]) rows.get(0);
	}
	
	public boolean useSignLink(Integer id, String image, String ip, String agent) {
		return session()
		        .createSQLQuery(
		            "update handover_sign_link set date_signed = :d, signature_image = :i, ip_address = :ip, user_agent = :a "
		                    + "where sign_link_id = :id and date_signed is null and cancelled = 0")
		        .setTimestamp("d", new Date()).setString("i", image).setString("ip", ip).setString("a", agent)
		        .setInteger("id", id).executeUpdate() == 1;
	}
	
	/** Handwritten signatures of many handovers at once: key -> (person id -> PNG data URL). */
	public java.util.Map<String, java.util.Map<Integer, String>> signImagesFor(String type, java.util.Collection<String> keys) {
		java.util.Map<String, java.util.Map<Integer, String>> out = new java.util.HashMap<String, java.util.Map<Integer, String>>();
		if (keys == null || keys.isEmpty())
			return out;
		List<String> all = new java.util.ArrayList<String>(new java.util.LinkedHashSet<String>(keys));
		for (int from = 0; from < all.size(); from += 500) {
			for (Object o : session()
			        .createSQLQuery(
			            "select transaction_key, person_id, signature_image from handover_sign_link where handover_type = :t "
			                    + "and transaction_key in (:k) and date_signed is not null and signature_image is not null "
			                    + "order by date_signed").setString("t", type)
			        .setParameterList("k", all.subList(from, Math.min(all.size(), from + 500))).list()) {
				Object[] row = (Object[]) o;
				String key = String.valueOf(row[0]);
				java.util.Map<Integer, String> images = out.get(key);
				if (images == null)
					out.put(key, images = new java.util.LinkedHashMap<Integer, String>());
				images.put(((Number) row[1]).intValue(), String.valueOf(row[2]));
			}
		}
		return out;
	}
	
	/** Handwritten signatures of a handover: person id -> PNG data URL (the latest one). */
	public java.util.Map<Integer, String> signImages(String type, String key) {
		java.util.Map<Integer, String> out = new java.util.LinkedHashMap<Integer, String>();
		for (Object o : session()
		        .createSQLQuery(
		            "select person_id, signature_image from handover_sign_link where handover_type = :t and transaction_key = :k "
		                    + "and date_signed is not null and signature_image is not null order by date_signed")
		        .setString("t", type).setString("k", key).list()) {
			Object[] row = (Object[]) o;
			out.put(((Number) row[0]).intValue(), String.valueOf(row[1]));
		}
		return out;
	}
	
	// ------------------------------------------------------------------ committee member details
	
	/**
	 * Details of the committee of a review: team member id -> {designation, institution, phone,
	 * external}.
	 */
	public java.util.Map<Integer, Object[]> memberDetails(String reviewUuid) {
		java.util.Map<Integer, Object[]> out = new java.util.HashMap<Integer, Object[]>();
		for (Object o : session()
		        .createSQLQuery(
		            "select d.team_member_id, d.designation, d.institution, d.phone, d.external from "
		                    + "handover_death_review_member d join handover_team_member m on m.handover_team_member_id = "
		                    + "d.team_member_id where m.handover_type = :t and m.transaction_key = :k")
		        .setString("t", DeathReviewRules.TEAM_TYPE).setString("k", reviewUuid).list()) {
			Object[] row = (Object[]) o;
			out.put(((Number) row[0]).intValue(), new Object[] { row[1], row[2], row[3], truthy(row[4]) });
		}
		return out;
	}
	
	/** Saves (inserts or replaces) the details of a committee member. */
	public void saveMemberDetails(Integer memberId, String designation, String institution, String phone, boolean external) {
		int updated = session()
		        .createSQLQuery(
		            "update handover_death_review_member set designation = :d, institution = :i, phone = :p, external = :e "
		                    + "where team_member_id = :m").setString("d", designation).setString("i", institution)
		        .setString("p", phone).setBoolean("e", external).setInteger("m", memberId).executeUpdate();
		if (updated == 0)
			session()
			        .createSQLQuery(
			            "insert into handover_death_review_member (team_member_id, designation, institution, phone, external) "
			                    + "values (:m, :d, :i, :p, :e)").setInteger("m", memberId).setString("d", designation)
			        .setString("i", institution).setString("p", phone).setBoolean("e", external).executeUpdate();
	}
	
	/** Whether this committee seat is a person without an EMR account. */
	public boolean isExternalMember(Integer memberId) {
		List<?> rows = session()
		        .createSQLQuery("select external from handover_death_review_member where team_member_id = :m")
		        .setInteger("m", memberId).list();
		return !rows.isEmpty() && truthy(rows.get(0));
	}
	
	/** Whether a person was added before as an outside participant (so can be reused). */
	public boolean isExternalPerson(Integer personId) {
		return personId != null
		        && !session()
		                .createSQLQuery(
		                    "select m.handover_team_member_id from handover_team_member m join handover_death_review_member d "
		                            + "on d.team_member_id = m.handover_team_member_id where m.person_id = :p and d.external = 1")
		                .setInteger("p", personId).setMaxResults(1).list().isEmpty();
	}
	
	/**
	 * Outside participants of earlier reviews, latest details first: {person id, given, middle,
	 * family, designation, institution, phone}.
	 */
	@SuppressWarnings("unchecked")
	public List<Object[]> externalPeople() {
		return session()
		        .createSQLQuery(
		            "select m.person_id, pn.given_name, pn.middle_name, pn.family_name, d.designation, d.institution, d.phone "
		                    + "from handover_death_review_member d join handover_team_member m on m.handover_team_member_id = "
		                    + "d.team_member_id join person p on p.person_id = m.person_id and p.voided = 0 left join person_name pn "
		                    + "on pn.person_id = m.person_id and pn.voided = 0 and pn.preferred = 1 where d.external = 1 "
		                    + "order by m.date_created desc").setMaxResults(500).list();
	}
	
	private static boolean truthy(Object value) {
		return value instanceof Boolean ? (Boolean) value : value instanceof Number && ((Number) value).intValue() != 0;
	}
	
	// ------------------------------------------------------------------ death notifications
	
	public org.openmrs.module.phsurveillance.domain.DeathNotification getNotificationByUuid(String uuid) {
		return (org.openmrs.module.phsurveillance.domain.DeathNotification) session()
		        .createCriteria(org.openmrs.module.phsurveillance.domain.DeathNotification.class)
		        .add(Restrictions.eq("uuid", uuid)).uniqueResult();
	}
	
	/** The patient's notification of this type that is not voided, or null. */
	public org.openmrs.module.phsurveillance.domain.DeathNotification getActiveNotification(Patient patient, String type) {
		List<?> rows = session().createCriteria(org.openmrs.module.phsurveillance.domain.DeathNotification.class)
		        .add(Restrictions.eq("patient", patient)).add(Restrictions.eq("notificationType", type))
		        .add(Restrictions.eq("voided", false)).addOrder(Order.desc("id")).setMaxResults(1).list();
		return rows.isEmpty() ? null : (org.openmrs.module.phsurveillance.domain.DeathNotification) rows.get(0);
	}
	
	/**
	 * Notifications of this type (not voided) of deaths in the period, or started in it without a
	 * date.
	 */
	@SuppressWarnings("unchecked")
	public List<org.openmrs.module.phsurveillance.domain.DeathNotification> getNotifications(Date from, Date toExclusive,
	        String type) {
		return session()
		        .createCriteria(org.openmrs.module.phsurveillance.domain.DeathNotification.class)
		        .add(Restrictions.eq("voided", false))
		        .add(Restrictions.eq("notificationType", type))
		        .add(
		            Restrictions.or(
		                Restrictions.and(Restrictions.ge("deathDate", from), Restrictions.lt("deathDate", toExclusive)),
		                Restrictions.and(
		                    Restrictions.isNull("deathDate"),
		                    Restrictions.and(Restrictions.ge("dateCreated", from),
		                        Restrictions.lt("dateCreated", toExclusive))))).addOrder(Order.desc("deathDate")).list();
	}
	
	public org.openmrs.module.phsurveillance.domain.DeathNotification saveNotification(
	        org.openmrs.module.phsurveillance.domain.DeathNotification notification) {
		session().saveOrUpdate(notification);
		return notification;
	}
	
	/** Locks the notification row and returns its committed status (VOIDED when voided), or null. */
	public String lockNotificationStatus(Integer id) {
		List<?> rows = session()
		        .createSQLQuery(
		            "select status, voided from handover_death_notification where death_notification_id = :id for update")
		        .setInteger("id", id).list();
		if (rows.isEmpty())
			return null;
		Object[] row = (Object[]) rows.get(0);
		return truthy(row[1]) ? "VOIDED" : (String) row[0];
	}
	
	public void evict(Object entity) {
		session().evict(entity);
	}
}

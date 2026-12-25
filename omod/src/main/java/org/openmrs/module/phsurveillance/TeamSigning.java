package org.openmrs.module.phsurveillance;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.openmrs.Location;
import org.openmrs.Person;
import org.openmrs.User;
import org.openmrs.api.APIException;
import org.openmrs.api.context.Context;
import org.openmrs.module.phsurveillance.api.PatienthandoverService;
import org.openmrs.module.phsurveillance.domain.EmergencyTrolleyHandover;
import org.openmrs.module.phsurveillance.domain.EquipmentHandover;
import org.openmrs.module.phsurveillance.domain.HandoverTeamMember;
import org.openmrs.module.phsurveillance.domain.LaboratoryHandover;
import org.openmrs.module.phsurveillance.domain.PatientHandover;
import org.openmrs.module.phsurveillance.domain.PharmacyHandover;
import org.openmrs.module.phsurveillance.domain.PharmacyHandoverParticipant;
import org.openmrs.module.phsurveillance.page.controller.PatientHandoverAuditSupport;

/**
 * Signing a handover as the logged-in person, the same for every handover type (patient, pharmacy,
 * emergency trolley, equipment, laboratory) and for every way of signing: the Sign button, a
 * handwritten signature on the computer, or the person's own phone. Each type keeps its rules:
 * senders sign first, receivers after every sender, and the handover completes when the whole team
 * has signed. Nobody signs for someone else: the signer is always the logged-in account.
 */
public final class TeamSigning {
	
	public static final String PATIENT = "PATIENT", PHARMACY = "PHARMACY", TROLLEY = "TROLLEY", EQUIPMENT = "EQUIPMENT",
	        LABORATORY = "LABORATORY";
	
	/** A member of a handover team, as the signing pages show it. */
	public static final class Seat {
		
		public Integer personId;
		
		public String name, role;
		
		public boolean signed;
		
		public Date dateSigned;
		
		public Integer getPersonId() {
			return personId;
		}
		
		public String getName() {
			return name;
		}
		
		public String getRole() {
			return role;
		}
		
		public boolean isSigned() {
			return signed;
		}
		
		public Date getDateSigned() {
			return dateSigned;
		}
	}
	
	/** What is being signed: title, details and the team. Null fields when the handover is gone. */
	public static final class Handover {
		
		public String type, key, title, reference, backPath;
		
		public boolean open;
		
		public final Map<String, String> details = new LinkedHashMap<String, String>();
		
		public final List<Seat> team = new ArrayList<Seat>();
		
		/** The seat of a person still to sign, or null. */
		public Seat pending(Integer personId) {
			for (Seat s : team)
				if (!s.signed && s.personId != null && s.personId.equals(personId))
					return s;
			return null;
		}
		
		public boolean allSigned(String role) {
			boolean found = false;
			for (Seat s : team)
				if (role.equals(s.role)) {
					found = true;
					if (!s.signed)
						return false;
				}
			return found;
		}
		
		/** Why the person cannot sign now, or null. */
		public String cannotSign(Integer personId) {
			if (!open)
				return "This handover is completed or cancelled.";
			Seat s = pending(personId);
			if (s == null)
				return "You have no signature to give on this handover.";
			if (!HandoverTeamSupport.OUTGOING.equals(s.role) && !allSigned(HandoverTeamSupport.OUTGOING))
				return "Receivers sign after every member of the sending team has signed.";
			return null;
		}
	}
	
	private TeamSigning() {
	}
	
	private static PatienthandoverService service() {
		return Context.getService(PatienthandoverService.class);
	}
	
	/** The team key of a patient handover page key ("single:uuid" or a batch uuid). */
	static String patientTeamKey(String key) {
		return key != null && key.startsWith("single:") ? key.substring(7) : key;
	}
	
	private static List<PatientHandover> patients(String key) {
		List<PatientHandover> out = new ArrayList<PatientHandover>();
		if (key == null)
			return out;
		if (key.startsWith("single:")) {
			PatientHandover h = service().getPatientHandoverByUuid(key.substring(7));
			if (h != null && !Boolean.TRUE.equals(h.getVoided()))
				out.add(h);
		} else
			out.addAll(service().getHandoversByBatchUuid(key));
		return out;
	}
	
	/** The handover being signed, or null when unknown. */
	public static Handover load(String type, String key) {
		Handover h = new Handover();
		h.type = type;
		h.key = key;
		SimpleDateFormat day = new SimpleDateFormat("dd MMM yyyy HH:mm", Locale.ENGLISH);
		if (PHARMACY.equals(type)) {
			PharmacyHandover p = service().getPharmacyHandoverByUuid(key);
			if (p == null)
				return null;
			h.title = "Pharmacy handover";
			h.reference = p.getPharmacyName();
			h.open = !p.isAcknowledged() && !p.isCancelled();
			h.details.put("Pharmacy", p.getPharmacyName());
			h.details.put("Shift", p.getShift());
			h.details.put("Stock lines", String.valueOf(p.getItems() == null ? 0 : p.getItems().size()));
			h.details.put("Submitted", p.getDateSubmitted() == null ? "-" : day.format(p.getDateSubmitted()));
			h.backPath = "phsurveillance/pharmacyHandover.page";
			for (PharmacyHandoverParticipant m : p.getParticipants())
				h.team.add(seat(m.getPerson(), m.getRole(), m.isSigned(), m.getDateSigned()));
			return h;
		}
		List<HandoverTeamMember> members;
		if (PATIENT.equals(type)) {
			List<PatientHandover> list = patients(key);
			if (list.isEmpty())
				return null;
			PatientHandover first = list.get(0);
			h.title = "Patient handover";
			h.reference = first.getTransactionReference();
			boolean open = false;
			for (PatientHandover p : list)
				open |= !p.isAcknowledged() && !p.isCancelled();
			h.open = open;
			h.details.put("From", name(first.getLocation()));
			if (first.getDestinationLocation() != null)
				h.details.put("To", name(first.getDestinationLocation()));
			h.details.put("Shift", first.getShift());
			h.details.put("Patients", String.valueOf(list.size()));
			h.backPath = "phsurveillance/batchHandover.page?batchKey=" + key;
			members = service().getHandoverTeam(PATIENT, patientTeamKey(key));
		} else if (TROLLEY.equals(type)) {
			EmergencyTrolleyHandover t = service().getTrolleyHandoverByUuid(key);
			if (t == null)
				return null;
			h.title = "Emergency trolley handover";
			h.reference = t.getTransactionReference();
			h.open = "PENDING".equals(t.getStatus());
			h.details.put("Trolley", t.getTrolley() == null ? "-" : t.getTrolley().getTrolleyName());
			h.details.put("Service", name(t.getLocation()));
			h.details.put("Shift", t.getShift());
			h.details.put("Items", String.valueOf(t.getItems() == null ? 0 : t.getItems().size()));
			h.backPath = "phsurveillance/emergencyTrolley.page";
			members = service().getHandoverTeam(TROLLEY, key);
		} else if (EQUIPMENT.equals(type)) {
			EquipmentHandover e = service().getEquipmentHandoverByUuid(key);
			if (e == null)
				return null;
			h.title = "Equipment handover";
			h.reference = e.getTransactionReference();
			h.open = "PENDING".equals(e.getStatus());
			h.details.put("Service", name(e.getLocation()));
			h.details.put("Shift", e.getShift());
			h.details.put("Items", String.valueOf(e.getItems() == null ? 0 : e.getItems().size()));
			h.backPath = "phsurveillance/equipmentHandover.page";
			members = service().getHandoverTeam(EQUIPMENT, key);
		} else if (LABORATORY.equals(type)) {
			LaboratoryHandover l = service().getLaboratoryHandoverByUuid(key);
			if (l == null)
				return null;
			h.title = "Laboratory handover";
			h.reference = l.getTransactionReference();
			h.open = "PENDING".equals(l.getStatus());
			h.details.put("Laboratory", name(l.getLocation()));
			h.details.put("Shift", l.getShift());
			h.details.put("Items", String.valueOf(l.getItems() == null ? 0 : l.getItems().size()));
			h.backPath = "phsurveillance/laboratoryHandover.page";
			members = service().getHandoverTeam(LABORATORY, key);
		} else
			return null;
		for (HandoverTeamMember m : members)
			if (!Boolean.TRUE.equals(m.getVoided()))
				h.team.add(seat(m.getPerson(), m.getRole(), m.isSigned(), m.getDateSigned()));
		if (h.team.isEmpty())
			h.open = false; // older handovers without a team are received with the old button
		return h;
	}
	
	/**
	 * Signs the handover as the logged-in person, with the rules of its type, and completes it when
	 * the whole team has signed.
	 * 
	 * @return true when this signature completed the handover
	 * @throws APIException with the reason when the person cannot sign
	 */
	public static boolean sign(String type, String key) {
		User user = Context.getAuthenticatedUser();
		if (user == null || user.getPerson() == null)
			throw new APIException("Log in to sign.");
		Handover h = load(type, key);
		if (h == null)
			throw new APIException("This handover was not found.");
		String why = h.cannotSign(user.getPerson().getPersonId());
		if (why != null)
			throw new APIException(why);
		boolean sender = HandoverTeamSupport.OUTGOING.equals(h.pending(user.getPerson().getPersonId()).role);
		PatienthandoverService s = service();
		if (PHARMACY.equals(type))
			return signPharmacy(key, user, sender, s);
		if (TROLLEY.equals(type))
			Context.requirePrivilege(PatienthandoverConfig.PRIVILEGE_RECEIVE);
		else
			Context.requirePrivilege(sender ? PatienthandoverConfig.PRIVILEGE_CREATE
			        : PatienthandoverConfig.PRIVILEGE_RECEIVE);
		String teamKey = PATIENT.equals(type) ? patientTeamKey(key) : key;
		List<HandoverTeamMember> team = s.getHandoverTeam(type, teamKey);
		HandoverTeamMember member = HandoverTeamSupport.assignment(team, user);
		if (!HandoverTeamSupport.maySign(member, team))
			throw new APIException("Receivers sign after every member of the sending team has signed.");
		boolean complete = HandoverTeamSupport.sign(member, s);
		Date now = new Date();
		if (PATIENT.equals(type)) {
			List<PatientHandover> list = patients(key);
			PatientHandoverAuditSupport.record(s, sender ? "SENDER_SIGNED" : "RECEIVER_SIGNED", key, list.get(0).getUuid(),
			    null, true, "Team member signed the patient handover.");
			if (complete) {
				for (PatientHandover p : list) {
					p.setAcknowledged(true);
					p.setAcknowledgedBy(user);
					p.setDateAcknowledged(now);
				}
				s.savePatientHandovers(list);
			}
		} else if (TROLLEY.equals(type)) {
			if (complete)
				s.receiveTrolleyHandover(s.getTrolleyHandoverByUuid(key));
		} else if (EQUIPMENT.equals(type)) {
			if (complete) {
				EquipmentHandover e = s.getEquipmentHandoverByUuid(key);
				e.setStatus("RECEIVED");
				e.setDateReceived(now);
				e.setReceivedBy(user);
				e.setChangedBy(user);
				e.setDateChanged(now);
				s.saveEquipmentHandover(e);
			}
		} else if (LABORATORY.equals(type)) {
			if (complete) {
				LaboratoryHandover l = s.getLaboratoryHandoverByUuid(key);
				l.setStatus("RECEIVED");
				l.setDateReceived(now);
				l.setReceivedBy(user);
				l.setChangedBy(user);
				l.setDateChanged(now);
				s.saveLaboratoryHandover(l);
			}
		}
		return complete;
	}
	
	private static boolean signPharmacy(String key, User user, boolean sender, PatienthandoverService s) {
		Context.requirePrivilege(sender ? PatienthandoverConfig.PRIVILEGE_CREATE : PatienthandoverConfig.PRIVILEGE_RECEIVE);
		PharmacyHandover handover = s.getPharmacyHandoverByUuid(key);
		PharmacyHandoverParticipant assignment = null;
		for (PharmacyHandoverParticipant p : handover.getParticipants())
			if (!p.isSigned() && p.getPerson() != null && p.getPerson().getPersonId().equals(user.getPerson().getPersonId())
			        && ("OUTGOING".equals(p.getRole()) || handover.allSigned("OUTGOING"))) {
				assignment = p;
				break;
			}
		if (assignment == null)
			throw new APIException("You have no signature to give on this handover.");
		Date now = new Date();
		assignment.setSigned(true);
		assignment.setSignedBy(user);
		assignment.setDateSigned(now);
		assignment.setChangedBy(user);
		assignment.setDateChanged(now);
		boolean complete = "RECEIVING".equals(assignment.getRole()) && handover.allSigned("RECEIVING");
		if (complete) {
			handover.setAcknowledged(true);
			handover.setAcknowledgedBy(user);
			handover.setDateAcknowledged(now);
		}
		handover.setChangedBy(user);
		handover.setDateChanged(now);
		s.savePharmacyHandover(handover);
		PatientHandoverAuditSupport.record(s, "PHARMACY_" + assignment.getRole() + "_SIGNED", key, key, null, true, user
		        .getPerson().getPersonName().getFullName()
		        + " signed the pharmacy handover.");
		return complete;
	}
	
	private static Seat seat(Person person, String role, boolean signed, Date when) {
		Seat s = new Seat();
		s.personId = person == null ? null : person.getPersonId();
		s.name = person == null || person.getPersonName() == null ? "-" : person.getPersonName().getFullName();
		s.role = role;
		s.signed = signed;
		s.dateSigned = when;
		return s;
	}
	
	private static String name(Location l) {
		return l == null ? "-" : l.getName();
	}
}

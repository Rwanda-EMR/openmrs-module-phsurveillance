package org.openmrs.module.phsurveillance.page.controller;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.openmrs.BaseOpenmrsData;
import org.openmrs.Location;
import org.openmrs.Person;
import org.openmrs.Provider;
import org.openmrs.User;
import org.openmrs.module.phsurveillance.api.PatienthandoverService;
import org.openmrs.module.phsurveillance.domain.EmergencyTrolleyHandover;
import org.openmrs.module.phsurveillance.domain.EmergencyTrolleyHandoverItem;
import org.openmrs.module.phsurveillance.domain.EquipmentHandover;
import org.openmrs.module.phsurveillance.domain.EquipmentHandoverItem;
import org.openmrs.module.phsurveillance.domain.FlashReport;
import org.openmrs.module.phsurveillance.domain.HandoverTeamMember;
import org.openmrs.module.phsurveillance.domain.LaboratoryHandover;
import org.openmrs.module.phsurveillance.domain.LaboratoryHandoverItem;
import org.openmrs.module.phsurveillance.domain.PharmacyHandover;
import org.openmrs.module.phsurveillance.domain.PharmacyHandoverItem;
import org.openmrs.module.phsurveillance.domain.PharmacyHandoverParticipant;
import org.openmrs.module.phsurveillance.flash.FlashReportTemplates;

/**
 * What Handover Administration shows when an administrator opens (View) a pharmacy, emergency
 * trolley, equipment or laboratory handover or a flash report, from any login location and voided
 * ones included: {title, meta: [label, value], sections: [{title, headers, rows}], voided,
 * voidReason}. Patient handovers open their own page instead.
 */
public final class AdminRecordDetail {
	
	private AdminRecordDetail() {
	}
	
	public static Map<String, Object> build(String type, String key, PatienthandoverService service) {
		List<Object> rows = service.getAdminRows(type, key);
		if (rows.isEmpty() || "PATIENT".equals(type))
			return null;
		Object row = rows.get(0);
		Map<String, Object> d = new LinkedHashMap<String, Object>();
		List<String[]> meta = new ArrayList<String[]>();
		List<Map<String, Object>> sections = new ArrayList<Map<String, Object>>();
		BaseOpenmrsData data = (BaseOpenmrsData) row;
		
		if (row instanceof PharmacyHandover) {
			PharmacyHandover h = (PharmacyHandover) row;
			d.put("title", "Pharmacy handover");
			meta(meta, "Location", name(h.getLocation()), "Pharmacy", h.getPharmacyName(), "Shift", h.getShift(), "Status",
			    h.getStatus(), "Submitted", date(h.getDateSubmitted()), "Receiving provider",
			    name(h.getReceivingProvider()), "Received", date(h.getDateAcknowledged()) + by(h.getAcknowledgedBy()),
			    "Cancelled", date(h.getDateCancelled()) + by(h.getCancelledBy()), "Cancellation reason",
			    h.getCancellationReason());
			List<String[]> team = new ArrayList<String[]>();
			for (PharmacyHandoverParticipant p : h.getParticipants())
				if (!Boolean.TRUE.equals(p.getVoided()))
					team.add(new String[] { role(p.getRole()), name(p.getPerson()), p.isSigned() ? "Signed" : "Awaiting",
					        date(p.getDateSigned()) });
			team(sections, team);
			List<String[]> items = new ArrayList<String[]>();
			for (PharmacyHandoverItem i : h.getItems())
				items.add(new String[] { i.getItemName(), i.getItemCode(), i.getBatchNumber(), day(i.getExpiryDate()),
				        text(i.getAvailableQuantity()) });
			section(sections, "Handed stock items", items, "Item", "Code", "Batch", "Expiry date", "Handed quantity");
		} else if (row instanceof EmergencyTrolleyHandover) {
			EmergencyTrolleyHandover h = (EmergencyTrolleyHandover) row;
			d.put("title", "Emergency trolley handover " + text(h.getTransactionReference()));
			meta(meta, "Location", name(h.getLocation()), "Trolley", h.getTrolley() == null ? "Default emergency trolley"
			        : h.getTrolley().toString(), "Shift", h.getShift(), "Status", h.getStatus(), "Submitted",
			    date(h.getDateSubmitted()), "Receiving provider", name(h.getReceivingProvider()), "Received",
			    date(h.getDateReceived()) + by(h.getReceivedBy()), "Cancelled",
			    date(h.getDateCancelled()) + by(h.getCancelledBy()), "Cancellation reason", h.getCancellationReason());
			List<HandoverTeamMember> members = service.getHandoverTeam("TROLLEY", h.getUuid());
			if (members.isEmpty() && h.getTransactionReference() != null)
				members = service.getHandoverTeam("TROLLEY", h.getTransactionReference());
			team(sections, members(members));
			List<String[]> items = new ArrayList<String[]>();
			for (EmergencyTrolleyHandoverItem i : h.getItems())
				items.add(new String[] { i.getItemNameSnapshot(), text(i.getPreviousQuantity()),
				        text(i.getHandedQuantity()), text(i.getMinimumQuantitySnapshot()),
				        text(i.getMaximumQuantitySnapshot()), date(i.getExpirationDateSnapshot()), i.getNote() });
			section(sections, "Trolley items", items, "Item", "Previous", "Handed", "Minimum", "Maximum", "Expiration",
			    "Note");
		} else if (row instanceof EquipmentHandover) {
			EquipmentHandover h = (EquipmentHandover) row;
			d.put("title", "Equipment handover " + text(h.getTransactionReference()));
			meta(meta, "Location", name(h.getLocation()), "Shift", h.getShift(), "Status", h.getStatus(), "Submitted",
			    date(h.getDateSubmitted()), "Received", date(h.getDateReceived()) + by(h.getReceivedBy()));
			team(sections, members(service.getHandoverTeam("EQUIPMENT", h.getUuid())));
			List<String[]> items = new ArrayList<String[]>();
			for (EquipmentHandoverItem i : h.getItems())
				items.add(new String[] { i.getEquipmentName(), text(i.getQuantity()), i.getEquipmentStatus(),
				        i.getObservation() });
			section(sections, "Handed equipment", items, "Equipment", "Quantity", "Status", "Observation");
		} else if (row instanceof LaboratoryHandover) {
			LaboratoryHandover h = (LaboratoryHandover) row;
			d.put("title", "Laboratory handover " + text(h.getTransactionReference()));
			meta(meta, "Location", name(h.getLocation()), "Shift", h.getShift(), "Status", h.getStatus(), "Submitted",
			    date(h.getDateSubmitted()), "Received", date(h.getDateReceived()) + by(h.getReceivedBy()));
			team(sections, members(service.getHandoverTeam("LABORATORY", h.getUuid())));
			List<String[]> items = new ArrayList<String[]>();
			for (LaboratoryHandoverItem i : h.getItems())
				items.add(new String[] { i.getPatientName(), i.getPatientIdentifier(), i.getLabCode(),
				        date(i.getOrderedOn()), i.getComment() });
			section(sections, "Patients with pending laboratory results", items, "Patient", "Identifier", "Lab code",
			    "Ordered on", "Comment");
		} else if (row instanceof FlashReport) {
			FlashReport f = (FlashReport) row;
			d.put("title", "Daily flash report");
			meta(
			    meta,
			    "Location",
			    name(f.getLocation()),
			    "Date",
			    day(f.getReportDate()),
			    "Shift",
			    f.getShift(),
			    "Service",
			    FlashReportTemplates.label(f.getService()),
			    "Filled",
			    FlashReportTemplates.filled(f) + " / " + FlashReportTemplates.total(f.getService()),
			    "Saved",
			    date(f.getDateChanged() != null ? f.getDateChanged() : f.getDateCreated())
			            + by(f.getChangedBy() != null ? f.getChangedBy() : f.getCreator()));
			section(sections, "Values", FlashReportTemplates.rows(f), "Field", "Value");
			d.put("batchKey", f.getBatchUuid());
		} else
			return null;
		
		meta(meta, "Created by", name(data.getCreator()));
		d.put("meta", meta);
		d.put("sections", sections);
		d.put("voided", Boolean.TRUE.equals(data.getVoided()));
		d.put("voidReason", data.getVoidReason());
		return d;
	}
	
	private static void meta(List<String[]> meta, String... pairs) {
		for (int i = 0; i + 1 < pairs.length; i += 2)
			if (pairs[i + 1] != null && !pairs[i + 1].trim().isEmpty() && !"-".equals(pairs[i + 1].trim()))
				meta.add(new String[] { pairs[i], pairs[i + 1] });
	}
	
	private static void section(List<Map<String, Object>> sections, String title, List<String[]> rows, String... headers) {
		Map<String, Object> s = new LinkedHashMap<String, Object>();
		s.put("title", title);
		s.put("headers", Arrays.asList(headers));
		s.put("rows", rows);
		sections.add(s);
	}
	
	private static void team(List<Map<String, Object>> sections, List<String[]> rows) {
		if (!rows.isEmpty())
			section(sections, "Team", rows, "Role", "Member", "Signature", "Signed at");
	}
	
	private static List<String[]> members(List<HandoverTeamMember> team) {
		List<String[]> rows = new ArrayList<String[]>();
		for (HandoverTeamMember m : team)
			if (!Boolean.TRUE.equals(m.getVoided()))
				rows.add(new String[] { role(m.getRole()), name(m.getPerson()), m.isSigned() ? "Signed" : "Awaiting",
				        date(m.getDateSigned()) });
		return rows;
	}
	
	private static String role(String role) {
		return "OUTGOING".equals(role) ? "Sending" : "RECEIVING".equals(role) ? "Receiving" : text(role);
	}
	
	static String name(Object o) {
		if (o instanceof Location)
			return ((Location) o).getName();
		if (o instanceof Provider) {
			Provider p = (Provider) o;
			return p.getName() != null ? p.getName() : name(p.getPerson());
		}
		if (o instanceof User)
			return name(((User) o).getPerson());
		if (o instanceof Person)
			return ((Person) o).getPersonName() == null ? "" : ((Person) o).getPersonName().getFullName();
		return "";
	}
	
	private static String by(User user) {
		String n = name(user);
		return n.isEmpty() ? "" : " by " + n;
	}
	
	private static String date(Date d) {
		return d == null ? "-" : new SimpleDateFormat("dd/MM/yyyy HH:mm").format(d);
	}
	
	private static String day(Date d) {
		return d == null ? "-" : new SimpleDateFormat("dd/MM/yyyy").format(d);
	}
	
	private static String text(Object o) {
		return o == null ? "" : String.valueOf(o);
	}
}

package org.openmrs.module.phsurveillance.web.controller;

import java.io.IOException;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.Set;

import javax.servlet.http.HttpServletResponse;

import org.openmrs.Location;
import org.openmrs.Patient;
import org.openmrs.api.context.Context;
import org.openmrs.module.phsurveillance.PatienthandoverConfig;
import org.openmrs.module.phsurveillance.api.PatienthandoverService;
import org.openmrs.module.phsurveillance.deathreview.DeathAuditForm;
import org.openmrs.module.phsurveillance.deathreview.DeathReviewRules;
import org.openmrs.module.phsurveillance.deathreview.Participant;
import org.openmrs.module.phsurveillance.domain.DeathReview;
import org.openmrs.module.phsurveillance.domain.DeathReviewSignature;
import org.openmrs.module.phsurveillance.domain.HandoverTeamMember;
import org.openmrs.module.phsurveillance.page.controller.DeathReviewSupport;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RequestParam;

import com.itextpdf.text.BaseColor;
import com.itextpdf.text.Document;
import com.itextpdf.text.DocumentException;
import com.itextpdf.text.Element;
import com.itextpdf.text.Font;
import com.itextpdf.text.PageSize;
import com.itextpdf.text.Paragraph;
import com.itextpdf.text.Phrase;
import com.itextpdf.text.pdf.PdfPCell;
import com.itextpdf.text.pdf.PdfPTable;
import com.itextpdf.text.pdf.PdfWriter;

/**
 * PDF of one child death review: the child, the deadlines, the key findings, every answer of the
 * death review form, the findings and the committee's signatures.
 */
@Controller
@RequestMapping("module/phsurveillance/deathReviewPdf.form")
public class DeathReviewPdfController {
	
	private static final BaseColor TEAL = new BaseColor(15, 110, 110);
	
	private static final BaseColor PALE = new BaseColor(230, 242, 240);
	
	private static final BaseColor AMBER = new BaseColor(140, 90, 18);
	
	private static final Font TITLE = new Font(Font.FontFamily.HELVETICA, 15, Font.BOLD, TEAL);
	
	private static final Font SECTION = new Font(Font.FontFamily.HELVETICA, 11, Font.BOLD, TEAL);
	
	private static final Font NORMAL = new Font(Font.FontFamily.HELVETICA, 9);
	
	private static final Font SMALL = new Font(Font.FontFamily.HELVETICA, 8);
	
	private static final Font BOLD = new Font(Font.FontFamily.HELVETICA, 8, Font.BOLD);
	
	private static final Font HEADER = new Font(Font.FontFamily.HELVETICA, 8, Font.BOLD, BaseColor.WHITE);
	
	private static final Font WARN = new Font(Font.FontFamily.HELVETICA, 8, Font.BOLD, AMBER);
	
	@RequestMapping(method = RequestMethod.GET)
	public void download(@RequestParam("uuid") String uuid, HttpServletResponse response) throws IOException {
		Context.requirePrivilege(PatienthandoverConfig.PRIVILEGE_DEATH_REVIEW);
		PatienthandoverService service = Context.getService(PatienthandoverService.class);
		DeathReview review = service.getDeathReviewByUuid(uuid);
		if (review == null) {
			response.sendError(HttpServletResponse.SC_NOT_FOUND, "Death review not found.");
			return;
		}
		Patient patient = review.getPatient();
		List<HandoverTeamMember> team = DeathReviewSupport.team(review);
		Date formChanged = review.getFormSaved();
		boolean complete = DeathReviewSupport.complete(review);
		Set<HandoverTeamMember> before = new java.util.HashSet<HandoverTeamMember>(DeathReviewRules.signedBeforeChange(team,
		    formChanged));
		String identifier = DeathReviewSupport.identifier(patient);
		boolean maternal = review.isMaternal();
		Map<Integer, Participant> details = DeathReviewSupport.details(review);
		response.setContentType("application/pdf");
		response.setHeader("Content-Disposition", "attachment; filename=\"" + (maternal ? "maternal" : "child")
		        + "-death-review-" + identifier.replaceAll("[^A-Za-z0-9._-]", "-") + ".pdf\"");
		Document doc = new Document(PageSize.A4, 32, 32, 30, 30);
		try {
			PdfWriter.getInstance(doc, response.getOutputStream());
			doc.open();
			Location facility = review.getLocation();
			while (facility != null && facility.getParentLocation() != null)
				facility = facility.getParentLocation();
			if (facility != null)
				doc.add(new Paragraph(facility.getName(), BOLD));
			Paragraph title = new Paragraph(maternal ? "MATERNAL DEATH REVIEW" : "UNDER 5 DEATH REVIEW", TITLE);
			title.setAlignment(Element.ALIGN_CENTER);
			doc.add(title);
			Paragraph subtitle = new Paragraph(maternal ? "Maternal Death Review Form, hospital level (MPCDSR, Annex 9)"
			        : "Child Death Audit Tool in Health Facilities (MCCH Division, 2020)", SMALL);
			subtitle.setAlignment(Element.ALIGN_CENTER);
			doc.add(subtitle);
			Paragraph status = new Paragraph(review.isClosed() ? "Completed: signed by the chair on "
			        + DeathReviewSupport.dateTimeText(review.getDateClosed()) : "IN PROGRESS - not yet signed by the chair",
			        review.isClosed() ? NORMAL : WARN);
			status.setAlignment(Element.ALIGN_CENTER);
			doc.add(status);
			if (Boolean.TRUE.equals(review.getVoided()))
				doc.add(new Paragraph("VOIDED: " + review.getVoidReason(), WARN));
			doc.add(new Paragraph(" ", SMALL));
			
			Map<String, Object> facts = DeathReviewSupport.keyFacts(review);
			PdfPTable info = new PdfPTable(new float[] { 1.2f, 2f, 1.2f, 2f });
			info.setWidthPercentage(100);
			pair(info, maternal ? "Deceased" : "Child", DeathReviewSupport.personNameText(patient), "Identifier", identifier);
			pair(info, "Sex", patient.getGender(), "Age at death",
			    DeathReviewSupport.ageText(patient, review.getDeathDate(), review.getReviewType()));
			pair(info, "Date of death", DeathReviewSupport.dateTimeText(review.getDeathDate()), "Ward / service",
			    DeathReviewSupport.ward(patient, review.getDeathDate()));
			pair(
			    info,
			    "Review due",
			    DeathReviewSupport.dateText(DeathReviewRules.reviewDue(review.getDeathDate(),
			        DeathReviewSupport.reviewDays())), "Enter by",
			    DeathReviewSupport.dateText(DeathReviewRules.entryDeadline(review.getDeathDate())));
			if (maternal)
				pair(info, "Date of review", DeathReviewSupport.dateTimeText(review.getMeetingDate()), "Period of death",
				    facts.get("period") == null ? "-" : (String) facts.get("period"));
			else
				pair(info, "Date of audit", DeathReviewSupport.dateTimeText(review.getMeetingDate()), "Audit number",
				    (String) facts.get("auditNumber"));
			pair(info, "Form saved", formChanged == null ? "Not filled" : DeathReviewSupport.dateTimeText(formChanged),
			    "Form", formChanged == null ? "Not filled" : complete ? "Complete" : "Incomplete");
			doc.add(info);
			
			section(doc, "Conclusion");
			if (maternal)
				maternalConclusion(doc, facts);
			else
				childConclusion(doc, facts);
			
			section(doc, maternal ? "Attendance list and signatures" : "Team of participants and signatures");
			Map<Integer, DeathReviewSignature> signatures = DeathReviewSupport.signaturesByMember(review);
			PdfPTable sign = new PdfPTable(new float[] { 0.4f, 1.9f, 1.4f, 1.4f, 1.1f, 1.2f, 1.9f });
			sign.setWidthPercentage(100);
			sign.setHeaderRows(1);
			for (String c : new String[] { "SN", "Name", "Designation", "Institution / dept", "Phone", "Signed on",
			        "Signature" })
				header(sign, c);
			HandoverTeamMember chair = DeathReviewRules.chair(team);
			int sn = 0;
			if (chair != null)
				signatureRow(sign, ++sn, true, chair, before, signatures.get(chair.getId()), details.get(chair.getId()));
			for (HandoverTeamMember m : DeathReviewRules.members(team, DeathReviewRules.ROLE_MEMBER))
				signatureRow(sign, ++sn, false, m, before, signatures.get(m.getId()), details.get(m.getId()));
			doc.add(sign);
			if (review.getCloseNote() != null)
				doc.add(new Paragraph("Chair's note: " + review.getCloseNote(), SMALL));
			if (facts.get("otherParticipants") != null)
				doc.add(new Paragraph("Other people present who did not sign: "
				        + ((String) facts.get("otherParticipants")).replaceAll("\\s*\\n\\s*", "; "), SMALL));
			doc.add(new Paragraph("Signatures are electronic. EMR users signed with their own login (in the EMR, or on "
			        + "a smart device with a one-time link and their password); participants without an EMR account signed "
			        + "with a one-time link sent only to them (name typed, signature drawn, time and device recorded). "
			        + "Members confirmed: " + DeathReviewSupport.signStatement(review), SMALL));
			
			List<DeathReviewSupport.AnsweredSection> sections = DeathReviewSupport.answered(review);
			if (sections.isEmpty()) {
				section(doc, DeathReviewSupport.formTitle(review.getReviewType()));
				doc.add(new Paragraph("The form has not been filled.", NORMAL));
			}
			for (DeathReviewSupport.AnsweredSection s : sections) {
				section(doc, s.title);
				PdfPTable all = new PdfPTable(new float[] { 3f, 2f });
				all.setWidthPercentage(100);
				String grid = null;
				for (String[] r : s.rows) {
					if (r[0] != null && !r[0].equals(grid)) {
						PdfPCell group = new PdfPCell(new Phrase(r[0], BOLD));
						group.setColspan(2);
						group.setBackgroundColor(PALE);
						group.setPadding(4);
						all.addCell(group);
					}
					grid = r[0];
					row(all, r[0] != null ? "    " + r[1] : r[1], r[2]);
				}
				doc.add(all);
			}
			Paragraph generated = new Paragraph("Generated " + DeathReviewSupport.dateTimeText(new Date()) + " by "
			        + DeathReviewSupport.personNameText(Context.getAuthenticatedUser().getPerson()), SMALL);
			generated.setAlignment(Element.ALIGN_RIGHT);
			doc.add(generated);
		}
		catch (DocumentException e) {
			throw new IOException(e);
		}
		finally {
			if (doc.isOpen())
				doc.close();
		}
	}
	
	@SuppressWarnings("unchecked")
	private static void maternalConclusion(Document doc, Map<String, Object> facts) throws DocumentException {
		PdfPTable key = new PdfPTable(new float[] { 1.3f, 4f });
		key.setWidthPercentage(100);
		row(key, "Cause of death (Part 1)", facts.get("cause") == null ? "Not recorded" : (String) facts.get("cause"));
		row(key, "Contributing conditions (Part 2)",
		    facts.get("contributing") == null ? "-" : (String) facts.get("contributing"));
		row(key, "ICD-MM classification", facts.get("icdmm") == null ? "Not recorded" : (String) facts.get("icdmm"));
		row(key, "The woman was", facts.get("womanWas") == null ? "-" : (String) facts.get("womanWas"));
		StringBuilder d = new StringBuilder();
		for (String x : (List<String>) facts.get("delays"))
			d.append(d.length() == 0 ? "" : "\n").append("- ").append(x);
		row(key, "Delays (modifiable factors)", d.length() == 0 ? "None recorded" : d.toString());
		doc.add(key);
		List<List<String>> plan = (List<List<String>>) facts.get("plan");
		List<String> columns = (List<String>) facts.get("planColumns");
		Paragraph p = new Paragraph("Response plan", BOLD);
		p.setSpacingBefore(6);
		doc.add(p);
		if (plan.isEmpty()) {
			doc.add(new Paragraph("Not recorded.", NORMAL));
			return;
		}
		PdfPTable t = new PdfPTable(columns.size());
		t.setWidthPercentage(100);
		t.setHeaderRows(1);
		for (String c : columns)
			header(t, DeathAuditForm.Question.columnTitle(c));
		for (List<String> r : plan)
			for (int i = 0; i < columns.size(); i++)
				t.addCell(cell(i < r.size() ? r.get(i) : "", SMALL));
		doc.add(t);
	}
	
	private static void childConclusion(Document doc, Map<String, Object> facts) throws DocumentException {
		PdfPTable key = new PdfPTable(new float[] { 1.3f, 4f });
		key.setWidthPercentage(100);
		row(key, "Final diagnosis", facts.get("diagnosis") == null ? "Not recorded" : (String) facts.get("diagnosis"));
		@SuppressWarnings("unchecked")
		List<String> factors = (List<String>) facts.get("factors");
		StringBuilder text = new StringBuilder();
		for (String f : factors)
			text.append(text.length() == 0 ? "" : "\n").append("- ").append(f);
		row(key, "Contributing factors", text.length() > 0 ? text.toString()
		        : "No".equals(facts.get("factorsPresent")) ? "None" : "Not recorded");
		row(key, "Recommendations and key actions",
		    facts.get("recommendations") == null ? "Not recorded" : (String) facts.get("recommendations"));
		doc.add(key);
	}
	
	private static void signatureRow(PdfPTable table, int sn, boolean chair, HandoverTeamMember m,
	        Set<HandoverTeamMember> before, DeathReviewSignature sig, Participant details) {
		table.addCell(cell(String.valueOf(sn), SMALL));
		boolean outside = details != null && details.external;
		table.addCell(cell(DeathReviewSupport.personNameText(m.getPerson())
		        + (chair ? "\nChair" : "")
		        + (outside ? "\n(no EMR account)" : "")
		        + (sig != null && sig.isDevice() && sig.getSignedName() != null ? "\n(typed: " + sig.getSignedName() + ")"
		                : ""), chair ? BOLD : SMALL));
		table.addCell(cell(details == null || details.designation == null ? "" : details.designation, SMALL));
		table.addCell(cell(details == null || details.institution == null ? "" : details.institution, SMALL));
		table.addCell(cell(details == null || details.phone == null ? "" : details.phone, SMALL));
		table.addCell(cell(m.isSigned() ? DeathReviewSupport.dateTimeText(m.getDateSigned()) + "\n"
		        + (sig == null ? "EMR login" : DeathReviewSupport.methodText(sig)) : "Not signed", m.isSigned() ? SMALL
		        : WARN));
		PdfPCell image = null;
		if (sig != null && sig.isDevice() && sig.getSignatureImage() != null) {
			try {
				String data = sig.getSignatureImage();
				com.itextpdf.text.Image png = com.itextpdf.text.Image.getInstance(java.util.Base64.getDecoder().decode(
				    data.substring(data.indexOf(',') + 1)));
				png.scaleToFit(120, 40);
				image = new PdfPCell(png, false);
				image.setPadding(3);
			}
			catch (Exception e) {
				image = null;
			}
		}
		if (image == null)
			image = cell(m.isSigned() ? "Electronic (EMR login)" : "", SMALL);
		table.addCell(image);
		if (before.contains(m)) {
			PdfPCell note = cell("Signed before the form was last changed", WARN);
			note.setColspan(7);
			table.addCell(note);
		}
	}
	
	private static void section(Document doc, String text) throws DocumentException {
		Paragraph p = new Paragraph(text, SECTION);
		p.setSpacingBefore(10);
		p.setSpacingAfter(4);
		doc.add(p);
	}
	
	private static void pair(PdfPTable table, String k1, String v1, String k2, String v2) {
		table.addCell(label(k1));
		table.addCell(cell(v1, NORMAL));
		table.addCell(label(k2));
		table.addCell(cell(v2, NORMAL));
	}
	
	private static void row(PdfPTable table, String k, String v) {
		table.addCell(label(k));
		table.addCell(cell(v, SMALL));
	}
	
	private static PdfPCell label(String text) {
		PdfPCell c = cell(text, BOLD);
		c.setBackgroundColor(PALE);
		return c;
	}
	
	private static void header(PdfPTable table, String text) {
		PdfPCell c = new PdfPCell(new Phrase(text, HEADER));
		c.setBackgroundColor(TEAL);
		c.setPadding(4);
		table.addCell(c);
	}
	
	private static PdfPCell cell(String text, Font font) {
		PdfPCell c = new PdfPCell(new Phrase(text == null ? "-" : text, font));
		c.setPadding(4);
		return c;
	}
}

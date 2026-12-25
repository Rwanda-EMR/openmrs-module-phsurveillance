package org.openmrs.module.phsurveillance.web.controller;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.Map;

import javax.servlet.http.HttpServletResponse;

import org.openmrs.api.context.Context;
import org.openmrs.module.phsurveillance.PatienthandoverConfig;
import org.openmrs.module.phsurveillance.api.PatienthandoverService;
import org.openmrs.module.phsurveillance.deathreview.DeathAuditForm;
import org.openmrs.module.phsurveillance.domain.DeathNotification;
import org.openmrs.module.phsurveillance.page.controller.DeathReviewSupport;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.RequestMapping;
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
 * The maternal death notification as a PDF, laid out as the paper form (MPCDSR Annex 3:
 * Notification and identification form for a maternal death in a health facility): the copy
 * e-mailed and downloaded.
 */
@Controller
public class MaternalDeathNotificationPdf {
	
	private static final BaseColor TEAL = new BaseColor(15, 110, 110);
	
	private static final BaseColor PALE = new BaseColor(230, 242, 240);
	
	private static final Font TITLE = new Font(Font.FontFamily.HELVETICA, 13, Font.BOLD, TEAL);
	
	private static final Font SECTION = new Font(Font.FontFamily.HELVETICA, 10, Font.BOLD, BaseColor.WHITE);
	
	private static final Font NORMAL = new Font(Font.FontFamily.HELVETICA, 9);
	
	private static final Font SMALL = new Font(Font.FontFamily.HELVETICA, 7.5f, Font.NORMAL, BaseColor.DARK_GRAY);
	
	private static final Font BOLD = new Font(Font.FontFamily.HELVETICA, 9, Font.BOLD);
	
	private static final Font WARN = new Font(Font.FontFamily.HELVETICA, 9, Font.BOLD, new BaseColor(160, 40, 30));
	
	@RequestMapping("/module/phsurveillance/maternalDeathNotificationPdf.form")
	public void download(@RequestParam("uuid") String uuid, HttpServletResponse response) throws IOException {
		Context.requirePrivilege(PatienthandoverConfig.PRIVILEGE_DEATH_REVIEW);
		DeathNotification n = Context.getService(PatienthandoverService.class).getDeathNotificationByUuid(uuid);
		if (n == null) {
			response.sendError(HttpServletResponse.SC_NOT_FOUND, "Notification not found.");
			return;
		}
		byte[] pdf = build(n);
		response.setContentType("application/pdf");
		response.setHeader("Content-Disposition", "attachment; filename=\"" + fileName(n) + "\"");
		response.setContentLength(pdf.length);
		response.getOutputStream().write(pdf);
	}
	
	public static String fileName(DeathNotification n) {
		return "maternal-death-notification-"
		        + DeathReviewSupport.identifier(n.getPatient()).replaceAll("[^A-Za-z0-9._-]", "-") + ".pdf";
	}
	
	/** The notification as PDF bytes. */
	public static byte[] build(DeathNotification n) throws IOException {
		Map<String, String> a = n.getAnswers();
		DeathAuditForm form = DeathAuditForm.maternalNotification();
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		Document doc = new Document(PageSize.A4, 36, 36, 30, 30);
		try {
			PdfWriter.getInstance(doc, out);
			doc.open();
			Paragraph top = new Paragraph("MPCDSR - Annex 3", SMALL);
			top.setAlignment(Element.ALIGN_RIGHT);
			doc.add(top);
			Paragraph title = new Paragraph(
			        "NOTIFICATION AND IDENTIFICATION FORM\nFOR A MATERNAL DEATH IN A HEALTH FACILITY", TITLE);
			title.setAlignment(Element.ALIGN_CENTER);
			doc.add(title);
			Paragraph sub = new Paragraph("Fill in and send within 24 hours. "
			        + DeathReviewSupport.facilityName(n.getLocation()), SMALL);
			sub.setAlignment(Element.ALIGN_CENTER);
			sub.setSpacingAfter(6);
			doc.add(sub);
			if (Boolean.TRUE.equals(n.getVoided()))
				doc.add(new Paragraph("VOIDED: " + n.getVoidReason(), WARN));
			else if (!n.isNotified())
				doc.add(new Paragraph("DRAFT - not yet signed and sent", WARN));
			
			for (DeathAuditForm.Section s : form.getSections()) {
				PdfPTable t = new PdfPTable(new float[] { 3.2f, 4f });
				t.setWidthPercentage(100);
				t.setSpacingBefore(6);
				PdfPCell head = new PdfPCell(new Phrase(s.title, SECTION));
				head.setColspan(2);
				head.setBackgroundColor(TEAL);
				head.setPadding(4);
				t.addCell(head);
				for (DeathAuditForm.Question q : s.questions) {
					if (!form.visible(q, a))
						continue;
					String v = a.get(q.key);
					t.addCell(cell(q.label, NORMAL, PALE));
					t.addCell(cell(v == null || v.isEmpty() ? "-" : form.display(q, v), BOLD, null));
				}
				if ("C".equals(s.code)) {
					t.addCell(cell("Date and time of notification", NORMAL, PALE));
					t.addCell(cell(n.getDateNotified() == null ? "-" : new SimpleDateFormat("dd/MM/yyyy HH:mm",
					        Locale.ENGLISH).format(n.getDateNotified()), BOLD, null));
					t.addCell(cell("Signature", NORMAL, PALE));
					PdfPCell sig = null;
					String data = n.getSignatureImage();
					if (data != null && data.indexOf(',') > 0) {
						try {
							com.itextpdf.text.Image png = com.itextpdf.text.Image.getInstance(java.util.Base64.getDecoder()
							        .decode(data.substring(data.indexOf(',') + 1)));
							png.scaleToFit(150, 50);
							sig = new PdfPCell(png, false);
							sig.setPadding(4);
						}
						catch (Exception e) {
							sig = null;
						}
					}
					t.addCell(sig != null ? sig : cell(n.isNotified() ? "Signed electronically" : "-", BOLD, null));
				}
				doc.add(t);
			}
			Paragraph note = new Paragraph("Signed electronically in the EMR by "
			        + (n.getNotifiedBy() == null ? "-" : DeathReviewSupport.personNameText(n.getNotifiedBy().getPerson()))
			        + " (own account, handwritten signature drawn). Hospital identifier of the deceased: "
			        + DeathReviewSupport.identifier(n.getPatient()) + ". Notification " + n.getUuid() + ".", SMALL);
			note.setSpacingBefore(8);
			doc.add(note);
			Paragraph gen = new Paragraph("Generated "
			        + new SimpleDateFormat("dd MMM yyyy HH:mm", Locale.ENGLISH).format(new Date()), SMALL);
			gen.setAlignment(Element.ALIGN_RIGHT);
			doc.add(gen);
		}
		catch (DocumentException e) {
			throw new IOException(e);
		}
		finally {
			if (doc.isOpen())
				doc.close();
		}
		return out.toByteArray();
	}
	
	private static PdfPCell cell(String text, Font font, BaseColor bg) {
		PdfPCell c = new PdfPCell(new Phrase(text == null ? "" : text, font));
		c.setPadding(4);
		if (bg != null)
			c.setBackgroundColor(bg);
		return c;
	}
}

package org.openmrs.module.phsurveillance.web.controller;

import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;

import javax.servlet.http.HttpServletResponse;

import org.openmrs.api.context.Context;
import org.openmrs.module.phsurveillance.PatienthandoverConfig;
import org.openmrs.module.phsurveillance.lab.PatientLabOrders;
import org.openmrs.module.phsurveillance.lab.ReportTable;
import org.openmrs.module.phsurveillance.page.controller.LabReportSupport;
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

/** PDF download of one laboratory report (landscape A4, all rows). */
@Controller
@RequestMapping("module/phsurveillance/labReportPdf.form")
public class LabReportPdfController {
	
	private static final BaseColor TEAL = new BaseColor(15, 110, 110);
	
	private static final BaseColor PALE = new BaseColor(230, 242, 240);
	
	private static final Font TITLE = new Font(Font.FontFamily.HELVETICA, 15, Font.BOLD, TEAL);
	
	private static final Font NORMAL = new Font(Font.FontFamily.HELVETICA, 9);
	
	private static final Font SMALL = new Font(Font.FontFamily.HELVETICA, 8);
	
	private static final Font HEADER = new Font(Font.FontFamily.HELVETICA, 8, Font.BOLD, BaseColor.WHITE);
	
	private static final Font BOLD = new Font(Font.FontFamily.HELVETICA, 8, Font.BOLD);
	
	@RequestMapping(method = RequestMethod.GET)
	public void download(@RequestParam(value = "report", defaultValue = "answered") String report,
	        @RequestParam(value = "from", required = false) String from,
	        @RequestParam(value = "to", required = false) String to,
	        @RequestParam(value = "wardId", required = false) Integer wardId,
	        @RequestParam(value = "test", required = false) Integer test,
	        @RequestParam(value = "answer", required = false) String answer,
	        @RequestParam(value = "patient", required = false) Integer patient, HttpServletResponse response)
	        throws IOException {
		Context.requirePrivilege(PatienthandoverConfig.PRIVILEGE_EXPORT_REPORTS);
		LabReportSupport request = new LabReportSupport(report, from, to, null, wardId, Context.getUserContext()
		        .getLocation());
		if (request.hospital == null) {
			response.sendError(HttpServletResponse.SC_BAD_REQUEST, "Select a login location first.");
			return;
		}
		request.testId = test;
		request.answer = answer;
		request.patientId = patient;
		ReportTable table = request.build(true);
		if (PatientLabOrders.CODE.equals(request.report) && patient != null) {
			patientReport(request, table, response);
			return;
		}
		String period = LabReportSupport.format(request.from) + " to " + LabReportSupport.format(request.toInclusive);
		response.setContentType("application/pdf");
		response.setHeader("Content-Disposition",
		    "attachment; filename=\"lab-" + request.report + "-" + LabReportSupport.format(request.from) + "-to-"
		            + LabReportSupport.format(request.toInclusive) + ".pdf\"");
		Document doc = new Document(PageSize.A4.rotate(), 28, 28, 28, 28);
		try {
			PdfWriter.getInstance(doc, response.getOutputStream());
			doc.open();
			String facility = facilityName(request);
			if (facility != null)
				doc.add(new Paragraph(facility, BOLD));
			doc.add(new Paragraph("LABORATORY REPORT - " + table.title.toUpperCase(), TITLE));
			doc.add(new Paragraph("Period: " + period + "    Ward / service: " + request.wardName() + "    Generated: "
			        + new SimpleDateFormat("dd/MM/yyyy HH:mm").format(new Date()), NORMAL));
			if (table.note != null)
				doc.add(new Paragraph(table.note, SMALL));
			doc.add(new Paragraph(" ", SMALL));
			if (table.summary != null && !table.summary.rows.isEmpty()) {
				doc.add(new Paragraph(table.summary.title, BOLD));
				addTable(doc, table.summary);
				doc.add(new Paragraph(" ", SMALL));
				doc.add(new Paragraph(table.title, BOLD));
			}
			addTable(doc, table);
			Paragraph count = new Paragraph(table.rows.size() + " row(s)", SMALL);
			count.setAlignment(Element.ALIGN_RIGHT);
			doc.add(count);
		}
		catch (DocumentException e) {
			throw new IOException(e);
		}
		finally {
			if (doc.isOpen())
				doc.close();
		}
	}
	
	/**
	 * One patient's laboratory orders, laid out like the laboratory order sheet: identification
	 * box, then the tests grouped by lab department.
	 */
	private static void patientReport(LabReportSupport request, ReportTable table, HttpServletResponse response)
	        throws IOException {
		List<String> patient = table.summary != null && !table.summary.rows.isEmpty() ? table.summary.rows.get(0) : null;
		String identifier = patient == null ? String.valueOf(request.patientId) : patient.get(0);
		String period = LabReportSupport.format(request.from) + " to " + LabReportSupport.format(request.toInclusive);
		response.setContentType("application/pdf");
		response.setHeader("Content-Disposition", "attachment; filename=\"lab-orders-" + fileSafe(identifier) + "-"
		        + LabReportSupport.format(request.from) + "-to-" + LabReportSupport.format(request.toInclusive) + ".pdf\"");
		Document doc = new Document(PageSize.A4.rotate(), 28, 28, 28, 28);
		try {
			PdfWriter.getInstance(doc, response.getOutputStream());
			doc.open();
			String facility = facilityName(request);
			if (facility != null)
				doc.add(new Paragraph(facility, BOLD));
			Paragraph title = new Paragraph("LABORATORY ORDERS", TITLE);
			title.setAlignment(Element.ALIGN_CENTER);
			doc.add(title);
			Paragraph sub = new Paragraph("Ordered " + period + "    Ward / service: " + request.wardName()
			        + "    Generated: " + new SimpleDateFormat("dd/MM/yyyy HH:mm").format(new Date()), NORMAL);
			sub.setAlignment(Element.ALIGN_CENTER);
			doc.add(sub);
			doc.add(new Paragraph(" ", SMALL));
			
			// Identification box
			PdfPTable id = new PdfPTable(new float[] { 1.2f, 3f });
			id.setWidthPercentage(50);
			id.setHorizontalAlignment(Element.ALIGN_LEFT);
			String[] labels = { "Patient ID:", "Given name:", "Family name:", "Age:", "Gender:" };
			for (int i = 0; i < labels.length; i++) {
				PdfPCell label = new PdfPCell(new Phrase(labels[i], BOLD));
				PdfPCell value = new PdfPCell(new Phrase(patient == null || patient.size() <= i ? "-" : patient.get(i),
				        NORMAL));
				label.setBorder(PdfPCell.NO_BORDER);
				value.setBorder(PdfPCell.NO_BORDER);
				label.setPadding(3);
				value.setPadding(3);
				id.addCell(label);
				id.addCell(value);
			}
			PdfPTable box = new PdfPTable(1);
			box.setWidthPercentage(100);
			PdfPCell boxCell = new PdfPCell(id);
			boxCell.setBorderWidth(1.5f);
			boxCell.setPadding(6);
			box.addCell(boxCell);
			doc.add(box);
			doc.add(new Paragraph(" ", SMALL));
			
			if (table.rows.isEmpty()) {
				doc.add(new Paragraph("No laboratory order for this patient in this period.", NORMAL));
			} else {
				// Every column but the department, which becomes a heading row.
				int columns = table.columns.size() - 1;
				PdfPTable pdf = new PdfPTable(new float[] { 2.8f, 1.4f, 1.9f, 1.3f, 1.6f, 1.4f, 1.6f, 1.4f, 3.0f });
				pdf.setWidthPercentage(100);
				pdf.setHeaderRows(1);
				for (int c = 1; c <= columns; c++) {
					PdfPCell cell = new PdfPCell(new Phrase(table.columns.get(c), HEADER));
					cell.setBackgroundColor(TEAL);
					cell.setPadding(4);
					pdf.addCell(cell);
				}
				String department = null;
				for (List<String> row : table.rows) {
					if (!row.get(0).equals(department)) {
						department = row.get(0);
						PdfPCell heading = new PdfPCell(new Phrase(department.toUpperCase(), BOLD));
						heading.setColspan(columns);
						heading.setBackgroundColor(PALE);
						heading.setPadding(4);
						pdf.addCell(heading);
					}
					for (int c = 1; c <= columns; c++) {
						PdfPCell cell = new PdfPCell(new Phrase(row.get(c), SMALL));
						cell.setPadding(3);
						if (c == 1)
							cell.setPaddingLeft(10);
						pdf.addCell(cell);
					}
				}
				doc.add(pdf);
				Paragraph count = new Paragraph(table.rows.size() + " test(s)", SMALL);
				count.setAlignment(Element.ALIGN_RIGHT);
				doc.add(count);
			}
			if (table.note != null)
				doc.add(new Paragraph(table.note, SMALL));
		}
		catch (DocumentException e) {
			throw new IOException(e);
		}
		finally {
			if (doc.isOpen())
				doc.close();
		}
	}
	
	/**
	 * The Laboratory Management facility name when it is really filled in (not its placeholder
	 * "Healtfacility.name"), else the name of the hospital of the login location.
	 */
	static String facilityName(LabReportSupport request) {
		String name = Context.getAdministrationService().getGlobalProperty("laboratorymanagement.healthfacility.name", "")
		        .trim();
		if (!name.isEmpty() && !name.toLowerCase().matches("heal?th?facility\\.name"))
			return name;
		return request.hospital == null ? null : request.hospital.getName();
	}
	
	/** Letters, digits and dashes only, for a download file name. */
	public static String fileSafe(String text) {
		String safe = text == null ? "" : text.replaceAll("[^A-Za-z0-9_-]+", "-").replaceAll("^-+|-+$", "");
		return safe.isEmpty() ? "patient" : safe;
	}
	
	private static void addTable(Document doc, ReportTable table) throws DocumentException {
		if (table.rows.isEmpty()) {
			doc.add(new Paragraph("Nothing to show for this period.", NORMAL));
		} else {
			PdfPTable pdf = new PdfPTable(table.columns.size());
			pdf.setWidthPercentage(100);
			pdf.setHeaderRows(1);
			for (String column : table.columns) {
				PdfPCell cell = new PdfPCell(new Phrase(column, HEADER));
				cell.setBackgroundColor(TEAL);
				cell.setPadding(4);
				pdf.addCell(cell);
			}
			int i = 0;
			for (List<String> row : table.rows) {
				for (String value : row) {
					PdfPCell cell = new PdfPCell(new Phrase(value, SMALL));
					cell.setPadding(3);
					if (i % 2 == 1)
						cell.setBackgroundColor(new BaseColor(248, 250, 249));
					pdf.addCell(cell);
				}
				i++;
			}
			if (table.total != null)
				for (String value : table.total) {
					PdfPCell cell = new PdfPCell(new Phrase(value, BOLD));
					cell.setBackgroundColor(PALE);
					cell.setPadding(4);
					pdf.addCell(cell);
				}
			doc.add(pdf);
		}
	}
}

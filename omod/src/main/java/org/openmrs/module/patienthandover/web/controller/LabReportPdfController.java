package org.openmrs.module.patienthandover.web.controller;

import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;

import javax.servlet.http.HttpServletResponse;

import org.openmrs.api.context.Context;
import org.openmrs.module.patienthandover.PatienthandoverConfig;
import org.openmrs.module.patienthandover.lab.ReportTable;
import org.openmrs.module.patienthandover.page.controller.LabReportSupport;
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
@RequestMapping("module/patienthandover/labReportPdf.form")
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
	        @RequestParam(value = "wardId", required = false) Integer wardId, HttpServletResponse response)
	        throws IOException {
		Context.requirePrivilege(PatienthandoverConfig.PRIVILEGE_EXPORT_REPORTS);
		LabReportSupport request = new LabReportSupport(report, from, to, null, wardId, Context.getUserContext()
		        .getLocation());
		if (request.hospital == null) {
			response.sendError(HttpServletResponse.SC_BAD_REQUEST, "Select a login location first.");
			return;
		}
		ReportTable table = request.build(true);
		String period = LabReportSupport.format(request.from) + " to " + LabReportSupport.format(request.toInclusive);
		response.setContentType("application/pdf");
		response.setHeader("Content-Disposition",
		    "attachment; filename=\"lab-" + request.report + "-" + LabReportSupport.format(request.from) + "-to-"
		            + LabReportSupport.format(request.toInclusive) + ".pdf\"");
		Document doc = new Document(PageSize.A4.rotate(), 28, 28, 28, 28);
		try {
			PdfWriter.getInstance(doc, response.getOutputStream());
			doc.open();
			String facility = Context.getAdministrationService().getGlobalProperty(
			    "laboratorymanagement.healthfacility.name", "");
			if (!facility.trim().isEmpty())
				doc.add(new Paragraph(facility.trim(), BOLD));
			doc.add(new Paragraph("LABORATORY REPORT - " + table.title.toUpperCase(), TITLE));
			doc.add(new Paragraph("Period: " + period + "    Ward / service: " + request.wardName() + "    Generated: "
			        + new SimpleDateFormat("dd/MM/yyyy HH:mm").format(new Date()), NORMAL));
			if (table.note != null)
				doc.add(new Paragraph(table.note, SMALL));
			doc.add(new Paragraph(" ", SMALL));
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
}

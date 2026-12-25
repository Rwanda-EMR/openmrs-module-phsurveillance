package org.openmrs.module.phsurveillance.web.controller;

import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import javax.servlet.http.HttpServletResponse;

import org.openmrs.Location;
import org.openmrs.User;
import org.openmrs.api.context.Context;
import org.openmrs.module.phsurveillance.PatienthandoverConfig;
import org.openmrs.module.phsurveillance.api.PatienthandoverService;
import org.openmrs.module.phsurveillance.domain.FlashReport;
import org.openmrs.module.phsurveillance.flash.FlashReportTemplates;
import org.openmrs.module.phsurveillance.page.controller.FlashReportPageController;
import org.openmrs.module.phsurveillance.page.controller.FlashReportSupport;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RequestParam;

import com.itextpdf.text.BaseColor;
import com.itextpdf.text.Document;
import com.itextpdf.text.DocumentException;
import com.itextpdf.text.Font;
import com.itextpdf.text.PageSize;
import com.itextpdf.text.Paragraph;
import com.itextpdf.text.Phrase;
import com.itextpdf.text.pdf.PdfPCell;
import com.itextpdf.text.pdf.PdfPTable;
import com.itextpdf.text.pdf.PdfWriter;

/**
 * The Daily Flash Report on its own, without the patient handover: as PDF or CSV (Excel), for the
 * same date, shift and scope as the Daily Flash Report page, or one ward's report ({@code reportId}
 * ).
 */
@Controller
public class FlashReportExportController {
	
	private static final BaseColor TEAL = new BaseColor(15, 110, 110);
	
	private static final BaseColor PALE = new BaseColor(230, 242, 240);
	
	private static final Font TITLE = new Font(Font.FontFamily.HELVETICA, 15, Font.BOLD, TEAL);
	
	private static final Font SERVICE = new Font(Font.FontFamily.HELVETICA, 12, Font.BOLD, TEAL);
	
	private static final Font UNIT = new Font(Font.FontFamily.HELVETICA, 10, Font.BOLD);
	
	private static final Font NORMAL = new Font(Font.FontFamily.HELVETICA, 9);
	
	private static final Font SMALL = new Font(Font.FontFamily.HELVETICA, 8, Font.NORMAL, BaseColor.DARK_GRAY);
	
	private static final Font EMPTY = new Font(Font.FontFamily.HELVETICA, 9, Font.NORMAL, BaseColor.GRAY);
	
	/** The reports to export, and what they are. */
	private static final class Selection {
		
		Date date;
		
		String shift;
		
		boolean hospital;
		
		Location location;
		
		List<FlashReport> reports;
		
		String scopeText() {
			if (reports.size() == 1 && single)
				return reports.get(0).getLocation() == null ? "-" : reports.get(0).getLocation().getName();
			return hospital ? "Whole hospital" : (location == null ? "-" : location.getName() + " (and its sub-locations)");
		}
		
		boolean single;
	}
	
	private Selection select(String dateText, String shift, String scope, Integer reportId) {
		Context.requirePrivilege(PatienthandoverConfig.PRIVILEGE_VIEW);
		PatienthandoverService service = Context.getService(PatienthandoverService.class);
		Selection s = new Selection();
		s.date = FlashReportSupport.parseDate(dateText);
		s.shift = "DAY".equals(shift) || "NIGHT".equals(shift) ? shift : "LATEST";
		s.location = Context.getUserContext().getLocation();
		List<FlashReport> all = service.getFlashReports(s.date);
		if (reportId != null) {
			s.single = true;
			s.reports = new ArrayList<FlashReport>();
			for (FlashReport r : all)
				if (reportId.equals(r.getId()))
					s.reports.add(r);
			return s;
		}
		s.hospital = "HOSPITAL".equals(scope) && Context.hasPrivilege(PatienthandoverConfig.PRIVILEGE_VIEW_REPORTS);
		s.reports = FlashReportPageController.pick(all, s.shift);
		if (!s.hospital)
			s.reports = FlashReportPageController.inScope(s.reports, s.location);
		s.reports = FlashReportTemplates.ordered(s.reports);
		return s;
	}
	
	@RequestMapping(value = "module/phsurveillance/flashReportPdf.form", method = RequestMethod.GET)
	public void pdf(@RequestParam(value = "date", required = false) String date,
	        @RequestParam(value = "shift", defaultValue = "LATEST") String shift,
	        @RequestParam(value = "scope", defaultValue = "WARD") String scope,
	        @RequestParam(value = "reportId", required = false) Integer reportId, HttpServletResponse response)
	        throws IOException {
		Selection s = select(date, shift, scope, reportId);
		response.setContentType("application/pdf");
		response.setHeader("Content-Disposition", "attachment; filename=\"" + fileName(s, "pdf") + "\"");
		Document doc = new Document(PageSize.A4, 32, 32, 30, 30);
		try {
			PdfWriter.getInstance(doc, response.getOutputStream());
			doc.open();
			Location top = s.location;
			while (top != null && top.getParentLocation() != null)
				top = top.getParentLocation();
			if (top != null)
				doc.add(new Paragraph(top.getName(), UNIT));
			doc.add(new Paragraph("DAILY HOSPITAL FLASH REPORT", TITLE));
			doc.add(new Paragraph("Date: " + new SimpleDateFormat("dd/MM/yyyy").format(s.date) + "    Shift: "
			        + shiftText(s.shift) + "    " + s.scopeText() + "    Printed: "
			        + new SimpleDateFormat("dd/MM/yyyy HH:mm").format(new Date()), NORMAL));
			doc.add(new Paragraph(" ", SMALL));
			if (s.reports.isEmpty())
				doc.add(new Paragraph("No flash report saved for this date.", NORMAL));
			String lastGroup = null;
			for (FlashReport report : s.reports) {
				FlashReportTemplates.Service template = FlashReportTemplates.get(report.getService());
				String group = FlashReportTemplates.group(report.getService());
				if (!group.equals(lastGroup)) {
					Paragraph heading = new Paragraph(FlashReportTemplates.label(group), SERVICE);
					heading.setSpacingBefore(8);
					doc.add(heading);
					lastGroup = group;
				}
				String unit = template != null && template.parent != null ? template.label + " - " : "";
				Paragraph sub = new Paragraph(unit + (report.getLocation() == null ? "" : report.getLocation().getName()),
				        UNIT);
				sub.setSpacingBefore(4);
				doc.add(sub);
				doc.add(new Paragraph(savedText(report), SMALL));
				List<String[]> rows = FlashReportTemplates.rows(report);
				PdfPTable table = new PdfPTable(4);
				table.setWidthPercentage(100);
				table.setWidths(new float[] { 3.2f, 1f, 3.2f, 1f });
				table.setSpacingBefore(3);
				for (int i = 0; i < rows.size(); i++)
					addPair(table, rows.get(i), i / 2 % 2 == 1);
				if (rows.size() % 2 == 1)
					addPair(table, new String[] { "", "" }, (rows.size() - 1) / 2 % 2 == 1);
				doc.add(table);
			}
			if (s.hospital && !s.single) {
				List<String> missing = missing(s.reports);
				if (!missing.isEmpty()) {
					Paragraph p = new Paragraph("Not submitted: " + join(missing), NORMAL);
					p.setSpacingBefore(10);
					doc.add(p);
				}
			}
		}
		catch (DocumentException e) {
			throw new IOException(e);
		}
		finally {
			if (doc.isOpen())
				doc.close();
		}
	}
	
	@RequestMapping(value = "module/phsurveillance/flashReportCsv.form", method = RequestMethod.GET)
	public void csv(@RequestParam(value = "date", required = false) String date,
	        @RequestParam(value = "shift", defaultValue = "LATEST") String shift,
	        @RequestParam(value = "scope", defaultValue = "WARD") String scope,
	        @RequestParam(value = "reportId", required = false) Integer reportId, HttpServletResponse response)
	        throws IOException {
		Selection s = select(date, shift, scope, reportId);
		StringBuilder out = new StringBuilder();
		line(out, "Date", "Shift", "Service", "Unit", "Ward", "Field", "Value", "Saved", "Saved by");
		SimpleDateFormat day = new SimpleDateFormat("dd/MM/yyyy"), time = new SimpleDateFormat("dd/MM/yyyy HH:mm");
		for (FlashReport report : s.reports) {
			FlashReportTemplates.Service template = FlashReportTemplates.get(report.getService());
			String group = FlashReportTemplates.label(FlashReportTemplates.group(report.getService()));
			String unit = template != null && template.parent != null ? template.label : "";
			User by = report.getChangedBy() != null ? report.getChangedBy() : report.getCreator();
			for (String[] row : FlashReportTemplates.rows(report))
				line(out, day.format(report.getReportDate()), shiftText(report.getShift()), group, unit,
				    report.getLocation() == null ? "" : report.getLocation().getName(), row[0], "__".equals(row[1]) ? ""
				            : row[1], time.format(FlashReportPageController.savedAt(report)), name(by));
		}
		response.setContentType("text/csv;charset=UTF-8");
		response.setHeader("Content-Disposition", "attachment; filename=\"" + fileName(s, "csv") + "\"");
		response.getWriter().write('﻿'); // so Excel reads accents correctly
		response.getWriter().write(out.toString());
		response.getWriter().flush();
	}
	
	private static void addPair(PdfPTable table, String[] row, boolean shaded) {
		boolean empty = "__".equals(row[1]);
		PdfPCell label = new PdfPCell(new Phrase(row[0], NORMAL));
		PdfPCell value = new PdfPCell(new Phrase(empty ? "-" : row[1], empty ? EMPTY : UNIT));
		value.setHorizontalAlignment(PdfPCell.ALIGN_RIGHT);
		for (PdfPCell cell : new PdfPCell[] { label, value }) {
			cell.setPadding(3);
			cell.setBorderColor(new BaseColor(210, 222, 219));
			if (shaded)
				cell.setBackgroundColor(PALE);
			table.addCell(cell);
		}
	}
	
	/** Top-level services (in use) with no report at all among these. */
	private static List<String> missing(List<FlashReport> reports) {
		Set<String> reported = new HashSet<String>();
		for (FlashReport r : reports)
			reported.add(FlashReportTemplates.group(r.getService()));
		List<String> missing = new ArrayList<String>();
		for (FlashReportTemplates.Service service : FlashReportTemplates.services())
			if (service.parent == null && !service.retired && !reported.contains(service.code))
				missing.add(service.label);
		return missing;
	}
	
	private static String savedText(FlashReport report) {
		User by = report.getChangedBy() != null ? report.getChangedBy() : report.getCreator();
		return shiftText(report.getShift()) + " shift - saved "
		        + new SimpleDateFormat("dd/MM/yyyy HH:mm").format(FlashReportPageController.savedAt(report))
		        + (by == null ? "" : " by " + name(by)) + "    " + FlashReportTemplates.filled(report) + "/"
		        + FlashReportTemplates.total(report.getService()) + " filled";
	}
	
	private static String name(User user) {
		if (user == null)
			return "";
		return user.getPersonName() != null ? user.getPersonName().getFullName() : user.getUsername();
	}
	
	private static String shiftText(String shift) {
		return "NIGHT".equals(shift) ? "Night" : "DAY".equals(shift) ? "Day" : "Latest of each ward";
	}
	
	private static String fileName(Selection s, String extension) {
		String scope = s.single && !s.reports.isEmpty() && s.reports.get(0).getLocation() != null ? s.reports.get(0)
		        .getLocation().getName() : s.hospital ? "hospital" : s.location == null ? "ward" : s.location.getName();
		return "flash-report-" + FlashReportSupport.formatDate(s.date) + "-"
		        + scope.replaceAll("[^A-Za-z0-9]+", "-").replaceAll("^-|-$", "").toLowerCase() + "." + extension;
	}
	
	private static String join(List<String> values) {
		StringBuilder out = new StringBuilder();
		for (String v : values)
			out.append(out.length() == 0 ? "" : ", ").append(v);
		return out.toString();
	}
	
	private static void line(StringBuilder out, String... cells) {
		for (int i = 0; i < cells.length; i++) {
			String cell = cells[i] == null ? "" : cells[i];
			if (cell.indexOf(',') >= 0 || cell.indexOf('"') >= 0 || cell.indexOf('\n') >= 0)
				cell = '"' + cell.replace("\"", "\"\"") + '"';
			out.append(i == 0 ? "" : ",").append(cell);
		}
		out.append("\r\n");
	}
}

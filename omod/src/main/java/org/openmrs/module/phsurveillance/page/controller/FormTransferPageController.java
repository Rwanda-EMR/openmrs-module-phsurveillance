package org.openmrs.module.phsurveillance.page.controller;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpSession;

import org.openmrs.Location;
import org.openmrs.api.APIException;
import org.openmrs.api.context.Context;
import org.openmrs.module.phsurveillance.api.PatienthandoverService;
import org.openmrs.module.phsurveillance.domain.FormImport;
import org.openmrs.module.phsurveillance.formworkspace.FormPackageExporter;
import org.openmrs.module.phsurveillance.formworkspace.FormPackageImport;
import org.openmrs.module.phsurveillance.formworkspace.FormPackageInstaller;
import org.openmrs.ui.framework.page.FileDownload;
import org.openmrs.ui.framework.page.PageModel;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.multipart.MultipartHttpServletRequest;

/**
 * Form Workspaces > Import / export forms. Export: chosen forms to one file with what they use.
 * Import: the file is checked against this server (nothing changed), the person confirms the
 * suggested choices, can test the install (done then rolled back), installs (all or nothing, forms
 * test-opened), and can undo an import from the history.
 */
public class FormTransferPageController {
	
	static final String PLAN = "phsurveillance.formImportPlan";
	
	private static final String MESSAGE = "formTransferMessage";
	
	private static final String ERROR = "formTransferError";
	
	private static final String NOTES = "formTransferNotes";
	
	private static final long MAX_BYTES = 60L * 1024 * 1024;
	
	public void get(PageModel model, @RequestParam(value = "tab", required = false) String tab, HttpSession session) {
		Context.requirePrivilege(FormImport.PRIVILEGE);
		PatienthandoverService service = Context.getService(PatienthandoverService.class);
		FormPackageImport plan = (FormPackageImport) session.getAttribute(PLAN);
		List<Map<String, Object>> forms = new ArrayList<Map<String, Object>>();
		for (Object[] r : service.getFormTransferChoices()) {
			Map<String, Object> m = new LinkedHashMap<String, Object>();
			m.put("uuid", r[0]);
			m.put("name", r[1]);
			m.put("version", r[2]);
			m.put("encounterType", r[3]);
			m.put("published", r[4] != null && ("1".equals(r[4].toString()) || "true".equals(r[4].toString())));
			m.put("retired", r[5] != null && ("1".equals(r[5].toString()) || "true".equals(r[5].toString())));
			m.put("changed", r[6]);
			m.put("description", r[7]);
			m.put("flowsheet",
			    r.length > 8 && r[8] != null && ("1".equals(r[8].toString()) || "true".equals(r[8].toString())));
			forms.add(m);
		}
		model.addAttribute("forms", forms);
		model.addAttribute("plan", plan);
		model.addAttribute("tab", tab != null ? tab : plan != null ? "import" : "export");
		model.addAttribute("history", service.getFormImports(50));
		model.addAttribute("message", DeathReviewsPageController.take(session, MESSAGE));
		model.addAttribute("error", DeathReviewsPageController.take(session, ERROR));
		model.addAttribute("notes", DeathReviewsPageController.take(session, NOTES));
	}
	
	public Object post(@RequestParam("action") String action,
	        @RequestParam(value = "formUuids", required = false) String[] formUuids,
	        @RequestParam(value = "importUuid", required = false) String importUuid, HttpServletRequest request,
	        HttpSession session, org.openmrs.module.appui.UiSessionContext emrSession) throws FileDownload {
		Context.requirePrivilege(FormImport.PRIVILEGE);
		PatienthandoverService service = Context.getService(PatienthandoverService.class);
		Location hospital = FormWorkspacesPageController.hospital(emrSession == null ? null : emrSession
		        .getSessionLocation());
		try {
			if ("export".equals(action)) {
				if (formUuids == null || formUuids.length == 0)
					throw new APIException("Tick the forms to export.");
				List<String> uuids = Arrays.asList(formUuids);
				String json = service
				        .exportForms(uuids, hospital == null ? "" : hospital.getName(), new ArrayList<String>());
				List<String> names = new ArrayList<String>();
				for (String u : uuids) {
					org.openmrs.Form f = Context.getFormService().getFormByUuid(u);
					names.add(f == null ? u : f.getName());
				}
				throw new FileDownload(FormPackageExporter.fileName(names), "application/json",
				        json.getBytes(StandardCharsets.UTF_8));
			}
			if ("analyse".equals(action)) {
				String[] file = upload(request);
				FormPackageImport plan = service.analyseFormPackage(file[1], file[0],
				    hospital == null ? null : hospital.getUuid());
				session.setAttribute(PLAN, plan);
				return "redirect:phsurveillance/formTransfer.page?tab=import";
			}
			if ("cancel".equals(action)) {
				session.removeAttribute(PLAN);
				return "redirect:phsurveillance/formTransfer.page?tab=import";
			}
			if ("install".equals(action) || "test".equals(action)) {
				FormPackageImport plan = (FormPackageImport) session.getAttribute(PLAN);
				if (plan == null)
					throw new APIException("Choose the file again: the checked package is no longer in this session.");
				Map<String, String> choices = choices(plan, request);
				try {
					FormImport record = service.installFormPackage(plan, choices, session, "test".equals(action));
					List<String> notes = new ArrayList<String>(record.getNotes());
					notes.addAll(writeFiles(record.getFilesToWrite()));
					session.removeAttribute(PLAN);
					session.setAttribute(MESSAGE, "Installed from " + plan.getFileName() + ". " + record.getSummary());
					session.setAttribute(NOTES, notes);
					return "redirect:phsurveillance/formTransfer.page?tab=history";
				}
				catch (FormPackageInstaller.TestOnly t) {
					session.setAttribute(MESSAGE, "Test install passed: everything can be installed with these choices. "
					        + "Nothing was changed.");
					session.setAttribute(NOTES, t.getNotes());
					return "redirect:phsurveillance/formTransfer.page?tab=import";
				}
			}
			if ("undo".equals(action)) {
				FormImport record = importUuid == null ? null : service.getFormImportByUuid(importUuid);
				if (record == null)
					throw new APIException("Import not found.");
				record = service.undoFormImport(record);
				List<String> notes = new ArrayList<String>(record.getNotes());
				notes.addAll(writeFiles(record.getFilesToWrite()));
				notes.add("Concepts and encounter types created by the import were left: they do no harm.");
				session.setAttribute(MESSAGE, "Import undone: " + record.getFileName());
				session.setAttribute(NOTES, notes);
				return "redirect:phsurveillance/formTransfer.page?tab=history";
			}
			throw new APIException("Unknown action.");
		}
		catch (APIException e) {
			String message = e.getMessage();
			if ("install".equals(action) || "test".equals(action))
				message = ("test".equals(action) ? "Test install failed" : "Not installed") + " (nothing was changed): "
				        + message;
			session.setAttribute(ERROR, message);
			return "redirect:phsurveillance/formTransfer.page?tab="
			        + ("undo".equals(action) ? "history" : "export".equals(action) ? "export" : "import");
		}
	}
	
	/** {file name, text} of the uploaded package. */
	private static String[] upload(HttpServletRequest request) {
		if (request instanceof MultipartHttpServletRequest) {
			MultipartFile f = ((MultipartHttpServletRequest) request).getFile("packageFile");
			if (f != null && !f.isEmpty()) {
				if (f.getSize() > MAX_BYTES)
					throw new APIException("The file is too big (" + f.getSize() / 1024 / 1024 + " MB).");
				try {
					return new String[] { f.getOriginalFilename(), new String(f.getBytes(), StandardCharsets.UTF_8) };
				}
				catch (IOException e) {
					throw new APIException("The file could not be read: " + e.getMessage(), e);
				}
			}
		}
		String text = request.getParameter("packageText");
		if (text == null || text.trim().isEmpty())
			throw new APIException("Choose the .forms.json file to import.");
		String name = request.getParameter("packageName");
		return new String[] { name == null ? "package.forms.json" : name, text };
	}
	
	/** The person's choices: decisions as posted, fixes "on" when ticked, else "off". */
	static Map<String, String> choices(FormPackageImport plan, HttpServletRequest request) {
		Map<String, String> out = new HashMap<String, String>();
		for (FormPackageImport.Issue i : plan.getIssues()) {
			if (i.key == null)
				continue;
			String v = request.getParameter(i.key);
			if (FormPackageImport.FIX.equals(i.level))
				out.put(i.key, "on".equals(v) ? "on" : "off");
			else if (v != null && !v.isEmpty())
				out.put(i.key, v);
		}
		return out;
	}
	
	/** Writes configuration files once the database change is committed. */
	static List<String> writeFiles(List<String[]> files) {
		List<String> notes = new ArrayList<String>();
		for (String[] f : files) {
			if (f[0] == null || f[1] == null)
				continue;
			try {
				Files.write(new File(f[0]).toPath(), f[1].getBytes(StandardCharsets.UTF_8));
				notes.add("Configuration file written: " + f[0]);
			}
			catch (IOException e) {
				notes.add("Could not write " + f[0] + " (" + e.getMessage()
				        + "): copy the form into it by hand, else the old form comes back at the next restart.");
			}
			catch (RuntimeException e) {
				notes.add("Could not write " + f[0] + ": " + e.getMessage());
			}
		}
		return notes;
	}
}

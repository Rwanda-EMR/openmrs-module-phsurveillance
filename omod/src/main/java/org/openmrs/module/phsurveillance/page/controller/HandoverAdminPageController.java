package org.openmrs.module.phsurveillance.page.controller;

import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import javax.servlet.http.HttpServletRequest;

import org.openmrs.GlobalProperty;
import org.openmrs.Privilege;
import org.openmrs.Provider;
import org.openmrs.Role;
import org.openmrs.api.AdministrationService;
import org.openmrs.api.APIException;
import org.openmrs.api.context.Context;
import org.openmrs.module.phsurveillance.PatienthandoverConfig;
import org.openmrs.module.phsurveillance.admin.AdminQuery;
import org.openmrs.module.phsurveillance.admin.AdminRecord;
import org.openmrs.module.phsurveillance.api.PatienthandoverService;
import org.openmrs.module.phsurveillance.lab.LabReports;
import org.openmrs.ui.framework.annotation.SpringBean;
import org.openmrs.ui.framework.page.PageModel;
import org.openmrs.ui.framework.session.Session;
import org.openmrs.util.PrivilegeConstants;

/**
 * Module administration: overview with configuration checks, every handover record (edit, void,
 * restore, remove permanently), settings, who may do what (roles and privileges), unsent drafts and
 * the audit log. Needs "PH Surveillance: Manage".
 */
public class HandoverAdminPageController {
	
	static final String MESSAGE = "handoverAdminMessage";
	
	static final String ERROR = "handoverAdminError";
	
	static final int PAGE_SIZE = 20;
	
	static final List<String> TABS = Arrays.asList("overview", "records", "settings", "drafts", "audit");
	
	static final Map<String, String> TYPE_LABELS = new LinkedHashMap<String, String>();
	static {
		TYPE_LABELS.put("PATIENT", "Patient handovers");
		TYPE_LABELS.put("PHARMACY", "Pharmacy handovers");
		TYPE_LABELS.put("TROLLEY", "Emergency trolley handovers");
		TYPE_LABELS.put("EQUIPMENT", "Equipment handovers");
		TYPE_LABELS.put("LABORATORY", "Laboratory handovers");
		TYPE_LABELS.put("FLASH", "Daily flash reports");
	}
	
	/** Module privileges, checked by the configuration check. */
	static final List<String[]> PRIVILEGES = Arrays.asList(new String[] { PatienthandoverConfig.PRIVILEGE_VIEW,
	        "See dashboards, saved handovers and details" }, new String[] { PatienthandoverConfig.PRIVILEGE_CREATE,
	        "Make handovers and fill flash reports" }, new String[] { PatienthandoverConfig.PRIVILEGE_RECEIVE,
	        "Acknowledge (receive) handovers" }, new String[] { PatienthandoverConfig.PRIVILEGE_COMPLETE_TASKS,
	        "Complete tasks handed over" }, new String[] { PatienthandoverConfig.PRIVILEGE_EDIT,
	        "Edit an item of a pending handover (with reason)" }, new String[] { PatienthandoverConfig.PRIVILEGE_CANCEL,
	        "Cancel a pending handover (with reason)" }, new String[] { PatienthandoverConfig.PRIVILEGE_VIEW_ALL_PROVIDERS,
	        "See handovers addressed to colleagues" }, new String[] { PatienthandoverConfig.PRIVILEGE_VIEW_REPORTS,
	        "Open reports, lab dashboard and lab reports" }, new String[] { PatienthandoverConfig.PRIVILEGE_EXPORT_REPORTS,
	        "Download CSV / PDF with clinical data" }, new String[] { PatienthandoverConfig.PRIVILEGE_MANAGE,
	        "Administration, item catalogues, TAT targets" }, new String[] { PatienthandoverConfig.PRIVILEGE_DEATH_REVIEW,
	        "Child death review: start, fill the form and sign" });
	
	/**
	 * The module's own settings that administrators change: {name, group, label, kind (int, bool,
	 * text, long), help}. TAT targets have their own page; settings owned by the Laboratory
	 * Management module stay on its pages and in OpenMRS settings.
	 */
	static final List<String[]> SETTINGS = Arrays
	        .asList(
	            new String[] { "phsurveillance.overdueHours", "General", "Overdue after (hours)", "int",
	                    "A pending handover is shown as overdue after this many hours." },
	            new String[] { "phsurveillance.draft.maxAgeHours", "General", "Keep unsent drafts (hours)", "int",
	                    "An unsent Make Handover draft without changes is discarded after this many hours." },
	            new String[] { "phsurveillance.sbar.prefillEnabled", "SBAR pre-fill", "Pre-fill SBAR from records", "bool",
	                    "Fill empty Situation / Background / Assessment / Recommendation boxes from recent observations for the nurse to review." },
	            new String[] { "phsurveillance.sbar.maxAgeDays", "SBAR pre-fill", "Ignore values older than (days)", "int",
	                    "0 = use the latest value whatever its age (its date is shown)." },
	            new String[] { "phsurveillance.sbar.episodeGapHours", "SBAR pre-fill", "New stay after a gap of (hours)",
	                    "int",
	                    "A longer gap between two encounters means the patient left and came back; older values are not used." },
	            new String[] { "phsurveillance.sbar.admissionEncounterTypes", "SBAR pre-fill", "Admission encounter types",
	                    "text", "Encounter type UUIDs of admission forms, comma-separated." },
	            new String[] { "phsurveillance.sbar.situationConcepts", "SBAR pre-fill", "Situation concepts", "long",
	                    "Concept UUIDs, comma-separated; alternatives joined with | share one line." },
	            new String[] { "phsurveillance.sbar.backgroundConcepts", "SBAR pre-fill", "Background concepts", "long",
	                    "Concept UUIDs, comma-separated." },
	            new String[] { "phsurveillance.sbar.assessmentConcepts", "SBAR pre-fill", "Assessment concepts", "long",
	                    "Concept UUIDs; ABNORMAL_LABS and DIAGNOSES mark where abnormal labs and diagnoses are listed." },
	            new String[] { "phsurveillance.sbar.recommendationConcepts", "SBAR pre-fill", "Recommendation concepts",
	                    "long", "Concept UUIDs, comma-separated." },
	            new String[] {
	                    "pihapps.labs.labOrderType",
	                    "Laboratory",
	                    "Lab order type",
	                    "text",
	                    "Order type of laboratory tests (uuid, id or name; shared with RwandaEMR lab workflow). Empty: labworkflowowa.testOrderType, then laboratorymanagement.orderType.labOrderTypeId, then the Test Order type." },
	            new String[] { "phsurveillance.laboratoryLocationIds", "Laboratory", "Extra laboratory location IDs",
	                    "text",
	                    "Location IDs allowed to use Laboratory Handover when their name does not contain Laboratory or Lab." },
	            new String[] {
	                    "phsurveillance.lab.malariaConcepts",
	                    "Laboratory",
	                    "Malaria test concept IDs",
	                    "text",
	                    "Extra tests counted in the dashboard's malaria positivity. Malaria RDTs and thick / thin blood smears (goutte épaisse) are found by name anyway." },
	            new String[] {
	                    "phsurveillance.deathReview.diagnoses",
	                    "Child death review",
	                    "Final diagnoses (question 38)",
	                    "text",
	                    "Choices of the final diagnosis in the Under 5 Death Review Form, separated by commas. \"Other\" is always added. Empty: Pneumonia, Diarrhoea / dehydration, Malaria, Severe acute malnutrition, Sepsis, Meningitis and the other usual causes." },
	            new String[] {
	                    "phsurveillance.deathReview.notificationEncounterType",
	                    "Child death review",
	                    "Child death notification encounter type (UUID)",
	                    "text",
	                    "A child with this notification (MPCDSR Annex 7) is listed for review even when the death is not recorded on the patient. Empty: only patients recorded as dead (any other child can still be found by name or ID)." },
	            new String[] {
	                    "phsurveillance.deathReview.signingBaseUrl",
	                    "Signing on phones (QR codes)",
	                    "Public address for phone signing",
	                    "text",
	                    "The public IP or name of this EMR, e.g. 41.186.12.34:8443 or emr.hospital.rw. QR codes of every handover and of the death review then open from any phone, also on its own mobile data. Saved as an encrypted https:// link (/openmrs is added when missing); the server must accept HTTPS on that address. Empty: the address of the computer showing the QR code (works only on the hospital Wi-Fi)." },
	            new String[] { "phsurveillance.deathReview.minAgeDays", "Child death review",
	                    "Youngest age at death (days)", "int",
	                    "Children from this age to under 5 years are listed (MPCDSR: 8 days; younger deaths go to the perinatal review)." },
	            new String[] {
	                    "phsurveillance.deathReview.reviewDays",
	                    "Child death review",
	                    "Review within (days)",
	                    "int",
	                    "Days after the death within which the review should be held (MPCDSR: 7). Reviews must also be entered by the 5th of the following month." });
	
	public void get(PageModel model, Session session, HttpServletRequest request, @SpringBean PatienthandoverService service) {
		Context.requirePrivilege(PatienthandoverConfig.PRIVILEGE_ADMINISTER);
		String tab = TABS.contains(request.getParameter("tab")) ? request.getParameter("tab") : "overview";
		model.addAttribute("tab", tab);
		model.addAttribute("typeLabels", TYPE_LABELS);
		model.addAttribute("message", take(session, MESSAGE));
		model.addAttribute("error", take(session, ERROR));
		model.addAttribute("canManageSettings", Context.hasPrivilege(PrivilegeConstants.MANAGE_GLOBAL_PROPERTIES));
		
		if ("overview".equals(tab)) {
			model.addAttribute("counts", service.getAdminCounts());
			model.addAttribute("checks", checks(service));
		} else if ("records".equals(tab)) {
			records(model, request, service);
		} else if ("settings".equals(tab)) {
			model.addAttribute("settings", settings());
		} else if ("drafts".equals(tab)) {
			model.addAttribute("drafts", service.getAllHandoverDrafts());
			model.addAttribute("draftMaxHours", draftMaxHours());
		} else if ("audit".equals(tab)) {
			audit(model, request, service);
		}
	}
	
	// ---------------------------------------------------------------- records
	
	private void records(PageModel model, HttpServletRequest request, PatienthandoverService service) {
		AdminQuery q = query(request);
		int page = page(request.getParameter("page"));
		q.first = (page - 1) * PAGE_SIZE;
		q.max = PAGE_SIZE;
		Object[] result = service.getAdminRecords(q);
		@SuppressWarnings("unchecked")
		List<AdminRecord> records = (List<AdminRecord>) result[0];
		int total = (Integer) result[1];
		model.addAttribute("records", records);
		pages(model, "rec", page, total);
		model.addAttribute("q", q);
		model.addAttribute("filters", filters(request));
		model.addAttribute("locations", Context.getLocationService().getAllLocations(false));
		
		String editKey = request.getParameter("edit");
		AdminRecord editing = null;
		if (editKey != null)
			editing = service.getAdminRecord(q.type, editKey);
		model.addAttribute("editing", editing);
		String viewKey = request.getParameter("view");
		model.addAttribute("viewing", viewKey == null ? null : AdminRecordDetail.build(q.type, viewKey, service));
		List<Provider> providers = new ArrayList<Provider>();
		if (editing != null && editing.isHasReceiver()) {
			providers.addAll(Context.getProviderService().getAllProviders(false));
			Collections.sort(providers, new Comparator<Provider>() {
				
				public int compare(Provider a, Provider b) {
					return providerName(a).compareToIgnoreCase(providerName(b));
				}
			});
		}
		model.addAttribute("providers", providers);
	}
	
	static String providerName(Provider p) {
		if (p.getName() != null && !p.getName().trim().isEmpty())
			return p.getName();
		if (p.getPerson() != null && p.getPerson().getPersonName() != null)
			return p.getPerson().getPersonName().getFullName();
		return p.getIdentifier() == null ? "#" + p.getProviderId() : p.getIdentifier();
	}
	
	static AdminQuery query(HttpServletRequest request) {
		AdminQuery q = new AdminQuery();
		String type = request.getParameter("type");
		q.type = TYPE_LABELS.containsKey(type) ? type : "PATIENT";
		q.from = parse(request.getParameter("from"));
		Date to = parse(request.getParameter("to"));
		if (to != null) {
			Calendar c = Calendar.getInstance();
			c.setTime(to);
			c.add(Calendar.DAY_OF_MONTH, 1);
			q.to = c.getTime();
		}
		try {
			String loc = request.getParameter("locationId");
			q.locationId = loc == null || loc.trim().isEmpty() ? null : Integer.valueOf(loc.trim());
		}
		catch (NumberFormatException e) {
			q.locationId = null;
		}
		String status = request.getParameter("status");
		q.status = Arrays.asList("PENDING", "RECEIVED", "CANCELLED").contains(status) ? status : null;
		String voided = request.getParameter("voided");
		q.voided = "voided".equals(voided) || "all".equals(voided) ? voided : "active";
		String ref = request.getParameter("ref");
		q.reference = ref == null || ref.trim().isEmpty() ? null : ref.trim();
		return q;
	}
	
	/** The record filters as page parameters, for links and redirects. */
	static Map<String, String> filters(HttpServletRequest request) {
		Map<String, String> f = new LinkedHashMap<String, String>();
		for (String name : new String[] { "type", "from", "to", "locationId", "status", "voided", "ref", "page" }) {
			String value = request.getParameter(name);
			if (value != null && !value.trim().isEmpty())
				f.put(name, value.trim());
		}
		return f;
	}
	
	// ---------------------------------------------------------------- settings, audit
	
	static List<Map<String, Object>> settings() {
		AdministrationService admin = Context.getAdministrationService();
		List<Map<String, Object>> rows = new ArrayList<Map<String, Object>>();
		for (String[] s : SETTINGS) {
			Map<String, Object> row = new LinkedHashMap<String, Object>();
			row.put("name", s[0]);
			row.put("group", s[1]);
			row.put("label", s[2]);
			row.put("kind", s[3]);
			row.put("help", s[4]);
			GlobalProperty gp = admin.getGlobalPropertyObject(s[0]);
			row.put("value", gp == null || gp.getPropertyValue() == null ? "" : gp.getPropertyValue());
			row.put("exists", gp != null);
			row.put("reach", DeathReviewSupport.reach(String.valueOf(row.get("value"))));
			rows.add(row);
		}
		return rows;
	}
	
	private void audit(PageModel model, HttpServletRequest request, PatienthandoverService service) {
		String type = request.getParameter("eventType");
		type = type == null || type.trim().isEmpty() ? null : type.trim();
		Date from = parse(request.getParameter("from"));
		Date to = parse(request.getParameter("to"));
		if (to != null) {
			Calendar c = Calendar.getInstance();
			c.setTime(to);
			c.add(Calendar.DAY_OF_MONTH, 1);
			to = c.getTime();
		}
		int page = page(request.getParameter("page"));
		Object[] result = service.getAuditEvents(type, from, to, (page - 1) * PAGE_SIZE, PAGE_SIZE);
		model.addAttribute("events", result[0]);
		pages(model, "audit", page, (Integer) result[1]);
		model.addAttribute("eventTypes", service.getAuditEventTypes());
		model.addAttribute("eventType", type == null ? "" : type);
		model.addAttribute("from", request.getParameter("from") == null ? "" : request.getParameter("from"));
		model.addAttribute("to", request.getParameter("to") == null ? "" : request.getParameter("to"));
	}
	
	// ---------------------------------------------------------------- configuration check
	
	/** {level (ok, warn, error), title, detail, fix tab or page}. */
	static List<String[]> checks(PatienthandoverService service) {
		List<String[]> out = new ArrayList<String[]>();
		AdministrationService admin = Context.getAdministrationService();
		
		String orderTypeSource = org.openmrs.module.phsurveillance.lab.LabOrderSettings.orderTypeSource();
		if (orderTypeSource == null)
			out.add(new String[] {
			        "error",
			        "Lab order type not found",
			        "None of pihapps.labs.labOrderType, labworkflowowa.testOrderType or laboratorymanagement.orderType.labOrderTypeId names an existing order type, so laboratory handover, dashboard and reports show nothing.",
			        "settings" });
		else
			out.add(new String[] {
			        "ok",
			        "Lab order type",
			        "Order type " + org.openmrs.module.phsurveillance.lab.LabOrderSettings.orderTypeId() + " (from "
			                + orderTypeSource + ").", null });
		
		// Phone signing opens without a login: the authentication module (if running) must let it through.
		// It reads authentication.whiteList only from openmrs-runtime.properties.
		java.util.Properties runtime = Context.getRuntimeProperties();
		String whiteList = runtime == null ? null : runtime.getProperty("authentication.whiteList");
		String[] signPaths = { DeathReviewSupport.SIGN_PATH, "/module/phsurveillance/handoverSign.form" };
		java.util.List<String> notListed = new java.util.ArrayList<String>();
		for (String path : signPaths)
			if (!whiteListed(whiteList, path))
				notListed.add(path);
		if (!org.openmrs.module.ModuleFactory.isModuleStarted("authentication"))
			out.add(new String[] { "ok", "Phone signing", "No login module is running: signing links open on phones.", null });
		else if (notListed.isEmpty())
			out.add(new String[] { "ok", "Phone signing", "The signing pages are in authentication.whiteList.", null });
		else
			out.add(new String[] {
			        "warn",
			        "Phone signing is blocked by the login page",
			        "The authentication module sends phones to the login page. Add this line to openmrs-runtime.properties "
			                + "and restart Tomcat (if the line exists, add the paths after a comma): authentication.whiteList="
			                + (whiteList == null || whiteList.trim().isEmpty() ? "" : whiteList.trim() + ",")
			                + joinPaths(notListed), null });
		
		boolean labCodeTable = service.isTableReadable("laboratorymanagement_lab_code_assignment");
		Integer orderNumberConcept = org.openmrs.module.phsurveillance.lab.LabOrderSettings.orderNumberConceptId();
		out.add(orderNumberConcept != null ? new String[] {
		        "ok",
		        "RwandaEMR specimen collection",
		        "Sample receipt times for TAT come from the specimen received date of the specimen collection form"
		                + (labCodeTable ? " (or the old Laboratory Management lab codes)." : "."), null }
		        : labCodeTable ? new String[] { "ok", "Laboratory Management lab codes",
		                "Sample receipt (lab code) times are available for TAT.", null }
		                : new String[] {
		                        "warn",
		                        "Sample receipt times unavailable",
		                        "pihapps.labs.testOrderNumberConcept is not set, so specimen collections cannot be linked to orders: TAT and sample status are unavailable.",
		                        null });
		
		List<String> missing = new ArrayList<String>();
		for (String field : new String[] { "situation", "background", "assessment", "recommendation" }) {
			String value = admin.getGlobalProperty("phsurveillance.sbar." + field + "Concepts", "");
			for (String token : value.split("[,|]")) {
				token = token.trim();
				if (token.isEmpty() || "ABNORMAL_LABS".equals(token) || "DIAGNOSES".equals(token))
					continue;
				if (Context.getConceptService().getConceptByUuid(token) == null)
					missing.add(field + ": " + token);
			}
		}
		out.add(missing.isEmpty() ? new String[] { "ok", "SBAR concepts", "All configured SBAR concepts exist.", null }
		        : new String[] { "warn", missing.size() + " SBAR concept(s) not found",
		                "These are skipped when pre-filling: " + join(missing), "settings" });
		
		List<String> badTypes = new ArrayList<String>();
		for (String token : admin.getGlobalProperty("phsurveillance.sbar.admissionEncounterTypes", "").split(",")) {
			token = token.trim();
			if (!token.isEmpty() && Context.getEncounterService().getEncounterTypeByUuid(token) == null)
				badTypes.add(token);
		}
		if (!badTypes.isEmpty())
			out.add(new String[] { "warn", "Admission encounter type not found",
			        "Not found: " + join(badTypes) + ". SBAR pre-fill then starts from the visit only.", "settings" });
		
		List<String> unassigned = new ArrayList<String>();
		List<Role> roles = Context.getUserService().getAllRoles();
		for (String[] p : PRIVILEGES) {
			boolean any = false;
			for (Role role : roles)
				if (!"System Developer".equals(role.getRole()) && role.getPrivileges() != null)
					for (Privilege held : role.getPrivileges())
						if (p[0].equals(held.getPrivilege()))
							any = true;
			if (!any)
				unassigned.add(p[0]);
		}
		out.add(unassigned.isEmpty() ? new String[] { "ok", "Privileges", "Every module privilege is given to a role.", null }
		        : new String[] { "warn", unassigned.size() + " privilege(s) not given to any role",
		                "Only System Developers can: " + join(unassigned) + ". Give them to roles in OpenMRS.", "roles" });
		
		LabReports.Options options = new LabReports.Options();
		LabReportSupport.readTargets(admin.getGlobalProperty(LabReportSupport.GP_TAT_TARGETS, ""), options);
		out.add(options.targets.isEmpty() ? new String[] { "warn", "No per-test TAT targets",
		        "Every test uses the default target of " + LabReports.duration(options.defaultTargetHours) + ".",
		        "labTatTargets" } : new String[] {
		        "ok",
		        "TAT targets",
		        options.targets.size() + " test(s) with their own target; default "
		                + LabReports.duration(options.defaultTargetHours) + ".", null });
		
		Calendar cutoff = Calendar.getInstance();
		cutoff.add(Calendar.HOUR_OF_DAY, -draftMaxHours());
		long oldDrafts = service.countHandoverDraftsOlderThan(cutoff.getTime());
		if (oldDrafts > 0)
			out.add(new String[] { "warn", oldDrafts + " old unsent draft(s)",
			        "Drafts unchanged for more than " + draftMaxHours() + " h can be removed.", "drafts" });
		return out;
	}
	
	static int draftMaxHours() {
		try {
			int h = Integer.parseInt(Context.getAdministrationService()
			        .getGlobalProperty("phsurveillance.draft.maxAgeHours", "12").trim());
			return h > 0 ? h : 12;
		}
		catch (NumberFormatException e) {
			return 12;
		}
	}
	
	// ---------------------------------------------------------------- actions
	
	public String post(HttpServletRequest request, Session session, @SpringBean PatienthandoverService service) {
		Context.requirePrivilege(PatienthandoverConfig.PRIVILEGE_ADMINISTER);
		String action = request.getParameter("action");
		String tab = TABS.contains(request.getParameter("tab")) ? request.getParameter("tab") : "overview";
		try {
			if ("update".equals(action)) {
				String status = blank(request.getParameter("status"));
				String shift = blank(request.getParameter("shift"));
				String receiver = blank(request.getParameter("receiverId"));
				service.updateAdminRecord(req(request, "type"), req(request, "key"), shift, receiver == null ? null
				        : Integer.valueOf(receiver), status, request.getParameter("reason"));
				session.setAttribute(MESSAGE, "Record updated.");
			} else if ("void".equals(action)) {
				service.voidAdminRecord(req(request, "type"), req(request, "key"), request.getParameter("reason"));
				session.setAttribute(MESSAGE, "Record voided. It is hidden everywhere and can be restored from \"Voided\".");
			} else if ("restore".equals(action)) {
				service.restoreAdminRecord(req(request, "type"), req(request, "key"));
				session.setAttribute(MESSAGE, "Record restored.");
			} else if ("purge".equals(action)) {
				AdminRecord record = service.getAdminRecord(req(request, "type"), req(request, "key"));
				if (record == null)
					throw new IllegalArgumentException("Record not found.");
				if (!record.reference.equalsIgnoreCase(String.valueOf(request.getParameter("confirm")).trim()))
					throw new IllegalArgumentException("Type the reference " + record.reference
					        + " to confirm permanent removal.");
				int removed = service.purgeAdminRecord(record.type, record.key);
				session.setAttribute(MESSAGE, record.reference + " removed permanently (" + removed + " row"
				        + (removed == 1 ? "" : "s") + ").");
			} else if ("saveSettings".equals(action)) {
				session.setAttribute(MESSAGE, saveSettings(request));
			} else if ("deleteDraft".equals(action)) {
				service.deleteHandoverDraft(req(request, "uuid"));
				session.setAttribute(MESSAGE, "Draft removed.");
			} else if ("purgeDrafts".equals(action)) {
				Calendar cutoff = Calendar.getInstance();
				cutoff.add(Calendar.HOUR_OF_DAY, -draftMaxHours());
				int removed = service.deleteHandoverDraftsOlderThan(cutoff.getTime());
				session.setAttribute(MESSAGE, removed + " old draft(s) removed.");
			}
		}
		catch (IllegalArgumentException e) {
			session.setAttribute(ERROR, e.getMessage());
		}
		catch (APIException e) {
			session.setAttribute(ERROR, e.getMessage());
		}
		return "redirect:phsurveillance/handoverAdmin.page?" + returnQuery(tab, request.getParameter("returnQuery"));
	}
	
	static String returnQuery(String tab, String query) {
		String q = "tab=" + tab;
		if (query != null && query.matches("[A-Za-z0-9=&%._+-]{1,800}") && !query.contains("tab="))
			q += "&" + query;
		return q;
	}
	
	static String saveSettings(HttpServletRequest request) {
		if (!Context.hasPrivilege(PrivilegeConstants.MANAGE_GLOBAL_PROPERTIES))
			throw new IllegalArgumentException("Changing settings needs the Manage Global Properties privilege.");
		AdministrationService admin = Context.getAdministrationService();
		int changed = 0;
		String warning = "";
		for (String[] s : SETTINGS) {
			String value = request.getParameter("gp_" + s[0]);
			if ("bool".equals(s[3]))
				value = request.getParameter("gp_" + s[0]) != null ? "true" : "false";
			if (value == null)
				continue;
			value = value.trim();
			if ("int".equals(s[3]) && !value.isEmpty() && !value.matches("[0-9]{1,6}"))
				throw new IllegalArgumentException(s[2] + " must be a whole number.");
			if ("text".equals(s[3]) || "long".equals(s[3]))
				value = value.replaceAll("\\s*\\n\\s*", "");
			if (DeathReviewSupport.GP_SIGNING_URL.equals(s[0])) {
				value = DeathReviewSupport.normalizeSigningAddress(value, request.getContextPath());
				if (value.startsWith("http://") && "public".equals(DeathReviewSupport.reach(value)))
					warning = " The phone signing address uses http://: passwords typed on phones would travel unencrypted over the internet. Use https:// (the server must accept HTTPS).";
			}
			GlobalProperty gp = admin.getGlobalPropertyObject(s[0]);
			String old = gp == null || gp.getPropertyValue() == null ? "" : gp.getPropertyValue();
			if (old.equals(value))
				continue;
			if (gp == null)
				gp = new GlobalProperty(s[0], value, s[4]);
			else
				gp.setPropertyValue(value);
			admin.saveGlobalProperty(gp);
			changed++;
		}
		return (changed == 0 ? "No setting changed." : changed + " setting(s) saved.") + warning;
	}
	
	// ---------------------------------------------------------------- helpers
	
	private static void pages(PageModel model, String prefix, int page, int total) {
		int pages = Math.max(1, (total + PAGE_SIZE - 1) / PAGE_SIZE);
		model.addAttribute(prefix + "Page", Math.min(page, pages));
		model.addAttribute(prefix + "Pages", pages);
		model.addAttribute(prefix + "Total", total);
	}
	
	private static int page(String text) {
		try {
			return Math.max(1, Integer.parseInt(text));
		}
		catch (RuntimeException e) {
			return 1;
		}
	}
	
	static Date parse(String text) {
		if (text == null || text.trim().isEmpty())
			return null;
		try {
			SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd");
			f.setLenient(false);
			return f.parse(text.trim());
		}
		catch (ParseException e) {
			return null;
		}
	}
	
	private static String take(Session session, String name) {
		String value = session.getAttribute(name, String.class);
		if (value != null)
			session.setAttribute(name, null);
		return value;
	}
	
	private static String req(HttpServletRequest request, String name) {
		String value = blank(request.getParameter(name));
		if (value == null)
			throw new IllegalArgumentException("Missing " + name + ".");
		return value;
	}
	
	private static String blank(String value) {
		return value == null || value.trim().isEmpty() ? null : value.trim();
	}
	
	private static String join(List<String> values) {
		StringBuilder out = new StringBuilder();
		for (String v : values)
			out.append(out.length() == 0 ? "" : ", ").append(v);
		return out.toString();
	}
	
	/** True when a whitelist (comma-separated, * and ** wildcards) lets the path through. */
	public static boolean whiteListed(String whiteList, String path) {
		if (whiteList == null)
			return false;
		for (String item : whiteList.split(",")) {
			String pattern = item.trim();
			if (pattern.isEmpty())
				continue;
			String regex = "\\Q" + pattern.replace("**", "\u0000").replace("*", "\\E[^/]*\\Q").replace("\u0000", "\\E.*\\Q")
			        + "\\E";
			if (path.matches(regex))
				return true;
		}
		return false;
	}
	
	private static String joinPaths(java.util.List<String> items) {
		StringBuilder b = new StringBuilder();
		for (String item : items)
			b.append(b.length() == 0 ? "" : ",").append(item);
		return b.toString();
	}
}

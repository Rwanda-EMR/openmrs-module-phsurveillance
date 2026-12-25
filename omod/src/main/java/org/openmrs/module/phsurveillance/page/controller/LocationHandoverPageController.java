package org.openmrs.module.phsurveillance.page.controller;

import org.openmrs.module.phsurveillance.HandoverTeamSupport;
import java.net.URLEncoder;
import java.io.UnsupportedEncodingException;
import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import javax.servlet.http.HttpServletRequest;

import org.openmrs.Location;
import org.openmrs.Patient;
import org.openmrs.Provider;
import org.openmrs.api.PatientService;
import org.openmrs.api.ProviderService;
import org.openmrs.api.context.Context;
import org.openmrs.module.appui.UiSessionContext;
import org.openmrs.module.phsurveillance.PatienthandoverConfig;
import org.openmrs.module.phsurveillance.page.controller.PatientHandoverAuditSupport;
import org.openmrs.module.phsurveillance.api.PatienthandoverService;
import org.openmrs.module.phsurveillance.domain.PatientHandover;
import org.openmrs.module.phsurveillance.domain.EmergencyTrolleyItem;
import org.openmrs.module.phsurveillance.domain.PatientHandoverTask;
import org.openmrs.module.phsurveillance.domain.PatientHandoverDraft;
import org.openmrs.ui.framework.UiUtils;
import org.openmrs.ui.framework.page.PageModel;
import org.openmrs.ui.framework.session.Session;
import org.springframework.web.bind.annotation.RequestParam;

public class LocationHandoverPageController {
	
	/**
	 * Optional admission date filter from the "Admitted from / to" fields: keeps patients who had
	 * an encounter at the location on those dates (visits are not used). Both dates are inclusive.
	 * When both are blank the filter is off and the worklist shows every patient with recent
	 * encounters; a single date filters from that day up to today (or everything up to that day);
	 * invalid dates are ignored and reversed dates are swapped.
	 */
	static final class AdmissionRange {
		
		/** Null when no lower bound. */
		final Date from;
		
		/** Null when no upper bound. */
		final Date toExclusive;
		
		/** Empty string when not set, so it can be passed through page links. */
		final String fromText;
		
		final String toText;
		
		private AdmissionRange(Date from, Date to) {
			this.from = from;
			if (to == null) {
				this.toExclusive = null;
			} else {
				Calendar end = Calendar.getInstance();
				end.setTime(to);
				end.add(Calendar.DAY_OF_MONTH, 1);
				this.toExclusive = end.getTime();
			}
			this.fromText = from == null ? "" : format(from);
			this.toText = to == null ? "" : format(to);
		}
		
		boolean isActive() {
			return from != null || toExclusive != null;
		}
		
		static AdmissionRange parse(String fromText, String toText) {
			Date from = parse(fromText);
			Date to = parse(toText);
			if (from != null && to != null && from.after(to))
				return new AdmissionRange(to, from);
			return new AdmissionRange(from, to);
		}
		
		private static Date parse(String text) {
			if (text == null || text.trim().isEmpty())
				return null;
			try {
				SimpleDateFormat format = new SimpleDateFormat("yyyy-MM-dd");
				format.setLenient(false);
				return startOfDay(format.parse(text.trim()));
			}
			catch (ParseException e) {
				return null;
			}
		}
		
		private static String format(Date date) {
			return new SimpleDateFormat("yyyy-MM-dd").format(date);
		}
	}
	
	/** Number of days back (from the start of today) a patient's latest encounter may be. */
	static final int DEFAULT_RECENT_ENCOUNTER_DAYS = 4;
	
	static final int MAX_RECENT_ENCOUNTER_DAYS = 365;
	
	/** Parses the "Recent encounters (days)" field; blank, invalid or out-of-range values give 4. */
	static int parseRecentDays(String value) {
		if (value == null || value.trim().isEmpty())
			return DEFAULT_RECENT_ENCOUNTER_DAYS;
		try {
			int days = Integer.parseInt(value.trim());
			if (days < 1)
				return DEFAULT_RECENT_ENCOUNTER_DAYS;
			return Math.min(days, MAX_RECENT_ENCOUNTER_DAYS);
		}
		catch (NumberFormatException e) {
			return DEFAULT_RECENT_ENCOUNTER_DAYS;
		}
	}
	
	/** Start of the day {@code days} days before today. */
	static Date recentEncounterSince(int days) {
		Calendar c = Calendar.getInstance();
		c.setTime(startOfDay(new Date()));
		c.add(Calendar.DAY_OF_MONTH, -days);
		return c.getTime();
	}
	
	private static Date startOfDay(Date date) {
		Calendar c = Calendar.getInstance();
		c.setTime(date);
		c.set(Calendar.HOUR_OF_DAY, 0);
		c.set(Calendar.MINUTE, 0);
		c.set(Calendar.SECOND, 0);
		c.set(Calendar.MILLISECOND, 0);
		return c.getTime();
	}
	
	/** SBAR columns are varchar(1000). */
	static final int MAX_SBAR_LENGTH = 1000;
	
	/** A JSON array of strings, e.g. ["Pulse","Systolic"]. */
	static String toJsonArray(List<String> values) {
		StringBuilder out = new StringBuilder("[");
		for (String value : values) {
			if (out.length() > 1)
				out.append(',');
			out.append('"');
			for (char c : value.toCharArray()) {
				if (c == '"' || c == '\\')
					out.append('\\').append(c);
				else if (c < 0x20)
					out.append(' ');
				else
					out.append(c);
			}
			out.append('"');
		}
		return out.append(']').toString();
	}
	
	/**
	 * Renders a value as a JavaScript string literal that is safe inside an inline script element
	 * (no "</script>", HTML-significant characters or line separators survive unescaped). Null
	 * becomes the literal null.
	 */
	static String jsStringLiteral(String value) {
		if (value == null)
			return "null";
		StringBuilder out = new StringBuilder(value.length() + 16).append('"');
		for (int i = 0; i < value.length(); i++) {
			char c = value.charAt(i);
			if (c == '"' || c == '\\')
				out.append('\\').append(c);
			else if (c < 0x20 || c == '<' || c == '>' || c == '&' || c == '\'' || c == 0x2028 || c == 0x2029)
				out.append(String.format("\\u%04x", (int) c));
			else
				out.append(c);
		}
		return out.append('"').toString();
	}
	
	/**
	 * Handles GET requests: displays the worklist.
	 */
	public void get(@RequestParam(value = "careSetting", defaultValue = "IPD") String careSetting,
	        @RequestParam(value = "admittedFrom", required = false) String admittedFrom,
	        @RequestParam(value = "admittedTo", required = false) String admittedTo,
	        @RequestParam(value = "recentDays", required = false) String recentDaysParam,
	        @RequestParam(value = "query", required = false) String query,
	        @RequestParam(value = "worklistQuery", required = false) String worklistQuery,
	        @RequestParam(value = "manualPatientId", required = false) Integer manualPatientId,
	        @RequestParam(value = "stagePatientId", required = false) Integer stagePatientId,
	        @RequestParam(value = "removeStagedPatientId", required = false) Integer removeStagedPatientId,
	        @RequestParam(value = "commitStaged", defaultValue = "false") boolean commitStaged,
	        @RequestParam(value = "clearStaged", defaultValue = "false") boolean clearStaged,
	        @RequestParam(value = "removePatientId", required = false) Integer removePatientId,
	        @RequestParam(value = "clearManual", defaultValue = "false") boolean clearManual,
	        @RequestParam(value = "showSaved", defaultValue = "false") boolean showSaved,
	        @RequestParam(value = "showManual", defaultValue = "false") boolean showManual,
	        @RequestParam(value = "viewAll", defaultValue = "false") boolean viewAll,
	        @RequestParam(value = "selectAll", defaultValue = "false") boolean selectAll,
	        @RequestParam(value = "confirmList", defaultValue = "false") boolean confirmList,
	        @RequestParam(value = "changeList", defaultValue = "false") boolean changeList,
	        @RequestParam(value = "page", defaultValue = "1") int page, PageModel model, UiSessionContext sessionContext,
	        Session session, HttpServletRequest request) {
		
		Context.requirePrivilege(PatienthandoverConfig.PRIVILEGE_CREATE);
		
		// Get services from Context
		PatientService patientService = Context.getPatientService();
		ProviderService providerService = Context.getProviderService();
		PatienthandoverService phsurveillanceService = Context.getService(PatienthandoverService.class);
		
		Location location = sessionContext.getSessionLocation();
		// The admission date filter was removed from the page; old links that still carry the dates
		// are ignored so nothing filters the worklist without being visible.
		AdmissionRange admission = AdmissionRange.parse(null, null);
		int recentDays = parseRecentDays(recentDaysParam);
		model.addAttribute("currentLocation", location);
		model.addAttribute("careSetting", careSetting);
		model.addAttribute("admittedFrom", admission.fromText);
		model.addAttribute("admittedTo", admission.toText);
		model.addAttribute("admissionFilterActive", admission.isActive());
		model.addAttribute("recentDays", recentDays);
		model.addAttribute("maxRecentDays", MAX_RECENT_ENCOUNTER_DAYS);
		model.addAttribute("providers", providerService.getAllProviders(false));
		Map<Location, String> destinations = destinationLocations(location);
		model.addAttribute("handoverLocations", new ArrayList<Location>(destinations.keySet()));
		Map<Integer, String> destinationLabels = new HashMap<Integer, String>();
		for (Map.Entry<Location, String> destination : destinations.entrySet())
			destinationLabels.put(destination.getKey().getLocationId(), destination.getValue());
		model.addAttribute("handoverLocationLabels", destinationLabels);
		
		// Move any flash-style session messages into the model
		String locationHandoverMessage = session.getAttribute("locationHandoverMessage", String.class);
		if (locationHandoverMessage != null) {
			model.addAttribute("locationHandoverMessage", locationHandoverMessage);
			session.setAttribute("locationHandoverMessage", null);
		}
		String locationHandoverError = session.getAttribute("locationHandoverError", String.class);
		if (locationHandoverError != null) {
			model.addAttribute("locationHandoverError", locationHandoverError);
			session.setAttribute("locationHandoverError", null);
		}
		
		if (location != null && isValidCareSetting(careSetting)) {
			model.addAttribute("draftStorageKey", getDraftStorageKey(location, careSetting));
			model.addAttribute("draftMaxAgeHours", PatienthandoverConfig.draftMaxAgeHours());
			// Drafts live only in the browser tab now; remove any copy an earlier version kept on the server.
			if (phsurveillanceService.getPatientHandoverDraft(Context.getAuthenticatedUser(), location, careSetting) != null)
				phsurveillanceService.deletePatientHandoverDraft(Context.getAuthenticatedUser(), location, careSetting);
			Map<String, String[]> rejectedForm = session.getAttribute(getRejectedFormSessionKey(location, careSetting),
			    Map.class);
			if (rejectedForm != null)
				model.addAttribute("rejectedForm", rejectedForm);
		}
		
		if (location == null) {
			model.addAttribute("worklistError", "Please select a login location before opening the handover worklist.");
			return;
		}
		
		if (!isValidCareSetting(careSetting)) {
			model.addAttribute("worklistError", "Please select OPD or IPD.");
			return;
		}
		
		// Ward flash report panel (typed by the ward; saved on its own, linked to the handover on submit).
		model.addAttribute("flashTemplatesJson", org.openmrs.module.phsurveillance.flash.FlashReportTemplates.toJson());
		model.addAttribute("flashStateJson", FlashReportSupport.stateJson(location, FlashReportSupport.currentShiftDate(),
		    FlashReportSupport.currentShift(), phsurveillanceService));
		
		String sessionKey = getManualSessionKey(location, careSetting);
		String stagedSessionKey = getStagedSessionKey(location, careSetting);
		String excludedSessionKey = getExcludedSessionKey(location, careSetting);
		Set<Integer> stagedPatientIds = getManualPatientIds(session, stagedSessionKey);
		// The provider's own handover list: ticked in the patient grid, then confirmed to open SBAR.
		Set<Integer> handoverList = getManualPatientIds(session, getHandoverListSessionKey(location, careSetting));
		String confirmedKey = getHandoverListConfirmedSessionKey(location, careSetting);
		if (changeList)
			session.setAttribute(confirmedKey, null);
		if (confirmList) {
			Set<Integer> chosen = parseIds(request.getParameterValues("listPatientIds"));
			if (chosen.isEmpty()) {
				model.addAttribute("locationHandoverError", "Tick at least one patient to hand over, then confirm the list.");
			} else {
				handoverList.clear();
				handoverList.addAll(chosen);
				session.setAttribute(confirmedKey, Boolean.TRUE);
			}
		}
		if (clearStaged)
			stagedPatientIds.clear();
		if (removeStagedPatientId != null)
			stagedPatientIds.remove(removeStagedPatientId);
		if (stagePatientId != null) {
			Patient patient = patientService.getPatient(stagePatientId);
			if (patient != null && !Boolean.TRUE.equals(patient.getVoided())) {
				stagedPatientIds.add(stagePatientId);
				model.addAttribute(
				    "locationHandoverMessage",
				    patient.getPersonName().getFullName()
				            + " added to the temporary patient list. Search for another patient or add the list to the worklist.");
			}
		}
		if (commitStaged && !stagedPatientIds.isEmpty()) {
			int added = 0;
			for (Integer patientId : new LinkedHashSet<Integer>(stagedPatientIds)) {
				getExcludedPatientIds(session, excludedSessionKey).remove(patientId);
				handoverList.add(patientId);
				if (getManualPatientIds(session, sessionKey).add(patientId))
					added++;
			}
			stagedPatientIds.clear();
			model.addAttribute("locationHandoverMessage", added + " patient(s) added to the worklist.");
		}
		if (clearManual) {
			session.setAttribute(sessionKey, null);
		}
		
		if (removePatientId != null) {
			getExcludedPatientIds(session, excludedSessionKey).add(removePatientId);
			getManualPatientIds(session, sessionKey).remove(removePatientId);
			handoverList.remove(removePatientId);
			session.setAttribute("locationHandoverMessage", "Patient removed from this worklist.");
		}
		String[] removePatientIds = request.getParameterValues("removePatientIds");
		int removedPatients = 0;
		if (removePatientIds != null)
			for (String value : removePatientIds)
				try {
					Integer patientId = Integer.valueOf(value);
					getExcludedPatientIds(session, excludedSessionKey).add(patientId);
					getManualPatientIds(session, sessionKey).remove(patientId);
					handoverList.remove(patientId);
					removedPatients++;
				}
				catch (NumberFormatException ignored) {}
		if (removedPatients > 0)
			session.setAttribute("locationHandoverMessage", removedPatients + " patient(s) removed from this worklist.");
		
		if (manualPatientId != null) {
			Patient manualPatient = patientService.getPatient(manualPatientId);
			if (manualPatient != null && !Boolean.TRUE.equals(manualPatient.getVoided())) {
				getExcludedPatientIds(session, excludedSessionKey).remove(manualPatientId);
				getManualPatientIds(session, sessionKey).add(manualPatientId);
				handoverList.add(manualPatientId);
				model.addAttribute("justAddedPatientId", manualPatientId);
				model.addAttribute("locationHandoverMessage", manualPatient.getPersonName().getFullName()
				        + " added to your handover list.");
			}
		}
		
		String[] manualPatientIds = request.getParameterValues("manualPatientIds");
		int manuallyAdded = 0;
		if (manualPatientIds != null)
			for (String value : manualPatientIds)
				try {
					Integer patientId = Integer.valueOf(value);
					Patient patient = patientService.getPatient(patientId);
					if (patient != null && !Boolean.TRUE.equals(patient.getVoided())) {
						getExcludedPatientIds(session, excludedSessionKey).remove(patientId);
						handoverList.add(patientId);
						if (getManualPatientIds(session, sessionKey).add(patientId))
							manuallyAdded++;
					}
				}
				catch (NumberFormatException ignored) {}
		if (manuallyAdded > 0)
			session.setAttribute("locationHandoverMessage", manuallyAdded + " patient(s) added manually to this worklist.");
		
		if (query != null && !query.trim().isEmpty()) {
			query = query.trim();
			List<Patient> searchResults = phsurveillanceService.getPatientsByIds(phsurveillanceService
			        .searchActivePatientIds(query, 50));
			model.addAttribute("searchQuery", query);
			model.addAttribute("searchResults", searchResults);
		}
		
		model.addAttribute("manuallyAddedPatients",
		    phsurveillanceService.getPatientsByIds(new ArrayList<Integer>(getManualPatientIds(session, sessionKey))));
		model.addAttribute("stagedPatients",
		    phsurveillanceService.getPatientsByIds(new ArrayList<Integer>(stagedPatientIds)));
		
		Map<Integer, Date> admissionDates = new HashMap<Integer, Date>();
		List<Patient> worklistPatients = getPatientsForWorklist(location, careSetting, admission, recentDays, session,
		    phsurveillanceService, admissionDates);
		model.addAttribute("showManualPatients", false);
		if (worklistQuery != null && !worklistQuery.trim().isEmpty()) {
			worklistQuery = worklistQuery.trim();
			worklistPatients = filterPatients(worklistPatients, worklistQuery);
		}
		model.addAttribute("worklistQuery", worklistQuery);
		model.addAttribute("admissionDates", admissionDates);
		model.addAttribute("listPatientIds", new LinkedHashSet<Integer>(handoverList));
		// Manually added patients always belong to the handover list.
		model.addAttribute("manualPatientIds", new LinkedHashSet<Integer>(getManualPatientIds(session, sessionKey)));
		boolean listConfirmed = Boolean.TRUE.equals(session.getAttribute(confirmedKey, Boolean.class));
		if (listConfirmed) {
			List<Patient> listed = new ArrayList<Patient>();
			for (Patient patient : worklistPatients)
				if (handoverList.contains(patient.getPatientId()))
					listed.add(patient);
			if (listed.isEmpty() && (worklistQuery == null || worklistQuery.isEmpty())) {
				// Everyone on the list was removed or left the worklist: choose again.
				listConfirmed = false;
				session.setAttribute(confirmedKey, null);
			} else {
				worklistPatients = listed;
			}
		}
		model.addAttribute("pickerMode", !listConfirmed);
		if (!listConfirmed) {
			// Step 1: identifier/name grid only, no SBAR work, so it opens fast even for big wards.
			model.addAttribute("patients", worklistPatients);
			model.addAttribute("patientTotalItems", worklistPatients.size());
			model.addAttribute("viewAllPatients", true);
			model.addAttribute("sbarSuggestions", new HashMap<Integer, Object>());
			model.addAttribute("showSaved", false);
			return;
		}
		model.addAttribute("viewAllPatients", viewAll);
		model.addAttribute("selectAllPatientsOnLoad", viewAll && selectAll);
		List<Patient> shownPatients;
		if (viewAll) {
			shownPatients = new ArrayList<Patient>(worklistPatients);
			model.addAttribute("patientCurrentPage", 1);
			model.addAttribute("patientTotalPages", 1);
			model.addAttribute("patientTotalItems", worklistPatients.size());
		} else {
			shownPatients = PaginationSupport.list(worklistPatients, page, model, "patient");
		}
		model.addAttribute("patients", shownPatients);
		// Suggestions only for the patients rendered on this page, so large worklists stay fast.
		Map<Integer, Map<String, org.openmrs.module.phsurveillance.sbar.SbarSuggestionBuilder.Suggestion>> suggestions = phsurveillanceService
		        .getSbarSuggestions(shownPatients);
		// Manually added patients are often not (or newly) admitted, so nothing is "since admission":
		// fall back to their latest records instead of leaving SBAR empty.
		Set<Integer> manualIds = getManualPatientIds(session, sessionKey);
		List<Patient> emptyManual = new ArrayList<Patient>();
		Set<Integer> emptyManualIds = new LinkedHashSet<Integer>();
		for (Patient patient : shownPatients) {
			Map<?, ?> s = suggestions.get(patient.getPatientId());
			if (manualIds.contains(patient.getPatientId()) && (s == null || s.isEmpty())) {
				emptyManual.add(patient);
				emptyManualIds.add(patient.getPatientId());
			}
		}
		if (!emptyManual.isEmpty())
			suggestions.putAll(phsurveillanceService.getSbarSuggestions(emptyManual, emptyManualIds));
		model.addAttribute("sbarSuggestions", suggestions);
		model.addAttribute("canExplainSbar", PatienthandoverConfig.canExplainSbar());
		List<String> removableTitles = new ArrayList<String>();
		List<String> keptTitles = new ArrayList<String>();
		for (Map.Entry<String, Boolean> title : phsurveillanceService.getSbarTitles().entrySet())
			(Boolean.TRUE.equals(title.getValue()) ? removableTitles : keptTitles).add(title.getKey());
		model.addAttribute("sbarTitlesLiteral", jsStringLiteral(toJsonArray(removableTitles)));
		model.addAttribute("sbarKeptTitlesLiteral", jsStringLiteral(toJsonArray(keptTitles)));
		model.addAttribute("showSaved", showSaved);
		if (showSaved) {
			List<PatientHandover> recentHandovers = phsurveillanceService.getRecentHandoversByLocation(location,
			    careSetting, 500);
			model.addAttribute("recentHandoverBatches", groupHandoversByBatch(recentHandovers));
		}
	}
	
	/**
	 * Handles POST requests: saves the batch.
	 */
	public String post(HttpServletRequest request, UiSessionContext sessionContext, Session session) {
		
		Context.requirePrivilege(PatienthandoverConfig.PRIVILEGE_CREATE);
		
		// Get services from Context
		ProviderService providerService = Context.getProviderService();
		PatienthandoverService phsurveillanceService = Context.getService(PatienthandoverService.class);
		
		Location location = sessionContext.getSessionLocation();
		
		String careSetting = request.getParameter("careSetting");
		careSetting = careSetting == null ? null : careSetting.trim().toUpperCase();
		AdmissionRange admission = AdmissionRange.parse(null, null);
		int recentDays = parseRecentDays(request.getParameter("recentDays"));
		String shift = request.getParameter("shift");
		shift = shift == null ? null : shift.trim().toUpperCase();
		String receivingProviderIdParam = request.getParameter("receivingProviderId");
		Location destinationLocation = location;
		String destinationLocationId = request.getParameter("destinationLocationId");
		if (destinationLocationId != null && !destinationLocationId.trim().isEmpty()) {
			try {
				destinationLocation = Context.getLocationService().getLocation(Integer.valueOf(destinationLocationId));
			}
			catch (Exception ignored) {
				destinationLocation = null;
			}
		}
		
		if (location != null) {
			String snapshotCareSetting = isValidCareSetting(careSetting) ? careSetting : "IPD";
			session.setAttribute(getRejectedFormSessionKey(location, snapshotCareSetting), copyParameters(request));
		}
		
		if (location == null) {
			session.setAttribute("locationHandoverError", "Please select a login location before saving handovers.");
			return validationRedirect(request, null);
		}
		if (destinationLocation == null || destinationLocation.isRetired()) {
			session.setAttribute("locationHandoverError", "Please select a valid destination location.");
			return validationRedirect(request, careSetting);
		}
		
		if (!isValidCareSetting(careSetting)) {
			session.setAttribute("locationHandoverError", "Please select a valid care setting (IPD or OPD).");
			return validationRedirect(request, "IPD");
		}
		if (!"DAY".equals(shift) && !"NIGHT".equals(shift)) {
			session.setAttribute("locationHandoverError",
			    "Please select a shift (DAY or NIGHT). Your entered handover details were preserved.");
			return validationRedirect(request, careSetting);
		}
		
		List<Provider> receivingTeam = selectedProviders(request.getParameterValues("receivingProviderIds"), providerService);
		if (receivingTeam.isEmpty() && receivingProviderIdParam != null)
			receivingTeam = selectedProviders(new String[] { receivingProviderIdParam }, providerService);
		List<Provider> outgoingTeam = selectedProviders(request.getParameterValues("outgoingProviderIds"), providerService);
		if (receivingTeam.isEmpty()) {
			session.setAttribute("locationHandoverError", "Please select at least one receiving team member.");
			return validationRedirect(request, careSetting);
		}
		Provider receivingProvider = receivingTeam.get(0);
		
		String[] patientIdParams = request.getParameterValues("patientIds");
		if (patientIdParams == null || patientIdParams.length == 0) {
			session.setAttribute("locationHandoverError", "Select at least one patient.");
			return validationRedirect(request, careSetting);
		}
		
		Map<Integer, Patient> allowedPatients = new LinkedHashMap<Integer, Patient>();
		for (Patient patient : getPatientsForWorklist(location, careSetting, admission, recentDays, session,
		    phsurveillanceService, null)) {
			allowedPatients.put(patient.getPatientId(), patient);
		}
		
		String batchUuid = UUID.randomUUID().toString();
		List<PatientHandover> handovers = new ArrayList<PatientHandover>();
		for (String patientIdParam : patientIdParams) {
			Integer patientId;
			try {
				patientId = Integer.valueOf(patientIdParam);
			}
			catch (NumberFormatException e) {
				continue;
			}
			Patient patient = allowedPatients.get(patientId);
			if (patient == null) {
				continue;
			}
			
			String priority = request.getParameter("priority_" + patientId);
			if (!isValidPriority(priority)) {
				session.setAttribute("locationHandoverError", "Each selected patient must have a valid status.");
				return validationRedirect(request, careSetting);
			}
			
			String[] taskDescriptions = request.getParameterValues("taskDescription_" + patientId);
			String[] taskDueDates = request.getParameterValues("taskDueDate_" + patientId);
			List<PatientHandoverTask> structuredTasks = new ArrayList<PatientHandoverTask>();
			if (taskDescriptions != null) {
				for (int taskIndex = 0; taskIndex < taskDescriptions.length; taskIndex++) {
					String description = taskDescriptions[taskIndex] == null ? "" : taskDescriptions[taskIndex].trim();
					if (description.isEmpty()) {
						continue;
					}
					if (taskDueDates == null || taskIndex >= taskDueDates.length || isBlank(taskDueDates[taskIndex])) {
						session.setAttribute("locationHandoverError", "Every entered task must have its own due time.");
						return validationRedirect(request, careSetting);
					}
					Date dueDate;
					try {
						dueDate = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm").parse(taskDueDates[taskIndex]);
					}
					catch (ParseException e) {
						session.setAttribute("locationHandoverError", "A task due date is invalid.");
						return validationRedirect(request, careSetting);
					}
					for (Provider receiver : receivingTeam) {
						PatientHandoverTask task = new PatientHandoverTask();
						task.setUuid(UUID.randomUUID().toString());
						task.setDescription(description);
						task.setDueDate(dueDate);
						task.setAssignee(receiver);
						task.setCreator(Context.getAuthenticatedUser());
						task.setDateCreated(new Date());
						structuredTasks.add(task);
					}
				}
			}
			
			PatientHandover handover = new PatientHandover();
			handover.setPatient(patient);
			handover.setBatchUuid(batchUuid);
			handover.setLocation(location);
			handover.setDestinationLocation(destinationLocation);
			handover.setCareSetting(careSetting);
			handover.setShift(shift);
			handover.setReceivingProvider(receivingProvider);
			handover.setPriority(priority);
			for (String field : new String[] { "situation", "background", "assessment", "recommendation" }) {
				String text = request.getParameter(field + "_" + patientId);
				if (text != null && text.length() > MAX_SBAR_LENGTH) {
					session.setAttribute("locationHandoverError", "The " + field + " of "
					        + patient.getPersonName().getFullName() + " is longer than " + MAX_SBAR_LENGTH
					        + " characters. Shorten it and submit again.");
					return validationRedirect(request, careSetting);
				}
			}
			handover.setSituation(request.getParameter("situation_" + patientId));
			handover.setBackground(request.getParameter("background_" + patientId));
			handover.setAssessment(request.getParameter("assessment_" + patientId));
			handover.setRecommendation(request.getParameter("recommendation_" + patientId));
			for (PatientHandoverTask task : structuredTasks) {
				handover.addTask(task);
			}
			handovers.add(handover);
		}
		int saved = handovers.size();
		if (saved > 0) {
			phsurveillanceService.savePatientHandovers(handovers);
			saveTeamMember(phsurveillanceService, batchUuid, Context.getAuthenticatedUser().getPerson(), "OUTGOING",
			    HandoverTeamSupport.signsNow(request));
			java.util.Set<Integer> seen = new java.util.HashSet<Integer>();
			seen.add(Context.getAuthenticatedUser().getPerson().getPersonId());
			for (org.openmrs.Person person : HandoverTeamSupport.people(outgoingTeam))
				if (seen.add(person.getPersonId()))
					saveTeamMember(phsurveillanceService, batchUuid, person, "OUTGOING", false);
			seen.clear();
			for (org.openmrs.Person person : HandoverTeamSupport.people(receivingTeam))
				if (seen.add(person.getPersonId()))
					saveTeamMember(phsurveillanceService, batchUuid, person, "RECEIVING", false);
			PatientHandoverAuditSupport.record(phsurveillanceService, "SUBMITTED", batchUuid, handovers.get(0).getUuid(),
			    null, true, saved + " patient handover(s) submitted atomically.");
		}
		String flashWarning = saved > 0 ? FlashReportSupport.saveWithHandover(location, shift, batchUuid,
		    request.getParameterMap(), phsurveillanceService) : null;
		
		if (saved == 0) {
			session.setAttribute("locationHandoverError",
			    "No handovers were saved because the selected patients are no longer active at this location.");
			return validationRedirect(request, careSetting);
		}
		
		session.setAttribute(getRejectedFormSessionKey(location, careSetting), null);
		session.setAttribute(getHandoverListSessionKey(location, careSetting), null);
		session.setAttribute(getHandoverListConfirmedSessionKey(location, careSetting), null);
		// The next handover starts from a clean worklist: no manually added, removed or staged patients.
		session.setAttribute(getManualSessionKey(location, careSetting), null);
		session.setAttribute(getExcludedSessionKey(location, careSetting), null);
		session.setAttribute(getStagedSessionKey(location, careSetting), null);
		session.setAttribute("completedDraftStorageKey", getDraftStorageKey(location, careSetting));
		phsurveillanceService.deletePatientHandoverDraft(Context.getAuthenticatedUser(), location, careSetting);
		session.setAttribute("dashboardMessage", saved + " patient handover(s) submitted successfully."
		        + (flashWarning == null ? "" : " " + flashWarning));
		String sign = HandoverTeamSupport.signRedirect(request, "PATIENT", batchUuid);
		return sign != null ? sign : "redirect:phsurveillance/handoverDashboard.page";
	}
	
	private String validationRedirect(HttpServletRequest request, String careSetting) {
		StringBuilder redirect = new StringBuilder("redirect:phsurveillance/locationHandover.page");
		boolean first = true;
		if (!isBlank(careSetting)) {
			redirect.append("?careSetting=").append(urlEncode(careSetting));
			first = false;
		}
		String viewAll = request.getParameter("viewAll");
		if ("true".equalsIgnoreCase(viewAll)) {
			redirect.append(first ? '?' : '&').append("viewAll=true");
			first = false;
		}
		String showManual = request.getParameter("showManual");
		if ("true".equalsIgnoreCase(showManual)) {
			redirect.append(first ? '?' : '&').append("showManual=true");
			first = false;
		}
		String page = request.getParameter("page");
		if (page != null && page.matches("[1-9][0-9]*")) {
			redirect.append(first ? '?' : '&').append("page=").append(page);
			first = false;
		}
		String worklistQuery = request.getParameter("worklistQuery");
		if (!isBlank(worklistQuery))
			redirect.append(first ? '?' : '&').append("worklistQuery=").append(urlEncode(worklistQuery));
		for (String name : new String[] { "recentDays" }) {
			String value = request.getParameter(name);
			if (!isBlank(value)) {
				redirect.append(first ? '?' : '&').append(name).append('=').append(urlEncode(value));
				first = false;
			}
		}
		return redirect.toString();
	}
	
	private String urlEncode(String value) {
		try {
			return URLEncoder.encode(value, "UTF-8");
		}
		catch (UnsupportedEncodingException impossible) {
			return value;
		}
	}
	
	private List<Integer> getPatientIdsAtLocation(Location location, int recentDays,
	        PatienthandoverService phsurveillanceService) {
		List<Integer> locationIds = new ArrayList<Integer>();
		locationIds.add(location.getLocationId());
		for (Location descendant : location.getDescendantLocations(false)) {
			locationIds.add(descendant.getLocationId());
		}
		return phsurveillanceService.getActivePatientIdsWithRecentEncounters(locationIds, recentEncounterSince(recentDays),
		    null, null);
	}
	
	/**
	 * Patients with recent encounters at the location, narrowed by the optional admission date
	 * filter, plus manually added patients (always kept), minus removed ones, ordered by admission
	 * date, newest first. Admission dates are put into {@code admissionsOut} when given.
	 */
	private List<Patient> getPatientsForWorklist(Location location, String careSetting, AdmissionRange admission,
	        int recentDays, Session session, PatienthandoverService phsurveillanceService, Map<Integer, Date> admissionsOut) {
		Set<Integer> manual = getManualPatientIds(session, getManualSessionKey(location, careSetting));
		Set<Integer> patientIds = new LinkedHashSet<Integer>(getPatientIdsAtLocation(location, recentDays,
		    phsurveillanceService));
		patientIds.addAll(manual);
		patientIds.removeAll(getExcludedPatientIds(session, getExcludedSessionKey(location, careSetting)));
		List<Integer> ids = new ArrayList<Integer>(patientIds);
		Map<Integer, Date> admissions = phsurveillanceService.getAdmissionDates(ids);
		if (admission.isActive())
			for (java.util.Iterator<Integer> it = ids.iterator(); it.hasNext();) {
				Integer id = it.next();
				if (!manual.contains(id) && !admittedWithin(admissions.get(id), admission))
					it.remove();
			}
		sortByAdmissionNewestFirst(ids, admissions);
		if (admissionsOut != null)
			admissionsOut.putAll(admissions);
		return phsurveillanceService.getPatientsByIds(ids);
	}
	
	static boolean admittedWithin(Date admitted, AdmissionRange range) {
		if (admitted == null)
			return false;
		if (range.from != null && admitted.before(range.from))
			return false;
		return range.toExclusive == null || admitted.before(range.toExclusive);
	}
	
	/** Newest admission first; patients without a known admission last; stable otherwise. */
	static void sortByAdmissionNewestFirst(List<Integer> ids, final Map<Integer, Date> admissions) {
		java.util.Collections.sort(ids, new java.util.Comparator<Integer>() {
			
			@Override
			public int compare(Integer a, Integer b) {
				Date da = admissions.get(a), db = admissions.get(b);
				if (da == null || db == null)
					return da == null ? (db == null ? 0 : 1) : -1;
				return db.compareTo(da);
			}
		});
	}
	
	private List<Patient> filterPatients(List<Patient> patients, String query) {
		String normalized = query.toLowerCase();
		List<Patient> matches = new ArrayList<Patient>();
		for (Patient patient : patients) {
			String name = patient.getPersonName() == null ? "" : patient.getPersonName().getFullName();
			boolean matched = name != null && name.toLowerCase().contains(normalized);
			if (!matched) {
				for (org.openmrs.PatientIdentifier identifier : patient.getIdentifiers()) {
					if (identifier.getIdentifier() != null && identifier.getIdentifier().toLowerCase().contains(normalized)) {
						matched = true;
						break;
					}
				}
			}
			if (matched) {
				matches.add(patient);
			}
		}
		return matches;
	}
	
	@SuppressWarnings("unchecked")
	private Set<Integer> getManualPatientIds(Session session, String sessionKey) {
		Set<Integer> patientIds = session.getAttribute(sessionKey, Set.class);
		if (patientIds == null) {
			patientIds = new LinkedHashSet<Integer>();
			session.setAttribute(sessionKey, patientIds);
		}
		return patientIds;
	}
	
	@SuppressWarnings("unchecked")
	private Set<Integer> getExcludedPatientIds(Session session, String sessionKey) {
		Set<Integer> patientIds = session.getAttribute(sessionKey, Set.class);
		if (patientIds == null) {
			patientIds = new LinkedHashSet<Integer>();
			session.setAttribute(sessionKey, patientIds);
		}
		return patientIds;
	}
	
	private String getExcludedSessionKey(Location location, String careSetting) {
		return "phsurveillanceExcludedPatients_" + location.getLocationId() + "_" + careSetting;
	}
	
	private Map<String, List<PatientHandover>> groupHandoversByBatch(List<PatientHandover> handovers) {
		Map<String, List<PatientHandover>> batches = new LinkedHashMap<String, List<PatientHandover>>();
		for (PatientHandover handover : handovers) {
			String key = handover.getBatchUuid() == null || handover.getBatchUuid().trim().isEmpty() ? "single:"
			        + handover.getUuid() : handover.getBatchUuid();
			List<PatientHandover> batch = batches.get(key);
			if (batch == null) {
				batch = new ArrayList<PatientHandover>();
				batches.put(key, batch);
			}
			batch.add(handover);
		}
		return batches;
	}
	
	private Map<String, String[]> copyParameters(HttpServletRequest request) {
		Map<String, String[]> copy = new HashMap<String, String[]>();
		for (Map.Entry<String, String[]> entry : request.getParameterMap().entrySet())
			copy.put(entry.getKey(), entry.getValue() == null ? null : entry.getValue().clone());
		return copy;
	}
	
	private String getRejectedFormSessionKey(Location location, String careSetting) {
		Integer userId = Context.getAuthenticatedUser() == null ? null : Context.getAuthenticatedUser().getUserId();
		return "phsurveillanceRejectedForm_" + (userId == null ? "anonymous" : userId) + "_" + location.getLocationId()
		        + "_" + careSetting;
	}
	
	private String getDraftStorageKey(Location location, String careSetting) {
		Integer userId = Context.getAuthenticatedUser() == null ? null : Context.getAuthenticatedUser().getUserId();
		return "phsurveillanceDraft_" + (userId == null ? "anonymous" : userId) + "_" + location.getLocationId() + "_"
		        + careSetting;
	}
	
	private String getManualSessionKey(Location location, String careSetting) {
		return "phsurveillanceManualPatients_" + location.getLocationId() + "_" + careSetting;
	}
	
	private String getHandoverListSessionKey(Location location, String careSetting) {
		Integer userId = Context.getAuthenticatedUser() == null ? null : Context.getAuthenticatedUser().getUserId();
		return "phsurveillanceList_" + (userId == null ? "anonymous" : userId) + "_" + location.getLocationId() + "_"
		        + careSetting;
	}
	
	private String getHandoverListConfirmedSessionKey(Location location, String careSetting) {
		return getHandoverListSessionKey(location, careSetting) + "_confirmed";
	}
	
	private static Set<Integer> parseIds(String[] values) {
		Set<Integer> ids = new LinkedHashSet<Integer>();
		if (values != null)
			for (String value : values)
				try {
					ids.add(Integer.valueOf(value.trim()));
				}
				catch (NumberFormatException ignored) {}
		return ids;
	}
	
	private String getStagedSessionKey(Location location, String careSetting) {
		Integer userId = Context.getAuthenticatedUser() == null ? null : Context.getAuthenticatedUser().getUserId();
		return "phsurveillanceStagedPatients_" + (userId == null ? "anonymous" : userId) + "_" + location.getLocationId()
		        + "_" + careSetting;
	}
	
	private List<Provider> selectedProviders(String[] ids, ProviderService service) {
		List<Provider> result = new ArrayList<Provider>();
		Set<Integer> people = new LinkedHashSet<Integer>();
		if (ids != null)
			for (String value : ids)
				try {
					Provider provider = service.getProvider(Integer.valueOf(value));
					if (provider != null && !provider.isRetired() && provider.getPerson() != null
					        && people.add(provider.getPerson().getPersonId()))
						result.add(provider);
				}
				catch (NumberFormatException ignored) {}
		return result;
	}
	
	private void saveTeamMember(PatienthandoverService service, String batchUuid, org.openmrs.Person person, String role,
	        boolean signed) {
		if (person == null)
			return;
		org.openmrs.module.phsurveillance.domain.HandoverTeamMember member = new org.openmrs.module.phsurveillance.domain.HandoverTeamMember();
		Date now = new Date();
		member.setUuid(UUID.randomUUID().toString());
		member.setHandoverType("PATIENT");
		member.setTransactionKey(batchUuid);
		member.setPerson(person);
		member.setRole(role);
		member.setSigned(signed);
		member.setSignedBy(signed ? Context.getAuthenticatedUser() : null);
		member.setDateSigned(signed ? now : null);
		member.setCreator(Context.getAuthenticatedUser());
		member.setDateCreated(now);
		service.saveHandoverTeamMember(member);
	}
	
	private boolean isValidCareSetting(String careSetting) {
		return "OPD".equals(careSetting) || "IPD".equals(careSetting);
	}
	
	/**
	 * Destinations within the current hospital: every active service and sub-service below it, as a
	 * tree (each location followed by its children, by name). Children of a retired location are
	 * left out with it. Maps each location to its label, indented by depth.
	 */
	static Map<Location, String> destinationLocations(Location loginLocation) {
		Map<Location, String> destinations = new LinkedHashMap<Location, String>();
		if (loginLocation == null)
			return destinations;
		Location mainHospital = loginLocation;
		while (mainHospital.getParentLocation() != null)
			mainHospital = mainHospital.getParentLocation();
		addDestinations(mainHospital, 0, destinations, new java.util.HashSet<Integer>());
		if (destinations.isEmpty())
			destinations.put(loginLocation, loginLocation.getName());
		return destinations;
	}
	
	private static void addDestinations(Location parent, int depth, Map<Location, String> destinations, Set<Integer> seen) {
		if (parent.getLocationId() != null && !seen.add(parent.getLocationId()))
			return; // guards against a cycle in the location tree
		List<Location> children = new ArrayList<Location>(parent.getChildLocations(false));
		java.util.Collections.sort(children, new java.util.Comparator<Location>() {
			
			@Override
			public int compare(Location a, Location b) {
				return String.valueOf(a.getName()).compareToIgnoreCase(String.valueOf(b.getName()));
			}
		});
		StringBuilder indent = new StringBuilder();
		for (int i = 0; i < depth; i++)
			indent.append("    ");
		for (Location child : children) {
			if (child.isRetired())
				continue;
			destinations.put(child, depth == 0 ? child.getName() : indent + "↳ " + child.getName());
			addDestinations(child, depth + 1, destinations, seen);
		}
	}
	
	private boolean isValidPriority(String priority) {
		return "STABLE".equals(priority) || "URGENT".equals(priority) || "CRITICAL".equals(priority)
		        || "DIED".equals(priority) || "CURED".equals(priority) || "DEFAULTED".equals(priority)
		        || "TRANSFERRED".equals(priority);
	}
	
	private boolean isBlank(String value) {
		return value == null || value.trim().isEmpty();
	}
}

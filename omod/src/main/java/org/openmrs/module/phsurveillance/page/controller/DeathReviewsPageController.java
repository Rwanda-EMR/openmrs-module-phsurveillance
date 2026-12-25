package org.openmrs.module.phsurveillance.page.controller;

import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.HashSet;
import java.util.Set;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpSession;

import org.openmrs.Patient;
import org.openmrs.Person;
import org.openmrs.Provider;
import org.openmrs.User;
import org.openmrs.api.APIException;
import org.openmrs.api.context.Context;
import org.openmrs.module.phsurveillance.HandoverTeamSupport;
import org.openmrs.module.phsurveillance.PatienthandoverConfig;
import org.openmrs.module.phsurveillance.api.PatienthandoverService;
import org.openmrs.module.phsurveillance.deathreview.DeathAuditForm;
import org.openmrs.module.phsurveillance.deathreview.DeathReviewRules;
import org.openmrs.module.phsurveillance.deathreview.Participant;
import org.openmrs.module.phsurveillance.domain.DeathReview;
import org.openmrs.module.phsurveillance.domain.HandoverTeamMember;
import org.openmrs.ui.framework.page.PageModel;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * Death Review home, for child (under 5) or maternal deaths (type=MATERNAL): the deaths of a period
 * with the stage of their review, the reviews waiting for the logged-in user's signature, and
 * starting a review with its committee (EMR users and people without an EMR account).
 */
public class DeathReviewsPageController {
	
	static final String TAB_TODO = "todo", TAB_OPEN = "open", TAB_MINE = "mine", TAB_DONE = "done";
	
	public void get(PageModel model, @RequestParam(value = "tab", required = false) String tab,
	        @RequestParam(value = "type", required = false) String typeParam,
	        @RequestParam(value = "from", required = false) String fromText,
	        @RequestParam(value = "to", required = false) String toText,
	        @RequestParam(value = "start", required = false) String startRef,
	        @RequestParam(value = "q", required = false) String query, HttpSession session) {
		Context.requirePrivilege(PatienthandoverConfig.PRIVILEGE_DEATH_REVIEW);
		String type = DeathReviewSupport.type(typeParam);
		boolean maternal = DeathReview.TYPE_MATERNAL.equals(type);
		SimpleDateFormat iso = new SimpleDateFormat("yyyy-MM-dd");
		Date to = parse(toText, iso);
		if (to == null)
			to = startOfDay(new Date());
		Date from = parse(fromText, iso);
		if (from == null) {
			Calendar c = Calendar.getInstance();
			c.setTime(to);
			c.add(Calendar.MONTH, -3);
			from = c.getTime();
		}
		if (from.after(to)) {
			Date swap = from;
			from = to;
			to = swap;
		}
		Date toExclusive = new Date(to.getTime() + 24L * 3600 * 1000);
		
		Date now = new Date();
		List<DeathReviewSupport.Death> deaths = DeathReviewSupport.deaths(from, toExclusive, type);
		List<DeathReviewSupport.Death> todo = new ArrayList<DeathReviewSupport.Death>();
		List<DeathReviewSupport.Death> open = new ArrayList<DeathReviewSupport.Death>();
		List<DeathReviewSupport.Death> done = new ArrayList<DeathReviewSupport.Death>();
		for (DeathReviewSupport.Death d : deaths)
			(d.review == null ? todo : d.review.isClosed() ? done : open).add(d);
		List<DeathReviewSupport.Death> mine = new ArrayList<DeathReviewSupport.Death>();
		User user = Context.getAuthenticatedUser();
		for (DeathReview r : Context.getService(PatienthandoverService.class).getDeathReviewsAwaitingSignature(
		    user == null ? null : user.getPerson()))
			if (type.equals(r.getReviewType()))
				mine.add(DeathReviewSupport.fromReview(r, now));
		
		if (tab == null || !java.util.Arrays.asList(TAB_TODO, TAB_OPEN, TAB_MINE, TAB_DONE).contains(tab))
			tab = !mine.isEmpty() ? TAB_MINE : !todo.isEmpty() ? TAB_TODO : TAB_OPEN;
		List<DeathReviewSupport.Death> rows = TAB_TODO.equals(tab) ? todo : TAB_OPEN.equals(tab) ? open : TAB_MINE
		        .equals(tab) ? mine : done;
		
		// The patient to start a review for: id, or uuid (the link of the patient dashboard).
		Patient startPatient = MaternalDeathNotificationPageController.patient(startRef);
		Integer startPatientId = startPatient == null ? null : startPatient.getPatientId();
		DeathReviewSupport.Death starting = null;
		model.addAttribute("existingUuid", null);
		if (startPatientId != null) {
			for (DeathReviewSupport.Death d : todo)
				if (d.patient.getPatientId().equals(startPatientId))
					starting = d;
			Patient patient = starting == null ? Context.getPatientService().getPatient(startPatientId) : null;
			if (patient != null) {
				DeathReview active = Context.getService(PatienthandoverService.class).getActiveDeathReview(patient, type);
				if (active != null) {
					model.addAttribute("existingUuid", active.getUuid());
				} else {
					// A child found by the search: the death date may not be in the EMR yet.
					starting = new DeathReviewSupport.Death();
					starting.patient = patient;
					starting.deathDate = deathDate(patient, type);
					if (starting.deathDate != null) {
						starting.ageText = DeathReviewSupport.ageText(patient, starting.deathDate, type);
						starting.ward = DeathReviewSupport.ward(patient, starting.deathDate);
						starting.reviewDue = DeathReviewRules.reviewDue(starting.deathDate, DeathReviewSupport.reviewDays());
						starting.overdue = now.after(starting.reviewDue);
					}
				}
			}
		}
		
		List<Patient> found = new ArrayList<Patient>();
		if (query != null && query.trim().length() >= 2) {
			for (Patient p : Context.getPatientService().getPatients(query.trim(), 0, 25))
				if (!Boolean.TRUE.equals(p.getVoided()) && (!maternal || !"M".equals(p.getGender())))
					found.add(p);
		}
		
		model.addAttribute("type", type);
		model.addAttribute("maternal", maternal);
		model.addAttribute("title", DeathReviewSupport.title(type));
		model.addAttribute("formTitle", DeathReviewSupport.formTitle(type));
		List<String> formSections = new ArrayList<String>();
		DeathAuditForm reviewForm = DeathReviewSupport.form(type);
		for (DeathAuditForm.Section sec : reviewForm.getSections())
			formSections.add(sec.title);
		model.addAttribute("formSections", formSections);
		model.addAttribute("formQuestions", reviewForm.questions().size());
		model.addAttribute("externals", DeathReviewSupport.externalPeople());
		model.addAttribute("tab", tab);
		model.addAttribute("rows", rows);
		model.addAttribute("counts", new int[] { todo.size(), open.size(), mine.size(), done.size() });
		model.addAttribute("from", iso.format(from));
		model.addAttribute("to", iso.format(to));
		model.addAttribute("query", query == null ? "" : query.trim());
		model.addAttribute("found", found);
		model.addAttribute("today", iso.format(now));
		model.addAttribute("starting", starting);
		model.addAttribute("providers", activeProviders());
		model.addAttribute("now", now);
		model.addAttribute("minAgeDays", DeathReviewSupport.intSetting(DeathReviewSupport.GP_MIN_AGE_DAYS, 8));
		model.addAttribute("reviewDays", DeathReviewSupport.intSetting(DeathReviewSupport.GP_REVIEW_DAYS, 7));
		model.addAttribute("message", take(session, "deathReviewMessage"));
		model.addAttribute("error", take(session, "deathReviewError"));
	}
	
	/** Starts the review of a death with its committee. */
	public String post(@RequestParam("patientId") Integer patientId,
	        @RequestParam(value = "type", required = false) String typeParam,
	        @RequestParam(value = "meetingDate", required = false) String meetingDate, HttpServletRequest request,
	        HttpSession session) {
		Context.requirePrivilege(PatienthandoverConfig.PRIVILEGE_DEATH_REVIEW);
		String type = DeathReviewSupport.type(typeParam);
		boolean maternal = DeathReview.TYPE_MATERNAL.equals(type);
		String list = "redirect:phsurveillance/deathReviews.page?type=" + type;
		String back = list + "&tab=todo&start=" + patientId;
		Patient patient = Context.getPatientService().getPatient(patientId);
		if (patient == null) {
			session.setAttribute("deathReviewError", "This patient was not found.");
			return list;
		}
		if (maternal && "M".equals(patient.getGender())) {
			session.setAttribute("deathReviewError", "This patient is a man: a maternal death review is for women.");
			return list;
		}
		Date death = deathDate(patient, type);
		if (death == null)
			death = parseDateTime(request.getParameter("deathDate"));
		if (death == null) {
			session.setAttribute("deathReviewError", "Enter the date of death.");
			return back;
		}
		if (death.after(new Date())) {
			session.setAttribute("deathReviewError", "The date of death cannot be in the future.");
			return back;
		}
		if (patient.getBirthdate() != null && death.before(patient.getBirthdate())) {
			session.setAttribute("deathReviewError", "The date of death is before the birth date.");
			return back;
		}
		if (!maternal && patient.getBirthdate() != null && !DeathReviewRules.underFive(patient.getBirthdate(), death, 0)) {
			session.setAttribute("deathReviewError", "This child was 5 years old or more at death; the Under 5 Death "
			        + "Review Form is for children under 5.");
			return back;
		}
		List<Participant> chairs = DeathReviewSupport.participants(request, "c");
		List<Participant> members = DeathReviewSupport.participants(request, "m");
		if (chairs.isEmpty()) {
			session.setAttribute("deathReviewError", "Choose the chair of the review committee.");
			return back;
		}
		if (members.isEmpty()) {
			session.setAttribute("deathReviewError", "Add at least one committee member besides the chair.");
			return back;
		}
		DeathReview existing = Context.getService(PatienthandoverService.class).getActiveDeathReview(patient, type);
		if (existing != null) {
			session.setAttribute("deathReviewError", "This " + DeathReviewSupport.deceasedWord(type)
			        + " already has a death review.");
			return "redirect:phsurveillance/deathReview.page?uuid=" + existing.getUuid();
		}
		DeathReview review = new DeathReview();
		review.setUuid(UUID.randomUUID().toString());
		review.setReviewType(type);
		review.setPatient(patient);
		review.setLocation(Context.getUserContext().getLocation());
		review.setDeathDate(death);
		review.setMeetingDate(parseDateTime(meetingDate));
		review.setStatus(DeathReview.STATUS_OPEN);
		review.setCreator(Context.getAuthenticatedUser());
		review.setDateCreated(new Date());
		PatienthandoverService service = Context.getService(PatienthandoverService.class);
		try {
			service.startDeathReview(review, chairs.get(0), members);
		}
		catch (APIException e) {
			session.setAttribute("deathReviewError", e.getMessage());
			return back;
		}
		int outside = 0;
		for (Participant p : members)
			if (p.external)
				outside++;
		if (chairs.get(0).external)
			outside++;
		PatientHandoverAuditSupport.record(service, "DEATH_REVIEW_STARTED", review.getUuid(), null, null, true,
		    DeathReviewSupport.title(type) + " started for patient " + DeathReviewSupport.identifier(patient) + " with "
		            + (members.size() + 1) + " committee members (" + outside + " without an EMR account).");
		session.setAttribute(
		    "deathReviewMessage",
		    "The review was started. Fill the "
		            + DeathReviewSupport.formTitle(type)
		            + ", then the committee signs: EMR users with their own login, the others with the signing link sent to them.");
		return "redirect:phsurveillance/deathReviewForm.page?uuid=" + review.getUuid();
	}
	
	/**
	 * Death date of the patient: recorded on the person, else the latest child death notification;
	 * null when neither is in the EMR (the person starting the review then enters it).
	 */
	static Date deathDate(Patient patient) {
		return deathDate(patient, DeathReview.TYPE_CHILD);
	}
	
	/** Death date by review type: a maternal death also from the maternal death notification. */
	static Date deathDate(Patient patient, String type) {
		if (patient.getDead() != null && patient.getDead() && patient.getDeathDate() != null)
			return patient.getDeathDate();
		if (DeathReview.TYPE_MATERNAL.equals(type)) {
			org.openmrs.module.phsurveillance.domain.DeathNotification n = Context.getService(PatienthandoverService.class)
			        .getActiveDeathNotification(patient,
			            org.openmrs.module.phsurveillance.domain.DeathNotification.TYPE_MATERNAL);
			return n == null ? null : n.getDeathDate();
		}
		List<String> notification = DeathReviewSupport.notificationTypeUuids();
		if (notification.isEmpty())
			return null;
		Date to = new Date(System.currentTimeMillis() + 24L * 3600 * 1000);
		Date from = new Date(to.getTime() - 6L * 366 * 24 * 3600 * 1000); // a child under 5 died within 6 years
		for (Object[] row : Context.getService(PatienthandoverService.class).findChildDeaths(from, to, notification, null))
			if (patient.getPatientId().equals(((Number) row[0]).intValue()))
				return row[1] != null ? (Date) row[1] : (Date) row[4];
		return null;
	}
	
	/**
	 * EMR accounts for the committee pickers, as maps (name, identifier = login, providerId = user
	 * id; the key keeps the pages' field names). A seat is always the account's own person, so the
	 * member signs with that account.
	 */
	static List<Map<String, Object>> activeProviders() {
		List<Map<String, Object>> out = new ArrayList<Map<String, Object>>();
		Set<Integer> seen = new HashSet<Integer>();
		for (Object[] row : Context.getService(PatienthandoverService.class).getDeathReviewCommitteeAccounts()) {
			Integer userId = ((Number) row[0]).intValue();
			if (!seen.add(userId))
				continue;
			StringBuilder name = new StringBuilder();
			for (int k = 3; k <= 5; k++)
				if (row[k] != null && !row[k].toString().trim().isEmpty())
					name.append(name.length() == 0 ? "" : " ").append(row[k].toString().trim());
			Map<String, Object> m = new HashMap<String, Object>();
			m.put("providerId", userId);
			m.put("identifier", row[1]);
			m.put("name", name.length() == 0 ? String.valueOf(row[1]) : name.toString());
			out.add(m);
		}
		return out;
	}
	
	/** The person of the chosen EMR account (by user id), or null. */
	static Person person(Integer userId) {
		return userId == null ? null : Context.getService(PatienthandoverService.class).getDeathReviewAccountPerson(userId);
	}
	
	static Integer parseInt(String text) {
		try {
			return text == null || text.trim().isEmpty() ? null : Integer.valueOf(text.trim());
		}
		catch (NumberFormatException e) {
			return null;
		}
	}
	
	static Date parseDateTime(String text) {
		if (text == null || text.trim().isEmpty())
			return null;
		try {
			return new SimpleDateFormat("yyyy-MM-dd'T'HH:mm").parse(text.trim());
		}
		catch (ParseException e) {
			return parse(text, new SimpleDateFormat("yyyy-MM-dd"));
		}
	}
	
	private static Date parse(String text, SimpleDateFormat format) {
		if (text == null || text.trim().isEmpty())
			return null;
		try {
			format.setLenient(false);
			return format.parse(text.trim());
		}
		catch (ParseException e) {
			return null;
		}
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
	
	static Object take(HttpSession session, String key) {
		Object value = session.getAttribute(key);
		session.removeAttribute(key);
		return value;
	}
}

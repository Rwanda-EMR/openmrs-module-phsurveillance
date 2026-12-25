package org.openmrs.module.phsurveillance.page.controller;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Set;
import java.util.List;
import java.util.Map;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpSession;

import org.openmrs.Person;
import org.openmrs.api.APIException;
import org.openmrs.api.context.Context;
import org.openmrs.module.phsurveillance.HandoverTeamSupport;
import org.openmrs.module.phsurveillance.PatienthandoverConfig;
import org.openmrs.module.phsurveillance.api.PatienthandoverService;
import org.openmrs.module.phsurveillance.deathreview.DeathAuditForm;
import org.openmrs.module.phsurveillance.deathreview.DeathReviewRules;
import org.openmrs.module.phsurveillance.domain.DeathReview;
import org.openmrs.module.phsurveillance.domain.HandoverTeamMember;
import org.openmrs.ui.framework.page.PageModel;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * The review form of one death review, filled in the module: the Under 5 Death Review Form (Child
 * Death Audit Tool, MCCH 2020) or the Maternal Death Review Form (MPCDSR Annex 9). It can be saved
 * incomplete (draft) any time while the review is open; members can sign only once every required
 * question is answered.
 */
public class DeathReviewFormPageController {
	
	/** Prefix of the answer fields in the page, so they never clash with other parameters. */
	static final String FIELD = "a_";
	
	public String get(PageModel model, @RequestParam("uuid") String uuid,
	        @RequestParam(value = "sec", required = false) String sec, HttpSession session) {
		uuid = DeathReviewSupport.oneUuid(uuid);
		Context.requirePrivilege(PatienthandoverConfig.PRIVILEGE_DEATH_REVIEW);
		DeathReview review = Context.getService(PatienthandoverService.class).getDeathReviewByUuid(uuid);
		if (review == null || Boolean.TRUE.equals(review.getVoided()) || review.isClosed()) {
			if (review != null)
				session.setAttribute("deathReviewError", review.isClosed() ? "This review is completed; its form can no "
				        + "longer change." : "This review was voided.");
			return review == null ? "redirect:phsurveillance/deathReviews.page"
			        : "redirect:phsurveillance/deathReview.page?uuid=" + uuid;
		}
		DeathAuditForm form = DeathReviewSupport.form(review);
		@SuppressWarnings("unchecked")
		Map<String, String> returned = (Map<String, String>) DeathReviewsPageController.take(session,
		    "deathReviewFormValues");
		model.addAttribute("review", review);
		model.addAttribute("type", review.getReviewType());
		model.addAttribute("title", DeathReviewSupport.title(review.getReviewType()));
		model.addAttribute("formTitle", DeathReviewSupport.formTitle(review.getReviewType()));
		model.addAttribute("patient", review.getPatient());
		model.addAttribute("identifier", DeathReviewSupport.identifier(review.getPatient()));
		model.addAttribute("ageText",
		    DeathReviewSupport.ageText(review.getPatient(), review.getDeathDate(), review.getReviewType()));
		model.addAttribute("form", form);
		model.addAttribute("startSec", section(form, sec));
		Map<String, String> values = returned != null ? returned : DeathReviewSupport.prefill(review);
		model.addAttribute("values", values);
		// Required questions are marked once the form was saved, not on a blank first visit.
		model.addAttribute("missing",
		    review.getAnswers().isEmpty() ? new ArrayList<DeathAuditForm.Question>() : form.missing(review.getAnswers()));
		model.addAttribute("today", new SimpleDateFormat("yyyy-MM-dd").format(new Date()));
		model.addAttribute(
		    "meetingDate",
		    review.getMeetingDate() == null ? ""
		            : new SimpleDateFormat("yyyy-MM-dd'T'HH:mm").format(review.getMeetingDate()));
		List<HandoverTeamMember> team = DeathReviewSupport.team(review);
		model.addAttribute("chair", DeathReviewRules.chair(team));
		model.addAttribute("members", DeathReviewRules.members(team, DeathReviewRules.ROLE_MEMBER));
		model.addAttribute("providers", DeathReviewsPageController.activeProviders());
		// Tick-all answers as lists and table answers as rows, for the template.
		Map<String, List<String>> multiValues = new HashMap<String, List<String>>();
		Map<String, List<List<String>>> rowValues = new HashMap<String, List<List<String>>>();
		for (DeathAuditForm.Question q : form.questions()) {
			if (DeathAuditForm.MULTI.equals(q.type))
				multiValues.put(q.key, DeathAuditForm.split(values.get(q.key)));
			else if (DeathAuditForm.ROWS.equals(q.type))
				rowValues.put(q.key, DeathAuditForm.rows(values.get(q.key)));
		}
		model.addAttribute("multiValues", multiValues);
		model.addAttribute("rowValues", rowValues);
		model.addAttribute("externals", DeathReviewSupport.externalPeople());
		model.addAttribute("details", DeathReviewSupport.details(review));
		model.addAttribute("message", DeathReviewsPageController.take(session, "deathReviewMessage"));
		model.addAttribute("error", DeathReviewsPageController.take(session, "deathReviewError"));
		return null;
	}
	
	public String post(@RequestParam("uuid") String uuid, @RequestParam(value = "next", required = false) String next,
	        HttpServletRequest request, HttpSession session) {
		uuid = DeathReviewSupport.oneUuid(uuid);
		Context.requirePrivilege(PatienthandoverConfig.PRIVILEGE_DEATH_REVIEW);
		PatienthandoverService service = Context.getService(PatienthandoverService.class);
		DeathReview review = service.getDeathReviewByUuid(uuid);
		String sec = section(DeathReviewSupport.form(review), request.getParameter("sec"));
		String formPage = "redirect:phsurveillance/deathReviewForm.page?uuid=" + uuid + (sec == null ? "" : "&sec=" + sec);
		String reviewPage = "redirect:phsurveillance/deathReview.page?uuid=" + uuid;
		if (review == null || Boolean.TRUE.equals(review.getVoided()) || review.isClosed()) {
			session.setAttribute("deathReviewError", review == null ? "This review was not found; nothing was saved."
			        : "This review is completed or voided; its form can no longer change.");
			return review == null ? "redirect:phsurveillance/deathReviews.page" : reviewPage;
		}
		DeathAuditForm form = DeathReviewSupport.form(review);
		Map<String, String> submitted = submitted(form, request);
		List<String> problems = new ArrayList<String>();
		Map<String, String> answers = form.clean(submitted, problems, endOfToday());
		if (!problems.isEmpty()) {
			// Nothing is saved: the page comes back with what was typed and the problems.
			session.setAttribute("deathReviewFormValues", submitted);
			session.setAttribute("deathReviewError", "Please correct: " + join(problems));
			return formPage;
		}
		int added = 0;
		try {
			boolean reviewChanged = false;
			Date meeting = DeathReviewsPageController.parseDateTime(request.getParameter("meetingDate"));
			if (meeting != null && meeting.after(new Date())) {
				session.setAttribute("deathReviewFormValues", submitted);
				session.setAttribute("deathReviewError", "The date of audit cannot be in the future.");
				return formPage;
			}
			if (meeting == null ? review.getMeetingDate() != null : !meeting.equals(review.getMeetingDate())) {
				review.setMeetingDate(meeting);
				reviewChanged = true;
			}
			// The date (and time) of death of the form is the review's (its deadlines follow it).
			Date death = DeathAuditForm.parseDate(answers.get(DeathAuditForm.DATE_OF_DEATH));
			String time = answers.get(DeathAuditForm.M_TIME_OF_DEATH);
			if (death != null && review.isMaternal() && time != null && time.matches("\\d{2}:\\d{2}"))
				death = new Date(death.getTime()
				        + (Integer.parseInt(time.substring(0, 2)) * 60L + Integer.parseInt(time.substring(3))) * 60000L);
			if (death != null
			        && (review.isMaternal() ? !death.equals(review.getDeathDate()) : !sameDay(death, review.getDeathDate()))) {
				review.setDeathDate(death);
				reviewChanged = true;
			}
			if (reviewChanged) {
				review.setChangedBy(Context.getAuthenticatedUser());
				review.setDateChanged(new Date());
				service.saveDeathReview(review, null);
			}
			added = service.addDeathReviewParticipants(review, DeathReviewSupport.participants(request, "m"),
			    DeathReviewRules.ROLE_MEMBER).size();
			boolean changed = service.saveDeathReviewForm(review, answers);
			if (changed)
				PatientHandoverAuditSupport.record(
				    service,
				    "DEATH_REVIEW_FORM",
				    review.getUuid(),
				    null,
				    null,
				    true,
				    DeathReviewSupport.formTitle(review.getReviewType()) + " of "
				            + DeathReviewSupport.identifier(review.getPatient()) + " saved (" + answers.size() + " answers"
				            + (form.complete(answers) ? ", complete" : ", incomplete") + ").");
		}
		catch (APIException e) {
			session.setAttribute("deathReviewFormValues", submitted);
			session.setAttribute("deathReviewError", e.getMessage());
			return formPage;
		}
		List<DeathAuditForm.Question> missing = form.missing(answers);
		String addedText = added > 0 ? " " + added + " participant" + (added == 1 ? " was" : "s were") + " added." : "";
		if (missing.isEmpty())
			session.setAttribute("deathReviewMessage", "The form was saved and is complete. The committee can now sign."
			        + addedText);
		else
			session.setAttribute("deathReviewMessage", "The form was saved as a draft. Still required before signing: "
			        + titles(missing) + "." + addedText);
		return "stay".equals(next) ? formPage : reviewPage;
	}
	
	/**
	 * The answers sent by the page: one field per question (a_key); tick-all questions send one
	 * value per ticked option; tables send one field per cell (a_key_r{row}_c{column}).
	 */
	static Map<String, String> submitted(DeathAuditForm form, HttpServletRequest request) {
		Map<String, String> submitted = new HashMap<String, String>();
		for (DeathAuditForm.Question q : form.questions()) {
			if (DeathAuditForm.MULTI.equals(q.type)) {
				String[] values = request.getParameterValues(FIELD + q.key);
				StringBuilder b = new StringBuilder();
				if (values != null)
					for (String v : values)
						if (v != null && !v.trim().isEmpty())
							b.append(b.length() == 0 ? "" : DeathAuditForm.MULTI_SEPARATOR).append(v.trim());
				submitted.put(q.key, b.toString());
			} else if (DeathAuditForm.ROWS.equals(q.type)) {
				List<List<String>> rows = new ArrayList<List<String>>();
				for (int r = 0; r < q.maxRows; r++) {
					List<String> row = new ArrayList<String>();
					for (int c = 0; c < q.columns.size(); c++) {
						String v = request.getParameter(FIELD + q.key + "_r" + r + "_c" + c);
						row.add(v == null ? "" : v);
					}
					rows.add(row);
				}
				submitted.put(q.key, DeathAuditForm.joinRows(rows));
			} else
				submitted.put(q.key, request.getParameter(FIELD + q.key));
		}
		return submitted;
	}
	
	/** A section code of the form, or null when the value is not one. */
	static String section(DeathAuditForm form, String code) {
		if (code == null)
			return null;
		for (DeathAuditForm.Section s : form.getSections())
			if (s.code.equals(code.trim()))
				return s.code;
		return null;
	}
	
	private static Date endOfToday() {
		Calendar c = Calendar.getInstance();
		c.set(Calendar.HOUR_OF_DAY, 23);
		c.set(Calendar.MINUTE, 59);
		c.set(Calendar.SECOND, 59);
		return c.getTime();
	}
	
	private static boolean sameDay(Date a, Date b) {
		if (a == null || b == null)
			return false;
		SimpleDateFormat f = new SimpleDateFormat("yyyyMMdd");
		return f.format(a).equals(f.format(b));
	}
	
	private static String titles(List<DeathAuditForm.Question> questions) {
		List<String> out = new ArrayList<String>();
		for (DeathAuditForm.Question q : questions)
			out.add(q.number == null ? q.label : "Q" + q.number);
		return join(out);
	}
	
	private static String join(List<String> values) {
		StringBuilder out = new StringBuilder();
		for (String v : values)
			out.append(out.length() == 0 ? "" : "; ").append(v);
		return out.toString();
	}
}

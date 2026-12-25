package org.openmrs.module.phsurveillance.page.controller;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpSession;

import org.openmrs.Location;
import org.openmrs.Patient;
import org.openmrs.api.APIException;
import org.openmrs.api.context.Context;
import org.openmrs.module.phsurveillance.PatienthandoverConfig;
import org.openmrs.module.phsurveillance.api.PatienthandoverService;
import org.openmrs.module.phsurveillance.deathreview.DeathAuditForm;
import org.openmrs.module.phsurveillance.domain.DeathNotification;
import org.openmrs.module.phsurveillance.domain.DeathReview;
import org.openmrs.module.phsurveillance.web.controller.DeathNotificationMailer;
import org.openmrs.module.phsurveillance.web.controller.MaternalDeathNotificationPdf;
import org.openmrs.ui.framework.page.PageModel;
import org.openmrs.module.appui.UiSessionContext;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * Maternal death notification (MPCDSR Annex 3): filled from the EMR, checked and completed by the
 * doctor or head of health centre, signed with a drawn signature, then e-mailed as a PDF to the
 * national address (setting phsurveillance.maternalDeath.notificationEmail). It can be saved as a
 * draft; once sent it no longer changes (it can be e-mailed again, or voided by an administrator).
 */
public class MaternalDeathNotificationPageController {
	
	static final String FIELD = "a_";
	
	public void get(PageModel model, @RequestParam(value = "patientId", required = false) String patientRef,
	        @RequestParam(value = "uuid", required = false) String uuid, HttpSession session, UiSessionContext emrSession) {
		Context.requirePrivilege(PatienthandoverConfig.PRIVILEGE_DEATH_REVIEW);
		PatienthandoverService service = Context.getService(PatienthandoverService.class);
		DeathNotification n = uuid == null ? null : service.getDeathNotificationByUuid(DeathReviewSupport.oneUuid(uuid));
		Patient patient = n != null ? n.getPatient() : patient(patientRef);
		if (n == null && patient != null)
			n = service.getActiveDeathNotification(patient, DeathNotification.TYPE_MATERNAL);
		DeathAuditForm form = DeathAuditForm.maternalNotification();
		@SuppressWarnings("unchecked")
		Map<String, String> submitted = (Map<String, String>) DeathReviewsPageController.take(session, "notificationValues");
		Location location = n != null && n.getLocation() != null ? n.getLocation() : emrSession == null ? null : emrSession
		        .getSessionLocation();
		Map<String, String> values = patient == null ? new HashMap<String, String>() : DeathReviewSupport
		        .prefillNotification(patient, n == null ? null : n.getAnswers(), location);
		if (submitted != null)
			values.putAll(submitted);
		DeathReview review = patient == null ? null : service.getActiveDeathReview(patient, DeathReview.TYPE_MATERNAL);
		
		model.addAttribute("patient", patient);
		model.addAttribute("notification", n);
		model.addAttribute("form", form);
		model.addAttribute("values", values);
		model.addAttribute("missing", n == null || n.getAnswers().isEmpty() ? new ArrayList<DeathAuditForm.Question>()
		        : form.missing(n.getAnswers()));
		model.addAttribute("review", review);
		model.addAttribute("identifier", patient == null ? null : DeathReviewSupport.identifier(patient));
		model.addAttribute("today", new SimpleDateFormat("yyyy-MM-dd").format(new Date()));
		model.addAttribute("emailTo", DeathReviewSupport.notificationEmail());
		model.addAttribute("emailCc", DeathReviewSupport.notificationEmailCc());
		model.addAttribute("mailReady", mailReady());
		model.addAttribute(
		    "canVoid",
		    n != null && !Boolean.TRUE.equals(n.getVoided())
		            && Context.hasPrivilege(PatienthandoverConfig.PRIVILEGE_ADMINISTER));
		model.addAttribute("isMan", patient != null && "M".equals(patient.getGender()));
		model.addAttribute("message", DeathReviewsPageController.take(session, "deathReviewMessage"));
		model.addAttribute("error", DeathReviewsPageController.take(session, "deathReviewError"));
		model.addAttribute("pdfUrl", n == null || n.getId() == null ? null
		        : "/module/phsurveillance/maternalDeathNotificationPdf.form?uuid=" + n.getUuid());
	}
	
	public String post(@RequestParam(value = "patientId", required = false) String patientRef,
	        @RequestParam("action") String action, HttpServletRequest request, HttpSession session,
	        UiSessionContext emrSession) {
		Context.requirePrivilege(PatienthandoverConfig.PRIVILEGE_DEATH_REVIEW);
		PatienthandoverService service = Context.getService(PatienthandoverService.class);
		Patient patient = patient(patientRef);
		if (patient == null) {
			session.setAttribute("deathReviewError", "This patient was not found.");
			return "redirect:phsurveillance/deathReviews.page?type=MATERNAL";
		}
		String back = "redirect:phsurveillance/maternalDeathNotification.page?patientId=" + patient.getUuid();
		DeathNotification n = service.getActiveDeathNotification(patient, DeathNotification.TYPE_MATERNAL);
		try {
			if ("resend".equals(action)) {
				if (n == null || !n.isNotified())
					throw new APIException("Sign and send the notification first.");
				email(n, service, session);
				return back;
			}
			if ("void".equals(action)) {
				service.voidDeathNotification(n, request.getParameter("reason"));
				PatientHandoverAuditSupport.record(
				    service,
				    "DEATH_NOTIFICATION_VOIDED",
				    n.getUuid(),
				    null,
				    null,
				    true,
				    "Maternal death notification of " + DeathReviewSupport.identifier(patient) + " voided: "
				            + request.getParameter("reason"));
				session.setAttribute("deathReviewMessage", "The notification was voided. A new one can be made.");
				return back;
			}
			if ("M".equals(patient.getGender()))
				throw new APIException("This patient is a man: a maternal death notification is for women.");
			DeathAuditForm form = DeathAuditForm.maternalNotification();
			Map<String, String> submitted = new HashMap<String, String>();
			for (DeathAuditForm.Question q : form.questions())
				submitted.put(q.key, request.getParameter(FIELD + q.key));
			List<String> problems = new ArrayList<String>();
			Map<String, String> answers = form.clean(submitted, problems, endOfToday());
			if (!problems.isEmpty()) {
				session.setAttribute("notificationValues", submitted);
				session.setAttribute("deathReviewError", "Not saved: " + join(problems));
				return back;
			}
			if (n == null) {
				n = new DeathNotification();
				n.setNotificationType(DeathNotification.TYPE_MATERNAL);
				n.setPatient(patient);
				n.setStatus(DeathNotification.STATUS_DRAFT);
				Location location = emrSession == null ? null : emrSession.getSessionLocation();
				n.setLocation(location);
			}
			if ("send".equals(action)) {
				if (!form.complete(answers)) {
					session.setAttribute("notificationValues", submitted);
					List<String> labels = new ArrayList<String>();
					for (DeathAuditForm.Question q : form.missing(answers))
						labels.add(q.label);
					throw new APIException("Answer every required question before signing: " + join(labels) + ".");
				}
				String signature = request.getParameter("signature");
				try {
					service.signDeathNotification(n, answers, signature);
				}
				catch (APIException e) {
					session.setAttribute("notificationValues", submitted);
					throw e;
				}
				PatientHandoverAuditSupport.record(service, "DEATH_NOTIFIED", n.getUuid(), null, null, true,
				    "Maternal death of " + DeathReviewSupport.identifier(patient) + " notified and signed.");
				email(n, service, session);
				return back;
			}
			service.saveDeathNotificationDraft(n, answers);
			session.setAttribute("deathReviewMessage", "Draft saved. Sign and send it within 24 hours of the death.");
		}
		catch (APIException e) {
			session.setAttribute("deathReviewError", e.getMessage());
		}
		return back;
	}
	
	/** E-mails the signed notification (PDF attached) and records the result on it. */
	private static void email(DeathNotification n, PatienthandoverService service, HttpSession session) {
		String to = DeathReviewSupport.notificationEmail(), cc = DeathReviewSupport.notificationEmailCc();
		String error = null;
		Context.addProxyPrivilege("Get Global Properties");
		Context.addProxyPrivilege("View Global Properties");
		try {
			byte[] pdf = MaternalDeathNotificationPdf.build(n);
			Map<String, String> a = n.getAnswers();
			String facility = DeathReviewSupport.facilityName(n.getLocation());
			String when = n.getDeathDate() == null ? "-" : new SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.ENGLISH).format(n
			        .getDeathDate());
			String subject = "Maternal death notification - " + (facility == null ? "" : facility + " - ") + when;
			StringBuilder text = new StringBuilder();
			text.append("Notification of a maternal death in a health facility (MPCDSR Annex 3).\n\n");
			text.append("Health facility: ").append(a.get(DeathAuditForm.N_PLACE_NAME)).append('\n');
			text.append("Deceased: ").append(a.get(DeathAuditForm.N_NAME)).append(", ").append(a.get(DeathAuditForm.N_AGE))
			        .append(" years\n");
			text.append("Date and time of death: ").append(when).append('\n');
			text.append("Period: ").append(a.get(DeathAuditForm.N_PERIOD)).append('\n');
			text.append("Probable cause of death: ").append(a.get(DeathAuditForm.N_CAUSE)).append('\n');
			text.append("Notified by: ").append(a.get(DeathAuditForm.N_NOTIFIER)).append(" (")
			        .append(a.get("notifier_function")).append(")\n");
			text.append("Surveillance officer phone: ").append(a.get(DeathAuditForm.N_PHONE)).append("\n\n");
			text.append("The signed form is attached (PDF). Sent from the EMR.");
			DeathNotificationMailer.send(to, cc, subject, text.toString(), MaternalDeathNotificationPdf.fileName(n), pdf);
		}
		catch (Exception e) {
			error = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
			Throwable cause = e.getCause();
			if (cause != null && cause.getMessage() != null && !error.contains(cause.getMessage()))
				error += " (" + cause.getMessage() + ")";
			try {
				error += " [mail server " + DeathNotificationMailer.describe() + "]";
			}
			catch (Exception ignored) {
				// the reason above is enough
			}
		}
		finally {
			Context.removeProxyPrivilege("Get Global Properties");
			Context.removeProxyPrivilege("View Global Properties");
		}
		service.recordDeathNotificationEmail(n, to + (cc == null ? "" : "; cc " + cc), error == null ? new Date() : null,
		    error);
		PatientHandoverAuditSupport.record(service, error == null ? "DEATH_NOTIFICATION_EMAIL"
		        : "DEATH_NOTIFICATION_EMAIL_FAILED", n.getUuid(), null, null, error == null,
		    error == null ? "Maternal death notification e-mailed to " + to : "E-mail to " + to + " failed: " + error);
		if (error == null)
			session.setAttribute("deathReviewMessage", "The notification was signed and e-mailed to " + to
			        + (cc == null ? "" : " (copy " + cc + ")") + ". Start the maternal death review within 7 days.");
		else
			session.setAttribute("deathReviewError", "The notification is signed and saved, but the e-mail to " + to
			        + " was not sent: " + error + ". Download the PDF and send it, or press Send the e-mail again.");
	}
	
	private static boolean mailReady() {
		Context.addProxyPrivilege("Get Global Properties");
		Context.addProxyPrivilege("View Global Properties");
		try {
			return DeathNotificationMailer.configured();
		}
		finally {
			Context.removeProxyPrivilege("Get Global Properties");
			Context.removeProxyPrivilege("View Global Properties");
		}
	}
	
	/** A patient by uuid or id. */
	static Patient patient(String ref) {
		if (ref == null || ref.trim().isEmpty())
			return null;
		String v = DeathReviewSupport.oneUuid(ref.trim());
		Patient p = Context.getPatientService().getPatientByUuid(v);
		if (p == null && v.matches("\\d{1,10}"))
			p = Context.getPatientService().getPatient(Integer.valueOf(v));
		return p == null || Boolean.TRUE.equals(p.getVoided()) ? null : p;
	}
	
	private static Date endOfToday() {
		java.util.Calendar c = java.util.Calendar.getInstance();
		c.set(java.util.Calendar.HOUR_OF_DAY, 23);
		c.set(java.util.Calendar.MINUTE, 59);
		c.set(java.util.Calendar.SECOND, 59);
		return c.getTime();
	}
	
	private static String join(List<String> values) {
		StringBuilder b = new StringBuilder();
		for (String v : values)
			b.append(b.length() == 0 ? "" : "; ").append(v);
		return b.toString();
	}
}

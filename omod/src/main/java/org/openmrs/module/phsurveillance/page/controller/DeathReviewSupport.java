package org.openmrs.module.phsurveillance.page.controller;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import org.openmrs.Location;
import org.openmrs.Patient;
import org.openmrs.PersonAddress;
import org.openmrs.Person;
import org.openmrs.User;
import org.openmrs.api.context.Context;
import org.openmrs.module.phsurveillance.PatienthandoverConfig;
import org.openmrs.module.phsurveillance.api.PatienthandoverService;
import org.openmrs.module.phsurveillance.deathreview.DeathAuditForm;
import org.openmrs.module.phsurveillance.deathreview.DeathReviewRules;
import org.openmrs.module.phsurveillance.domain.DeathReview;
import org.openmrs.module.phsurveillance.domain.DeathReviewSignature;
import org.openmrs.module.phsurveillance.domain.HandoverTeamMember;

/**
 * Shared by the death review pages (child under 5 and maternal), the maternal death notification
 * and the PDFs: settings, the lists of deaths, the forms filled in the module and the committee.
 */
public final class DeathReviewSupport {
	
	public static final String GP_NOTIFICATION = "phsurveillance.deathReview.notificationEncounterType";
	
	public static final String GP_MIN_AGE_DAYS = "phsurveillance.deathReview.minAgeDays";
	
	public static final String GP_REVIEW_DAYS = "phsurveillance.deathReview.reviewDays";
	
	public static final String GP_DIAGNOSES = "phsurveillance.deathReview.diagnoses";
	
	/**
	 * Base of the smart-device signing link, e.g. https://emr.hospital.rw/openmrs; empty: from the
	 * request.
	 */
	public static final String GP_SIGNING_URL = "phsurveillance.deathReview.signingBaseUrl";
	
	/** Hours a smart-device signing link stays valid. */
	public static final int LINK_HOURS = 24;
	
	public static final String SIGN_PATH = "/module/phsurveillance/deathReviewSign.form";
	
	public static final String DEFAULT_NOTIFICATION = "c8fd9040-e52c-51ae-8ce8-ab49a13906bb";
	
	public static final String SIGN_STATEMENT = "I took part in the audit of this child's death and I agree with the "
	        + "review as recorded in the Under 5 Death Review Form.";
	
	public static final String CHAIR_STATEMENT = "As chair of the death audit committee I confirm that this review is "
	        + "complete and I approve it. After my signature the review can no longer be changed.";
	
	public static final String MATERNAL_SIGN_STATEMENT = "I attended the MPCDSR committee meeting that reviewed this "
	        + "maternal death and I agree with the review as recorded in the Maternal Death Review Form.";
	
	public static final String MATERNAL_CHAIR_STATEMENT = "As chair of the hospital MPCDSR committee I confirm that this "
	        + "maternal death review is complete and I approve it. After my signature the review can no longer be changed.";
	
	/** Hours a death review signing link stays valid (members outside the EMR may sign later). */
	public static final String GP_LINK_HOURS = "phsurveillance.deathReview.linkHours";
	
	/** Where the maternal death notification is e-mailed (comma-separated). */
	public static final String GP_NOTIFICATION_EMAIL = "phsurveillance.maternalDeath.notificationEmail";
	
	public static final String GP_NOTIFICATION_CC = "phsurveillance.maternalDeath.notificationEmailCc";
	
	/** Test address used until the central address (deathnotification@moh.gov.rw) is set. */
	public static final String DEFAULT_NOTIFICATION_EMAIL = "venant.simpigirwa@moh.gov.rw";
	
	/** Ages (years at death) of women listed as possible maternal deaths. */
	public static final int MATERNAL_MIN_AGE = 10, MATERNAL_MAX_AGE = 54;
	
	private DeathReviewSupport() {
	}
	
	static PatienthandoverService service() {
		return Context.getService(PatienthandoverService.class);
	}
	
	static String setting(String name, String fallback) {
		String value = Context.getAdministrationService().getGlobalProperty(name);
		return value == null || value.trim().isEmpty() ? fallback : value.trim();
	}
	
	static int intSetting(String name, int fallback) {
		try {
			return Integer.parseInt(setting(name, String.valueOf(fallback)));
		}
		catch (NumberFormatException e) {
			return fallback;
		}
	}
	
	/** The Under 5 Death Review Form, with the final diagnoses of the setting. */
	public static DeathAuditForm form() {
		return new DeathAuditForm(DeathAuditForm.parseDiagnoses(setting(GP_DIAGNOSES, null)));
	}
	
	/** The form of a review type: the Under 5 or the Maternal Death Review Form. */
	public static DeathAuditForm form(String reviewType) {
		return DeathReview.TYPE_MATERNAL.equals(reviewType) ? DeathAuditForm.maternalReview() : form();
	}
	
	public static DeathAuditForm form(DeathReview review) {
		return form(review == null ? null : review.getReviewType());
	}
	
	public static boolean complete(DeathReview review) {
		return review != null && form(review).complete(review.getAnswers());
	}
	
	/** A review type from a page parameter ("maternal" or the type), child by default. */
	public static String type(String value) {
		return value != null && value.trim().equalsIgnoreCase(DeathReview.TYPE_MATERNAL) ? DeathReview.TYPE_MATERNAL
		        : DeathReview.TYPE_CHILD;
	}
	
	/** "Under 5 Death Review" or "Maternal Death Review". */
	public static String title(String reviewType) {
		return DeathReview.TYPE_MATERNAL.equals(reviewType) ? "Maternal Death Review" : "Under 5 Death Review";
	}
	
	/** Name of the paper form of a review type. */
	public static String formTitle(String reviewType) {
		return DeathReview.TYPE_MATERNAL.equals(reviewType) ? "Maternal Death Review Form" : "Under 5 Death Review Form";
	}
	
	/** Who died, in words: "child" or "woman". */
	public static String deceasedWord(String reviewType) {
		return DeathReview.TYPE_MATERNAL.equals(reviewType) ? "woman" : "child";
	}
	
	public static String signStatement(DeathReview review) {
		return review != null && review.isMaternal() ? MATERNAL_SIGN_STATEMENT : SIGN_STATEMENT;
	}
	
	public static String chairStatement(DeathReview review) {
		return review != null && review.isMaternal() ? MATERNAL_CHAIR_STATEMENT : CHAIR_STATEMENT;
	}
	
	/** Hours a signing link stays valid (setting, 1 to 72, default 72). */
	public static int linkHours() {
		return Math.max(1, Math.min(72, intSetting(GP_LINK_HOURS, 72)));
	}
	
	/** Addresses the maternal death notification goes to. */
	public static String notificationEmail() {
		return setting(GP_NOTIFICATION_EMAIL, DEFAULT_NOTIFICATION_EMAIL);
	}
	
	public static String notificationEmailCc() {
		return setting(GP_NOTIFICATION_CC, null);
	}
	
	public static List<String> notificationTypeUuids() {
		List<String> out = new ArrayList<String>();
		for (String uuid : setting(GP_NOTIFICATION, "").split(","))
			if (!uuid.trim().isEmpty())
				out.add(uuid.trim());
		return out;
	}
	
	// ---------------------------------------------------------------- list of deaths
	
	/** One child who died in the period, with what the list shows. */
	public static class Death {
		
		public Patient patient;
		
		public Date deathDate;
		
		public Date notified;
		
		/** Maternal: the death notification (draft or sent), or null. */
		public org.openmrs.module.phsurveillance.domain.DeathNotification notification;
		
		/** Maternal: a woman of reproductive age recorded dead, not notified: check if maternal. */
		public boolean candidate;
		
		public String ageText;
		
		public String ward;
		
		public DeathReview review;
		
		public String stage;
		
		public Date reviewDue;
		
		public Date entryDeadline;
		
		public boolean overdue;
		
		public int signed, members;
		
		/** Questions of the form answered / shown. */
		public int answered, shown;
		
		public Patient getPatient() {
			return patient;
		}
		
		public Date getDeathDate() {
			return deathDate;
		}
		
		public Date getNotified() {
			return notified;
		}
		
		public org.openmrs.module.phsurveillance.domain.DeathNotification getNotification() {
			return notification;
		}
		
		public boolean isCandidate() {
			return candidate;
		}
		
		public String getAgeText() {
			return ageText;
		}
		
		public String getWard() {
			return ward;
		}
		
		public DeathReview getReview() {
			return review;
		}
		
		public String getStage() {
			return stage;
		}
		
		public String getStageLabel() {
			return review == null ? "Not started" : DeathReviewRules.stageLabel(stage);
		}
		
		public Date getReviewDue() {
			return reviewDue;
		}
		
		public Date getEntryDeadline() {
			return entryDeadline;
		}
		
		public boolean isOverdue() {
			return overdue;
		}
		
		public int getSigned() {
			return signed;
		}
		
		public int getMembers() {
			return members;
		}
		
		public int getAnswered() {
			return answered;
		}
		
		public int getShown() {
			return shown;
		}
	}
	
	/**
	 * Children aged minAgeDays to under 5 years who died in the period (recorded as dead, or with a
	 * child death notification), plus the reviews of the period started for any other child, with
	 * their review when there is one.
	 */
	public static List<Death> deaths(Date from, Date toExclusive) {
		return deaths(from, toExclusive, DeathReview.TYPE_CHILD);
	}
	
	/** The deaths of the period for a review type (see {@link #maternalDeaths} for women). */
	public static List<Death> deaths(Date from, Date toExclusive, String reviewType) {
		if (DeathReview.TYPE_MATERNAL.equals(reviewType))
			return maternalDeaths(from, toExclusive);
		PatienthandoverService service = service();
		int minAgeDays = intSetting(GP_MIN_AGE_DAYS, 8);
		Map<Integer, DeathReview> reviews = new HashMap<Integer, DeathReview>();
		for (DeathReview r : service.getDeathReviews(new Date(from.getTime() - 400L * 24 * 3600 * 1000), new Date(
		        toExclusive.getTime() + 400L * 24 * 3600 * 1000)))
			reviews.put(r.getPatient().getPatientId(), r);
		DeathAuditForm form = form();
		Date now = new Date();
		List<Death> out = new ArrayList<Death>();
		Set<Integer> listed = new HashSet<Integer>();
		for (Object[] row : service.findChildDeaths(from, toExclusive, notificationTypeUuids(), null)) {
			Integer patientId = ((Number) row[0]).intValue();
			Date death = (Date) row[1], birth = (Date) row[2], notified = (Date) row[4];
			Date when = death != null ? death : notified;
			if (when == null)
				continue;
			// A recorded death must be within the ages; a notification is a child death by definition.
			if (notified == null && (birth == null || !DeathReviewRules.underFive(birth, when, minAgeDays)))
				continue;
			Patient patient = Context.getPatientService().getPatient(patientId);
			if (patient == null)
				continue;
			DeathReview review = reviews.get(patientId);
			Death d = row(patient, review != null ? review.getDeathDate() : when, review, form, now);
			d.notified = notified;
			out.add(d);
			listed.add(patientId);
		}
		for (DeathReview r : reviews.values())
			if (!listed.contains(r.getPatient().getPatientId()) && !r.getDeathDate().before(from)
			        && r.getDeathDate().before(toExclusive))
				out.add(row(r.getPatient(), r.getDeathDate(), r, form, now));
		java.util.Collections.sort(out, new java.util.Comparator<Death>() {
			
			public int compare(Death a, Death b) {
				return b.deathDate.compareTo(a.deathDate);
			}
		});
		return out;
	}
	
	/**
	 * Maternal deaths of the period: women with a maternal death notification (draft or sent), the
	 * maternal reviews, and women aged 10 to 54 recorded dead without a notification (to check
	 * whether the death is maternal).
	 */
	static List<Death> maternalDeaths(Date from, Date toExclusive) {
		PatienthandoverService service = service();
		Map<Integer, DeathReview> reviews = new HashMap<Integer, DeathReview>();
		for (DeathReview r : service.getDeathReviews(new Date(from.getTime() - 400L * 24 * 3600 * 1000), new Date(
		        toExclusive.getTime() + 400L * 24 * 3600 * 1000), DeathReview.TYPE_MATERNAL))
			reviews.put(r.getPatient().getPatientId(), r);
		DeathAuditForm form = DeathAuditForm.maternalReview();
		Date now = new Date();
		Map<Integer, Death> out = new LinkedHashMap<Integer, Death>();
		for (org.openmrs.module.phsurveillance.domain.DeathNotification n : service.getDeathNotifications(from, toExclusive,
		    org.openmrs.module.phsurveillance.domain.DeathNotification.TYPE_MATERNAL)) {
			Integer id = n.getPatient().getPatientId();
			DeathReview review = reviews.get(id);
			Date when = review != null ? review.getDeathDate() : n.getDeathDate() != null ? n.getDeathDate() : n
			        .getDateCreated();
			Death d = row(n.getPatient(), when, review, form, now);
			d.notification = n;
			d.notified = n.getDateNotified();
			out.put(id, d);
		}
		for (DeathReview r : reviews.values())
			if (!out.containsKey(r.getPatient().getPatientId()) && !r.getDeathDate().before(from)
			        && r.getDeathDate().before(toExclusive))
				out.put(r.getPatient().getPatientId(), row(r.getPatient(), r.getDeathDate(), r, form, now));
		for (Object[] row : service.findChildDeaths(from, toExclusive, null, null)) {
			Integer patientId = ((Number) row[0]).intValue();
			Date death = (Date) row[1], birth = (Date) row[2];
			if (out.containsKey(patientId) || death == null || birth == null || !"F".equals(row[3]))
				continue;
			int age = years(birth, death);
			if (age < MATERNAL_MIN_AGE || age > MATERNAL_MAX_AGE)
				continue;
			Patient patient = Context.getPatientService().getPatient(patientId);
			if (patient == null)
				continue;
			Death d = row(patient, death, null, form, now);
			d.candidate = true;
			out.put(patientId, d);
		}
		List<Death> list = new ArrayList<Death>(out.values());
		java.util.Collections.sort(list, new java.util.Comparator<Death>() {
			
			public int compare(Death a, Death b) {
				return b.deathDate.compareTo(a.deathDate);
			}
		});
		return list;
	}
	
	/** Completed years from birth to the date. */
	public static int years(Date birth, Date when) {
		Calendar b = Calendar.getInstance(), d = Calendar.getInstance();
		b.setTime(birth);
		d.setTime(when);
		int years = d.get(Calendar.YEAR) - b.get(Calendar.YEAR);
		if (d.get(Calendar.DAY_OF_YEAR) < b.get(Calendar.DAY_OF_YEAR))
			years--;
		return Math.max(0, years);
	}
	
	/** Age at death in words, by review type: "34 years" for a woman, "3 months" for a child. */
	public static String ageText(Patient patient, Date death, String reviewType) {
		if (patient == null || patient.getBirthdate() == null || death == null)
			return "-";
		return DeathReview.TYPE_MATERNAL.equals(reviewType) ? years(patient.getBirthdate(), death) + " years"
		        : DeathReviewRules.ageText(patient.getBirthdate(), death);
	}
	
	/** A death row for a review (e.g. awaiting my signature, whatever the period). */
	static Death fromReview(DeathReview review, Date now) {
		return row(review.getPatient(), review.getDeathDate(), review, form(review), now);
	}
	
	private static Death row(Patient patient, Date when, DeathReview review, DeathAuditForm form, Date now) {
		Death d = new Death();
		d.patient = patient;
		d.deathDate = when;
		d.ageText = ageText(patient, when, form.isMaternal() ? DeathReview.TYPE_MATERNAL : DeathReview.TYPE_CHILD);
		d.ward = ward(patient, when);
		d.reviewDue = DeathReviewRules.reviewDue(when, intSetting(GP_REVIEW_DAYS, 7));
		d.entryDeadline = DeathReviewRules.entryDeadline(when);
		d.review = review;
		if (review == null) {
			d.overdue = d.reviewDue != null && now.after(d.reviewDue);
			return d;
		}
		List<HandoverTeamMember> team = team(review);
		d.stage = DeathReviewRules.stage(review.isClosed(), form.complete(review.getAnswers()), team);
		for (HandoverTeamMember m : team)
			if (!Boolean.TRUE.equals(m.getVoided())) {
				d.members++;
				if (m.isSigned())
					d.signed++;
			}
		int[] progress = form.progress(review.getAnswers());
		d.answered = progress[0];
		d.shown = progress[1];
		d.overdue = !review.isClosed() && d.entryDeadline != null && now.after(d.entryDeadline);
		return d;
	}
	
	/** Ward or service of the child's last encounter before the death, or "-". */
	public static String ward(Patient patient, Date when) {
		Integer ward = patient == null || when == null ? null : service().getDeathLocationId(patient.getPatientId(), when);
		Location location = ward == null ? null : Context.getLocationService().getLocation(ward);
		return location == null ? "-" : location.getName();
	}
	
	// ---------------------------------------------------------------- committee
	
	public static List<HandoverTeamMember> team(DeathReview review) {
		return service().getHandoverTeam(DeathReviewRules.TEAM_TYPE, review.getUuid());
	}
	
	/** The logged-in user's provider record (to join a committee), or null. */
	public static org.openmrs.Provider myProvider() {
		User user = Context.getAuthenticatedUser();
		if (user == null || user.getPerson() == null)
			return null;
		for (org.openmrs.Provider p : Context.getProviderService().getProvidersByPerson(user.getPerson(), false))
			return p;
		return null;
	}
	
	/** The logged-in user's committee assignment on a review, or null. */
	public static HandoverTeamMember mine(List<HandoverTeamMember> team) {
		User user = Context.getAuthenticatedUser();
		Person me = user == null ? null : user.getPerson();
		if (me == null)
			return null;
		for (HandoverTeamMember m : team)
			if (!Boolean.TRUE.equals(m.getVoided()) && m.getPerson() != null
			        && me.getPersonId().equals(m.getPerson().getPersonId()))
				return m;
		return null;
	}
	
	/**
	 * May change the committee or meeting date and create signing links for others: the chair, who
	 * started the review, who last drafted (saved) its form, or an administrator.
	 */
	public static boolean canManage(DeathReview review, List<HandoverTeamMember> team) {
		if (review == null || review.isClosed() || Boolean.TRUE.equals(review.getVoided()))
			return false;
		if (Context.hasPrivilege(PatienthandoverConfig.PRIVILEGE_ADMINISTER))
			return true;
		User user = Context.getAuthenticatedUser();
		if (user != null && (user.equals(review.getCreator()) || user.equals(review.getFormSavedBy())))
			return true;
		HandoverTeamMember mine = mine(team);
		return mine != null && DeathReviewRules.ROLE_CHAIR.equals(mine.getRole());
	}
	
	/**
	 * A review uuid from a request: when the uuid is both in the address and in a form field,
	 * Spring joins them with a comma; the first one is kept.
	 */
	public static String oneUuid(String uuid) {
		if (uuid == null)
			return null;
		String first = uuid.split(",")[0].trim();
		return first.isEmpty() ? null : first;
	}
	
	// ---------------------------------------------------------------- signatures
	
	/** The signature record of each signed member (team member id → how they signed). */
	public static Map<Integer, DeathReviewSignature> signaturesByMember(DeathReview review) {
		Map<Integer, DeathReviewSignature> out = new HashMap<Integer, DeathReviewSignature>();
		for (DeathReviewSignature s : service().getDeathReviewSignatures(review))
			if (s.getDateSigned() != null)
				out.put(s.getMember().getId(), s);
		return out;
	}
	
	/** The smart-device signing link of a token. */
	public static String signingUrl(javax.servlet.http.HttpServletRequest request, String token) {
		String base = setting(GP_SIGNING_URL, null);
		if (base == null) {
			String proto = request.getHeader("X-Forwarded-Proto");
			String host = request.getHeader("X-Forwarded-Host");
			if (host == null || host.trim().isEmpty()) {
				host = request.getServerName();
				int port = request.getServerPort();
				String scheme = proto != null ? proto : request.getScheme();
				if (!("http".equals(scheme) && port == 80 || "https".equals(scheme) && port == 443))
					host += ":" + port;
			}
			base = (proto != null ? proto : request.getScheme()) + "://" + host.split(",")[0].trim()
			        + request.getContextPath();
		}
		return base.replaceAll("/+$", "") + SIGN_PATH + "?t=" + token;
	}
	
	/**
	 * The phone signing address as an administrator typed it, made into a full link: a bare IP or
	 * name gets https:// (encrypted) and the EMR's context path, e.g. "41.186.12.34:8443" becomes
	 * "https://41.186.12.34:8443/openmrs". An address typed with http:// is kept as typed.
	 */
	public static String normalizeSigningAddress(String value, String contextPath) {
		String v = value == null ? "" : value.trim().replaceAll("/+$", "");
		if (v.isEmpty())
			return "";
		if (!v.matches("(?i)^https?://.*"))
			v = "https://" + v;
		try {
			java.net.URI uri = new java.net.URI(v);
			if (uri.getHost() == null || uri.getHost().isEmpty())
				throw new IllegalArgumentException();
			if (uri.getPath() == null || uri.getPath().isEmpty())
				v += contextPath == null || contextPath.isEmpty() ? "/openmrs" : contextPath;
		}
		catch (Exception e) {
			throw new IllegalArgumentException("The phone signing address is not valid: " + value
			        + ". Type the public IP or name, e.g. 41.186.12.34:8443 or emr.hospital.rw.");
		}
		return v;
	}
	
	/** Address of the handover signing page for a link code (same rules as the death review). */
	public static String handoverSigningUrl(javax.servlet.http.HttpServletRequest request, String token) {
		return signingUrl(request, token).replace(SIGN_PATH, "/module/phsurveillance/handoverSign.form");
	}
	
	/**
	 * Who can open a signing link, from its host: "local" (only this computer: localhost),
	 * "private" (a phone on the same network as the server, e.g. the hospital Wi-Fi) or "public"
	 * (any network).
	 */
	public static String reach(String url) {
		String host;
		try {
			host = new java.net.URI(url).getHost();
		}
		catch (Exception e) {
			return "public";
		}
		if (host == null)
			return "public";
		host = host.toLowerCase().replace("[", "").replace("]", "");
		if (host.equals("localhost") || host.startsWith("127.") || host.equals("::1") || host.equals("0.0.0.0"))
			return "local";
		java.util.regex.Matcher m = java.util.regex.Pattern.compile("^(\\d+)\\.(\\d+)\\.\\d+\\.\\d+$").matcher(host);
		if (m.matches()) {
			int a = Integer.parseInt(m.group(1)), b = Integer.parseInt(m.group(2));
			if (a == 10 || a == 192 && b == 168 || a == 172 && b >= 16 && b <= 31 || a == 169 && b == 254)
				return "private";
			return "public";
		}
		return host.indexOf('.') < 0 || host.endsWith(".local") || host.endsWith(".lan") ? "private" : "public";
	}
	
	/** A QR code of the text, as a PNG data URL (iText's QR encoder, already in the module). */
	public static String qrDataUri(String text) {
		try {
			com.itextpdf.text.pdf.BarcodeQRCode qr = new com.itextpdf.text.pdf.BarcodeQRCode(text, 1, 1, null);
			java.awt.Image small = qr.createAwtImage(java.awt.Color.BLACK, java.awt.Color.WHITE);
			int w = small.getWidth(null), h = small.getHeight(null), scale = 6, quiet = 4 * scale;
			java.awt.image.BufferedImage img = new java.awt.image.BufferedImage(w * scale + 2 * quiet,
			        h * scale + 2 * quiet, java.awt.image.BufferedImage.TYPE_INT_RGB);
			java.awt.Graphics2D g = img.createGraphics();
			g.setColor(java.awt.Color.WHITE);
			g.fillRect(0, 0, img.getWidth(), img.getHeight());
			g.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION,
			    java.awt.RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
			g.drawImage(small, quiet, quiet, w * scale, h * scale, null);
			g.dispose();
			java.io.ByteArrayOutputStream png = new java.io.ByteArrayOutputStream();
			javax.imageio.ImageIO.write(img, "png", png);
			return "data:image/png;base64," + java.util.Base64.getEncoder().encodeToString(png.toByteArray());
		}
		catch (Exception e) {
			return null;
		}
	}
	
	/** The client's address (first X-Forwarded-For hop when behind a proxy). */
	public static String clientIp(javax.servlet.http.HttpServletRequest request) {
		String forwarded = request.getHeader("X-Forwarded-For");
		return forwarded != null && !forwarded.trim().isEmpty() ? forwarded.split(",")[0].trim() : request.getRemoteAddr();
	}
	
	/** "EMR login" or "Smart device". */
	public static String methodText(DeathReviewSignature s) {
		return s == null ? "" : s.isDevice() ? "Smart device (handwritten)" : "EMR login";
	}
	
	/** Details of the review's committee (designation, institution, phone, EMR user or not). */
	public static Map<Integer, org.openmrs.module.phsurveillance.deathreview.Participant> details(DeathReview review) {
		return service().getDeathReviewMemberDetails(review);
	}
	
	/** Outside participants of earlier reviews, as maps for the pages' name lists. */
	public static List<Map<String, Object>> externalPeople() {
		List<Map<String, Object>> out = new ArrayList<Map<String, Object>>();
		for (org.openmrs.module.phsurveillance.deathreview.Participant p : service().getDeathReviewExternalPeople()) {
			Map<String, Object> m = new HashMap<String, Object>();
			m.put("personId", p.personId);
			m.put("name", p.name);
			m.put("designation", p.designation == null ? "" : p.designation);
			m.put("institution", p.institution == null ? "" : p.institution);
			m.put("phone", p.phone == null ? "" : p.phone);
			out.add(m);
		}
		return out;
	}
	
	/**
	 * Participants typed on a page. Each row of the committee widget sends, under the prefix (m for
	 * members, c for the chair): Kind (user or guest), UserId, PersonId, Name, Designation,
	 * Institution and Phone, every field once per row (empty when not used). Empty rows are
	 * skipped.
	 */
	public static List<org.openmrs.module.phsurveillance.deathreview.Participant> participants(
	        javax.servlet.http.HttpServletRequest request, String prefix) {
		List<org.openmrs.module.phsurveillance.deathreview.Participant> out = new ArrayList<org.openmrs.module.phsurveillance.deathreview.Participant>();
		String[] kinds = request.getParameterValues(prefix + "Kind");
		if (kinds == null)
			return out;
		for (int i = 0; i < kinds.length; i++) {
			org.openmrs.module.phsurveillance.deathreview.Participant p = new org.openmrs.module.phsurveillance.deathreview.Participant();
			p.external = "guest".equals(kinds[i]);
			p.userId = DeathReviewsPageController.parseInt(at(request, prefix + "UserId", i));
			p.personId = DeathReviewsPageController.parseInt(at(request, prefix + "PersonId", i));
			p.name = at(request, prefix + "Name", i);
			p.designation = at(request, prefix + "Designation", i);
			p.institution = at(request, prefix + "Institution", i);
			p.phone = at(request, prefix + "Phone", i);
			p.clean();
			if (p.external ? p.name == null : p.userId == null && p.name == null)
				continue; // an empty row
			out.add(p);
		}
		return out;
	}
	
	private static String at(javax.servlet.http.HttpServletRequest request, String name, int i) {
		String[] values = request.getParameterValues(name);
		return values == null || i >= values.length ? null : values[i];
	}
	
	// ---------------------------------------------------------------- form
	
	/**
	 * Answers to show when the form is opened: the child's details from the EMR (questions 1 to 10)
	 * and a suggested audit number, overridden by the saved answers.
	 */
	public static Map<String, String> prefill(DeathReview review) {
		if (review.isMaternal())
			return prefillMaternal(review);
		Map<String, String> out = new LinkedHashMap<String, String>();
		Patient p = review.getPatient();
		StringBuilder initials = new StringBuilder();
		if (p.getPersonName() != null)
			for (String part : new String[] { p.getPersonName().getGivenName(), p.getPersonName().getMiddleName(),
			        p.getPersonName().getFamilyName() })
				if (part != null && !part.trim().isEmpty())
					initials.append(Character.toUpperCase(part.trim().charAt(0))).append('.');
		put(out, "initials", initials.toString());
		if (p.getBirthdate() != null && review.getDeathDate() != null)
			put(out, "age_months", String.valueOf(months(p.getBirthdate(), review.getDeathDate())));
		put(out, "sex", "F".equals(p.getGender()) ? "Female" : "M".equals(p.getGender()) ? "Male" : null);
		put(out, "hospital_number", "-".equals(identifier(p)) ? null : identifier(p));
		PersonAddress address = p.getPersonAddress();
		if (address != null) {
			put(out, "province", address.getStateProvince());
			put(out, "district", address.getCountyDistrict());
		}
		Location facility = review.getLocation();
		while (facility != null && facility.getParentLocation() != null)
			facility = facility.getParentLocation();
		put(out, "facility", facility == null ? null : facility.getName());
		put(out, DeathAuditForm.DATE_OF_DEATH,
		    review.getDeathDate() == null ? null : new SimpleDateFormat("yyyy-MM-dd").format(review.getDeathDate()));
		put(out, DeathAuditForm.AUDIT_NUMBER, suggestedAuditNumber(review));
		out.putAll(review.getAnswers());
		return out;
	}
	
	/**
	 * Answers to show when the Maternal Death Review Form is opened: the woman's details from the
	 * EMR and from her death notification, the admission, the person filling the form, overridden
	 * by the saved answers.
	 */
	static Map<String, String> prefillMaternal(DeathReview review) {
		Map<String, String> out = new LinkedHashMap<String, String>();
		Patient p = review.getPatient();
		put(out, "facility", facilityName(review.getLocation()));
		put(out, "initials", initials(p));
		put(out, "hospital_id", "-".equals(identifier(p)) ? null : identifier(p));
		if (p.getBirthdate() != null && review.getDeathDate() != null)
			put(out, "age_years", String.valueOf(years(p.getBirthdate(), review.getDeathDate())));
		PersonAddress address = p.getPersonAddress();
		if (address != null)
			put(out, "province", province(address.getStateProvince()));
		// 103b is the district of the facility, not of the woman's address.
		for (Location l = review.getLocation(); l != null; l = l.getParentLocation())
			if (l.getCountyDistrict() != null && !l.getCountyDistrict().trim().isEmpty()) {
				put(out, "district", l.getCountyDistrict());
				break;
			}
		if (review.getDeathDate() != null) {
			put(out, DeathAuditForm.M_DATE_OF_DEATH, new SimpleDateFormat("yyyy-MM-dd").format(review.getDeathDate()));
			String time = new SimpleDateFormat("HH:mm").format(review.getDeathDate());
			if (!"00:00".equals(time)) {
				put(out, DeathAuditForm.M_TIME_OF_DEATH, time);
				put(out, "death_time_slot", timeSlot(review.getDeathDate()));
			}
			put(out, "day_of_death", isWeekend(review.getDeathDate()) ? "Weekend" : "Working day");
		}
		Date admitted = admission(p, review.getDeathDate());
		if (admitted != null) {
			put(out, "admission_date", new SimpleDateFormat("yyyy-MM-dd").format(admitted));
			put(out, "admission_time", new SimpleDateFormat("HH:mm").format(admitted));
			put(out, "admission_day", isWeekend(admitted) ? "Weekend" : "Working day");
		}
		org.openmrs.module.phsurveillance.domain.DeathNotification n = service().getActiveDeathNotification(p,
		    org.openmrs.module.phsurveillance.domain.DeathNotification.TYPE_MATERNAL);
		if (n != null) {
			Map<String, String> a = n.getAnswers();
			String marital = a.get("marital_status");
			put(out, "marital_status", "Widow".equals(marital) ? "Widowed" : marital);
			if (a.get("origin_facility") != null) {
				put(out, "referred", DeathAuditForm.YES);
				put(out, "referred_from_name", a.get("origin_facility"));
			}
			String mode = a.get("delivery_mode");
			put(out, "delivery_mode", "C-section".equals(mode) ? "Caesarean section"
			        : "Vacuum extraction".equals(mode) ? "Instrumental delivery (vacuum)"
			                : "Vaginal delivery".equals(mode) ? "Vaginal delivery" : null);
			if ("Antepartum".equals(a.get(DeathAuditForm.N_PERIOD)))
				put(out, DeathAuditForm.M_PERIOD, "Antenatal period");
			else if ("Intrapartum".equals(a.get(DeathAuditForm.N_PERIOD)))
				put(out, DeathAuditForm.M_PERIOD, "Intrapartum period (during labour)");
			else if ("Post abortion".equals(a.get(DeathAuditForm.N_PERIOD)))
				put(out, DeathAuditForm.M_PERIOD, "Abortion related (less than 28 weeks of pregnancy)");
		}
		User me = Context.getAuthenticatedUser();
		put(out, "staff_name", me == null ? null : personName(me.getPerson()));
		put(out, "form_filled_date", new SimpleDateFormat("yyyy-MM-dd").format(new Date()));
		out.putAll(review.getAnswers());
		return out;
	}
	
	/**
	 * Answers to show when the maternal death notification is opened: the woman's details from the
	 * EMR, her address, the admission, the death, the facility and the notifier, overridden by the
	 * saved answers.
	 */
	public static Map<String, String> prefillNotification(Patient p, Map<String, String> saved, Location location) {
		Map<String, String> out = new LinkedHashMap<String, String>();
		put(out, DeathAuditForm.N_NAME, personName(p));
		Date death = p.getDead() != null && p.getDead() ? p.getDeathDate() : null;
		if (p.getBirthdate() != null)
			put(out, DeathAuditForm.N_AGE, String.valueOf(years(p.getBirthdate(), death != null ? death : new Date())));
		PersonAddress address = p.getPersonAddress();
		if (address != null) {
			put(out, "province", address.getStateProvince());
			put(out, "district", address.getCountyDistrict());
			put(out, "sector", address.getCityVillage());
			put(out, "cell", address.getAddress3());
			put(out, "village", address.getAddress1());
		}
		put(out, DeathAuditForm.N_PLACE_NAME, facilityName(location));
		if (death != null) {
			put(out, DeathAuditForm.N_DEATH_DATE, new SimpleDateFormat("yyyy-MM-dd").format(death));
			String time = new SimpleDateFormat("HH:mm").format(death);
			if (!"00:00".equals(time))
				put(out, DeathAuditForm.N_DEATH_TIME, time);
		}
		Date admitted = admission(p, death);
		if (admitted != null) {
			put(out, "admission_date", new SimpleDateFormat("yyyy-MM-dd").format(admitted));
			put(out, "admission_time", new SimpleDateFormat("HH:mm").format(admitted));
		}
		User me = Context.getAuthenticatedUser();
		put(out, DeathAuditForm.N_NOTIFIER, me == null ? null : personName(me.getPerson()));
		if (saved != null)
			out.putAll(saved);
		return out;
	}
	
	/** The hospital: the top of the location's parents. */
	public static String facilityName(Location location) {
		Location facility = location;
		while (facility != null && facility.getParentLocation() != null)
			facility = facility.getParentLocation();
		return facility == null ? null : facility.getName();
	}
	
	static String initials(Patient p) {
		StringBuilder initials = new StringBuilder();
		if (p.getPersonName() != null)
			for (String part : new String[] { p.getPersonName().getGivenName(), p.getPersonName().getMiddleName(),
			        p.getPersonName().getFamilyName() })
				if (part != null && !part.trim().isEmpty())
					initials.append(Character.toUpperCase(part.trim().charAt(0))).append('.');
		return initials.toString();
	}
	
	/** A province of the address as the choices of question 103, or null. */
	static String province(String value) {
		if (value == null)
			return null;
		String v = value.toLowerCase(Locale.ENGLISH);
		if (v.contains("kigali"))
			return "City of Kigali";
		if (v.contains("north") || v.contains("amajyaruguru"))
			return "Northern";
		if (v.contains("south") || v.contains("amajyepfo"))
			return "Southern";
		if (v.contains("east") || v.contains("iburasirazuba"))
			return "Eastern";
		if (v.contains("west") || v.contains("iburengerazuba"))
			return "Western";
		return null;
	}
	
	/** The period of the day of question 111. */
	static String timeSlot(Date when) {
		Calendar c = Calendar.getInstance();
		c.setTime(when);
		int m = c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE);
		if (m >= 8 * 60 && m < 12 * 60)
			return "08:00 to 12:00";
		if (m >= 12 * 60 && m < 14 * 60)
			return "12:00 to 14:00 (break time)";
		if (m >= 14 * 60 && m < 17 * 60)
			return "14:00 to 17:00";
		if (m >= 17 * 60 && m < 19 * 60)
			return "17:00 to 19:00";
		if (m >= 19 * 60)
			return "19:00 to midnight";
		return "Midnight to 08:00";
	}
	
	static boolean isWeekend(Date when) {
		Calendar c = Calendar.getInstance();
		c.setTime(when);
		int day = c.get(Calendar.DAY_OF_WEEK);
		return day == Calendar.SATURDAY || day == Calendar.SUNDAY;
	}
	
	/** Start of the visit in which the death happened (or of the latest visit), or null. */
	static Date admission(Patient p, Date death) {
		Date best = null;
		for (org.openmrs.Visit v : Context.getVisitService().getVisitsByPatient(p, true, false)) {
			Date start = v.getStartDatetime();
			if (start == null || death != null && start.after(death))
				continue;
			if (best == null || start.after(best))
				best = start;
		}
		return best;
	}
	
	/** "n/MM/yyyy": the review's rank among the reviews started in its month. */
	static String suggestedAuditNumber(DeathReview review) {
		Date created = review.getDateCreated() == null ? new Date() : review.getDateCreated();
		Calendar c = Calendar.getInstance();
		c.setTime(created);
		c.set(Calendar.DAY_OF_MONTH, 1);
		c.set(Calendar.HOUR_OF_DAY, 0);
		c.set(Calendar.MINUTE, 0);
		c.set(Calendar.SECOND, 0);
		c.set(Calendar.MILLISECOND, 0);
		Date monthStart = c.getTime();
		int rank = 1;
		for (DeathReview r : service().getDeathReviewsCreated(monthStart, created))
			if (!r.getUuid().equals(review.getUuid()))
				rank++;
		return rank + new SimpleDateFormat("/MM/yyyy").format(created);
	}
	
	private static void put(Map<String, String> map, String key, String value) {
		if (value != null && !value.trim().isEmpty())
			map.put(key, value.trim());
	}
	
	static int months(Date birth, Date death) {
		Calendar b = Calendar.getInstance(), d = Calendar.getInstance();
		b.setTime(birth);
		d.setTime(death);
		int months = (d.get(Calendar.YEAR) - b.get(Calendar.YEAR)) * 12 + d.get(Calendar.MONTH) - b.get(Calendar.MONTH);
		if (d.get(Calendar.DAY_OF_MONTH) < b.get(Calendar.DAY_OF_MONTH))
			months--;
		return Math.max(0, months);
	}
	
	/** One section of the form with its answered questions, for the review page and the PDF. */
	public static class AnsweredSection {
		
		public final String title;
		
		/** Rows {grid title or null, question, answer}. */
		public final List<String[]> rows = new ArrayList<String[]>();
		
		AnsweredSection(String title) {
			this.title = title;
		}
		
		public String getTitle() {
			return title;
		}
		
		public List<String[]> getRows() {
			return rows;
		}
	}
	
	/** The answered questions of the review, section by section (empty sections left out). */
	public static List<AnsweredSection> answered(DeathReview review) {
		return answered(form(review), review.getAnswers());
	}
	
	/** The answered questions of a form, section by section (empty sections left out). */
	public static List<AnsweredSection> answered(DeathAuditForm form, Map<String, String> answers) {
		List<AnsweredSection> out = new ArrayList<AnsweredSection>();
		for (DeathAuditForm.Section s : form.getSections()) {
			AnsweredSection section = new AnsweredSection((form.isMaternal() ? "Section " : "") + s.code + ". " + s.title);
			for (DeathAuditForm.Question q : s.questions) {
				String value = answers.get(q.key);
				if (value != null && form.visible(q, answers))
					section.rows.add(new String[] { q.grid, q.getTitle(), form.display(q, value) });
			}
			if (!section.rows.isEmpty())
				out.add(section);
		}
		return out;
	}
	
	/** Final diagnosis, contributing factors and recommendations, for the summary at the top. */
	public static Map<String, Object> keyFacts(DeathReview review) {
		Map<String, Object> facts = new LinkedHashMap<String, Object>();
		Map<String, String> answers = review.getAnswers();
		if (review.isMaternal()) {
			StringBuilder cause = new StringBuilder();
			for (String key : new String[] { DeathAuditForm.M_COD_A, DeathAuditForm.M_COD_B, DeathAuditForm.M_COD_C,
			        DeathAuditForm.M_COD_D }) {
				String v = answers.get(key);
				if (v != null && !v.trim().isEmpty()) {
					String interval = answers.get(key + "_interval");
					cause.append(cause.length() == 0 ? "" : "\n  due to ").append(v.trim())
					        .append(interval == null ? "" : " (" + interval.trim() + ")");
				}
			}
			facts.put("cause", cause.length() == 0 ? null : cause.toString());
			facts.put("contributing", answers.get(DeathAuditForm.M_COD_PART2));
			facts.put("icdmm", answers.get(DeathAuditForm.M_ICD_MM));
			facts.put("womanWas", answers.get(DeathAuditForm.M_WOMAN_WAS));
			facts.put("period", answers.get(DeathAuditForm.M_PERIOD));
			DeathAuditForm form = DeathAuditForm.maternalReview();
			List<String> delays = new ArrayList<String>();
			String[][] kinds = { { DeathAuditForm.M_DELAY1, "1st delay" }, { DeathAuditForm.M_DELAY2, "2nd delay" },
			        { DeathAuditForm.M_DELAY3, "3rd delay" } };
			for (String[] k : kinds)
				for (String d : DeathAuditForm.split(answers.get(k[0])))
					if (!"None".equals(d))
						delays.add(k[1]
						        + ": "
						        + (DeathAuditForm.OTHER.equals(d) && answers.get(k[0] + "_other") != null ? answers.get(k[0]
						                + "_other") : d));
			facts.put("delays", delays);
			DeathAuditForm.Question plan = form.question(DeathAuditForm.M_RESPONSE_PLAN);
			facts.put("planColumns", plan.columns);
			facts.put("plan", DeathAuditForm.rows(answers.get(DeathAuditForm.M_RESPONSE_PLAN)));
			return facts;
		}
		facts.put("diagnosis", DeathAuditForm.diagnosis(answers));
		facts.put("factorsPresent", answers.get(DeathAuditForm.FACTORS_PRESENT));
		facts.put("factors", form().factors(answers));
		facts.put("recommendations", answers.get(DeathAuditForm.RECOMMENDATIONS));
		facts.put("auditNumber", answers.get(DeathAuditForm.AUDIT_NUMBER));
		facts.put("otherParticipants", answers.get(DeathAuditForm.OTHER_PARTICIPANTS));
		return facts;
	}
	
	// ---------------------------------------------------------------- text
	
	public static String dateText(Date date) {
		return date(date);
	}
	
	public static String dateTimeText(Date date) {
		return dateTime(date);
	}
	
	public static String personNameText(Person person) {
		return personName(person);
	}
	
	public static int reviewDays() {
		return intSetting(GP_REVIEW_DAYS, 7);
	}
	
	static String date(Date date) {
		return date == null ? "-" : new SimpleDateFormat("dd MMM yyyy", Locale.ENGLISH).format(date);
	}
	
	static String dateTime(Date date) {
		return date == null ? "-" : new SimpleDateFormat("dd MMM yyyy HH:mm", Locale.ENGLISH).format(date);
	}
	
	static String personName(Person person) {
		return person == null || person.getPersonName() == null ? "-" : person.getPersonName().getFullName();
	}
	
	public static String identifier(Patient patient) {
		return patient == null || patient.getPatientIdentifier() == null ? "-" : patient.getPatientIdentifier()
		        .getIdentifier();
	}
}

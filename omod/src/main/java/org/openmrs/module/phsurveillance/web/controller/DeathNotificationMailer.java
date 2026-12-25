package org.openmrs.module.phsurveillance.web.controller;

import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Properties;

import javax.activation.DataHandler;
import javax.mail.Authenticator;
import javax.mail.Message;
import javax.mail.MessagingException;
import javax.mail.PasswordAuthentication;
import javax.mail.Session;
import javax.mail.Transport;
import javax.mail.internet.InternetAddress;
import javax.mail.internet.MimeBodyPart;
import javax.mail.internet.MimeMessage;
import javax.mail.internet.MimeMultipart;
import javax.mail.util.ByteArrayDataSource;

import org.openmrs.GlobalProperty;
import org.openmrs.api.AdministrationService;
import org.openmrs.api.context.Context;

/**
 * Sends an e-mail with a PDF attached through the EMR's own mail settings (the global properties
 * mail.transport_protocol, mail.smtp_host, mail.smtp_port, mail.smtp_auth, mail.user,
 * mail.password, mail.from, and any mail.smtp.* such as mail.smtp.starttls.enable), the same ones
 * the EMR uses for its other e-mails. OpenMRS's own message service cannot attach a PDF, so the
 * message is built here.
 */
public final class DeathNotificationMailer {
	
	private DeathNotificationMailer() {
	}
	
	/** Addresses of a comma- or semicolon-separated list; invalid ones are left out. */
	public static List<InternetAddress> addresses(String list) {
		List<InternetAddress> out = new ArrayList<InternetAddress>();
		if (list != null)
			for (String part : list.split("[,;\\s]+")) {
				if (part.trim().isEmpty())
					continue;
				try {
					InternetAddress a = new InternetAddress(part.trim(), true);
					a.validate();
					out.add(a);
				}
				catch (MessagingException e) {
					// skipped: reported by the caller as "no valid address" if none is left
				}
			}
		return out;
	}
	
	/** Prefix of the mail settings of the pharmacy module (smtp.host, smtp.port, smtp.username...). */
	static final String PHARMACY = "rwandapharmacymanagement.smtp.";
	
	/** The SMTP settings to use, whichever set is filled. */
	static final class Settings {
		
		String source, protocol = "smtp", host, port, user, password, from;
		
		boolean auth, starttls;
	}
	
	/**
	 * The EMR's own mail.* settings, unless they are still the OpenMRS defaults (no host, or
	 * localhost): then the pharmacy module's settings (rwandapharmacymanagement.smtp.*), which
	 * Rwanda EMR servers have set to the MoH mail server.
	 */
	static Settings settings() {
		String core = gp("mail.smtp_host", null);
		boolean coreUsable = core != null && !isLocal(core);
		String pharmacy = gp(PHARMACY + "host", null);
		Settings s = new Settings();
		if (!coreUsable && pharmacy != null && !isLocal(pharmacy)) {
			s.source = PHARMACY + "*";
			s.host = pharmacy.trim();
			s.port = gp(PHARMACY + "port", "587").trim();
			s.auth = "true".equalsIgnoreCase(gp(PHARMACY + "auth", "true").trim());
			s.starttls = "true".equalsIgnoreCase(gp(PHARMACY + "starttls", "true").trim());
			s.user = gp(PHARMACY + "username", null);
			s.password = gp(PHARMACY + "password", null);
			s.from = gp(PHARMACY + "from", null);
			if (s.from == null && s.user != null && s.user.indexOf('@') < 0)
				s.from = s.user + "@" + s.host.replaceFirst("^(mail|smtp)\\.", "");
			return s;
		}
		if (core == null)
			return null;
		s.source = "mail.*";
		s.protocol = gp("mail.transport_protocol", "smtp").trim();
		s.host = core.trim();
		s.port = gp("mail.smtp_port", "25").trim();
		s.auth = "true".equalsIgnoreCase(gp("mail.smtp_auth", "false").trim());
		s.starttls = "true"
		        .equalsIgnoreCase(gp("mail.smtp.starttls.enable", "587".equals(s.port) ? "true" : "false").trim());
		s.user = gp("mail.user", null);
		s.password = gp("mail.password", null);
		s.from = gp("mail.from", s.user);
		return s;
	}
	
	private static boolean isLocal(String host) {
		String h = host.trim().toLowerCase();
		return h.isEmpty() || h.equals("localhost") || h.startsWith("127.") || h.equals("::1");
	}
	
	/** Whether an SMTP server is set. */
	public static boolean configured() {
		return settings() != null;
	}
	
	/** Which server is used, for the page: "mail.moh.gov.rw:587 (rwandapharmacymanagement.smtp.*)". */
	public static String describe() {
		Settings s = settings();
		return s == null ? "none" : s.host + ":" + s.port + " (" + s.source + ")";
	}
	
	/** Sends the message; throws with a readable reason when it cannot. */
	public static void send(String to, String cc, String subject, String text, String fileName, byte[] pdf)
	        throws MessagingException {
		List<InternetAddress> recipients = addresses(to);
		if (recipients.isEmpty())
			throw new MessagingException("No valid recipient address is set (" + to + ").");
		final Settings set = settings();
		if (set == null)
			throw new MessagingException("The EMR has no e-mail server set: an administrator sets mail.smtp_host and the "
			        + "other mail.* settings (Settings / global properties).");
		Properties props = new Properties();
		if ("mail.*".equals(set.source)) {
			// Literal mail.* properties first (mail.smtp.ssl.trust...).
			for (GlobalProperty p : admin().getGlobalPropertiesByPrefix("mail.")) {
				if (p.getProperty().indexOf('_') < 0 && p.getPropertyValue() != null
				        && !p.getPropertyValue().trim().isEmpty())
					props.setProperty(p.getProperty(), p.getPropertyValue().trim());
			}
		}
		String protocol = set.protocol;
		props.setProperty("mail.transport.protocol", protocol);
		props.setProperty("mail." + protocol + ".host", set.host);
		props.setProperty("mail." + protocol + ".port", set.port);
		props.setProperty("mail." + protocol + ".auth", String.valueOf(set.auth));
		if (set.starttls)
			props.setProperty("mail." + protocol + ".starttls.enable", "true");
		if ("465".equals(set.port) && props.getProperty("mail." + protocol + ".ssl.enable") == null)
			props.setProperty("mail." + protocol + ".ssl.enable", "true");
		if (props.getProperty("mail." + protocol + ".ssl.trust") == null)
			props.setProperty("mail." + protocol + ".ssl.trust", set.host);
		props.setProperty("mail." + protocol + ".connectiontimeout", "15000");
		props.setProperty("mail." + protocol + ".timeout", "30000");
		props.setProperty("mail." + protocol + ".writetimeout", "30000");
		Session session = set.auth ? Session.getInstance(props, new Authenticator() {
			
			@Override
			protected PasswordAuthentication getPasswordAuthentication() {
				return new PasswordAuthentication(set.user, set.password);
			}
		}) : Session.getInstance(props);
		
		MimeMessage message = new MimeMessage(session);
		String from = set.from;
		if (from == null || addresses(from).isEmpty() || from.trim().endsWith("@openmrs.org"))
			throw new MessagingException("The sender address is not set (" + set.source + ": "
			        + ("mail.*".equals(set.source) ? "mail.from" : "from") + ").");
		message.setFrom(addresses(from).get(0));
		message.setRecipients(Message.RecipientType.TO, recipients.toArray(new InternetAddress[0]));
		List<InternetAddress> copies = addresses(cc);
		if (!copies.isEmpty())
			message.setRecipients(Message.RecipientType.CC, copies.toArray(new InternetAddress[0]));
		message.setSubject(subject, "UTF-8");
		message.setSentDate(new Date());
		
		MimeBodyPart body = new MimeBodyPart();
		body.setText(text, "UTF-8");
		MimeBodyPart attachment = new MimeBodyPart();
		attachment.setDataHandler(new DataHandler(new ByteArrayDataSource(pdf, "application/pdf")));
		attachment.setFileName(fileName);
		MimeMultipart parts = new MimeMultipart();
		parts.addBodyPart(body);
		parts.addBodyPart(attachment);
		message.setContent(parts);
		Transport.send(message);
	}
	
	private static AdministrationService admin() {
		return Context.getAdministrationService();
	}
	
	private static String gp(String name, String fallback) {
		String v = admin().getGlobalProperty(name);
		return v == null || v.trim().isEmpty() ? fallback : v;
	}
}

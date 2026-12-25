package org.openmrs.module.phsurveillance.web.controller;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;

import javax.imageio.ImageIO;

import org.junit.Test;
import org.openmrs.module.phsurveillance.page.controller.DeathReviewSupport;

public class DeathReviewSignControllerTest {
	
	private static String png(boolean draw) throws Exception {
		BufferedImage img = new BufferedImage(600, 200, BufferedImage.TYPE_INT_ARGB); // transparent, like a canvas
		if (draw) {
			Graphics2D g = img.createGraphics();
			g.setColor(new Color(13, 27, 74));
			g.setStroke(new BasicStroke(3));
			g.drawLine(40, 150, 200, 40);
			g.drawLine(200, 40, 320, 160);
			g.drawLine(320, 160, 520, 60);
			g.dispose();
		}
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		ImageIO.write(img, "png", out);
		return "data:image/png;base64," + java.util.Base64.getEncoder().encodeToString(out.toByteArray());
	}
	
	@Test
	public void drawn_shouldAcceptARealSignatureAndRefuseAnEmptyBox() throws Exception {
		assertNull(DeathReviewSignController.drawn(png(true)));
		assertNotNull(DeathReviewSignController.drawn(png(false)));
		assertNotNull(DeathReviewSignController.drawn(null));
		assertNotNull(DeathReviewSignController.drawn("data:image/png;base64,not-base64!!"));
		assertNotNull(DeathReviewSignController.drawn("data:image/jpeg;base64,AAAA"));
	}
	
	@Test
	public void qrDataUri_shouldGiveAReadablePng() throws Exception {
		String uri = DeathReviewSupport
		        .qrDataUri("https://emr.example.org/openmrs/module/phsurveillance/deathReviewSign.form?t="
		                + "0123456789abcdef0123456789abcdef0123456789abcdef");
		assertTrue(uri.startsWith("data:image/png;base64,"));
		BufferedImage img = ImageIO.read(new ByteArrayInputStream(java.util.Base64.getDecoder().decode(
		    uri.substring(uri.indexOf(',') + 1))));
		assertTrue(img.getWidth() > 150);
		assertEquals(img.getWidth(), img.getHeight());
	}
	
	@Test
	public void esc_shouldEscapeHtml() {
		assertEquals("&lt;b&gt;&quot;A&quot; &amp; &#39;B&#39;&lt;/b&gt;",
		    DeathReviewSignController.esc("<b>\"A\" & 'B'</b>"));
	}
	
	@Test
	public void reach_tellsWhichPhonesCanOpenTheLink() {
		String path = "/openmrs/module/phsurveillance/deathReviewSign.form?t=abc";
		org.junit.Assert.assertEquals("local",
		    org.openmrs.module.phsurveillance.page.controller.DeathReviewSupport.reach("http://localhost:8080" + path));
		org.junit.Assert.assertEquals("local",
		    org.openmrs.module.phsurveillance.page.controller.DeathReviewSupport.reach("http://127.0.0.1:8080" + path));
		org.junit.Assert.assertEquals("private",
		    org.openmrs.module.phsurveillance.page.controller.DeathReviewSupport.reach("http://192.168.1.20:8080" + path));
		org.junit.Assert.assertEquals("private",
		    org.openmrs.module.phsurveillance.page.controller.DeathReviewSupport.reach("http://172.20.0.5" + path));
		org.junit.Assert.assertEquals("public",
		    org.openmrs.module.phsurveillance.page.controller.DeathReviewSupport.reach("http://197.243.0.43:8080" + path));
		org.junit.Assert.assertEquals("public",
		    org.openmrs.module.phsurveillance.page.controller.DeathReviewSupport.reach("https://emr.hospital.rw" + path));
	}
	
	@org.junit.Test
	public void normalizeSigningAddress_shouldMakeABarePublicAddressAnEncryptedLink() {
		org.junit.Assert.assertEquals("https://41.186.12.34:8443/openmrs",
		    org.openmrs.module.phsurveillance.page.controller.DeathReviewSupport.normalizeSigningAddress(
		        " 41.186.12.34:8443/ ", "/openmrs"));
		org.junit.Assert.assertEquals("https://emr.hospital.rw/emr",
		    org.openmrs.module.phsurveillance.page.controller.DeathReviewSupport.normalizeSigningAddress(
		        "https://emr.hospital.rw/emr", "/openmrs"));
		org.junit.Assert.assertEquals("http://41.186.12.34:8080/openmrs",
		    org.openmrs.module.phsurveillance.page.controller.DeathReviewSupport.normalizeSigningAddress(
		        "http://41.186.12.34:8080", "/openmrs"));
		org.junit.Assert.assertEquals("",
		    org.openmrs.module.phsurveillance.page.controller.DeathReviewSupport.normalizeSigningAddress("  ", "/openmrs"));
	}
	
	@org.junit.Test(expected = IllegalArgumentException.class)
	public void normalizeSigningAddress_shouldRefuseGarbage() {
		org.openmrs.module.phsurveillance.page.controller.DeathReviewSupport.normalizeSigningAddress("http:// bad",
		    "/openmrs");
	}
	
	@org.junit.Test
	public void whiteListed_shouldMatchPathsAndWildcards() {
		String path = "/module/phsurveillance/handoverSign.form";
		org.junit.Assert.assertTrue(org.openmrs.module.phsurveillance.page.controller.HandoverAdminPageController
		        .whiteListed("/login.htm, " + path, path));
		org.junit.Assert.assertTrue(org.openmrs.module.phsurveillance.page.controller.HandoverAdminPageController
		        .whiteListed("/module/phsurveillance/*", path));
		org.junit.Assert.assertTrue(org.openmrs.module.phsurveillance.page.controller.HandoverAdminPageController
		        .whiteListed("/module/**", path));
		org.junit.Assert.assertFalse(org.openmrs.module.phsurveillance.page.controller.HandoverAdminPageController
		        .whiteListed("/module/phsurveillance/deathReviewSign.form", path));
		org.junit.Assert.assertFalse(org.openmrs.module.phsurveillance.page.controller.HandoverAdminPageController
		        .whiteListed(null, path));
	}
}

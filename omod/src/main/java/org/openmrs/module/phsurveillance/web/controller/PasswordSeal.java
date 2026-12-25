package org.openmrs.module.phsurveillance.web.controller;

import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.SecureRandom;
import java.security.interfaces.RSAPublicKey;

import javax.crypto.Cipher;

/**
 * Keeps the EMR password typed on a phone secret on servers without HTTPS. The signing page
 * encrypts "link code + new line + password" with this server's RSA public key (in the browser),
 * and only the server can open it. The link code inside must be the page's own one-time link, so a
 * captured value cannot be reused on another link. The key pair lives in memory and is renewed at
 * each restart (a page opened before a restart must be reloaded).
 */
final class PasswordSeal {
	
	private static KeyPair keys;
	
	private PasswordSeal() {
	}
	
	static synchronized KeyPair keys() {
		if (keys == null)
			try {
				KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
				generator.initialize(2048, new SecureRandom());
				keys = generator.generateKeyPair();
			}
			catch (java.security.GeneralSecurityException e) {
				throw new IllegalStateException("RSA is not available", e);
			}
		return keys;
	}
	
	static String modulusHex() {
		return ((RSAPublicKey) keys().getPublic()).getModulus().toString(16);
	}
	
	static String exponentHex() {
		return ((RSAPublicKey) keys().getPublic()).getPublicExponent().toString(16);
	}
	
	/** The password inside a sealed value, or null when it is not valid for this link code. */
	static String open(String sealed, String token) {
		if (sealed == null || sealed.isEmpty() || token == null)
			return null;
		try {
			Cipher cipher = Cipher.getInstance("RSA/ECB/PKCS1Padding");
			cipher.init(Cipher.DECRYPT_MODE, keys().getPrivate());
			String message = new String(cipher.doFinal(java.util.Base64.getDecoder().decode(sealed.trim())),
			        StandardCharsets.UTF_8);
			int newline = message.indexOf('\n');
			if (newline < 0 || !message.substring(0, newline).equals(token))
				return null;
			return message.substring(newline + 1);
		}
		catch (Exception e) {
			return null;
		}
	}
	
	/** Attributes the password field carries so the page can seal what is typed. */
	static String fieldAttributes() {
		return " data-n=\"" + modulusHex() + "\" data-e=\"" + exponentHex() + "\"";
	}
	
	static BigInteger modulus() {
		return ((RSAPublicKey) keys().getPublic()).getModulus();
	}
}

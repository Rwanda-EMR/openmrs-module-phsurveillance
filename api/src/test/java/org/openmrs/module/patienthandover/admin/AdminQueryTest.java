package org.openmrs.module.patienthandover.admin;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

public class AdminQueryTest {
	
	private static String prefix(String reference) {
		AdminQuery q = new AdminQuery();
		q.reference = reference;
		return q.uuidPrefix();
	}
	
	@Test
	public void uuidPrefix_shouldReadReferencesAndUuids() {
		assertNull(prefix(null));
		assertEquals("1a2b3c4d", prefix("HX-1A2B3C4D"));
		assertEquals("1a2b3c4d", prefix("lab-1a2b3c4d"));
		assertEquals("1a2b3c4d", prefix("1a2b3c4d-0000-1111-2222-333344445555"));
		assertEquals("1a2b", prefix(" 1A2B "));
		assertEquals("#none#", prefix("not a ref"));
	}
}

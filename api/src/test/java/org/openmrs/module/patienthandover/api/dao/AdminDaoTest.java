package org.openmrs.module.patienthandover.api.dao;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.Date;

import org.junit.Test;
import org.openmrs.module.patienthandover.admin.AdminRecord;

public class AdminDaoTest {
	
	@Test
	public void statusCondition_shouldMatchEachRecordType() {
		assertEquals("h.cancelled = 1", AdminDao.statusCondition("PATIENT", "CANCELLED"));
		assertEquals("h.cancelled = 0 and h.acknowledged = 0", AdminDao.statusCondition("PATIENT", "PENDING"));
		assertEquals("h.date_cancelled is null and h.acknowledged = 1", AdminDao.statusCondition("PHARMACY", "RECEIVED"));
		assertEquals("h.status = 'PENDING'", AdminDao.statusCondition("LABORATORY", "PENDING"));
		assertNull(AdminDao.statusCondition("FLASH", "PENDING"));
		assertNull(AdminDao.statusCondition("PATIENT", null));
		assertEquals("FlashReport", AdminDao.entity("FLASH"));
	}
	
	@Test(expected = IllegalArgumentException.class)
	public void entity_shouldRejectUnknownTypes() {
		AdminDao.entity("USERS; drop table");
	}
	
	@Test
	public void record_shouldReadOneQueryRow() {
		Date when = new Date(0);
		AdminRecord r = AdminDao.record("PATIENT", new Object[] { "469039fb-1111-2222-3333-444455556666", when, "Maternity",
		        "Neonatology", "DAY", "PENDING", 3L, "Jane Doe", 7, "John Roe", "IPD", (byte) 0, null, null, null });
		assertEquals("HX-469039FB", r.reference);
		assertEquals("Maternity → Neonatology", r.location);
		assertEquals(3, r.items);
		assertEquals(Integer.valueOf(7), r.receiverId);
		assertFalse(r.voided);
		
		AdminRecord f = AdminDao.record("FLASH", new Object[] { "abcd1234-0000", when, "Maternity", null, "DAY", "SAVED",
		        null, "Jane Doe", null, null, "MATERNITY", Boolean.TRUE, "duplicate", when, "Admin" });
		assertEquals("FR-ABCD1234", f.reference);
		assertEquals(0, f.items);
		assertTrue(f.voided);
		assertEquals("Maternity", f.location);
	}
	
	@Test
	public void flag_shouldReadDatabaseBooleans() {
		assertTrue(AdminDao.flag(1));
		assertTrue(AdminDao.flag(Boolean.TRUE));
		assertTrue(AdminDao.flag(new byte[] { 1 }));
		assertFalse(AdminDao.flag(0L));
		assertFalse(AdminDao.flag(null));
	}
}

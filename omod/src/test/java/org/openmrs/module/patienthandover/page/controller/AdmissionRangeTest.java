package org.openmrs.module.patienthandover.page.controller;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.text.SimpleDateFormat;
import java.util.Calendar;

import org.junit.Test;

public class AdmissionRangeTest {
	
	private final SimpleDateFormat day = new SimpleDateFormat("yyyy-MM-dd HH:mm");
	
	@Test
	public void parse_shouldIncludeTheWholeLastDay() {
		LocationHandoverPageController.AdmissionRange range = LocationHandoverPageController.AdmissionRange.parse(
		    "2026-11-01", "2026-11-10");
		assertTrue(range.isActive());
		assertEquals("2026-11-01 00:00", day.format(range.from));
		assertEquals("2026-11-11 00:00", day.format(range.toExclusive));
		assertEquals("2026-11-10", range.toText);
	}
	
	@Test
	public void parse_shouldSwapReversedDates() {
		LocationHandoverPageController.AdmissionRange range = LocationHandoverPageController.AdmissionRange.parse(
		    "2026-11-10", "2026-11-01");
		assertEquals("2026-11-01", range.fromText);
		assertEquals("2026-11-10", range.toText);
	}
	
	@Test
	public void parse_shouldBeInactiveForMissingOrInvalidDates() {
		LocationHandoverPageController.AdmissionRange range = LocationHandoverPageController.AdmissionRange.parse(null,
		    "not-a-date");
		assertFalse(range.isActive());
		assertNull(range.from);
		assertNull(range.toExclusive);
		assertEquals("", range.fromText);
		assertEquals("", range.toText);
	}
	
	@Test
	public void parse_shouldAllowASingleBound() {
		LocationHandoverPageController.AdmissionRange range = LocationHandoverPageController.AdmissionRange.parse(
		    "2026-11-05", "");
		assertTrue(range.isActive());
		assertEquals("2026-11-05 00:00", day.format(range.from));
		assertNull(range.toExclusive);
	}
	
	@Test
	public void parseRecentDays_shouldDefaultToFourAndClamp() {
		assertEquals(4, LocationHandoverPageController.parseRecentDays(null));
		assertEquals(4, LocationHandoverPageController.parseRecentDays(""));
		assertEquals(4, LocationHandoverPageController.parseRecentDays("abc"));
		assertEquals(4, LocationHandoverPageController.parseRecentDays("0"));
		assertEquals(7, LocationHandoverPageController.parseRecentDays(" 7 "));
		assertEquals(365, LocationHandoverPageController.parseRecentDays("10000"));
	}
	
	@Test
	public void recentEncounterSince_shouldStartAtMidnightNDaysAgo() {
		Calendar expected = Calendar.getInstance();
		expected.add(Calendar.DAY_OF_MONTH, -4);
		assertEquals(new SimpleDateFormat("yyyy-MM-dd").format(expected.getTime()) + " 00:00",
		    day.format(LocationHandoverPageController.recentEncounterSince(4)));
	}
}

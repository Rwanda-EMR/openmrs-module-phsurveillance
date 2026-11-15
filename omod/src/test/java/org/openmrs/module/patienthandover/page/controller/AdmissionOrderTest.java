package org.openmrs.module.patienthandover.page.controller;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.Test;

public class AdmissionOrderTest {
	
	private static final long DAY = 24L * 3600 * 1000;
	
	@Test
	public void sortByAdmissionNewestFirst_shouldPutNewestFirstAndUnknownLast() {
		Map<Integer, Date> admissions = new HashMap<Integer, Date>();
		admissions.put(1, new Date(10 * DAY));
		admissions.put(2, new Date(30 * DAY));
		admissions.put(4, new Date(20 * DAY));
		List<Integer> ids = new ArrayList<Integer>(Arrays.asList(1, 3, 2, 4));
		LocationHandoverPageController.sortByAdmissionNewestFirst(ids, admissions);
		assertEquals(Arrays.asList(2, 4, 1, 3), ids);
	}
	
	@Test
	public void admittedWithin_shouldUseInclusiveDayBounds() {
		LocationHandoverPageController.AdmissionRange range = LocationHandoverPageController.AdmissionRange.parse(
		    "2026-11-05", "2026-11-05");
		assertTrue(LocationHandoverPageController.admittedWithin(new Date(range.from.getTime() + 3600 * 1000), range));
		assertFalse(LocationHandoverPageController.admittedWithin(range.toExclusive, range));
		assertFalse(LocationHandoverPageController.admittedWithin(null, range));
	}
}

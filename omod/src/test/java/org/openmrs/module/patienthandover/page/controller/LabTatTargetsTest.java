package org.openmrs.module.patienthandover.page.controller;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.LinkedHashMap;
import java.util.Map;

import org.junit.Test;
import org.openmrs.module.patienthandover.lab.LabReports;

public class LabTatTargetsTest {
	
	@Test
	public void targets_shouldRoundTripThroughTheSetting() {
		Map<Integer, Double> targets = new LinkedHashMap<Integer, Double>();
		targets.put(1019, 0.5);
		targets.put(1015, 2.0);
		String text = LabReportSupport.writeTargets(24, targets);
		assertEquals("default=24, 1015=2, 1019=0.5", text);
		
		LabReports.Options options = new LabReports.Options();
		LabReportSupport.readTargets(text, options);
		assertEquals(24, options.defaultTargetHours, 0);
		assertEquals(Double.valueOf(2), options.targets.get(1015));
		assertEquals(Double.valueOf(0.5), options.targets.get(1019));
	}
	
	@Test
	public void hours_shouldAcceptMinutesHoursAndRejectNonsense() {
		assertTrue(Double.isNaN(LabTatTargetsPageController.hours("  ", "h", "x")));
		assertEquals(1.5, LabTatTargetsPageController.hours("1,5", "h", "x"), 0);
		assertEquals(0.5, LabTatTargetsPageController.hours("30", "min", "x"), 0);
		assertEquals(0.3333, LabTatTargetsPageController.hours("20", "min", "x"), 0);
		for (String bad : new String[] { "0", "-2", "abc", "721" })
			try {
				LabTatTargetsPageController.hours(bad, "h", "Target");
				throw new AssertionError("accepted " + bad);
			}
			catch (IllegalArgumentException expected) {}
	}
	
	@Test
	public void returnTo_shouldOnlyGoBackToTheReportsPage() {
		assertEquals("laboratoryReports.page?report=tat&from=2026-11-01&to=2026-11-15",
		    LabTatTargetsPageController.returnTo("report=tat&from=2026-11-01&to=2026-11-15"));
		assertEquals("labTatTargets.page", LabTatTargetsPageController.returnTo(null));
		assertEquals("labTatTargets.page?show=own&page=2&q=cbc",
		    LabTatTargetsPageController.returnTo("show=own&page=2&q=cbc"));
		assertEquals("labTatTargets.page", LabTatTargetsPageController.returnTo("x=1/../../evil?y"));
	}
}

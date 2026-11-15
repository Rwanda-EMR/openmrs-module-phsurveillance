package org.openmrs.module.patienthandover.page.controller;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class HandoverAdminTest {
	
	@Test
	public void returnQuery_shouldKeepSafeFiltersOnly() {
		assertEquals("tab=records&type=PHARMACY&page=2",
		    HandoverAdminPageController.returnQuery("records", "type=PHARMACY&page=2"));
		assertEquals("tab=records", HandoverAdminPageController.returnQuery("records", "x=1/../evil?<script>"));
		assertEquals("tab=drafts", HandoverAdminPageController.returnQuery("drafts", "tab=settings"));
		assertEquals("tab=overview", HandoverAdminPageController.returnQuery("overview", null));
	}
}

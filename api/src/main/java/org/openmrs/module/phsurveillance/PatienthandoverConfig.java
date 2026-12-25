/**
 * This Source Code Form is subject to the terms of the Mozilla Public License,
 * v. 2.0. If a copy of the MPL was not distributed with this file, You can
 * obtain one at http://mozilla.org/MPL/2.0/. OpenMRS is also distributed under
 * the terms of the Healthcare Disclaimer located at http://openmrs.org/license.
 *
 * Copyright (C) OpenMRS Inc. OpenMRS is a registered trademark and the OpenMRS
 * graphic logo is a trademark of OpenMRS Inc.
 */
package org.openmrs.module.phsurveillance;

import org.springframework.stereotype.Component;

/**
 * Contains module's config.
 */
@Component("phsurveillance.PatienthandoverConfig")
public class PatienthandoverConfig {
	
	public final static String MODULE_PRIVILEGE = "PH Surveillance Privilege";
	
	public final static String PRIVILEGE_VIEW = "PH Surveillance: View";
	
	public final static String PRIVILEGE_CREATE = "PH Surveillance: Create";
	
	public final static String PRIVILEGE_RECEIVE = "PH Surveillance: Receive";
	
	public final static String PRIVILEGE_COMPLETE_TASKS = "PH Surveillance: Complete Tasks";
	
	public final static String PRIVILEGE_VIEW_REPORTS = "PH Surveillance: View Reports";
	
	public final static String PRIVILEGE_EXPORT_REPORTS = "PH Surveillance: Export Reports";
	
	public final static String PRIVILEGE_VIEW_ALL_PROVIDERS = "PH Surveillance: View All Providers";
	
	public final static String PRIVILEGE_MANAGE = "PH Surveillance: Manage";
	
	/** The Handover Administration page: all records, settings, roles, drafts, audit log. */
	public final static String PRIVILEGE_ADMINISTER = "PH Surveillance: Administer";
	
	public final static String PRIVILEGE_CANCEL = "PH Surveillance: Cancel";
	
	public final static String PRIVILEGE_EDIT = "PH Surveillance: Edit";
	
	/**
	 * Child (under 5) death review: open the list of deaths, start a review, fill the death review
	 * form and sign as a member or chair of the review committee.
	 */
	public final static String PRIVILEGE_DEATH_REVIEW = "PH Surveillance: Death Review";
	
	/**
	 * Hours an unsent handover draft is kept. A draft only protects what the user is entering
	 * against an accidental reload, crash or session timeout; after this it is discarded.
	 */
	public final static String GP_DRAFT_MAX_AGE_HOURS = "phsurveillance.draft.maxAgeHours";
	
	public final static int DEFAULT_DRAFT_MAX_AGE_HOURS = 12;
	
	/**
	 * True when the current user may use the SBAR "Why?" explanation: only the System Developer
	 * role (OpenMRS super user), because it shows settings and concept UUIDs.
	 */
	public static boolean canExplainSbar() {
		org.openmrs.User user = org.openmrs.api.context.Context.getAuthenticatedUser();
		return user != null && user.isSuperUser();
	}
	
	/** The configured draft lifetime in hours (at least 1). */
	public static int draftMaxAgeHours() {
		try {
			String value = org.openmrs.api.context.Context.getAdministrationService().getGlobalProperty(
			    GP_DRAFT_MAX_AGE_HOURS, String.valueOf(DEFAULT_DRAFT_MAX_AGE_HOURS));
			return Math.max(1, Integer.parseInt(value.trim()));
		}
		catch (RuntimeException e) {
			return DEFAULT_DRAFT_MAX_AGE_HOURS;
		}
	}
}

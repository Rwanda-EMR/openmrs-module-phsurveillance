package org.openmrs.module.phsurveillance.domain;

import java.util.ArrayList;
import java.util.List;

import org.openmrs.BaseOpenmrsMetadata;

/**
 * A form workspace, e.g. "Maternity Forms" or "Neonatal Forms": a page, opened for a patient, with
 * sections of buttons, each button opening one of the server's forms (its own Save, the latest
 * encounter of the visit). The sections and buttons are kept as JSON in {@link #getDefinition()}
 * (see {@code FormWorkspaceDefinition}). It can be limited to users with a privilege and to login
 * locations.
 */
public class FormWorkspace extends BaseOpenmrsMetadata {
	
	/** Open form workspaces for a patient (the patient dashboard link). */
	public static final String PRIVILEGE_USE = "PH Surveillance: Form Workspaces";
	
	/** Create, change, retire, export and import form workspaces. */
	public static final String PRIVILEGE_MANAGE = "PH Surveillance: Manage Form Workspaces";
	
	private Integer id;
	
	/** Extra privilege a user needs to open this workspace, or null. */
	private String requiredPrivilege;
	
	/** Login locations (uuids, comma separated) where it is offered; null or empty = everywhere. */
	private String locationUuids;
	
	/** Sections and buttons, JSON. */
	private String definition;
	
	@Override
	public Integer getId() {
		return id;
	}
	
	@Override
	public void setId(Integer id) {
		this.id = id;
	}
	
	public String getRequiredPrivilege() {
		return requiredPrivilege;
	}
	
	public void setRequiredPrivilege(String requiredPrivilege) {
		this.requiredPrivilege = requiredPrivilege;
	}
	
	public String getLocationUuids() {
		return locationUuids;
	}
	
	public void setLocationUuids(String locationUuids) {
		this.locationUuids = locationUuids;
	}
	
	public String getDefinition() {
		return definition;
	}
	
	public void setDefinition(String definition) {
		this.definition = definition;
	}
	
	/** The location uuids as a list (empty = everywhere). */
	public List<String> getLocationUuidList() {
		List<String> out = new ArrayList<String>();
		if (locationUuids != null)
			for (String s : locationUuids.split(",")) {
				s = s.trim();
				if (!s.isEmpty() && !out.contains(s))
					out.add(s);
			}
		return out;
	}
}

package org.openmrs.module.phsurveillance.domain;

import java.util.ArrayList;
import java.util.Date;
import java.util.List;

import org.openmrs.BaseOpenmrsObject;
import org.openmrs.User;

/**
 * One form import (a package of forms exported on another server with Form Workspaces): what was
 * done, the report of the checks, and a backup of what it replaced (the forms as they were and the
 * configuration files), so that the import can be undone.
 */
public class FormImport extends BaseOpenmrsObject {
	
	/** Export forms to a package and import packages (creates concepts, forms, encounter types). */
	public static final String PRIVILEGE = "PH Surveillance: Import and Export Forms";
	
	private Integer id;
	
	private String fileName;
	
	private String checksum;
	
	/** Server (hospital) the package was exported on. */
	private String source;
	
	/** One line: forms installed, concepts created. */
	private String summary;
	
	/** The checks and what was done, plain text. */
	private String report;
	
	/** JSON: forms as they were before, forms created, configuration files as they were. */
	private String backup;
	
	private User creator;
	
	private Date dateCreated;
	
	private Boolean undone = false;
	
	private User undoneBy;
	
	private Date dateUndone;
	
	/** Not saved: configuration files to write once the transaction is committed: {path, content}. */
	private transient List<String[]> filesToWrite = new ArrayList<String[]>();
	
	/** Not saved: notes for the user (test results, warnings found while installing). */
	private transient List<String> notes = new ArrayList<String>();
	
	@Override
	public Integer getId() {
		return id;
	}
	
	@Override
	public void setId(Integer id) {
		this.id = id;
	}
	
	public String getFileName() {
		return fileName;
	}
	
	public void setFileName(String fileName) {
		this.fileName = fileName;
	}
	
	public String getChecksum() {
		return checksum;
	}
	
	public void setChecksum(String checksum) {
		this.checksum = checksum;
	}
	
	public String getSource() {
		return source;
	}
	
	public void setSource(String source) {
		this.source = source;
	}
	
	public String getSummary() {
		return summary;
	}
	
	public void setSummary(String summary) {
		this.summary = summary;
	}
	
	public String getReport() {
		return report;
	}
	
	public void setReport(String report) {
		this.report = report;
	}
	
	public String getBackup() {
		return backup;
	}
	
	public void setBackup(String backup) {
		this.backup = backup;
	}
	
	public User getCreator() {
		return creator;
	}
	
	public void setCreator(User creator) {
		this.creator = creator;
	}
	
	public Date getDateCreated() {
		return dateCreated;
	}
	
	public void setDateCreated(Date dateCreated) {
		this.dateCreated = dateCreated;
	}
	
	public Boolean getUndone() {
		return undone;
	}
	
	public void setUndone(Boolean undone) {
		this.undone = undone;
	}
	
	public User getUndoneBy() {
		return undoneBy;
	}
	
	public void setUndoneBy(User undoneBy) {
		this.undoneBy = undoneBy;
	}
	
	public Date getDateUndone() {
		return dateUndone;
	}
	
	public void setDateUndone(Date dateUndone) {
		this.dateUndone = dateUndone;
	}
	
	public List<String[]> getFilesToWrite() {
		if (filesToWrite == null)
			filesToWrite = new ArrayList<String[]>();
		return filesToWrite;
	}
	
	public List<String> getNotes() {
		if (notes == null)
			notes = new ArrayList<String>();
		return notes;
	}
}

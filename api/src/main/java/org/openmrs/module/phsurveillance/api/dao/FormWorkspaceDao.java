package org.openmrs.module.phsurveillance.api.dao;

import java.util.ArrayList;
import java.util.List;

import org.hibernate.criterion.Order;
import org.hibernate.criterion.Restrictions;
import org.openmrs.api.db.hibernate.DbSession;
import org.openmrs.api.db.hibernate.DbSessionFactory;
import org.openmrs.module.phsurveillance.domain.FormWorkspace;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Repository;

/** Data access of form workspaces (see {@link FormWorkspace}). */
@Repository("phsurveillance.FormWorkspaceDao")
public class FormWorkspaceDao {
	
	@Autowired
	private DbSessionFactory sessionFactory;
	
	private DbSession session() {
		return sessionFactory.getCurrentSession();
	}
	
	@SuppressWarnings("unchecked")
	public List<FormWorkspace> getAll(boolean includeRetired) {
		org.hibernate.Criteria c = session().createCriteria(FormWorkspace.class);
		if (!includeRetired)
			c.add(Restrictions.eq("retired", false));
		c.addOrder(Order.asc("retired")).addOrder(Order.asc("name"));
		return c.list();
	}
	
	public FormWorkspace getByUuid(String uuid) {
		return (FormWorkspace) session().createCriteria(FormWorkspace.class).add(Restrictions.eq("uuid", uuid))
		        .uniqueResult();
	}
	
	public FormWorkspace save(FormWorkspace workspace) {
		session().saveOrUpdate(workspace);
		return workspace;
	}
	
	/**
	 * The forms that can open in a workspace: forms that are not retired and have an HTML form (the
	 * Standard UI opens those). Rows {form id, uuid, name, version, encounter type name,
	 * published}. When the HTML Form Entry table is missing every form that is not retired is
	 * returned.
	 */
	@SuppressWarnings("unchecked")
	public List<Object[]> getFormChoices() {
		String select = "select f.form_id, f.uuid, f.name, f.version, et.name as encounter_type, f.published from form f "
		        + "left join encounter_type et on et.encounter_type_id = f.encounter_type ";
		try {
			return session().createSQLQuery(
			    select + "where f.retired = 0 and exists (select 1 from htmlformentry_html_form h "
			            + "where h.form_id = f.form_id and h.retired = 0) order by f.name").list();
		}
		catch (RuntimeException e) {
			List<Object[]> out = new ArrayList<Object[]>();
			out.addAll(session().createSQLQuery(select + "where f.retired = 0 order by f.name").list());
			return out;
		}
	}
	
	/**
	 * Forms the Form Entry app shows in the patient dashboard's General Actions (form_resource
	 * formentryapp.patientDashboard.overallActions.form.N), not retired: rows {form uuid, form
	 * name, extension JSON}.
	 */
	@SuppressWarnings("unchecked")
	public List<Object[]> getGeneralActionForms() {
		return session().createSQLQuery(
		    "select f.uuid, f.name, fr.value_reference from form_resource fr join form f on f.form_id = fr.form_id "
		            + "where fr.name like 'formentryapp.patientDashboard.overallActions.form.%' and f.retired = 0 "
		            + "order by f.name").list();
	}
	
	// ---- Form import and export ----
	
	/**
	 * Rows of a read query with named parameters (a collection value is expanded as a list). A
	 * single-column result comes as rows of one value.
	 */
	@SuppressWarnings({ "unchecked", "rawtypes" })
	public List<Object[]> rows(String sql, java.util.Map<String, ?> params) {
		org.hibernate.SQLQuery q = session().createSQLQuery(sql);
		if (params != null)
			for (java.util.Map.Entry<String, ?> e : params.entrySet())
				if (e.getValue() instanceof java.util.Collection)
					q.setParameterList(e.getKey(), (java.util.Collection) e.getValue());
				else
					q.setParameter(e.getKey(), e.getValue());
		List<Object[]> out = new ArrayList<Object[]>();
		for (Object r : q.list())
			out.add(r instanceof Object[] ? (Object[]) r : new Object[] { r });
		return out;
	}
	
	/** Runs a change (insert, update) with named parameters; returns the rows changed. */
	public int update(String sql, java.util.Map<String, ?> params) {
		org.hibernate.SQLQuery q = session().createSQLQuery(sql);
		if (params != null)
			for (java.util.Map.Entry<String, ?> e : params.entrySet())
				q.setParameter(e.getKey(), e.getValue());
		return q.executeUpdate();
	}
	
	/**
	 * Stops Hibernate from flushing the whole session before every query (each concept save runs
	 * several lookups; with many objects loaded, that made an import of 100 concepts take 15
	 * minutes). Returns the previous mode for {@link #endBulk(Object)}.
	 */
	public Object startBulk() {
		org.hibernate.FlushMode before = session().getFlushMode();
		session().setFlushMode(org.hibernate.FlushMode.MANUAL);
		return before;
	}
	
	/** Writes what is pending and puts the flush mode back. */
	public void endBulk(Object before) {
		try {
			session().flush();
		}
		finally {
			session().setFlushMode(
			    before instanceof org.hibernate.FlushMode ? (org.hibernate.FlushMode) before : org.hibernate.FlushMode.AUTO);
		}
	}
	
	/**
	 * Forgets a concept loaded in this session and in the second-level cache (after an SQL change).
	 */
	public void evictConcept(org.openmrs.Concept concept) {
		if (concept == null)
			return;
		session().flush();
		session().evict(concept);
		try {
			org.hibernate.Cache cache = sessionFactory.getHibernateSessionFactory().getCache();
			cache.evictEntity(org.openmrs.Concept.class, concept.getConceptId());
			cache.evictEntity(org.openmrs.ConceptNumeric.class, concept.getConceptId());
		}
		catch (RuntimeException ignored) {}
	}
	
	public org.openmrs.module.phsurveillance.domain.FormImport saveFormImport(
	        org.openmrs.module.phsurveillance.domain.FormImport record) {
		session().saveOrUpdate(record);
		return record;
	}
	
	@SuppressWarnings("unchecked")
	public List<org.openmrs.module.phsurveillance.domain.FormImport> getFormImports(int max) {
		return session().createCriteria(org.openmrs.module.phsurveillance.domain.FormImport.class)
		        .addOrder(Order.desc("dateCreated")).setMaxResults(max).list();
	}
	
	public org.openmrs.module.phsurveillance.domain.FormImport getFormImportByUuid(String uuid) {
		return (org.openmrs.module.phsurveillance.domain.FormImport) session()
		        .createCriteria(org.openmrs.module.phsurveillance.domain.FormImport.class)
		        .add(Restrictions.eq("uuid", uuid)).uniqueResult();
	}
	
	/**
	 * Forms that have an HTML form, retired too: {form uuid, name, version, encounter type,
	 * published, retired, last change of the form or its HTML form, description}.
	 */
	public List<Object[]> getHtmlFormList() {
		return rows(
		    "select f.uuid as form_uuid, f.name as form_name, f.version as form_version, et.name as et_name, "
		            + "f.published as published, f.retired as retired, "
		            + "greatest(coalesce(f.date_changed, f.date_created), coalesce(h.date_changed, h.date_created)) as changed, "
		            + "f.description as form_description, "
		            + "(h.xml_data like '%<htmlformflowsheet%' or h.xml_data like '%<encounterForm%') as flowsheet "
		            + "from form f join htmlformentry_html_form h on h.form_id = f.form_id "
		            + "left join encounter_type et on et.encounter_type_id = f.encounter_type order by f.retired, f.name",
		    null);
	}
}

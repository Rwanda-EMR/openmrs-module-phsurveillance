package org.openmrs.module.phsurveillance.lab;

import java.util.LinkedHashSet;
import java.util.Set;

import org.openmrs.Concept;
import org.openmrs.OrderType;
import org.openmrs.api.AdministrationService;
import org.openmrs.api.context.Context;

/**
 * Laboratory settings shared with the RwandaEMR / pihapps lab workflow (and, on older servers, the
 * Laboratory Management module), read the same way pihapps reads them.
 */
public final class LabOrderSettings {
	
	/** Setting names tried in order for the lab order type, as pihapps does. */
	public static final String[] ORDER_TYPE_SETTINGS = { "pihapps.labs.labOrderType", "labworkflowowa.testOrderType",
	        "laboratorymanagement.orderType.labOrderTypeId" };
	
	/** The core "Test Order" type, pihapps' default when none of the settings is filled in. */
	public static final String DEFAULT_ORDER_TYPE_UUID = "52a447d3-a64a-11e3-9aeb-50e549534c5e";
	
	/**
	 * Observations pihapps links to a lab order that are not test results: {setting, fallback
	 * setting, default}. The specimen collection form saves the order number obs against each
	 * order, so without this every collected sample looked as if its results were entered.
	 */
	static final String[][] NON_RESULT_CONCEPTS = {
	        { "pihapps.labs.testOrderNumberConcept", "labworkflowowa.testOrderNumberConcept", null },
	        { "pihapps.labs.labIdentifierConcept", null, "CIEL:162086" },
	        { "pihapps.labs.specimenReceivedDateConcept", null, "PIH:21057" },
	        { "pihapps.labs.resultsDateConcept", null, "PIH:10783" },
	        { "pihapps.labs.estimatedCollectionDateQuestion", "labworkflowowa.estimatedCollectionDateQuestion", null } };
	
	static final String LINKING_CONCEPTS = "pihapps.labs.fulfillerEncounterLinkingConcepts";
	
	private LabOrderSettings() {
	}
	
	/** Id of the laboratory order type, or null when none of the settings names an order type. */
	public static Integer orderTypeId() {
		OrderType type = orderType();
		return type == null ? null : type.getOrderTypeId();
	}
	
	public static OrderType orderType() {
		AdministrationService admin = Context.getAdministrationService();
		for (String setting : ORDER_TYPE_SETTINGS) {
			String value = admin.getGlobalProperty(setting, "").trim();
			if (!value.isEmpty()) {
				OrderType type = findOrderType(value);
				if (type != null)
					return type;
			}
		}
		return findOrderType(DEFAULT_ORDER_TYPE_UUID);
	}
	
	/** Which setting gave the order type, for the administration checks; null when none did. */
	public static String orderTypeSource() {
		AdministrationService admin = Context.getAdministrationService();
		for (String setting : ORDER_TYPE_SETTINGS) {
			String value = admin.getGlobalProperty(setting, "").trim();
			if (!value.isEmpty() && findOrderType(value) != null)
				return setting + " = " + value;
		}
		return findOrderType(DEFAULT_ORDER_TYPE_UUID) != null ? "default Test Order type" : null;
	}
	
	static OrderType findOrderType(String reference) {
		try {
			if (reference.matches("\\d+"))
				return Context.getOrderService().getOrderType(Integer.valueOf(reference));
			OrderType type = Context.getOrderService().getOrderTypeByUuid(reference);
			return type != null ? type : Context.getOrderService().getOrderTypeByName(reference);
		}
		catch (RuntimeException e) {
			return null;
		}
	}
	
	/** Concept ids of observations linked to lab orders that are not results (see above). */
	public static Set<Integer> nonResultConceptIds() {
		AdministrationService admin = Context.getAdministrationService();
		Set<Integer> ids = new LinkedHashSet<Integer>();
		for (String[] c : NON_RESULT_CONCEPTS)
			add(ids, reference(admin, c));
		for (String reference : admin.getGlobalProperty(LINKING_CONCEPTS, "").split(","))
			add(ids, reference.trim());
		return ids;
	}
	
	/**
	 * The pihapps "test order number" concept, whose obs links a specimen collection to its orders.
	 */
	public static Integer orderNumberConceptId() {
		Concept c = concept(reference(Context.getAdministrationService(), NON_RESULT_CONCEPTS[0]));
		return c == null ? null : c.getConceptId();
	}
	
	/** The pihapps Lab ID concept (default CIEL:162086). */
	public static Integer labIdConceptId() {
		Concept c = concept(reference(Context.getAdministrationService(), NON_RESULT_CONCEPTS[1]));
		return c == null ? null : c.getConceptId();
	}
	
	/**
	 * The concepts of {@code pihapps.labs.fulfillerEncounterLinkingConcepts}; empty when the
	 * setting is blank, in which case pihapps links an order to the encounter of any obs saved
	 * against it.
	 */
	public static Set<Integer> linkingConceptIds() {
		Set<Integer> ids = new LinkedHashSet<Integer>();
		for (String reference : Context.getAdministrationService().getGlobalProperty(LINKING_CONCEPTS, "").split(","))
			add(ids, reference.trim());
		return ids;
	}
	
	/** The pihapps "specimen received date" concept. */
	public static Integer receivedDateConceptId() {
		Concept c = concept(reference(Context.getAdministrationService(), NON_RESULT_CONCEPTS[2]));
		return c == null ? null : c.getConceptId();
	}
	
	private static String reference(AdministrationService admin, String[] c) {
		String value = admin.getGlobalProperty(c[0], "").trim();
		if (value.isEmpty() && c[1] != null)
			value = admin.getGlobalProperty(c[1], "").trim();
		if (value.isEmpty() && c[2] != null)
			value = c[2];
		return value;
	}
	
	private static void add(Set<Integer> ids, String reference) {
		Concept concept = concept(reference);
		if (concept != null)
			ids.add(concept.getConceptId());
	}
	
	static Concept concept(String reference) {
		if (reference == null || reference.isEmpty())
			return null;
		try {
			if (reference.matches("\\d+"))
				return Context.getConceptService().getConcept(Integer.valueOf(reference));
			int colon = reference.indexOf(':');
			if (colon > 0 && !reference.matches("[0-9a-fA-F-]{36}"))
				return Context.getConceptService().getConceptByMapping(reference.substring(colon + 1).trim(),
				    reference.substring(0, colon).trim());
			Concept concept = Context.getConceptService().getConceptByUuid(reference);
			return concept != null ? concept : Context.getConceptService().getConcept(reference);
		}
		catch (RuntimeException e) {
			return null;
		}
	}
}

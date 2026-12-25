package org.openmrs.module.phsurveillance.api.impl;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

import org.junit.Test;

/** Which ward a patient is listed in (PatienthandoverServiceImpl.currentPlace). */
public class WardPlaceTest {
	
	private static final int HOSPITAL = 1, MATERNITY = 2, NEONATOLOGY = 3, EMERGENCY = 4, THEATRE = 5;
	
	private static final int ADMISSION = 95, ADMISSION_FORM = 60, TRANSFER = 153, DISCHARGE = 61;
	
	private final Set<Integer> admission = new HashSet<Integer>(Arrays.asList(ADMISSION, ADMISSION_FORM, TRANSFER));
	
	private final Set<Integer> discharge = new HashSet<Integer>(Arrays.asList(DISCHARGE));
	
	/** Viewing a ward under the hospital: the hospital is a parent location. */
	private final Set<Integer> parents = new HashSet<Integer>(Arrays.asList(HOSPITAL));
	
	private Integer place(int latestId, Integer latestLocation, Integer adtId, Integer adtType, Integer adtLocation) {
		return PatienthandoverServiceImpl.currentPlace(latestId, latestLocation, adtId, adtType, adtLocation, admission,
		    discharge, parents);
	}
	
	@Test
	public void babyAdmittedToNeonatology_staysThereWhenProgressNoteIsSavedAtTheHospital() {
		assertEquals(Integer.valueOf(NEONATOLOGY), place(20, HOSPITAL, 10, ADMISSION_FORM, NEONATOLOGY));
	}
	
	@Test
	public void motherAdmittedToMaternity_isNotListedInNeonatologyBecauseOfAPrescriptionThere() {
		assertEquals(Integer.valueOf(MATERNITY), place(20, NEONATOLOGY, 10, ADMISSION, MATERNITY));
	}
	
	@Test
	public void patientInTheatre_staysInTheWard() {
		assertEquals(Integer.valueOf(MATERNITY), place(20, THEATRE, 10, ADMISSION_FORM, MATERNITY));
	}
	
	@Test
	public void transferredPatient_isInTheNewWard() {
		assertEquals(Integer.valueOf(NEONATOLOGY), place(20, MATERNITY, 15, TRANSFER, NEONATOLOGY));
	}
	
	@Test
	public void admittedAtTheHospitalOnly_isListedWhereLastSeen() {
		assertEquals(Integer.valueOf(EMERGENCY), place(20, EMERGENCY, 10, ADMISSION, HOSPITAL));
		assertEquals(Integer.valueOf(HOSPITAL), place(20, HOSPITAL, 10, TRANSFER, HOSPITAL));
	}
	
	@Test
	public void neverAdmitted_isListedWhereLastSeen() {
		assertEquals(Integer.valueOf(EMERGENCY), place(20, EMERGENCY, null, null, null));
	}
	
	@Test
	public void discharged_leavesTheWard() {
		assertNull(place(10, MATERNITY, 10, DISCHARGE, MATERNITY)); // the discharge is the latest encounter
		assertNull(place(20, MATERNITY, 10, DISCHARGE, MATERNITY)); // discharge medicines in the same ward
		assertNull(place(10, HOSPITAL, 10, DISCHARGE, HOSPITAL));
	}
	
	@Test
	public void discharged_thenSeenElsewhere_isListedThere() {
		assertEquals(Integer.valueOf(EMERGENCY), place(20, EMERGENCY, 10, DISCHARGE, MATERNITY));
	}
}

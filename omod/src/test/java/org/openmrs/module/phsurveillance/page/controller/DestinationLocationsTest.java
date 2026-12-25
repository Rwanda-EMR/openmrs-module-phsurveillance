package org.openmrs.module.phsurveillance.page.controller;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import org.junit.Test;
import org.openmrs.Location;

public class DestinationLocationsTest {
	
	private int nextId = 1;
	
	private Location location(String name, Location parent) {
		Location location = new Location(nextId++);
		location.setName(name);
		if (parent != null)
			parent.addChildLocation(location);
		return location;
	}
	
	@Test
	public void destinationLocations_shouldListSubServicesUnderTheirService() {
		Location hospital = location("Hospital", null);
		Location surgery = location("Surgery", hospital);
		Location maternity = location("Maternity", hospital);
		Location postPartum = location("Post Partum C/S", maternity);
		location("Admission", maternity);
		
		Map<Location, String> destinations = LocationHandoverPageController.destinationLocations(postPartum);
		
		List<String> labels = new ArrayList<String>(destinations.values());
		assertEquals(Arrays.asList("Maternity", "    ↳ Admission", "    ↳ Post Partum C/S", "Surgery"), labels);
		assertTrue(destinations.containsKey(surgery));
	}
	
	@Test
	public void destinationLocations_shouldLeaveOutRetiredServicesWithTheirSubServices() {
		Location hospital = location("Hospital", null);
		Location ward = location("Ward", hospital);
		Location closed = location("Closed", hospital);
		closed.setRetired(true);
		location("Closed Annex", closed);
		
		Map<Location, String> destinations = LocationHandoverPageController.destinationLocations(ward);
		
		assertEquals(Arrays.asList("Ward"), new ArrayList<String>(destinations.values()));
	}
	
	@Test
	public void destinationLocations_shouldFallBackToTheLoginLocation() {
		Location alone = location("Standalone", null);
		
		Map<Location, String> destinations = LocationHandoverPageController.destinationLocations(alone);
		
		assertEquals(1, destinations.size());
		assertEquals("Standalone", destinations.get(alone));
	}
}

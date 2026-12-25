package org.openmrs.module.phsurveillance.page.controller;

import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.openmrs.Location;
import org.openmrs.api.context.Context;
import org.openmrs.module.phsurveillance.api.PatienthandoverService;
import org.openmrs.module.phsurveillance.lab.LabDashboard;
import org.openmrs.module.phsurveillance.lab.LabReportData;
import org.openmrs.module.phsurveillance.lab.LabReports;
import org.openmrs.module.phsurveillance.lab.PatientLabOrders;
import org.openmrs.module.phsurveillance.lab.ReportTable;

/** Shared request handling of the laboratory reports page and its CSV download. */
public final class LabReportSupport {
	
	/** Per-test TAT targets, e.g. "default=24, 1015=2, 1019=1" (test concept id = hours). */
	public static final String GP_TAT_TARGETS = "phsurveillance.lab.tatTargets";
	
	/** Longest period one report may cover. */
	public static final int MAX_DAYS = 366;
	
	public final String report;
	
	public final Date from;
	
	public final Date toInclusive;
	
	public final Date toExclusive;
	
	public final String period;
	
	public final Integer wardId;
	
	public final Location hospital;
	
	public String error;
	
	/** Test and answer filter of the "Answers by test" report (null when not chosen). */
	public Integer testId;
	
	public String answer;
	
	/** Patient of the "Patient lab orders" report (null lists the patients). */
	public Integer patientId;
	
	public LabReportSupport(String report, String fromText, String toText, String period, Integer wardId,
	    Location loginLocation) {
		this.report = LabReports.title(report) == null ? "answered" : report;
		this.period = period == null ? "" : period;
		Location root = loginLocation;
		while (root != null && root.getParentLocation() != null)
			root = root.getParentLocation();
		this.hospital = root;
		this.wardId = wardId;
		
		Date today = day(new Date());
		Date start = parse(fromText);
		Date end = parse(toText);
		if ("today".equals(period)) {
			start = today;
			end = today;
		} else if ("week".equals(period)) {
			Calendar c = Calendar.getInstance();
			c.setTime(today);
			c.setFirstDayOfWeek(Calendar.MONDAY);
			c.set(Calendar.DAY_OF_WEEK, Calendar.MONDAY);
			start = c.getTime();
			end = today;
		} else if ("month".equals(period)) {
			Calendar c = Calendar.getInstance();
			c.setTime(today);
			c.set(Calendar.DAY_OF_MONTH, 1);
			start = c.getTime();
			end = today;
		}
		if (end == null)
			end = today;
		if (start == null)
			start = end;
		if (start.after(end)) {
			Date swap = start;
			start = end;
			end = swap;
		}
		Calendar limit = Calendar.getInstance();
		limit.setTime(end);
		limit.add(Calendar.DAY_OF_MONTH, -(MAX_DAYS - 1));
		if (start.before(limit.getTime())) {
			start = limit.getTime();
			error = "A report covers at most " + MAX_DAYS + " days; the start date was moved to " + format(start) + ".";
		}
		this.from = start;
		this.toInclusive = end;
		Calendar c = Calendar.getInstance();
		c.setTime(end);
		c.add(Calendar.DAY_OF_MONTH, 1);
		this.toExclusive = c.getTime();
	}
	
	/** Wards the user can filter on: the departments directly under the hospital. */
	public List<Location> wards() {
		List<Location> wards = new ArrayList<Location>();
		if (hospital != null)
			for (Location child : hospital.getChildLocations(false))
				if (!child.isRetired())
					wards.add(child);
		return wards;
	}
	
	/** The chosen ward (or the whole hospital) with all its sub-locations. */
	public List<Integer> locationIds() {
		Location base = hospital;
		if (wardId != null) {
			Location ward = Context.getLocationService().getLocation(wardId);
			if (ward != null)
				base = ward;
		}
		List<Integer> ids = new ArrayList<Integer>();
		if (base == null)
			return ids;
		ids.add(base.getLocationId());
		for (Location child : base.getDescendantLocations(true))
			ids.add(child.getLocationId());
		return ids;
	}
	
	/** Malaria test concept ids, e.g. "1015,32" (tests whose name contains "malaria" count too). */
	public static final String GP_MALARIA = "phsurveillance.lab.malariaConcepts";
	
	/** Loaded periods kept briefly so moving between reports, CSV and PDF does not reload. */
	private static final long CACHE_MILLIS = 5 * 60 * 1000L;
	
	private static final int CACHE_SIZE = 6;
	
	private static final Map<String, Object[]> CACHE = new LinkedHashMap<String, Object[]>(
	                                                                                       8, 0.75f, true) {
		
		@Override
		protected boolean removeEldestEntry(Map.Entry<String, Object[]> eldest) {
			return size() > CACHE_SIZE;
		}
	};
	
	/** The orders of the period and ward, from the short cache when loaded in the last minutes. */
	public LabReportData data() {
		List<Integer> locations = locationIds();
		String key = from.getTime() + "|" + toExclusive.getTime() + "|" + locations;
		long now = System.currentTimeMillis();
		synchronized (CACHE) {
			Object[] hit = CACHE.get(key);
			if (hit != null && now - (Long) hit[0] < CACHE_MILLIS)
				return (LabReportData) hit[1];
		}
		LabReportData data = Context.getService(PatienthandoverService.class).getLabReportData(from, toExclusive, locations);
		synchronized (CACHE) {
			CACHE.put(key, new Object[] { now, data });
		}
		return data;
	}
	
	public LabReports.Options options(boolean unlimited) {
		LabReports.Options options = new LabReports.Options();
		options.unlimited = unlimited;
		options.testId = testId;
		options.answer = answer == null || answer.trim().isEmpty() ? null : answer.trim();
		options.patientId = PatientLabOrders.CODE.equals(report) ? patientId : null;
		readTargets(Context.getAdministrationService().getGlobalProperty(GP_TAT_TARGETS, ""), options);
		return options;
	}
	
	public ReportTable build(boolean unlimited) {
		return LabReports.build(report, data(), options(unlimited));
	}
	
	public LabDashboard dashboard() {
		Set<Integer> malaria = new HashSet<Integer>();
		for (String id : Context.getAdministrationService().getGlobalProperty(GP_MALARIA, "").split(","))
			try {
				malaria.add(Integer.valueOf(id.trim()));
			}
			catch (NumberFormatException ignored) {}
		return LabDashboard.build(data(), options(false), from, toExclusive, malaria);
	}
	
	/**
	 * Tests answered in the period for the test picker: {concept id, name, answered samples}, by
	 * name.
	 */
	public static List<Object[]> testChoices(LabReportData data) {
		Map<Integer, int[]> counts = new java.util.HashMap<Integer, int[]>();
		for (LabReportData.Order o : data.orders)
			if (!o.cancelled && o.answered() && o.testConceptId != null) {
				int[] c = counts.get(o.testConceptId);
				if (c == null)
					counts.put(o.testConceptId, c = new int[1]);
				c[0]++;
			}
		List<Object[]> choices = new ArrayList<Object[]>();
		for (Map.Entry<Integer, int[]> e : counts.entrySet())
			choices.add(new Object[] { e.getKey(), data.concept(e.getKey()), e.getValue()[0] });
		java.util.Collections.sort(choices, new java.util.Comparator<Object[]>() {
			
			public int compare(Object[] a, Object[] b) {
				return ((String) a[1]).compareToIgnoreCase((String) b[1]);
			}
		});
		return choices;
	}
	
	public String wardName() {
		if (wardId == null)
			return "Whole hospital";
		Location ward = Context.getLocationService().getLocation(wardId);
		return ward == null ? "Whole hospital" : ward.getName();
	}
	
	static void readTargets(String setting, LabReports.Options options) {
		if (setting == null)
			return;
		for (String entry : setting.split(",")) {
			String[] parts = entry.split("=");
			if (parts.length != 2)
				continue;
			try {
				double hours = Double.parseDouble(parts[1].trim());
				if (hours <= 0)
					continue;
				if ("default".equalsIgnoreCase(parts[0].trim()))
					options.defaultTargetHours = hours;
				else
					options.targets.put(Integer.valueOf(parts[0].trim()), hours);
			}
			catch (NumberFormatException ignored) {}
		}
	}
	
	/** The setting text for a default and per-test targets, e.g. "default=24, 1015=1, 1019=0.5". */
	static String writeTargets(double defaultHours, Map<Integer, Double> targets) {
		StringBuilder out = new StringBuilder("default=").append(hoursText(defaultHours));
		for (Map.Entry<Integer, Double> e : new java.util.TreeMap<Integer, Double>(targets).entrySet())
			out.append(", ").append(e.getKey()).append('=').append(hoursText(e.getValue()));
		return out.toString();
	}
	
	static String hoursText(double hours) {
		if (hours == Math.rint(hours))
			return String.valueOf((long) hours);
		return new java.math.BigDecimal(String.valueOf(hours)).stripTrailingZeros().toPlainString();
	}
	
	public static String format(Date date) {
		return new SimpleDateFormat("yyyy-MM-dd").format(date);
	}
	
	private static Date parse(String text) {
		if (text == null || text.trim().isEmpty())
			return null;
		try {
			SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd");
			f.setLenient(false);
			return day(f.parse(text.trim()));
		}
		catch (ParseException e) {
			return null;
		}
	}
	
	private static Date day(Date date) {
		Calendar c = Calendar.getInstance();
		c.setTime(date);
		c.set(Calendar.HOUR_OF_DAY, 0);
		c.set(Calendar.MINUTE, 0);
		c.set(Calendar.SECOND, 0);
		c.set(Calendar.MILLISECOND, 0);
		return c.getTime();
	}
}

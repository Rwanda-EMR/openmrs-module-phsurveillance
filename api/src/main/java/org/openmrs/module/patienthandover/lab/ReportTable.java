package org.openmrs.module.patienthandover.lab;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** A report as a plain table: columns, rows of text, an optional total row and a note. */
public class ReportTable {
	
	public final String code;
	
	public final String title;
	
	public final String description;
	
	public final List<String> columns;
	
	public final List<List<String>> rows = new ArrayList<List<String>>();
	
	public List<String> total;
	
	public String note;
	
	/** Rows not shown because of the display limit. */
	public int hiddenRows;
	
	public ReportTable(String code, String title, String description, String... columns) {
		this.code = code;
		this.title = title;
		this.description = description;
		this.columns = Arrays.asList(columns);
	}
	
	public void add(Object... cells) {
		List<String> row = new ArrayList<String>(cells.length);
		for (Object cell : cells)
			row.add(cell == null ? "-" : String.valueOf(cell));
		rows.add(row);
	}
	
	public String getCode() {
		return code;
	}
	
	public String getTitle() {
		return title;
	}
	
	public String getDescription() {
		return description;
	}
	
	public List<String> getColumns() {
		return columns;
	}
	
	public List<List<String>> getRows() {
		return rows;
	}
	
	public List<String> getTotal() {
		return total;
	}
	
	public String getNote() {
		return note;
	}
	
	public int getHiddenRows() {
		return hiddenRows;
	}
	
	/** CSV text (RFC 4180 quoting). */
	public String toCsv() {
		StringBuilder out = new StringBuilder();
		line(out, columns);
		for (List<String> row : rows)
			line(out, row);
		if (total != null)
			line(out, total);
		return out.toString();
	}
	
	private static void line(StringBuilder out, List<String> cells) {
		for (int i = 0; i < cells.size(); i++) {
			if (i > 0)
				out.append(',');
			String cell = cells.get(i) == null ? "" : cells.get(i);
			if (cell.indexOf(',') >= 0 || cell.indexOf('"') >= 0 || cell.indexOf('\n') >= 0)
				cell = '"' + cell.replace("\"", "\"\"") + '"';
			out.append(cell);
		}
		out.append("\r\n");
	}
}

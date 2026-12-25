package org.openmrs.module.phsurveillance.lab;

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
	
	/** A second, smaller table shown above this one (e.g. answer counts above the samples). */
	public ReportTable summary;
	
	/**
	 * Optional link of each row: the page shows cell {@link #linkColumn} as a link that sets the
	 * request parameter {@link #linkParam} to the row's key. Null when rows are not links.
	 */
	public List<String> rowKeys;
	
	public int linkColumn;
	
	public String linkParam;
	
	/** Adds a row that is a link (see {@link #rowKeys}). */
	public void addLinked(String key, Object... cells) {
		if (rowKeys == null)
			rowKeys = new ArrayList<String>();
		rowKeys.add(key);
		add(cells);
	}
	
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
	
	public ReportTable getSummary() {
		return summary;
	}
	
	public List<String> getRowKeys() {
		return rowKeys;
	}
	
	public int getLinkColumn() {
		return linkColumn;
	}
	
	public String getLinkParam() {
		return linkParam;
	}
	
	/** CSV text (RFC 4180 quoting). */
	public String toCsv() {
		StringBuilder out = new StringBuilder();
		if (summary != null && !summary.rows.isEmpty()) {
			line(out, Arrays.asList(summary.title));
			out.append(summary.toCsv()).append("\r\n");
			line(out, Arrays.asList(title));
		}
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

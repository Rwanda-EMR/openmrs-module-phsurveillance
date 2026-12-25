package org.openmrs.module.phsurveillance.formworkspace;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * A small JSON reader and writer for form workspace definitions (a copy of the flash report reader,
 * plus {@link #write(Object)}): objects become {@link Map}s (keys in order), arrays {@link List}s,
 * strings, numbers ({@link Double}), booleans and null.
 */
final class WorkspaceJson {
	
	private final String text;
	
	private int at;
	
	private WorkspaceJson(String text) {
		this.text = text;
	}
	
	static Object parse(String text) {
		if (text == null)
			throw new IllegalArgumentException("No JSON text.");
		WorkspaceJson json = new WorkspaceJson(text);
		json.space();
		Object value = json.value();
		json.space();
		if (json.at < text.length())
			throw json.error("Unexpected text after the end");
		return value;
	}
	
	private IllegalArgumentException error(String message) {
		return new IllegalArgumentException(message + " at character " + (at + 1) + ".");
	}
	
	private void space() {
		while (at < text.length() && Character.isWhitespace(text.charAt(at)))
			at++;
	}
	
	private char peek() {
		if (at >= text.length())
			throw error("Unexpected end of text");
		return text.charAt(at);
	}
	
	private void expect(char c) {
		if (peek() != c)
			throw error("Expected '" + c + "'");
		at++;
	}
	
	private Object value() {
		char c = peek();
		if (c == '{')
			return object();
		if (c == '[')
			return array();
		if (c == '"')
			return string();
		if (text.startsWith("true", at)) {
			at += 4;
			return Boolean.TRUE;
		}
		if (text.startsWith("false", at)) {
			at += 5;
			return Boolean.FALSE;
		}
		if (text.startsWith("null", at)) {
			at += 4;
			return null;
		}
		if (c == '-' || (c >= '0' && c <= '9'))
			return number();
		throw error("Unexpected '" + c + "'");
	}
	
	private Map<String, Object> object() {
		Map<String, Object> map = new LinkedHashMap<String, Object>();
		expect('{');
		space();
		if (peek() == '}') {
			at++;
			return map;
		}
		while (true) {
			space();
			String key = string();
			space();
			expect(':');
			space();
			map.put(key, value());
			space();
			if (peek() == ',') {
				at++;
				continue;
			}
			expect('}');
			return map;
		}
	}
	
	private List<Object> array() {
		List<Object> list = new ArrayList<Object>();
		expect('[');
		space();
		if (peek() == ']') {
			at++;
			return list;
		}
		while (true) {
			space();
			list.add(value());
			space();
			if (peek() == ',') {
				at++;
				continue;
			}
			expect(']');
			return list;
		}
	}
	
	private String string() {
		expect('"');
		StringBuilder out = new StringBuilder();
		while (true) {
			char c = peek();
			at++;
			if (c == '"')
				return out.toString();
			if (c != '\\') {
				out.append(c);
				continue;
			}
			char e = peek();
			at++;
			switch (e) {
				case 'n':
					out.append('\n');
					break;
				case 't':
					out.append('\t');
					break;
				case 'r':
					out.append('\r');
					break;
				case 'b':
					out.append('\b');
					break;
				case 'f':
					out.append('\f');
					break;
				case 'u':
					if (at + 4 > text.length())
						throw error("Bad \\u escape");
					try {
						out.append((char) Integer.parseInt(text.substring(at, at + 4), 16));
					}
					catch (NumberFormatException ex) {
						throw error("Bad \\u escape");
					}
					at += 4;
					break;
				default:
					out.append(e);
			}
		}
	}
	
	private Double number() {
		int start = at;
		while (at < text.length() && "+-0123456789.eE".indexOf(text.charAt(at)) >= 0)
			at++;
		try {
			return Double.valueOf(text.substring(start, at));
		}
		catch (NumberFormatException e) {
			throw error("Bad number");
		}
	}
	
	/** JSON text of a value made of maps, lists, strings, numbers, booleans and null. */
	static String write(Object value) {
		StringBuilder out = new StringBuilder();
		write(value, out);
		return out.toString();
	}
	
	@SuppressWarnings("unchecked")
	private static void write(Object value, StringBuilder out) {
		if (value == null) {
			out.append("null");
		} else if (value instanceof Map) {
			out.append('{');
			boolean first = true;
			for (Map.Entry<String, Object> e : ((Map<String, Object>) value).entrySet()) {
				if (!first)
					out.append(',');
				first = false;
				quote(e.getKey(), out);
				out.append(':');
				write(e.getValue(), out);
			}
			out.append('}');
		} else if (value instanceof List) {
			out.append('[');
			boolean first = true;
			for (Object o : (List<Object>) value) {
				if (!first)
					out.append(',');
				first = false;
				write(o, out);
			}
			out.append(']');
		} else if (value instanceof Boolean || value instanceof Integer || value instanceof Long) {
			out.append(value);
		} else if (value instanceof Number) {
			double d = ((Number) value).doubleValue();
			out.append(d == Math.rint(d) && !Double.isInfinite(d) ? String.valueOf((long) d) : String.valueOf(d));
		} else {
			quote(value.toString(), out);
		}
	}
	
	private static void quote(String s, StringBuilder out) {
		out.append('"');
		for (int i = 0; i < s.length(); i++) {
			char c = s.charAt(i);
			if (c == '"' || c == '\\')
				out.append('\\').append(c);
			else if (c == '\n')
				out.append("\\n");
			else if (c == '\r')
				out.append("\\r");
			else if (c == '\t')
				out.append("\\t");
			else if (c < 0x20 || c == '<' || c == '>' || c == '&' || c == 0x2028 || c == 0x2029)
				out.append(String.format("\\u%04x", (int) c));
			else
				out.append(c);
		}
		out.append('"');
	}
}

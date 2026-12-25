package org.openmrs.module.phsurveillance.formworkspace;

import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.TreeMap;

import org.openmrs.Form;
import org.openmrs.Patient;
import org.openmrs.api.APIException;
import org.openmrs.api.context.Context;
import org.openmrs.module.Module;
import org.openmrs.module.ModuleClassLoader;
import org.openmrs.module.ModuleFactory;
import org.openmrs.util.OpenmrsClassLoader;

/**
 * The HTML Form Entry module, reached by reflection: the servers run different versions of it, and
 * this module must not depend on one.
 */
public final class HtmlForms {
	
	private static final String PKG = "org.openmrs.module.htmlformentry.";
	
	private HtmlForms() {
	}
	
	static Class<?> type(String name) {
		try {
			return Class.forName(PKG + name, true, OpenmrsClassLoader.getInstance());
		}
		catch (ClassNotFoundException e) {
			throw new APIException("The HTML Form Entry module is not running on this server.");
		}
	}
	
	static Object service() {
		return Context.getService(type("HtmlFormEntryService"));
	}
	
	static Object call(Object target, String method, Object... args) {
		for (Method m : target.getClass().getMethods())
			if (m.getName().equals(method) && m.getParameterTypes().length == args.length) {
				boolean ok = true;
				for (int i = 0; i < args.length; i++)
					if (args[i] != null && !wrap(m.getParameterTypes()[i]).isInstance(args[i]))
						ok = false;
				if (!ok)
					continue;
				try {
					return m.invoke(target, args);
				}
				catch (InvocationTargetException e) {
					throw unwrap(e);
				}
				catch (IllegalAccessException e) {
					throw new APIException(e.getMessage(), e);
				}
			}
		throw new APIException("HTML Form Entry has no " + method + " here (version " + version() + ").");
	}
	
	private static Class<?> wrap(Class<?> c) {
		if (!c.isPrimitive())
			return c;
		return c == boolean.class ? Boolean.class : c == int.class ? Integer.class : c == long.class ? Long.class : c;
	}
	
	static RuntimeException unwrap(Throwable e) {
		Throwable t = e;
		while ((t instanceof InvocationTargetException || t instanceof java.lang.reflect.UndeclaredThrowableException)
		        && t.getCause() != null)
			t = t.getCause();
		if (t instanceof RuntimeException)
			return (RuntimeException) t;
		return new APIException(message(t), t);
	}
	
	/** A readable message of an error and its causes. */
	public static String message(Throwable t) {
		StringBuilder sb = new StringBuilder();
		for (Throwable c = t; c != null && sb.length() < 600; c = c.getCause() == c ? null : c.getCause()) {
			String m = c.getMessage();
			if (m == null || m.trim().isEmpty())
				m = c.getClass().getSimpleName();
			if (sb.indexOf(m) < 0)
				sb.append(sb.length() == 0 ? "" : " / ").append(m);
		}
		return sb.toString();
	}
	
	public static String version() {
		Module m = ModuleFactory.getStartedModuleById("htmlformentry");
		return m == null ? "" : m.getVersion();
	}
	
	/** The HTML form of a form, or null. */
	static Object byForm(Form form) {
		return call(service(), "getHtmlFormByForm", form);
	}
	
	static Object byUuid(String uuid) {
		return call(service(), "getHtmlFormByUuid", uuid);
	}
	
	static String xml(Object htmlForm) {
		return (String) call(htmlForm, "getXmlData");
	}
	
	static void setXml(Object htmlForm, String xml) {
		call(htmlForm, "setXmlData", xml);
	}
	
	static String uuid(Object htmlForm) {
		return (String) call(htmlForm, "getUuid");
	}
	
	static Object create(Form form, String xml, String uuid) {
		try {
			Object h = type("HtmlForm").newInstance();
			call(h, "setForm", form);
			call(h, "setXmlData", xml);
			if (uuid != null)
				call(h, "setUuid", uuid);
			try {
				call(h, "setName", form.getName());
			}
			catch (RuntimeException ignored) {}
			return h;
		}
		catch (InstantiationException e) {
			throw new APIException(e.getMessage(), e);
		}
		catch (IllegalAccessException e) {
			throw new APIException(e.getMessage(), e);
		}
	}
	
	static Object save(Object htmlForm) {
		return call(service(), "saveHtmlForm", htmlForm);
	}
	
	/**
	 * The form's XML ready for another server: ids replaced by uuids (HTML Form Entry's own
	 * export), or the XML as it is when that fails.
	 */
	static String exportXml(Object htmlForm) {
		try {
			Object exporter = type("HtmlFormExporter").getConstructor(type("HtmlForm")).newInstance(htmlForm);
			Object copy = call(exporter, "export", Boolean.FALSE, Boolean.FALSE, Boolean.FALSE, Boolean.FALSE);
			String xml = xml(copy);
			if (xml != null && !xml.trim().isEmpty())
				return xml;
		}
		catch (Exception e) {
			org.apache.commons.logging.LogFactory.getLog(HtmlForms.class).warn(
			    "HTML Form Entry export failed, form XML kept as is: " + e);
		}
		return xml(htmlForm);
	}
	
	/** The tags of HTML Form Entry here: tag -> "module version" that gives it. */
	@SuppressWarnings("unchecked")
	static Map<String, String> tags() {
		Map<String, String> out = new TreeMap<String, String>();
		Map<String, Object> handlers = (Map<String, Object>) call(service(), "getHandlers");
		for (Map.Entry<String, Object> e : handlers.entrySet())
			out.put(e.getKey(), moduleOf(e.getValue()));
		return out;
	}
	
	static String moduleOf(Object o) {
		ClassLoader cl = o == null ? null : o.getClass().getClassLoader();
		if (cl instanceof ModuleClassLoader) {
			Module m = ((ModuleClassLoader) cl).getModule();
			return m.getModuleId() + " " + m.getVersion();
		}
		return "htmlformentry " + version();
	}
	
	/** Started modules: id -> version. */
	static Map<String, String> modules() {
		Map<String, String> out = new LinkedHashMap<String, String>();
		for (Module m : ModuleFactory.getStartedModules())
			out.put(m.getModuleId(), m.getVersion());
		return new TreeMap<String, String>(out);
	}
	
	/**
	 * Opens the form for a patient as HTML Form Entry does (nothing is saved): fails on a tag that
	 * no module gives, a concept that is missing or of the wrong type, and other errors of form
	 * design.
	 */
	static void render(Object htmlForm, Patient patient, Object httpSession) {
		Class<?> sessionType = type("FormEntrySession");
		Class<?> htmlFormType = type("HtmlForm");
		Constructor<?> ctor = null;
		for (Constructor<?> c : sessionType.getConstructors()) {
			Class<?>[] p = c.getParameterTypes();
			if (p.length == 3 && p[0] == Patient.class && p[1] == htmlFormType)
				ctor = c;
		}
		if (ctor == null)
			throw new APIException("This HTML Form Entry version cannot be used to test forms.");
		try {
			Object session = ctor.newInstance(patient, htmlForm, httpSession);
			call(session, "getHtmlToDisplay");
		}
		catch (InvocationTargetException e) {
			throw new APIException(message(e.getCause() == null ? e : e.getCause()), e.getCause());
		}
		catch (InstantiationException e) {
			throw new APIException(message(e), e);
		}
		catch (IllegalAccessException e) {
			throw new APIException(message(e), e);
		}
		catch (RuntimeException e) {
			throw new APIException(message(e), e);
		}
	}
	
	static void clearCaches() {
		try {
			call(service(), "clearConceptMappingCache");
		}
		catch (RuntimeException ignored) {}
	}
}

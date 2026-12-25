package org.openmrs.module.phsurveillance.web;

import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

import groovy.text.SimpleTemplateEngine;
import org.junit.Test;

/**
 * Compiles every .gsp page the way the OpenMRS UI framework does, so a template error (for example
 * a backslash in inline JavaScript, which Groovy treats as its own escape) fails the build instead
 * of the page at run time.
 */
public class GspTemplatesCompileTest {
	
	@Test
	public void allPagesShouldCompile() throws Exception {
		File dir = new File("src/main/webapp/pages");
		File[] pages = dir.listFiles();
		assertTrue("pages folder not found: " + dir.getAbsolutePath(), pages != null && pages.length > 0);
		List<String> errors = new ArrayList<String>();
		SimpleTemplateEngine engine = new SimpleTemplateEngine();
		for (File page : pages) {
			if (!page.getName().endsWith(".gsp"))
				continue;
			try {
				engine.createTemplate(new String(Files.readAllBytes(page.toPath()), StandardCharsets.UTF_8));
			}
			catch (Exception e) {
				errors.add(page.getName() + ": " + e.getMessage());
			}
		}
		if (!errors.isEmpty())
			fail("Templates that do not compile:\n" + String.join("\n", errors));
	}
	
	/**
	 * The UI framework compiles templates with a class loader that cannot see this module's
	 * classes: "org.openmrs.module..." in a template fails at run time (No such property: org).
	 * Load them by name through OpenmrsClassLoader, or put the value in the model from the
	 * controller.
	 */
	@Test
	public void templatesShouldNotNameModuleClassesDirectly() throws Exception {
		java.util.regex.Pattern direct = java.util.regex.Pattern.compile("(?<!['\"])org\\.openmrs\\.module\\.");
		StringBuilder bad = new StringBuilder();
		for (String folder : new String[] { "src/main/webapp/pages", "src/main/webapp/fragments" }) {
			File[] files = new File(folder).listFiles();
			if (files == null)
				continue;
			for (File f : files) {
				if (!f.getName().endsWith(".gsp"))
					continue;
				String text = new String(java.nio.file.Files.readAllBytes(f.toPath()), "UTF-8");
				if (direct.matcher(text).find())
					bad.append(' ').append(f.getName());
			}
		}
		org.junit.Assert.assertEquals("Templates naming module classes directly:" + bad, "", bad.toString());
	}
}

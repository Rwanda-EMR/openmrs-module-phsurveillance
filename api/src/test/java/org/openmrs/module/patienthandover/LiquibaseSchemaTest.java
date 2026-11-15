package org.openmrs.module.patienthandover;

import static org.junit.Assert.assertTrue;

import java.io.File;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;

import javax.xml.XMLConstants;
import javax.xml.transform.stream.StreamSource;
import javax.xml.validation.SchemaFactory;
import javax.xml.validation.Validator;

import org.junit.Assume;
import org.junit.Test;
import org.xml.sax.ErrorHandler;
import org.xml.sax.SAXParseException;

/**
 * OpenMRS refuses to start the module when a changelog breaks the Liquibase schema it declares
 * (dbchangelog-1.9), e.g. an attribute that version does not allow. Checked here so the build fails
 * instead of the server.
 */
public class LiquibaseSchemaTest {
	
	@Test
	public void changelogs_shouldMatchTheirLiquibaseSchema() throws Exception {
		URL xsd = getClass().getClassLoader().getResource("www.liquibase.org/xml/ns/dbchangelog/dbchangelog-1.9.xsd");
		Assume.assumeNotNull(xsd);
		Validator validator = SchemaFactory.newInstance(XMLConstants.W3C_XML_SCHEMA_NS_URI).newSchema(xsd).newValidator();
		final List<String> errors = new ArrayList<String>();
		for (String name : new String[] { "liquibase.xml", "liquibase-repair-1.1.5.xml", "liquibase-repair-1.1.6.xml" }) {
			final String file = name;
			validator.setErrorHandler(new ErrorHandler() {
				
				public void warning(SAXParseException e) {
				}
				
				public void error(SAXParseException e) {
					errors.add(file + ":" + e.getLineNumber() + ": " + e.getMessage());
				}
				
				public void fatalError(SAXParseException e) {
					error(e);
				}
			});
			validator.validate(new StreamSource(new File("src/main/resources/" + name)));
		}
		assertTrue(errors.toString(), errors.isEmpty());
	}
}

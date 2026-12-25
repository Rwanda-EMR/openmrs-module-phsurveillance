package org.openmrs.module.phsurveillance.web.controller;

import java.io.IOException;
import java.util.List;
import java.util.Map;

import javax.servlet.http.HttpServletResponse;

import org.openmrs.Form;
import org.openmrs.api.APIException;
import org.openmrs.api.context.Context;
import org.openmrs.module.phsurveillance.domain.FormWorkspace;
import org.openmrs.module.phsurveillance.page.controller.DashboardLinks;
import org.openmrs.module.phsurveillance.page.controller.FormWorkspacesPageController;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * Where a form shows outside the workspaces (dashboard links), and the switch that hides it there
 * so it opens only from workspaces. GET lists the links; POST with shown=false hides them,
 * shown=true shows them again.
 */
@Controller
@RequestMapping("module/phsurveillance/formVisibility.form")
public class FormVisibilityController {
	
	/** App Framework's own privilege to switch apps and links on or off. */
	static final String[] PROXY = { "App: coreapps.systemAdministration", "Manage Apps", "Get Forms",
	        "Get Global Properties" };
	
	@RequestMapping(method = RequestMethod.GET)
	public void get(@RequestParam("formUuid") String formUuid, HttpServletResponse response) throws IOException {
		run(formUuid, null, response);
	}
	
	@RequestMapping(method = RequestMethod.POST)
	public void post(@RequestParam("formUuid") String formUuid, @RequestParam("shown") boolean shown,
	        HttpServletResponse response) throws IOException {
		run(formUuid, shown, response);
	}
	
	private void run(String formUuid, Boolean shown, HttpServletResponse response) throws IOException {
		response.setContentType("application/json");
		response.setCharacterEncoding("UTF-8");
		response.setHeader("Cache-Control", "no-store");
		if (!Context.isAuthenticated() || !Context.hasPrivilege(FormWorkspace.PRIVILEGE_MANAGE)) {
			response.setStatus(HttpServletResponse.SC_FORBIDDEN);
			response.getWriter().write("{\"error\":\"Needs the privilege " + FormWorkspace.PRIVILEGE_MANAGE + "\"}");
			return;
		}
		for (String p : PROXY)
			Context.addProxyPrivilege(p);
		try {
			Form form = Context.getFormService().getFormByUuid(formUuid);
			if (form == null)
				throw new APIException("Form not found");
			List<Map<String, Object>> places = shown == null ? DashboardLinks.placesOf(form) : DashboardLinks.setShown(form,
			    shown);
			response.getWriter().write("{\"places\":" + FormWorkspacesPageController.json(places) + "}");
		}
		catch (RuntimeException e) {
			response.setStatus(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
			String m = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
			response.getWriter().write("{\"error\":" + FormWorkspacesPageController.quote(m) + "}");
		}
		finally {
			for (String p : PROXY)
				Context.removeProxyPrivilege(p);
		}
	}
}

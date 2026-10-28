/**
 * This Source Code Form is subject to the terms of the Mozilla Public License,
 * v. 2.0. If a copy of the MPL was not distributed with this file, You can
 * obtain one at http://mozilla.org/MPL/2.0/. eMAR is also distributed under
 * the terms of the Healthcare Disclaimer located at http://openmrs.org/license.
 *
 * Copyright (C) SciBack and the eMAR contributors.
 */
package org.openmrs.module.emar.web;

import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

import org.openmrs.api.APIAuthenticationException;
import org.openmrs.api.context.ContextAuthenticationException;
import org.openmrs.module.emar.api.AuditLog;
import org.openmrs.module.emar.api.EmarException;
import org.openmrs.module.emar.api.EmarJson;
import org.openmrs.module.emar.api.EmarMessages;
import org.openmrs.module.emar.api.EmarService;
import org.openmrs.module.emar.api.model.AdministrationRecord;
import org.openmrs.module.emar.api.model.AdministrationStatus;
import org.openmrs.module.emar.api.model.AdrSeverity;
import org.openmrs.module.emar.api.model.Coded;
import org.openmrs.module.emar.api.model.CorrectedField;
import org.openmrs.module.emar.api.model.CorrectionRequest;
import org.openmrs.module.emar.api.model.SuspectedAdr;
import org.openmrs.module.webservices.rest.web.RestConstants;
import org.openmrs.module.webservices.rest.web.v1_0.controller.BaseRestController;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;

/**
 * REST {@code /ws/rest/v1/emar}: only what FHIR does not provide (docs/API.md §5). Errors: {@link EmarException} →
 * 400/404/422 with {@code {"error":{"code","message"}}}; privileges → 403 (401 without a session).
 */
@Controller("emarRestController")
@RequestMapping("/rest/" + RestConstants.VERSION_1 + "/emar")
public class EmarRestController extends BaseRestController {

	@Autowired
	private EmarService emar;

	private <T> T withOrigin(HttpServletRequest req, Supplier<T> f) {
		AuditLog.setOrigin(req.getRemoteAddr());
		try {
			return f.get();
		}
		finally {
			AuditLog.setOrigin(null);
		}
	}

	@RequestMapping(value = "/configuration", method = RequestMethod.GET)
	@ResponseBody
	public Object configuration(HttpServletRequest req) {
		return withOrigin(req, () -> emar.configuration());
	}

	@RequestMapping(value = "/administration/{uuid}/history", method = RequestMethod.GET)
	@ResponseBody
	public Object history(@PathVariable("uuid") String uuid, HttpServletRequest req) {
		return withOrigin(req, () -> {
			List<AdministrationRecord> versions = emar.history(uuid);
			Map<String, Object> m = new LinkedHashMap<>();
			m.put("encounter", versions.isEmpty() ? null : versions.get(0).encounterUuid);
			String current = null;
			List<Object> l = new ArrayList<>();
			for (AdministrationRecord r : versions) {
				if (r.current) {
					current = r.uuid;
				}
				l.add(EmarJson.record(r));
			}
			m.put("current", current);
			m.put("versions", l);
			return m;
		});
	}

	@RequestMapping(value = "/administration/{uuid}/correction", method = RequestMethod.POST)
	@ResponseBody
	public Object correct(@PathVariable("uuid") String uuid, @RequestBody Map<String, Object> body, HttpServletRequest req,
	        HttpServletResponse resp) {
		return withOrigin(req, () -> {
			CorrectionRequest c = new CorrectionRequest();
			c.reason = text(body.get("reason"));
			Object fields = body.get("correctedFields");
			if (fields instanceof List) {
				for (Object f : (List<?>) fields) {
					c.correctedFields.add(code(CorrectedField.class, f, "correctedFields"));
				}
			}
			Object changesObj = body.get("changes");
			if (changesObj instanceof Map) {
				Map<?, ?> ch = (Map<?, ?>) changesObj;
				if (ch.get("dose") != null) {
					c.dose = number(ch.get("dose"));
				}
				c.doseUnitUuid = text(ch.get("doseUnit"));
				c.routeUuid = text(ch.get("route"));
				c.siteUuid = text(ch.get("site"));
				c.effectiveDateTime = EmarJson.parse(ch.get("effectiveDateTime"));
				c.medicationUuid = text(ch.get("medication"));
				c.status = code(AdministrationStatus.class, ch.get("status"), "status");
				c.reasonNotGivenUuid = text(ch.get("reasonNotGiven"));
				c.reasonDetail = rawText(ch, "reasonDetail");
				c.lotNumber = rawText(ch, "lotNumber");
				c.expirationDate = EmarJson.parse(ch.get("expirationDate"));
				c.note = rawText(ch, "note");
			}
			AdministrationRecord r = emar.correct(uuid, c);
			resp.setStatus(HttpServletResponse.SC_CREATED);
			return EmarJson.record(r);
		});
	}

	@RequestMapping(value = "/administration/{uuid}/countersign", method = RequestMethod.POST)
	@ResponseBody
	public Object countersign(@PathVariable("uuid") String uuid, @RequestBody(required = false) Map<String, Object> body,
	        HttpServletRequest req) {
		return withOrigin(req, () -> EmarJson.record(emar.countersign(uuid, body == null ? null : text(body.get("note")))));
	}

	@RequestMapping(value = "/administration/{uuid}/regularization", method = RequestMethod.POST)
	@ResponseBody
	public Object regularize(@PathVariable("uuid") String uuid, @RequestBody Map<String, Object> body,
	        HttpServletRequest req) {
		return withOrigin(req, () -> {
			String order = text(body.get("order"));
			if (order == null) {
				throw EmarException.badRequest("emar.error.orderRequired", "order is required");
			}
			return EmarJson.record(emar.regularize(uuid, order));
		});
	}

	@RequestMapping(value = "/administration/{uuid}/suspected-adr", method = RequestMethod.POST)
	@ResponseBody
	public Object recordSuspectedAdr(@PathVariable("uuid") String uuid, @RequestBody Map<String, Object> body,
	        HttpServletRequest req, HttpServletResponse resp) {
		return withOrigin(req, () -> {
			SuspectedAdr s = new SuspectedAdr();
			s.description = text(body.get("description"));
			s.onsetDate = EmarJson.parse(body.get("onsetDate"));
			s.identifiedDate = EmarJson.parse(body.get("identifiedDate"));
			s.severity = code(AdrSeverity.class, body.get("severity"), "severity");
			s.action = text(body.get("action"));
			SuspectedAdr r = emar.recordSuspectedAdr(uuid, s);
			resp.setStatus(HttpServletResponse.SC_CREATED);
			return EmarJson.suspectedAdr(r, new Date());
		});
	}

	@RequestMapping(value = "/suspected-adr/{uuid}/notification", method = RequestMethod.POST)
	@ResponseBody
	public Object notifySuspectedAdr(@PathVariable("uuid") String uuid,
	        @RequestBody(required = false) Map<String, Object> body, HttpServletRequest req) {
		return withOrigin(req, () -> EmarJson
		        .suspectedAdr(emar.notifySuspectedAdr(uuid, body == null ? null : EmarJson.parse(body.get("date"))), new Date()));
	}

	@RequestMapping(value = "/pending/countersign", method = RequestMethod.GET)
	@ResponseBody
	public Object pendingCountersign(@RequestParam(value = "patient", required = false) String patient,
	        @RequestParam(value = "location", required = false) String location, HttpServletRequest req) {
		return withOrigin(req, () -> results(emar.pendingCountersign(patient, location)));
	}

	@RequestMapping(value = "/pending/regularization", method = RequestMethod.GET)
	@ResponseBody
	public Object pendingRegularization(@RequestParam(value = "patient", required = false) String patient,
	        @RequestParam(value = "orderer", required = false) String orderer, HttpServletRequest req) {
		return withOrigin(req, () -> results(emar.pendingRegularization(patient, orderer)));
	}

	@RequestMapping(value = "/pending/adr", method = RequestMethod.GET)
	@ResponseBody
	public Object pendingAdrs(@RequestParam(value = "patient", required = false) String patient,
	        HttpServletRequest req) {
		return withOrigin(req, () -> {
			Date now = new Date();
			List<Object> l = new ArrayList<>();
			for (SuspectedAdr s : emar.pendingAdrs(patient)) {
				l.add(EmarJson.suspectedAdr(s, now));
			}
			Map<String, Object> m = new LinkedHashMap<>();
			m.put("results", l);
			return m;
		});
	}

	private static Map<String, Object> results(List<AdministrationRecord> rs) {
		List<Object> l = new ArrayList<>();
		for (AdministrationRecord r : rs) {
			l.add(EmarJson.record(r));
		}
		Map<String, Object> m = new LinkedHashMap<>();
		m.put("results", l);
		return m;
	}

	// ----------------------------------------------------------------------- conversion

	private static String text(Object o) {
		return o == null || o.toString().trim().isEmpty() ? null : o.toString().trim();
	}

	/** Keeps the empty string (to clear an optional text in a correction). */
	private static String rawText(Map<?, ?> m, String k) {
		return m.containsKey(k) ? (m.get(k) == null ? "" : m.get(k).toString()) : null;
	}

	private static Double number(Object o) {
		try {
			return o instanceof Number ? ((Number) o).doubleValue() : Double.valueOf(o.toString());
		}
		catch (NumberFormatException e) {
			throw EmarException.badRequest("emar.error.unreadableNumber", "Unreadable number: {0}", o);
		}
	}

	private static <E extends Enum<E> & Coded> E code(Class<E> type, Object v, String field) {
		try {
			return Coded.fromCode(type, text(v));
		}
		catch (IllegalArgumentException e) {
			throw EmarException.badRequest("emar.error.unsupportedValue", "{0}: unsupported value {1}", field, v);
		}
	}

	// ----------------------------------------------------------------------- errors

	@ExceptionHandler(EmarException.class)
	@ResponseBody
	public Object emarException(EmarException e, HttpServletResponse resp) {
		resp.setStatus(e.getType().http);
		Map<String, Object> err = new LinkedHashMap<>();
		err.put("code", e.getCode());
		err.put("message", EmarMessages.localize(e));
		Map<String, Object> m = new LinkedHashMap<>();
		m.put("error", err);
		return m;
	}

	@ExceptionHandler(ContextAuthenticationException.class)
	@ResponseBody
	public Object contextAuthentication(ContextAuthenticationException e, HttpServletRequest req,
	        HttpServletResponse resp) throws Exception {
		return apiAuthenticationExceptionHandler(new APIAuthenticationException(e.getMessage()), req, resp);
	}
}

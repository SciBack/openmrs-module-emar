/**
 * This Source Code Form is subject to the terms of the Mozilla Public License,
 * v. 2.0. If a copy of the MPL was not distributed with this file, You can
 * obtain one at http://mozilla.org/MPL/2.0/. eMAR is also distributed under
 * the terms of the Healthcare Disclaimer located at http://openmrs.org/license.
 *
 * Copyright (C) SciBack and the eMAR contributors.
 */
package org.openmrs.module.emar.api;

import java.text.SimpleDateFormat;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.openmrs.module.emar.api.model.AdministrationRecord;
import org.openmrs.module.emar.api.model.AdrNotificationStatus;
import org.openmrs.module.emar.api.model.Coded;
import org.openmrs.module.emar.api.model.CorrectedField;
import org.openmrs.module.emar.api.model.Ref;
import org.openmrs.module.emar.api.model.SuspectedAdr;

/** JSON representation (maps) of the REST contract /emar (docs/API.md §5) and ISO 8601 date parsing. */
public final class EmarJson {

	private EmarJson() {
	}

	public static String dateTime(Date d) {
		return d == null ? null : new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssXXX").format(d);
	}

	public static String date(Date d) {
		return d == null ? null : new SimpleDateFormat("yyyy-MM-dd").format(d);
	}

	/** ISO 8601 with offset, without offset (server time) or date only. null if empty. */
	public static Date parse(Object v) {
		if (v == null || v.toString().trim().isEmpty()) {
			return null;
		}
		String s = v.toString().trim();
		try {
			return Date.from(OffsetDateTime.parse(s).toInstant());
		}
		catch (DateTimeParseException e1) {
			try {
				return Date.from(LocalDateTime.parse(s).atZone(ZoneId.systemDefault()).toInstant());
			}
			catch (DateTimeParseException e2) {
				try {
					return Date.from(LocalDate.parse(s).atStartOfDay(ZoneId.systemDefault()).toInstant());
				}
				catch (DateTimeParseException e3) {
					throw EmarException.badRequest("emar.error.unreadableDate", "Unreadable date (use ISO 8601): {0}", s);
				}
			}
		}
	}

	static Map<String, Object> ref(Ref r) {
		if (r == null) {
			return null;
		}
		Map<String, Object> m = new LinkedHashMap<>();
		m.put("uuid", r.uuid);
		m.put("display", r.display);
		return m;
	}

	static String code(Coded c) {
		return c == null ? null : c.code();
	}

	public static Map<String, Object> record(AdministrationRecord r) {
		Map<String, Object> m = new LinkedHashMap<>();
		m.put("uuid", r.uuid);
		m.put("encounter", r.encounterUuid);
		m.put("current", r.current);
		m.put("voidReason", r.voidReason);
		Map<String, Object> pat = ref(r.patient);
		if (pat != null) {
			pat.put("identifier", r.patientIdentifier);
		}
		m.put("patient", pat);
		m.put("order", r.orderUuid);
		m.put("medication", ref(r.medication));
		m.put("restricted", r.restricted);
		m.put("status", code(r.status));
		m.put("reasonNotGiven", ref(r.reasonNotGiven));
		m.put("reasonDetail", r.reasonDetail);
		m.put("effectiveDateTime", dateTime(r.effectiveDateTime));
		m.put("recordedDateTime", dateTime(r.recordedDateTime));
		m.put("recordedBy", ref(r.recordedBy));
		m.put("dose", r.dose);
		Map<String, Object> u = ref(r.doseUnit);
		if (u != null) {
			u.put("ucum", r.doseUnitUcum);
		}
		m.put("doseUnit", u);
		m.put("route", ref(r.route));
		m.put("site", ref(r.site));
		m.put("lotNumber", r.lotNumber);
		m.put("expirationDate", date(r.expirationDate));
		m.put("note", r.note);
		m.put("type", code(r.type));
		m.put("adHocModality", code(r.adHocModality));
		m.put("adHocReason", r.adHocReason);
		m.put("orderer", ref(r.orderer));
		Map<String, Object> reg = new LinkedHashMap<>();
		reg.put("status", code(r.regularization));
		reg.put("order", r.regularizingOrderUuid);
		reg.put("dueDate", dateTime(r.regularizationDue));
		m.put("regularization", reg);
		m.put("lateEntryReason", r.lateEntryReason);
		m.put("performer", ref(r.performer));
		m.put("location", ref(r.location));
		Map<String, Object> cs = new LinkedHashMap<>();
		cs.put("status", code(r.countersign));
		cs.put("by", ref(r.countersigner));
		cs.put("date", dateTime(r.countersignDate));
		cs.put("note", r.countersignNote);
		m.put("countersign", cs);
		m.put("previousVersion", r.previousVersionUuid);
		m.put("correctionReason", r.correctionReason);
		List<String> fields = new ArrayList<>();
		for (CorrectedField f : r.correctedFields) {
			fields.add(f.code());
		}
		m.put("correctedFields", fields);
		m.put("suspectedAdrs", r.suspectedAdrs);
		return m;
	}

	public static Map<String, Object> suspectedAdr(SuspectedAdr s, Date now) {
		Map<String, Object> m = new LinkedHashMap<>();
		m.put("uuid", s.uuid);
		m.put("record", s.recordUuid);
		m.put("encounter", s.encounterUuid);
		Map<String, Object> pat = ref(s.patient);
		if (pat != null) {
			pat.put("identifier", s.patientIdentifier);
		}
		m.put("patient", pat);
		m.put("medication", ref(s.medication));
		m.put("restricted", s.restricted);
		m.put("description", s.description);
		m.put("onsetDate", dateTime(s.onsetDate));
		m.put("identifiedDate", dateTime(s.identifiedDate));
		m.put("severity", code(s.severity));
		m.put("action", s.action);
		Map<String, Object> n = new LinkedHashMap<>();
		n.put("status", code(s.notification));
		n.put("date", dateTime(s.notificationDate));
		m.put("notification", n);
		m.put("recordedBy", ref(s.recordedBy));
		m.put("dueDate", dateTime(s.dueDate));
		m.put("hoursRemaining", s.dueDate == null ? null : EmarRules.hoursRemaining(s.dueDate, now));
		m.put("overdue", s.dueDate != null && s.dueDate.before(now) && s.notification != AdrNotificationStatus.NOTIFIED);
		return m;
	}
}

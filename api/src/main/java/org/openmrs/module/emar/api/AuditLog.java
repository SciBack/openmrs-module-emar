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
import java.util.Date;

import org.openmrs.User;
import org.openmrs.api.context.Context;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * eMAR audit events (reads, writes, denials and record-lock rejections) as one JSON line on the logger
 * {@code org.openmrs.module.emar.AUDIT}, to be collected by the audit layer of the health information system. Storage
 * and retention are not the module's concern.
 */
public final class AuditLog {

	public static final String LOGGER = "org.openmrs.module.emar.AUDIT";

	private static final Logger LOG = LoggerFactory.getLogger(LOGGER);

	private static final ThreadLocal<String> ORIGIN = new ThreadLocal<>();

	private AuditLog() {
	}

	/** The web layer sets the IP/workstation of the current request. */
	public static void setOrigin(String origin) {
		if (origin == null) {
			ORIGIN.remove();
		} else {
			ORIGIN.set(origin);
		}
	}

	public static void event(String action, String resource, String patient, String result, String detail) {
		String user = null;
		try {
			User u = Context.isSessionOpen() ? Context.getAuthenticatedUser() : null;
			user = u == null ? null : u.getUsername() != null ? u.getUsername() : u.getSystemId();
		}
		catch (RuntimeException e) {
			// no context (unit tests): logged without a user
		}
		StringBuilder sb = new StringBuilder(160).append('{');
		field(sb, "timestamp", new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSSXXX").format(new Date())).append(',');
		field(sb, "module", "emar").append(',');
		field(sb, "action", action).append(',');
		field(sb, "resource", resource).append(',');
		field(sb, "patient", patient).append(',');
		field(sb, "user", user).append(',');
		field(sb, "origin", ORIGIN.get()).append(',');
		field(sb, "result", result).append(',');
		field(sb, "detail", detail);
		LOG.info(sb.append('}').toString());
	}

	private static StringBuilder field(StringBuilder sb, String k, String v) {
		sb.append('"').append(k).append("\":");
		if (v == null) {
			return sb.append("null");
		}
		sb.append('"');
		for (char c : v.toCharArray()) {
			if (c == '"' || c == '\\') {
				sb.append('\\').append(c);
			} else if (c < 0x20) {
				sb.append(' ');
			} else {
				sb.append(c);
			}
		}
		return sb.append('"');
	}
}

/**
 * This Source Code Form is subject to the terms of the Mozilla Public License,
 * v. 2.0. If a copy of the MPL was not distributed with this file, You can
 * obtain one at http://mozilla.org/MPL/2.0/. eMAR is also distributed under
 * the terms of the Healthcare Disclaimer located at http://openmrs.org/license.
 *
 * Copyright (C) SciBack and the eMAR contributors.
 */
package org.openmrs.module.emar.api;

import java.util.Date;

import org.openmrs.module.emar.EmarConstants;
import org.openmrs.module.emar.api.model.CountersignStatus;

/** Pure clinical rules (no OpenMRS), so they can be tested in isolation. */
public final class EmarRules {

	private EmarRules() {
	}

	/** Effective time in the future, with clock tolerance. */
	public static boolean isFuture(Date date, Date now) {
		return date.getTime() > now.getTime() + EmarConstants.FUTURE_TOLERANCE_MINUTES * 60_000L;
	}

	/**
	 * Late entry: the effective time is earlier than the recording time by more than the window. Window ≤ 0 = no
	 * control.
	 */
	public static boolean isLate(Date date, Date now, int windowMinutes) {
		return windowMinutes > 0 && date.getTime() < now.getTime() - windowMinutes * 60_000L;
	}

	/**
	 * Countersignature status depending on who records.
	 *
	 * @param canRecord has «eMAR: Record»
	 * @param withCountersign has «eMAR: Record With Countersignature»
	 * @param credentialsComplete the provider has the required provider attributes (professional registration)
	 * @return NOT_REQUIRED or PENDING; null if the user cannot record (missing privilege)
	 * @throws EmarException EMAR_PROVIDER_CREDENTIALS_MISSING if the user can only record independently and the
	 *             provider attributes are missing
	 */
	public static CountersignStatus countersignStatus(boolean canRecord, boolean withCountersign,
	        boolean credentialsComplete) {
		if (canRecord && credentialsComplete) {
			return CountersignStatus.NOT_REQUIRED;
		}
		if (withCountersign) {
			return CountersignStatus.PENDING;
		}
		if (canRecord) {
			throw EmarException.validation("EMAR_PROVIDER_CREDENTIALS_MISSING", "emar.error.providerCredentialsMissing",
			    "The provider does not have the required attributes (professional registration) to record without countersignature");
		}
		return null;
	}

	public static Date plusHours(Date from, int hours) {
		return from == null ? null : new Date(from.getTime() + hours * 3_600_000L);
	}

	/** Hours left until the deadline (negative if overdue), one decimal. */
	public static double hoursRemaining(Date due, Date now) {
		return Math.round((due.getTime() - now.getTime()) / 360_000.0) / 10.0;
	}

	public static boolean isBlank(String s) {
		return s == null || s.trim().isEmpty();
	}
}

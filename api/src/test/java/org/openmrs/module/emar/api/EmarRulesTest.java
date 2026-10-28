/**
 * This Source Code Form is subject to the terms of the Mozilla Public License,
 * v. 2.0. If a copy of the MPL was not distributed with this file, You can
 * obtain one at http://mozilla.org/MPL/2.0/. eMAR is also distributed under
 * the terms of the Healthcare Disclaimer located at http://openmrs.org/license.
 *
 * Copyright (C) SciBack and the eMAR contributors.
 */
package org.openmrs.module.emar.api;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Date;

import org.junit.jupiter.api.Test;
import org.openmrs.module.emar.api.model.CountersignStatus;

class EmarRulesTest {

	private static final long MIN = 60_000L;

	private final Date now = new Date(1_800_000_000_000L);

	@Test
	void futureTimeWithTwoMinuteTolerance() {
		assertFalse(EmarRules.isFuture(new Date(now.getTime() + MIN), now));
		assertTrue(EmarRules.isFuture(new Date(now.getTime() + 3 * MIN), now));
	}

	@Test
	void lateEntryAccordingToWindow() {
		assertFalse(EmarRules.isLate(new Date(now.getTime() - 29 * MIN), now, 30));
		assertTrue(EmarRules.isLate(new Date(now.getTime() - 31 * MIN), now, 30));
		assertFalse(EmarRules.isLate(new Date(now.getTime() - 999 * MIN), now, 0), "window 0 = no control");
	}

	@Test
	void countersignatureByPrivilegesAndCredentials() {
		assertEquals(CountersignStatus.NOT_REQUIRED, EmarRules.countersignStatus(true, false, true));
		assertEquals(CountersignStatus.NOT_REQUIRED, EmarRules.countersignStatus(true, true, true));
		assertEquals(CountersignStatus.PENDING, EmarRules.countersignStatus(false, true, true));
		assertEquals(CountersignStatus.PENDING, EmarRules.countersignStatus(true, true, false),
		    "without credentials it falls back to countersignature");
		assertNull(EmarRules.countersignStatus(false, false, true));
		EmarException e = assertThrows(EmarException.class, () -> EmarRules.countersignStatus(true, false, false));
		assertEquals("EMAR_PROVIDER_CREDENTIALS_MISSING", e.getCode());
	}

	@Test
	void hoursRemaining() {
		assertEquals(23.5, EmarRules.hoursRemaining(new Date(now.getTime() + 23 * 60 * MIN + 30 * MIN), now));
		assertEquals(-1.0, EmarRules.hoursRemaining(new Date(now.getTime() - 60 * MIN), now));
	}
}

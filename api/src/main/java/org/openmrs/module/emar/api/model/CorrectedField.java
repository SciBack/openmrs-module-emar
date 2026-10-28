/**
 * This Source Code Form is subject to the terms of the Mozilla Public License,
 * v. 2.0. If a copy of the MPL was not distributed with this file, You can
 * obtain one at http://mozilla.org/MPL/2.0/. eMAR is also distributed under
 * the terms of the Healthcare Disclaimer located at http://openmrs.org/license.
 *
 * Copyright (C) SciBack and the eMAR contributors.
 */
package org.openmrs.module.emar.api.model;

import org.openmrs.module.emar.api.ConceptKey;

/** Field that a correction amends (the correction states where the error was). */
public enum CorrectedField implements Coded {
	DOSE("dose", ConceptKey.FIELD_DOSE),
	DATE_TIME("date-time", ConceptKey.FIELD_DATE_TIME),
	ROUTE("route", ConceptKey.FIELD_ROUTE),
	SITE("site", ConceptKey.FIELD_SITE),
	MEDICATION("medication", ConceptKey.FIELD_MEDICATION),
	STATUS("status", ConceptKey.FIELD_STATUS),
	OTHER("other", ConceptKey.FIELD_OTHER);

	private final String code;

	private final ConceptKey conceptKey;

	CorrectedField(String code, ConceptKey conceptKey) {
		this.code = code;
		this.conceptKey = conceptKey;
	}

	@Override
	public String code() {
		return code;
	}

	@Override
	public ConceptKey conceptKey() {
		return conceptKey;
	}
}

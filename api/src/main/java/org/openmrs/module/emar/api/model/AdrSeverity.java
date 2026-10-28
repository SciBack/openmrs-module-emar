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

/**
 * Severity of a suspected adverse drug reaction. The reporting deadline of the <b>health professional</b> towards the
 * facility pharmacovigilance officer depends on whether it is severe; both deadlines are global properties
 * ({@code emar.adrSevereReportingDeadlineHours}, {@code emar.adrNonSevereReportingDeadlineHours}).
 */
public enum AdrSeverity implements Coded {
	MILD("mild", ConceptKey.ADR_MILD, false),
	MODERATE("moderate", ConceptKey.ADR_MODERATE, false),
	SEVERE("severe", ConceptKey.ADR_SEVERE, true);

	private final String code;

	private final ConceptKey conceptKey;

	private final boolean severe;

	AdrSeverity(String code, ConceptKey conceptKey, boolean severe) {
		this.code = code;
		this.conceptKey = conceptKey;
		this.severe = severe;
	}

	@Override
	public String code() {
		return code;
	}

	@Override
	public ConceptKey conceptKey() {
		return conceptKey;
	}

	/** true if the shorter (severe) reporting deadline applies. */
	public boolean isSevere() {
		return severe;
	}
}

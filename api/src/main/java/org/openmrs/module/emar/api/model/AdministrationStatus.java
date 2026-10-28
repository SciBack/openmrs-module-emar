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

/** FHIR MedicationAdministrationStatus values supported by the eMAR. */
public enum AdministrationStatus implements Coded {
	COMPLETED("completed", ConceptKey.STATUS_COMPLETED),
	NOT_DONE("not-done", ConceptKey.STATUS_NOT_DONE),
	ENTERED_IN_ERROR("entered-in-error", ConceptKey.STATUS_ENTERED_IN_ERROR);

	private final String code;

	private final ConceptKey conceptKey;

	AdministrationStatus(String code, ConceptKey conceptKey) {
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

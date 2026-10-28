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

/** Countersignature status. NOT_REQUIRED is not stored as an obs. */
public enum CountersignStatus implements Coded {
	NOT_REQUIRED("not-required", null),
	PENDING("pending", ConceptKey.COUNTERSIGN_PENDING),
	COUNTERSIGNED("countersigned", ConceptKey.COUNTERSIGN_DONE);

	private final String code;

	private final ConceptKey conceptKey;

	CountersignStatus(String code, ConceptKey conceptKey) {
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

/**
 * This Source Code Form is subject to the terms of the Mozilla Public License,
 * v. 2.0. If a copy of the MPL was not distributed with this file, You can
 * obtain one at http://mozilla.org/MPL/2.0/. eMAR is also distributed under
 * the terms of the Healthcare Disclaimer located at http://openmrs.org/license.
 *
 * Copyright (C) SciBack and the eMAR contributors.
 */
package org.openmrs.module.emar.lock;

import java.util.HashSet;
import java.util.Set;

import org.openmrs.module.emar.api.ConceptKey;
import org.openmrs.module.emar.api.FakeMetadataCatalog;

/** Test access to the record lock index. */
public final class EmarIndexTestSupport {

	public static final int ENCOUNTER_TYPE_ID = 20;

	private EmarIndexTestSupport() {
	}

	public static void setFrom(FakeMetadataCatalog catalog) {
		Set<Integer> ids = new HashSet<>();
		for (ConceptKey k : ConceptKey.values()) {
			if (k.isQuestion()) {
				ids.add(catalog.concept(k).getConceptId());
			}
		}
		EmarIndex.set(ids, ENCOUNTER_TYPE_ID);
	}
}

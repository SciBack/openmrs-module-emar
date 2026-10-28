/**
 * This Source Code Form is subject to the terms of the Mozilla Public License,
 * v. 2.0. If a copy of the MPL was not distributed with this file, You can
 * obtain one at http://mozilla.org/MPL/2.0/. eMAR is also distributed under
 * the terms of the Healthcare Disclaimer located at http://openmrs.org/license.
 *
 * Copyright (C) SciBack and the eMAR contributors.
 */
package org.openmrs.module.emar.api;

import java.util.EnumMap;
import java.util.Map;

import org.openmrs.Concept;
import org.openmrs.module.emar.EmarConstants;

/** In-memory catalog for tests: one Concept per key, id = 1000 + ordinal, uuid = the configured one. */
public class FakeMetadataCatalog implements MetadataCatalog {

	public final Map<ConceptKey, Concept> concepts = new EnumMap<>(ConceptKey.class);

	public FakeMetadataCatalog() {
		for (ConceptKey k : ConceptKey.values()) {
			Concept c = new Concept(1000 + k.ordinal());
			c.setUuid(k.defaultUuid());
			concepts.put(k, c);
		}
	}

	@Override
	public String uuid(ConceptKey key) {
		return key.defaultUuid();
	}

	@Override
	public Concept concept(ConceptKey key) {
		return concepts.get(key);
	}

	@Override
	public ConceptKey keyOf(Concept concept) {
		if (concept == null) {
			return null;
		}
		for (ConceptKey k : ConceptKey.values()) {
			if (k.defaultUuid().equals(concept.getUuid())) {
				return k;
			}
		}
		return null;
	}

	@Override
	public String encounterTypeUuid() {
		return EmarConstants.ENCOUNTER_TYPE;
	}

	@Override
	public String roleUuid(EmarEncounterRole role) {
		return role.defaultUuid();
	}

	@Override
	public String name(Concept concept) {
		ConceptKey k = keyOf(concept);
		return k != null ? k.name() : "concept-" + concept.getUuid();
	}
}

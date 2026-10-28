/**
 * This Source Code Form is subject to the terms of the Mozilla Public License,
 * v. 2.0. If a copy of the MPL was not distributed with this file, You can
 * obtain one at http://mozilla.org/MPL/2.0/. eMAR is also distributed under
 * the terms of the Healthcare Disclaimer located at http://openmrs.org/license.
 *
 * Copyright (C) SciBack and the eMAR contributors.
 */
package org.openmrs.module.emar.api;

import org.openmrs.Concept;

/** Resolves the eMAR metadata (configurable UUIDs) and the display names of concepts. */
public interface MetadataCatalog {

	String uuid(ConceptKey key);

	/** @throws EmarException EMAR_CONFIGURATION_INCOMPLETE if the concept does not exist */
	Concept concept(ConceptKey key);

	/** Key of the concept (by uuid), or null if it is not an eMAR concept. */
	ConceptKey keyOf(Concept concept);

	String encounterTypeUuid();

	String roleUuid(EmarEncounterRole role);

	/** Display name of the concept in the user's locale. */
	String name(Concept concept);
}

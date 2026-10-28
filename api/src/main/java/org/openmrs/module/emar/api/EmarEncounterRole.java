/**
 * This Source Code Form is subject to the terms of the Mozilla Public License,
 * v. 2.0. If a copy of the MPL was not distributed with this file, You can
 * obtain one at http://mozilla.org/MPL/2.0/. eMAR is also distributed under
 * the terms of the Healthcare Disclaimer located at http://openmrs.org/license.
 *
 * Copyright (C) SciBack and the eMAR contributors.
 */
package org.openmrs.module.emar.api;

import org.openmrs.module.emar.EmarConstants;

/** Encounter roles of the eMAR (who did what in the administration encounter). */
public enum EmarEncounterRole {
	/** Who administered (FHIR performer). */
	PERFORMER(EmarConstants.PERFORMER_ROLE),
	/** Clinician who gave an ad hoc order (verbal or emergency). */
	ORDERER(EmarConstants.ORDERER_ROLE),
	/** Nurse or physician who countersigned the record of a technician, intern or student. */
	COUNTERSIGNER(EmarConstants.COUNTERSIGNER_ROLE);

	private final String defaultUuid;

	EmarEncounterRole(String defaultUuid) {
		this.defaultUuid = defaultUuid;
	}

	public String defaultUuid() {
		return defaultUuid;
	}

	/** emar.uuid.performerRole, emar.uuid.ordererRole, emar.uuid.countersignerRole */
	public String globalProperty() {
		return EmarConstants.GP_UUID + ConceptKey.camelCase(name()) + "Role";
	}
}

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
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.openmrs.module.emar.api.model.AdministrationRecord;
import org.openmrs.module.emar.api.model.AdministrationRequest;
import org.openmrs.module.emar.api.model.AdministrationStatus;
import org.openmrs.module.emar.api.model.CorrectionRequest;
import org.openmrs.module.emar.api.model.SuspectedAdr;

/**
 * Medication administration record. The only write path for eMAR records (the record locks reject every other one).
 * Each method checks its {@code eMAR: ...} privileges and throws
 * {@link org.openmrs.api.APIAuthenticationException} if they are missing, or {@link EmarException} if a rule is broken.
 */
public interface EmarService {

	AdministrationRecord record(AdministrationRequest request);

	/** Current version; 404 if it does not exist or was voided. */
	AdministrationRecord get(String uuid);

	List<AdministrationRecord> search(String patientUuid, String orderUuid, Set<AdministrationStatus> statuses, Date from,
	        Date to);

	/** Every version of the record (from the uuid of any version), oldest first. */
	List<AdministrationRecord> history(String uuid);

	AdministrationRecord correct(String uuid, CorrectionRequest correction);

	AdministrationRecord countersign(String uuid, String note);

	AdministrationRecord regularize(String uuid, String orderUuid);

	SuspectedAdr recordSuspectedAdr(String uuid, SuspectedAdr adr);

	SuspectedAdr notifySuspectedAdr(String adrUuid, Date date);

	List<AdministrationRecord> pendingCountersign(String patientUuid, String locationUuid);

	List<AdministrationRecord> pendingRegularization(String patientUuid, String ordererUuid);

	List<SuspectedAdr> pendingAdrs(String patientUuid);

	Map<String, Object> configuration();
}

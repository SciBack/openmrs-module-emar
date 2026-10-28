/**
 * This Source Code Form is subject to the terms of the Mozilla Public License,
 * v. 2.0. If a copy of the MPL was not distributed with this file, You can
 * obtain one at http://mozilla.org/MPL/2.0/. eMAR is also distributed under
 * the terms of the Healthcare Disclaimer located at http://openmrs.org/license.
 *
 * Copyright (C) SciBack and the eMAR contributors.
 */
package org.openmrs.module.emar.api.model;

import java.util.Date;

/** Input to record an administration (built by the FHIR translator). Everything is optional except the patient. */
public class AdministrationRequest {

	public String patientUuid;

	/** DrugOrder; null = ad hoc. */
	public String orderUuid;

	/** Drug; defaults to the order's drug. */
	public String medicationUuid;

	public AdministrationStatus status;

	/** uuid of the answer concept of the reason not given. */
	public String reasonNotGivenUuid;

	public String reasonDetail;

	/** Defaults to now. */
	public Date effectiveDateTime;

	/** Defaults to the order's dose. */
	public Double dose;

	public String doseUnitUuid;

	public String routeUuid;

	public String siteUuid;

	public String lotNumber;

	public Date expirationDate;

	public String note;

	public AdministrationType type;

	public AdHocModality adHocModality;

	public String adHocReason;

	/** Provider of the ordering clinician (ad hoc). */
	public String ordererUuid;

	public String lateEntryReason;

	public String locationUuid;

	/** If present, must be the user's provider. */
	public String performerUuid;
}

/**
 * This Source Code Form is subject to the terms of the Mozilla Public License,
 * v. 2.0. If a copy of the MPL was not distributed with this file, You can
 * obtain one at http://mozilla.org/MPL/2.0/. eMAR is also distributed under
 * the terms of the Healthcare Disclaimer located at http://openmrs.org/license.
 *
 * Copyright (C) SciBack and the eMAR contributors.
 */
package org.openmrs.module.emar.api.model;

import java.util.ArrayList;
import java.util.Date;
import java.util.List;

/**
 * Correction of a record: a new version with a reason and the corrected fields. Only non-null fields are applied; to
 * clear an optional text (lot number, note) send an empty string.
 */
public class CorrectionRequest {

	public String reason;

	public List<CorrectedField> correctedFields = new ArrayList<>();

	public Double dose;

	public String doseUnitUuid;

	public String routeUuid;

	public String siteUuid;

	public Date effectiveDateTime;

	public String medicationUuid;

	public AdministrationStatus status;

	public String reasonNotGivenUuid;

	public String reasonDetail;

	public String lotNumber;

	public Date expirationDate;

	public String note;

	public boolean hasNoChanges() {
		return dose == null && doseUnitUuid == null && routeUuid == null && siteUuid == null && effectiveDateTime == null
		        && medicationUuid == null && status == null && reasonNotGivenUuid == null && reasonDetail == null
		        && lotNumber == null && expirationDate == null && note == null;
	}
}

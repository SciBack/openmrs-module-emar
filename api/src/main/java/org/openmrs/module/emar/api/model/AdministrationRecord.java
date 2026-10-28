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
 * A medication administration as stored by the eMAR (one version of the «Medication administration record» obs
 * group). Transport object: built by {@code ObsGroupMapper}, consumed by the FHIR translator and the REST
 * representation.
 */
public class AdministrationRecord {

	/** uuid of this version's obs group (= FHIR id). */
	public String uuid;

	/** uuid of the encounter: stable across versions, identifies the record. */
	public String encounterUuid;

	public Ref patient;

	public String patientIdentifier;

	public String orderUuid;

	public Ref medication;

	/** true if the drug is in a reinforced-confidentiality category. */
	public boolean restricted;

	public AdministrationStatus status;

	public Ref reasonNotGiven;

	public String reasonDetail;

	/** Effective administration time (obsDatetime). */
	public Date effectiveDateTime;

	/** Recording time (date_created, not editable). */
	public Date recordedDateTime;

	public Ref recordedBy;

	public Double dose;

	public Ref doseUnit;

	/** UCUM code of the unit, if the concept is mapped to UCUM. */
	public String doseUnitUcum;

	public Ref route;

	public Ref site;

	public String lotNumber;

	public Date expirationDate;

	public String note;

	public AdministrationType type;

	public AdHocModality adHocModality;

	public String adHocReason;

	public Ref orderer;

	public RegularizationStatus regularization;

	public String regularizingOrderUuid;

	public Date regularizationDue;

	public String lateEntryReason;

	public Ref performer;

	public Ref location;

	public CountersignStatus countersign = CountersignStatus.NOT_REQUIRED;

	public Ref countersigner;

	public Date countersignDate;

	public String countersignNote;

	public String previousVersionUuid;

	public String correctionReason;

	public List<CorrectedField> correctedFields = new ArrayList<>();

	public boolean current = true;

	public String voidReason;

	public List<String> suspectedAdrs = new ArrayList<>();
}

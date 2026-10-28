/**
 * This Source Code Form is subject to the terms of the Mozilla Public License,
 * v. 2.0. If a copy of the MPL was not distributed with this file, You can
 * obtain one at http://mozilla.org/MPL/2.0/. eMAR is also distributed under
 * the terms of the Healthcare Disclaimer located at http://openmrs.org/license.
 *
 * Copyright (C) SciBack and the eMAR contributors.
 */
package org.openmrs.module.emar;

/**
 * Module constants: privileges, global properties, default metadata UUIDs (the ones shipped in
 * {@code initializer-config/}) and FHIR extension URLs.
 */
public final class EmarConstants {

	public static final String MODULE_ID = "emar";

	/**
	 * Prefix shared by every metadata UUID of the module. The value is historical and kept for stable identity
	 * (existing records reference these UUIDs); do not change it.
	 */
	public static final String UUID_PREFIX = "5c1bac4d-4152-4000-8000-000000000";

	// ------------------------------------------------------------------ metadata (other than concepts)
	public static final String ENCOUNTER_TYPE = UUID_PREFIX + "201";

	public static final String PERFORMER_ROLE = UUID_PREFIX + "211";

	public static final String ORDERER_ROLE = UUID_PREFIX + "212";

	public static final String COUNTERSIGNER_ROLE = UUID_PREFIX + "213";

	// ------------------------------------------------------------------ privileges
	public static final String PRIV_VIEW = "eMAR: View";

	public static final String PRIV_RECORD = "eMAR: Record";

	public static final String PRIV_RECORD_WITH_COUNTERSIGN = "eMAR: Record With Countersignature";

	public static final String PRIV_RECORD_AD_HOC = "eMAR: Record Ad Hoc";

	public static final String PRIV_CORRECT = "eMAR: Correct";

	public static final String PRIV_COUNTERSIGN = "eMAR: Countersign";

	public static final String PRIV_REGULARIZE = "eMAR: Regularize";

	public static final String PRIV_MANAGE_PHARMACOVIGILANCE = "eMAR: Manage Pharmacovigilance";

	public static final String PRIV_VIEW_RESTRICTED = "eMAR: View Restricted Medications";

	public static final String[] PRIVILEGES = { PRIV_VIEW, PRIV_RECORD, PRIV_RECORD_WITH_COUNTERSIGN, PRIV_RECORD_AD_HOC,
	        PRIV_CORRECT, PRIV_COUNTERSIGN, PRIV_REGULARIZE, PRIV_MANAGE_PHARMACOVIGILANCE, PRIV_VIEW_RESTRICTED };

	// ------------------------------------------------------------------ global properties (all optional)
	/** Prefix to override metadata UUIDs: emar.uuid.&lt;key&gt; */
	public static final String GP_UUID = MODULE_ID + ".uuid.";

	public static final String GP_UUID_ENCOUNTER_TYPE = GP_UUID + "encounterType";

	public static final String GP_LATE_ENTRY_WINDOW_MINUTES = MODULE_ID + ".lateEntryWindowMinutes";

	public static final String GP_REGULARIZATION_DEADLINE_HOURS = MODULE_ID + ".regularizationDeadlineHours";

	public static final String GP_REQUIRE_ACTIVE_VISIT = MODULE_ID + ".requireActiveVisit";

	public static final String GP_RESTRICTED_MEDICATION_CONCEPTS = MODULE_ID + ".restrictedMedicationConcepts";

	public static final String GP_REQUIRED_PROVIDER_ATTRIBUTE_TYPES = MODULE_ID + ".requiredProviderAttributeTypes";

	public static final String GP_ADR_SEVERE_REPORTING_HOURS = MODULE_ID + ".adrSevereReportingDeadlineHours";

	public static final String GP_ADR_NON_SEVERE_REPORTING_HOURS = MODULE_ID + ".adrNonSevereReportingDeadlineHours";

	public static final int DEFAULT_LATE_ENTRY_WINDOW_MINUTES = 30;

	public static final int DEFAULT_REGULARIZATION_DEADLINE_HOURS = 24;

	public static final int DEFAULT_ADR_SEVERE_REPORTING_HOURS = 24;

	public static final int DEFAULT_ADR_NON_SEVERE_REPORTING_HOURS = 72;

	/** Clock tolerance for "time in the future" (minutes). */
	public static final int FUTURE_TOLERANCE_MINUTES = 2;

	// ------------------------------------------------------------------ FHIR
	/** Base of the module's FHIR extension URLs (same convention as fhir2: FhirConstants.OPENMRS_FHIR_EXT_PREFIX). */
	public static final String EXT = "http://fhir.openmrs.org/ext/emar/";

	public static final String EXT_ADMINISTRATION_TYPE = EXT + "administration-type";

	public static final String EXT_AD_HOC_MODALITY = EXT + "ad-hoc-modality";

	public static final String EXT_ORDERER = EXT + "orderer";

	public static final String EXT_LOT_NUMBER = EXT + "lot-number";

	public static final String EXT_EXPIRATION_DATE = EXT + "expiration-date";

	public static final String EXT_LOCATION = EXT + "location";

	public static final String EXT_LATE_ENTRY_REASON = EXT + "late-entry-reason";

	public static final String EXT_COUNTERSIGN_STATUS = EXT + "countersign-status";

	public static final String EXT_COUNTERSIGNER = EXT + "countersigner";

	public static final String EXT_COUNTERSIGN_DATE = EXT + "countersign-date";

	public static final String EXT_REGULARIZATION_STATUS = EXT + "regularization-status";

	public static final String EXT_REGULARIZING_ORDER = EXT + "regularizing-order";

	public static final String EXT_PREVIOUS_VERSION = EXT + "previous-version";

	public static final String EXT_CORRECTION_REASON = EXT + "correction-reason";

	public static final String EXT_CORRECTED_FIELD = EXT + "corrected-field";

	public static final String ERROR_CODE_SYSTEM = "http://fhir.openmrs.org/code-system/emar-error";

	public static final String CONFIDENTIALITY_SYSTEM = "http://terminology.hl7.org/CodeSystem/v3-Confidentiality";

	public static final String PERFORMER_FUNCTION_SYSTEM = "http://terminology.hl7.org/CodeSystem/med-admin-perform-function";

	public static final String UCUM_SYSTEM = "http://unitsofmeasure.org";

	/** Message key and English default of the label shown instead of a restricted medication's name. */
	public static final String MSG_RESTRICTED_MEDICATION = "emar.restrictedMedication";

	public static final String DEFAULT_RESTRICTED_MEDICATION_LABEL = "Restricted treatment";

	private EmarConstants() {
	}
}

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

/**
 * Concepts used by the module. Each key has a default UUID (the one in the shipped Initializer configuration) that can be
 * overridden with the global property {@code emar.uuid.<key in camelCase>} (e.g. {@code emar.uuid.administrationRecord}).
 * <p>
 * Every <b>question</b> concept is specific to the eMAR, so an obs is recognised as an eMAR obs by its concept alone
 * (used by the record locks, including the Hibernate interceptor, which cannot navigate relationships).
 */
public enum ConceptKey {
	// administration record group and members
	ADMINISTRATION_RECORD("101", true),
	MEDICATION("102", true),
	DOSE("103", true),
	DOSE_UNIT("104", true),
	ROUTE("105", true),
	SITE("106", true),
	STATUS("107", true),
	STATUS_COMPLETED("108", false),
	STATUS_NOT_DONE("109", false),
	STATUS_ENTERED_IN_ERROR("110", false),
	REASON_NOT_GIVEN("111", true),
	REASON_PATIENT_REFUSED("112", false),
	REASON_PATIENT_UNAVAILABLE("113", false),
	REASON_MEDICATION_UNAVAILABLE("114", false),
	REASON_CONTRAINDICATION("115", false),
	REASON_OTHER("116", false),
	REASON_DETAIL("117", true),
	ADMINISTRATION_TYPE("118", true),
	TYPE_SCHEDULED("119", false),
	TYPE_SINGLE_DOSE("120", false),
	TYPE_PRN("121", false),
	TYPE_AD_HOC("122", false),
	AD_HOC_MODALITY("123", true),
	MODALITY_VERBAL("124", false),
	MODALITY_EMERGENCY("125", false),
	AD_HOC_REASON("126", true),
	REGULARIZATION_STATUS("127", true),
	REGULARIZATION_PENDING("128", false),
	REGULARIZATION_DONE("129", false),
	REGULARIZING_ORDER("130", true),
	LOT_NUMBER("131", true),
	EXPIRATION_DATE("132", true),
	NOTE("133", true),
	LATE_ENTRY_REASON("134", true),
	COUNTERSIGN_STATUS("135", true),
	COUNTERSIGN_PENDING("136", false),
	COUNTERSIGN_DONE("137", false),
	CORRECTION_REASON("138", true),
	CORRECTED_FIELD("139", true),
	FIELD_DOSE("140", false),
	FIELD_DATE_TIME("141", false),
	FIELD_ROUTE("142", false),
	FIELD_SITE("143", false),
	FIELD_MEDICATION("144", false),
	FIELD_STATUS("145", false),
	FIELD_OTHER("146", false),
	COUNTERSIGN_NOTE("147", true),
	// suspected adverse drug reaction
	SUSPECTED_ADR("150", true),
	ADR_DESCRIPTION("151", true),
	ADR_ONSET("152", true),
	ADR_IDENTIFIED("153", true),
	ADR_SEVERITY("154", true),
	ADR_MILD("155", false),
	ADR_MODERATE("156", false),
	ADR_SEVERE("157", false),
	ADR_ACTION("158", true),
	ADR_NOTIFICATION_STATUS("159", true),
	ADR_NOTIFICATION_PENDING("161", false),
	ADR_NOTIFIED("162", false),
	ADR_NOTIFICATION_DATE("163", true),
	ADR_RELATED_RECORD("164", true),
	// confidentiality
	RESTRICTED_MEDICATIONS("170", false);

	private final String suffix;

	/** true = question concept used in eMAR obs (watched by the record locks). */
	private final boolean question;

	ConceptKey(String suffix, boolean question) {
		this.suffix = suffix;
		this.question = question;
	}

	public String defaultUuid() {
		return EmarConstants.UUID_PREFIX + suffix;
	}

	public boolean isQuestion() {
		return question;
	}

	public String globalProperty() {
		return EmarConstants.GP_UUID + camelCase(name());
	}

	/** ADMINISTRATION_RECORD → administrationRecord. */
	static String camelCase(String constant) {
		StringBuilder sb = new StringBuilder();
		boolean upper = false;
		for (char c : constant.toLowerCase().toCharArray()) {
			if (c == '_') {
				upper = true;
			} else {
				sb.append(upper ? Character.toUpperCase(c) : c);
				upper = false;
			}
		}
		return sb.toString();
	}
}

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

/** Suspected adverse drug reaction recorded from an administration. */
public class SuspectedAdr {

	public String uuid;

	/** uuid of the administration record version from which it was recorded. */
	public String recordUuid;

	public String encounterUuid;

	public Ref patient;

	public String patientIdentifier;

	public Ref medication;

	public boolean restricted;

	public String description;

	public Date onsetDate;

	public Date identifiedDate;

	public AdrSeverity severity;

	public String action;

	public AdrNotificationStatus notification;

	public Date notificationDate;

	public Ref recordedBy;

	/** identifiedDate + reporting deadline of the severity. */
	public Date dueDate;
}

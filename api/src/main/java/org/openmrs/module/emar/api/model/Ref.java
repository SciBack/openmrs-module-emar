/**
 * This Source Code Form is subject to the terms of the Mozilla Public License,
 * v. 2.0. If a copy of the MPL was not distributed with this file, You can
 * obtain one at http://mozilla.org/MPL/2.0/. eMAR is also distributed under
 * the terms of the Healthcare Disclaimer located at http://openmrs.org/license.
 *
 * Copyright (C) SciBack and the eMAR contributors.
 */
package org.openmrs.module.emar.api.model;

/** Readable reference to an OpenMRS entity: uuid + display name. */
public class Ref {

	public String uuid;

	public String display;

	public Ref() {
	}

	public Ref(String uuid, String display) {
		this.uuid = uuid;
		this.display = display;
	}

	public static Ref of(String uuid) {
		return uuid == null ? null : new Ref(uuid, null);
	}
}

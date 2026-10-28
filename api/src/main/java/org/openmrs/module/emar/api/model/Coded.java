/**
 * This Source Code Form is subject to the terms of the Mozilla Public License,
 * v. 2.0. If a copy of the MPL was not distributed with this file, You can
 * obtain one at http://mozilla.org/MPL/2.0/. eMAR is also distributed under
 * the terms of the Healthcare Disclaimer located at http://openmrs.org/license.
 *
 * Copyright (C) SciBack and the eMAR contributors.
 */
package org.openmrs.module.emar.api.model;

import org.openmrs.module.emar.api.ConceptKey;

/** Value of a closed list: external code (FHIR/REST) ⇄ answer concept. */
public interface Coded {

	String code();

	ConceptKey conceptKey();

	/** Looks up by external code; null if the code is null; IllegalArgumentException if it does not exist. */
	static <E extends Enum<E> & Coded> E fromCode(Class<E> type, String code) {
		if (code == null) {
			return null;
		}
		for (E e : type.getEnumConstants()) {
			if (e.code().equalsIgnoreCase(code.trim())) {
				return e;
			}
		}
		throw new IllegalArgumentException(code);
	}

	/** Looks up by concept key; null if none matches. */
	static <E extends Enum<E> & Coded> E fromConceptKey(Class<E> type, ConceptKey key) {
		for (E e : type.getEnumConstants()) {
			if (e.conceptKey() == key) {
				return e;
			}
		}
		return null;
	}
}

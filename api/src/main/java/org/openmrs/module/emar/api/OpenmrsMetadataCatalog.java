/**
 * This Source Code Form is subject to the terms of the Mozilla Public License,
 * v. 2.0. If a copy of the MPL was not distributed with this file, You can
 * obtain one at http://mozilla.org/MPL/2.0/. eMAR is also distributed under
 * the terms of the Healthcare Disclaimer located at http://openmrs.org/license.
 *
 * Copyright (C) SciBack and the eMAR contributors.
 */
package org.openmrs.module.emar.api;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;

import org.openmrs.Concept;
import org.openmrs.ConceptName;
import org.openmrs.api.context.Context;
import org.openmrs.module.emar.EmarConstants;
import org.springframework.stereotype.Component;

/**
 * Catalog read from OpenMRS. UUIDs come from the global properties {@code emar.uuid.*} when present (they are not
 * declared in config.xml so that no rows are created) and otherwise from the defaults of the Initializer configuration.
 * Cached for 60 s.
 */
@Component("emarMetadataCatalog")
public class OpenmrsMetadataCatalog implements MetadataCatalog {

	private static final long TTL_MS = 60_000L;

	private static final String ENCOUNTER_TYPE = "encounterType";

	private volatile Map<ConceptKey, String> uuids;

	private volatile Map<String, ConceptKey> byUuid;

	private volatile Map<String, String> others;

	private volatile long loadedAt;

	private void ensureLoaded() {
		long now = System.currentTimeMillis();
		if (uuids != null && now - loadedAt < TTL_MS) {
			return;
		}
		Map<ConceptKey, String> u = new EnumMap<>(ConceptKey.class);
		Map<String, ConceptKey> b = new HashMap<>();
		for (ConceptKey k : ConceptKey.values()) {
			String v = gp(k.globalProperty(), k.defaultUuid());
			u.put(k, v);
			b.put(v, k);
		}
		Map<String, String> o = new HashMap<>();
		o.put(ENCOUNTER_TYPE, gp(EmarConstants.GP_UUID_ENCOUNTER_TYPE, EmarConstants.ENCOUNTER_TYPE));
		for (EmarEncounterRole r : EmarEncounterRole.values()) {
			o.put(r.name(), gp(r.globalProperty(), r.defaultUuid()));
		}
		uuids = u;
		byUuid = b;
		others = o;
		loadedAt = now;
	}

	static String gp(String name, String defaultValue) {
		String v = Context.getAdministrationService().getGlobalProperty(name);
		return v == null || v.trim().isEmpty() ? defaultValue : v.trim();
	}

	@Override
	public String uuid(ConceptKey key) {
		ensureLoaded();
		return uuids.get(key);
	}

	@Override
	public Concept concept(ConceptKey key) {
		Concept c = Context.getConceptService().getConceptByUuid(uuid(key));
		if (c == null) {
			throw EmarException.validation("EMAR_CONFIGURATION_INCOMPLETE", "emar.error.missingConcept",
			    "Missing concept {0} ({1}): install the eMAR Initializer configuration", key, uuid(key));
		}
		return c;
	}

	@Override
	public ConceptKey keyOf(Concept concept) {
		if (concept == null) {
			return null;
		}
		ensureLoaded();
		return byUuid.get(concept.getUuid());
	}

	@Override
	public String encounterTypeUuid() {
		ensureLoaded();
		return others.get(ENCOUNTER_TYPE);
	}

	@Override
	public String roleUuid(EmarEncounterRole role) {
		ensureLoaded();
		return others.get(role.name());
	}

	@Override
	public String name(Concept concept) {
		if (concept == null) {
			return null;
		}
		ConceptName shortName = concept.getShortNameInLocale(Context.getLocale());
		if (shortName != null) {
			return shortName.getName();
		}
		ConceptName n = concept.getName(Context.getLocale());
		if (n == null) {
			n = concept.getName();
		}
		return n == null ? concept.getUuid() : n.getName();
	}
}

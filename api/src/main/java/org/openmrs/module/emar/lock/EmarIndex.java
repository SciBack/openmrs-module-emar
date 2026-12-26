/**
 * This Source Code Form is subject to the terms of the Mozilla Public License,
 * v. 2.0. If a copy of the MPL was not distributed with this file, You can
 * obtain one at http://mozilla.org/MPL/2.0/. eMAR is also distributed under
 * the terms of the Healthcare Disclaimer located at http://openmrs.org/license.
 *
 * Copyright (C) SciBack and the eMAR contributors.
 */
package org.openmrs.module.emar.lock;

import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

import org.apache.commons.logging.Log;
import org.apache.commons.logging.LogFactory;
import org.hibernate.FlushMode;
import org.hibernate.Session;
import org.hibernate.SessionFactory;
import org.hibernate.proxy.HibernateProxy;
import org.openmrs.Concept;
import org.openmrs.Encounter;
import org.openmrs.EncounterType;
import org.openmrs.Obs;
import org.openmrs.api.context.Context;
import org.openmrs.module.emar.EmarConstants;
import org.openmrs.module.emar.api.ConceptKey;
import org.openmrs.util.PrivilegeConstants;

/**
 * Static index of the internal ids of the eMAR question concepts and encounter type. Used by the record locks: the
 * Hibernate interceptor cannot query the database during a flush, so it compares against these ids. Reloaded by the
 * activator and, at most every 60 s, by the advice and the service.
 */
public final class EmarIndex {

	private static final Log log = LogFactory.getLog(EmarIndex.class);

	private static final long TTL_MS = 60_000L;

	private static volatile Set<Integer> concepts = Collections.emptySet();

	private static volatile Integer encounterType;

	private static volatile long loadedAt;

	private static volatile boolean complete;

	private EmarIndex() {
	}

	/** Reloads if expired or if the last load was incomplete. Must be called outside a flush. */
	public static void ensureLoaded() {
		if (complete && System.currentTimeMillis() - loadedAt < TTL_MS) {
			return;
		}
		reload();
	}

	private static final String[] PROXIES = { PrivilegeConstants.GET_CONCEPTS, PrivilegeConstants.GET_ENCOUNTER_TYPES,
	        PrivilegeConstants.GET_GLOBAL_PROPERTIES };

	/**
	 * Runs the load without the automatic flush. The advice calls it while the user's obs are being saved: a query would
	 * flush the half-edited obs, the core rejects that («Editing the fields [valueText] on Obs is not allowed») and the
	 * whole transaction is rolled back. Same pattern as the core's HibernateAdministrationDAO.validate().
	 */
	static void withoutFlush(Session session, Runnable load) {
		FlushMode previous = session.getHibernateFlushMode();
		session.setHibernateFlushMode(FlushMode.MANUAL);
		try {
			load.run();
		}
		finally {
			session.setHibernateFlushMode(previous);
		}
	}

	public static synchronized void reload() {
		try {
			withoutFlush(Context.getRegisteredComponent("sessionFactory", SessionFactory.class).getCurrentSession(),
			    EmarIndex::load);
		}
		catch (RuntimeException e) {
			log.warn("eMAR: could not load the record lock index: " + e.getMessage());
		}
	}

	/**
	 * Loads with read-only proxy privileges: the advice runs as the requesting user, who may not have «Get Concepts»;
	 * without this the lock would stay open for that user.
	 */
	private static void load() {
		for (String p : PROXIES) {
			Context.addProxyPrivilege(p);
		}
		try {
			Set<Integer> ids = new HashSet<>();
			int missing = 0;
			for (ConceptKey k : ConceptKey.values()) {
				if (!k.isQuestion()) {
					continue;
				}
				String uuid = value(k.globalProperty(), k.defaultUuid());
				Concept c = Context.getConceptService().getConceptByUuid(uuid);
				if (c == null) {
					missing++;
				} else {
					ids.add(c.getConceptId());
				}
			}
			EncounterType et = Context.getEncounterService()
			        .getEncounterTypeByUuid(value(EmarConstants.GP_UUID_ENCOUNTER_TYPE, EmarConstants.ENCOUNTER_TYPE));
			concepts = Collections.unmodifiableSet(ids);
			encounterType = et == null ? null : et.getEncounterTypeId();
			complete = missing == 0 && et != null;
			loadedAt = System.currentTimeMillis();
			if (!complete) {
				log.warn("eMAR: missing metadata (" + missing + " concepts" + (et == null ? " and the encounter type" : "")
				        + "); record locks are partial until the configuration is installed");
			}
		}
		finally {
			for (String p : PROXIES) {
				Context.removeProxyPrivilege(p);
			}
		}
	}

	private static String value(String gp, String defaultValue) {
		String v = Context.getAdministrationService().getGlobalProperty(gp);
		return v == null || v.trim().isEmpty() ? defaultValue : v.trim();
	}

	/** Tests only. */
	static void set(Set<Integer> conceptIds, Integer encounterTypeId) {
		concepts = conceptIds;
		encounterType = encounterTypeId;
		complete = true;
		loadedAt = System.currentTimeMillis();
	}

	public static boolean isEmarConcept(Concept c) {
		Integer id = id(c);
		return id != null && concepts.contains(id);
	}

	public static boolean isEmarEncounterType(EncounterType et) {
		Integer id = id(et);
		return id != null && id.equals(encounterType);
	}

	/** Full check (outside a flush): concept, parent group or encounter of the eMAR. */
	public static boolean isEmarObs(Obs o) {
		if (o == null) {
			return false;
		}
		if (isEmarConcept(o.getConcept())) {
			return true;
		}
		Obs g = o.getObsGroup();
		int hops = 0;
		while (g != null && hops++ < 10) {
			if (isEmarConcept(g.getConcept())) {
				return true;
			}
			g = g.getObsGroup();
		}
		return o.getEncounter() != null && isEmarEncounterType(o.getEncounter().getEncounterType());
	}

	public static boolean isEmarEncounter(Encounter e) {
		return e != null && isEmarEncounterType(e.getEncounterType());
	}

	/** Id without initialising the Hibernate proxy (safe during a flush). */
	static Integer id(Object entity) {
		if (entity == null) {
			return null;
		}
		if (entity instanceof HibernateProxy) {
			Object id = ((HibernateProxy) entity).getHibernateLazyInitializer().getIdentifier();
			return id instanceof Integer ? (Integer) id : null;
		}
		if (entity instanceof Concept) {
			return ((Concept) entity).getConceptId();
		}
		if (entity instanceof EncounterType) {
			return ((EncounterType) entity).getEncounterTypeId();
		}
		return null;
	}
}

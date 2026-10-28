/**
 * This Source Code Form is subject to the terms of the Mozilla Public License,
 * v. 2.0. If a copy of the MPL was not distributed with this file, You can
 * obtain one at http://mozilla.org/MPL/2.0/. eMAR is also distributed under
 * the terms of the Healthcare Disclaimer located at http://openmrs.org/license.
 *
 * Copyright (C) SciBack and the eMAR contributors.
 */
package org.openmrs.module.emar.api;

import java.util.Collection;
import java.util.Date;
import java.util.List;

import org.openmrs.Concept;
import org.openmrs.Drug;
import org.openmrs.Encounter;
import org.openmrs.EncounterRole;
import org.openmrs.EncounterType;
import org.openmrs.Location;
import org.openmrs.Obs;
import org.openmrs.Order;
import org.openmrs.Patient;
import org.openmrs.Provider;
import org.openmrs.User;
import org.openmrs.Visit;

/**
 * What the eMAR uses from the OpenMRS core, behind an interface so that the service can be tested without a context.
 * The implementation ({@link OpenmrsCoreGateway}) only calls public core services.
 */
public interface CoreGateway {

	Date now();

	boolean hasPrivilege(String privilege);

	boolean isAuthenticated();

	User user();

	/** First non-retired provider of the authenticated user's person, or null. */
	Provider currentProvider();

	Patient patient(String uuid);

	Order order(String uuid);

	Drug drug(String uuid);

	Provider provider(String uuid);

	Location location(String uuid);

	Concept concept(String uuid);

	EncounterType encounterType(String uuid);

	EncounterRole encounterRole(String uuid);

	List<Visit> activeVisits(Patient patient);

	Encounter saveEncounter(Encounter encounter);

	/** {@code Encounter.addProvider} (sets creator and date from the authenticated user). */
	void addProvider(Encounter encounter, EncounterRole role, Provider provider);

	Obs obs(String uuid);

	Obs saveObs(Obs obs);

	void voidObs(Obs obs, String reason);

	/** Non-voided obs with that question and answer (worklists). */
	List<Obs> obsWithAnswer(Concept question, Concept answer, Patient patient, Location location);

	/** Non-voided groups of the concept for the patient between dates (null = unbounded), newest first. */
	List<Obs> groups(Patient patient, Concept group, Date from, Date to);

	String globalProperty(String name);

	void addProxyPrivileges(Collection<String> privileges);

	void removeProxyPrivileges(Collection<String> privileges);

	void flushSession();
}

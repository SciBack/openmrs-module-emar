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
import java.util.Collections;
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
import org.openmrs.Person;
import org.openmrs.Provider;
import org.openmrs.User;
import org.openmrs.Visit;
import org.openmrs.api.context.Context;
import org.springframework.stereotype.Component;

/** {@link CoreGateway} implemented with the public core services (through {@link Context}). */
@Component("emarCoreGateway")
public class OpenmrsCoreGateway implements CoreGateway {

	@Override
	public Date now() {
		return new Date();
	}

	@Override
	public boolean hasPrivilege(String privilege) {
		return Context.hasPrivilege(privilege);
	}

	@Override
	public boolean isAuthenticated() {
		return Context.isAuthenticated();
	}

	@Override
	public User user() {
		return Context.getAuthenticatedUser();
	}

	@Override
	public Provider currentProvider() {
		User u = Context.getAuthenticatedUser();
		if (u == null || u.getPerson() == null) {
			return null;
		}
		for (Provider p : Context.getProviderService().getProvidersByPerson(u.getPerson(), false)) {
			return p;
		}
		return null;
	}

	@Override
	public Patient patient(String uuid) {
		return uuid == null ? null : Context.getPatientService().getPatientByUuid(uuid);
	}

	@Override
	public Order order(String uuid) {
		return uuid == null ? null : Context.getOrderService().getOrderByUuid(uuid);
	}

	@Override
	public Drug drug(String uuid) {
		return uuid == null ? null : Context.getConceptService().getDrugByUuid(uuid);
	}

	@Override
	public Provider provider(String uuid) {
		return uuid == null ? null : Context.getProviderService().getProviderByUuid(uuid);
	}

	@Override
	public Location location(String uuid) {
		return uuid == null ? null : Context.getLocationService().getLocationByUuid(uuid);
	}

	@Override
	public Concept concept(String uuid) {
		return uuid == null ? null : Context.getConceptService().getConceptByUuid(uuid);
	}

	@Override
	public EncounterType encounterType(String uuid) {
		return Context.getEncounterService().getEncounterTypeByUuid(uuid);
	}

	@Override
	public EncounterRole encounterRole(String uuid) {
		return Context.getEncounterService().getEncounterRoleByUuid(uuid);
	}

	@Override
	public List<Visit> activeVisits(Patient patient) {
		return Context.getVisitService().getActiveVisitsByPatient(patient);
	}

	@Override
	public Encounter saveEncounter(Encounter encounter) {
		return Context.getEncounterService().saveEncounter(encounter);
	}

	@Override
	public void addProvider(Encounter encounter, EncounterRole role, Provider provider) {
		encounter.addProvider(role, provider);
	}

	@Override
	public Obs obs(String uuid) {
		return uuid == null ? null : Context.getObsService().getObsByUuid(uuid);
	}

	@Override
	public Obs saveObs(Obs obs) {
		return Context.getObsService().saveObs(obs, null);
	}

	@Override
	public void voidObs(Obs obs, String reason) {
		Context.getObsService().voidObs(obs, reason);
	}

	@Override
	public List<Obs> obsWithAnswer(Concept question, Concept answer, Patient patient, Location location) {
		return Context.getObsService().getObservations(
		    patient == null ? null : Collections.<Person> singletonList(patient), null, Collections.singletonList(question),
		    Collections.singletonList(answer), null, location == null ? null : Collections.singletonList(location),
		    Collections.singletonList("obsDatetime"), null, null, null, null, false);
	}

	@Override
	public List<Obs> groups(Patient patient, Concept group, Date from, Date to) {
		return Context.getObsService().getObservations(Collections.<Person> singletonList(patient), null,
		    Collections.singletonList(group), null, null, null, Collections.singletonList("obsDatetime"), null, null, from,
		    to, false);
	}

	@Override
	public String globalProperty(String name) {
		return Context.getAdministrationService().getGlobalProperty(name);
	}

	@Override
	public void addProxyPrivileges(Collection<String> privileges) {
		for (String p : privileges) {
			Context.addProxyPrivilege(p);
		}
	}

	@Override
	public void removeProxyPrivileges(Collection<String> privileges) {
		for (String p : privileges) {
			Context.removeProxyPrivilege(p);
		}
	}

	@Override
	public void flushSession() {
		Context.flushSession();
	}
}

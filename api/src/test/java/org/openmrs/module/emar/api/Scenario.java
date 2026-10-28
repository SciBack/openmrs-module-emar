/**
 * This Source Code Form is subject to the terms of the Mozilla Public License,
 * v. 2.0. If a copy of the MPL was not distributed with this file, You can
 * obtain one at http://mozilla.org/MPL/2.0/. eMAR is also distributed under
 * the terms of the Healthcare Disclaimer located at http://openmrs.org/license.
 *
 * Copyright (C) SciBack and the eMAR contributors.
 */
package org.openmrs.module.emar.api;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;

import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import org.openmrs.Concept;
import org.openmrs.Drug;
import org.openmrs.DrugOrder;
import org.openmrs.Encounter;
import org.openmrs.EncounterProvider;
import org.openmrs.EncounterRole;
import org.openmrs.EncounterType;
import org.openmrs.Location;
import org.openmrs.Obs;
import org.openmrs.Patient;
import org.openmrs.Person;
import org.openmrs.PersonName;
import org.openmrs.Provider;
import org.openmrs.Visit;
import org.openmrs.module.emar.EmarConstants;
import org.openmrs.module.emar.lock.EmarIndexTestSupport;

/**
 * Test scenario with fictitious data (patient 99999901, «HTEST» marker): core mocked with Mockito, in-memory catalog
 * and the real mapper. «Saved» obs get a uuid and creation date and can be looked up by uuid.
 */
public class Scenario {

	public static final long MIN = 60_000L;

	public final Date now = new Date(1_800_000_000_000L);

	public final FakeMetadataCatalog catalog = new FakeMetadataCatalog();

	public final CoreGateway core = mock(CoreGateway.class);

	public final ObsGroupMapper mapper = new ObsGroupMapper(catalog);

	public final EmarServiceImpl service = new EmarServiceImpl(core, catalog, mapper);

	public final Set<String> privileges = new HashSet<>();

	public final Map<String, Obs> savedObs = new HashMap<>();

	public final Patient patient = new Patient(1);

	public final Provider nurse = provider("prov-nurse", "Nurse", "HTEST");

	public final Provider technician = provider("prov-tech", "Technician", "HTEST");

	public final Provider physician = provider("prov-phys", "Physician", "HTEST");

	public Provider me = nurse;

	public final Concept drugConcept = new Concept(50);

	public final Drug drug = new Drug(7);

	public final Concept ml = new Concept(60);

	public final Concept im = new Concept(61);

	public final DrugOrder order = new DrugOrder(9);

	public final Location ward = new Location(3);

	public final Visit visit = new Visit(4);

	/** The module's write permission was open when saving. */
	public boolean writeAllowedWhenSaving;

	public Scenario() {
		patient.setUuid("pat-99999901");
		patient.addName(new PersonName("Ana", null, "HTEST Test"));
		drugConcept.setUuid("concept-ketorolac");
		drug.setUuid("drug-ketorolac");
		drug.setName("Ketorolac 30 mg/mL injection");
		drug.setConcept(drugConcept);
		ml.setUuid("unit-ml");
		im.setUuid("route-im");
		order.setUuid("order-1");
		order.setPatient(patient);
		order.setDrug(drug);
		order.setConcept(drugConcept);
		order.setDose(1.0);
		order.setDoseUnits(ml);
		order.setRoute(im);
		order.setDateActivated(new Date(now.getTime() - 120 * MIN));
		ward.setUuid("loc-ward");
		ward.setName("Treatment room");
		visit.setUuid("visit-1");
		visit.setStartDatetime(new Date(now.getTime() - 180 * MIN));
		visit.setLocation(ward);
		visit.setPatient(patient);

		EmarIndexTestSupport.setFrom(catalog);

		EncounterType et = new EncounterType(20);
		et.setUuid(EmarConstants.ENCOUNTER_TYPE);
		Map<String, EncounterRole> roles = new HashMap<>();
		int i = 30;
		for (EmarEncounterRole r : EmarEncounterRole.values()) {
			EncounterRole er = new EncounterRole(i++);
			er.setUuid(r.defaultUuid());
			roles.put(r.defaultUuid(), er);
		}
		lenient().when(core.now()).thenAnswer(x -> now);
		lenient().when(core.hasPrivilege(anyString())).thenAnswer(x -> privileges.contains(x.getArgument(0)));
		lenient().when(core.isAuthenticated()).thenReturn(true);
		lenient().when(core.currentProvider()).thenAnswer(x -> me);
		lenient().when(core.patient("pat-99999901")).thenReturn(patient);
		lenient().when(core.order("order-1")).thenReturn(order);
		lenient().when(core.drug("drug-ketorolac")).thenReturn(drug);
		lenient().when(core.provider("prov-phys")).thenReturn(physician);
		lenient().when(core.location("loc-ward")).thenReturn(ward);
		lenient().when(core.concept(anyString())).thenAnswer(x -> {
			String u = x.getArgument(0);
			for (Concept c : catalog.concepts.values()) {
				if (c.getUuid().equals(u)) {
					return c;
				}
			}
			return u.equals("unit-ml") ? ml : u.equals("route-im") ? im : null;
		});
		lenient().when(core.encounterType(EmarConstants.ENCOUNTER_TYPE)).thenReturn(et);
		lenient().when(core.encounterRole(anyString())).thenAnswer(x -> roles.get(x.<String> getArgument(0)));
		lenient().when(core.activeVisits(patient)).thenAnswer(x -> Collections.singletonList(visit));
		lenient().when(core.obs(anyString())).thenAnswer(x -> savedObs.get(x.<String> getArgument(0)));
		lenient().when(core.saveEncounter(any(Encounter.class))).thenAnswer(x -> {
			Encounter e = x.getArgument(0);
			writeAllowedWhenSaving = EmarWriteContext.isActive();
			e.setDateCreated(now);
			for (Obs o : e.getAllObs(true)) {
				persist(o);
			}
			return e;
		});
		lenient().doAnswer(x -> {
			EncounterProvider ep = new EncounterProvider();
			ep.setEncounter(x.getArgument(0));
			ep.setEncounterRole(x.getArgument(1));
			ep.setProvider(x.getArgument(2));
			((Encounter) x.getArgument(0)).getEncounterProviders().add(ep);
			return null;
		}).when(core).addProvider(any(Encounter.class), any(EncounterRole.class), any(Provider.class));
		lenient().when(core.saveObs(any(Obs.class))).thenAnswer(x -> {
			writeAllowedWhenSaving = EmarWriteContext.isActive();
			Obs o = x.getArgument(0);
			persist(o);
			return o;
		});
		lenient().doAnswer(x -> {
			Obs o = x.getArgument(0);
			o.setVoided(true);
			o.setVoidReason(x.getArgument(1));
			o.setDateVoided(now);
			for (Obs m : ObsGroupMapper.membersOf(o, false)) {
				m.setVoided(true);
				m.setVoidReason(x.getArgument(1));
				m.setDateVoided(now);
			}
			return null;
		}).when(core).voidObs(any(Obs.class), anyString());
	}

	private void persist(Obs o) {
		if (o.getDateCreated() == null) {
			o.setDateCreated(now);
		}
		savedObs.put(o.getUuid(), o);
		for (Obs m : ObsGroupMapper.membersOf(o, true)) {
			persist(m);
		}
	}

	public static Provider provider(String uuid, String givenName, String familyName) {
		Person p = new Person();
		p.addName(new PersonName(givenName, null, familyName));
		Provider pr = new Provider();
		pr.setUuid(uuid);
		pr.setPerson(p);
		pr.setIdentifier(uuid);
		return pr;
	}

	public void with(String... privs) {
		privileges.clear();
		privileges.addAll(Arrays.asList(privs));
	}
}

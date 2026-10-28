/**
 * This Source Code Form is subject to the terms of the Mozilla Public License,
 * v. 2.0. If a copy of the MPL was not distributed with this file, You can
 * obtain one at http://mozilla.org/MPL/2.0/. eMAR is also distributed under
 * the terms of the Healthcare Disclaimer located at http://openmrs.org/license.
 *
 * Copyright (C) SciBack and the eMAR contributors.
 */
package org.openmrs.module.emar.api;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Collections;
import java.util.Date;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.openmrs.Concept;
import org.openmrs.ConceptMap;
import org.openmrs.ConceptReferenceTerm;
import org.openmrs.ConceptSource;
import org.openmrs.Obs;
import org.openmrs.module.emar.api.ObsGroupMapper.GroupData;
import org.openmrs.module.emar.api.model.AdministrationRecord;
import org.openmrs.module.emar.api.model.AdministrationStatus;
import org.openmrs.module.emar.api.model.AdministrationType;
import org.openmrs.module.emar.api.model.CorrectedField;
import org.openmrs.module.emar.api.model.CountersignStatus;

class ObsGroupMapperTest {

	private final Scenario s = new Scenario();

	private GroupData data() {
		GroupData d = new GroupData();
		d.order = s.order;
		d.medication = s.drug;
		d.status = AdministrationStatus.COMPLETED;
		d.effectiveDateTime = new Date(s.now.getTime() - 5 * Scenario.MIN);
		d.dose = 1.0;
		d.doseUnit = s.ml;
		d.route = s.im;
		d.type = AdministrationType.SCHEDULED;
		d.countersign = CountersignStatus.PENDING;
		d.lotNumber = "L-1";
		d.expirationDate = new Date(s.now.getTime() + 86_400_000L);
		d.location = s.ward;
		d.correctionReason = "reason";
		d.correctedFields.add(CorrectedField.DOSE);
		return d;
	}

	@Test
	void roundTripKeepsTheData() {
		Obs g = s.mapper.buildGroup(data(), s.patient, null);
		assertEquals(ConceptKey.ADMINISTRATION_RECORD, s.catalog.keyOf(g.getConcept()));
		Obs med = s.mapper.members(g, ConceptKey.MEDICATION).get(0);
		assertSame(s.drug, med.getValueDrug());
		assertSame(s.drugConcept, med.getValueCoded(), "ObsValidator requires valueCoded together with valueDrug");
		AdministrationRecord r = s.mapper.toRecord(g);
		assertEquals("drug-ketorolac", r.medication.uuid);
		assertEquals(AdministrationStatus.COMPLETED, r.status);
		assertEquals(1.0, r.dose);
		assertEquals("L-1", r.lotNumber);
		assertEquals(CountersignStatus.PENDING, r.countersign);
		assertEquals("order-1", r.orderUuid);
		assertEquals("loc-ward", r.location.uuid);
		assertEquals(1, r.correctedFields.size());
	}

	@Test
	void readDataDoesNotInheritCorrectionReasonOrCorrectedFields() {
		Obs g = s.mapper.buildGroup(data(), s.patient, null);
		GroupData d = s.mapper.readData(g);
		assertNull(d.correctionReason);
		assertTrue(d.correctedFields.isEmpty());
		assertEquals("L-1", d.lotNumber);
		assertSame(s.im, d.route);
	}

	@Test
	void voidedVersionKeepsItsMembersButNotThoseReplacedEarlier() {
		Obs g = s.mapper.buildGroup(data(), s.patient, null);
		Obs pending = s.mapper.members(g, ConceptKey.COUNTERSIGN_STATUS).get(0);
		pending.setVoided(true);
		pending.setVoidReason("eMAR: countersigned");
		pending.setDateVoided(new Date(1));
		s.mapper.addCoded(g, ConceptKey.COUNTERSIGN_STATUS, CountersignStatus.COUNTERSIGNED, s.now);
		g.setVoided(true);
		g.setVoidReason("eMAR correction: x");
		g.setDateVoided(s.now);
		for (Obs m : ObsGroupMapper.membersOf(g, false)) {
			m.setVoided(true);
			m.setVoidReason("eMAR correction: x");
			m.setDateVoided(s.now);
		}
		List<Obs> version = s.mapper.membersOfVersion(g);
		assertFalse(version.contains(pending));
		assertEquals(CountersignStatus.COUNTERSIGNED, s.mapper.toRecord(g).countersign);
		assertFalse(s.mapper.toRecord(g).current);
	}

	@Test
	void ucumFromMapping() {
		Concept ml = new Concept(77);
		ConceptSource ucum = new ConceptSource();
		ucum.setName("UCUM");
		ml.setConceptMappings(Collections.singletonList(new ConceptMap(new ConceptReferenceTerm(ucum, "mL", null), null)));
		assertEquals("mL", ObsGroupMapper.ucum(ml));
		assertNull(ObsGroupMapper.ucum(new Concept(78)));
	}
}

/**
 * This Source Code Form is subject to the terms of the Mozilla Public License,
 * v. 2.0. If a copy of the MPL was not distributed with this file, You can
 * obtain one at http://mozilla.org/MPL/2.0/. eMAR is also distributed under
 * the terms of the Healthcare Disclaimer located at http://openmrs.org/license.
 *
 * Copyright (C) SciBack and the eMAR contributors.
 */
package org.openmrs.module.emar.fhir;

import static org.junit.jupiter.api.Assertions.*;
import static org.openmrs.module.emar.EmarConstants.*;

import java.util.Date;

import org.hl7.fhir.r4.model.CodeType;
import org.hl7.fhir.r4.model.CodeableConcept;
import org.hl7.fhir.r4.model.Coding;
import org.hl7.fhir.r4.model.DateTimeType;
import org.hl7.fhir.r4.model.Extension;
import org.hl7.fhir.r4.model.MedicationAdministration;
import org.hl7.fhir.r4.model.MedicationAdministration.MedicationAdministrationStatus;
import org.hl7.fhir.r4.model.Quantity;
import org.hl7.fhir.r4.model.Reference;
import org.hl7.fhir.r4.model.StringType;
import org.junit.jupiter.api.Test;
import org.openmrs.module.emar.api.EmarException;
import org.openmrs.module.emar.api.model.AdHocModality;
import org.openmrs.module.emar.api.model.AdministrationRecord;
import org.openmrs.module.emar.api.model.AdministrationRequest;
import org.openmrs.module.emar.api.model.AdministrationStatus;
import org.openmrs.module.emar.api.model.AdministrationType;
import org.openmrs.module.emar.api.model.CorrectedField;
import org.openmrs.module.emar.api.model.CountersignStatus;
import org.openmrs.module.emar.api.model.Ref;

class MedicationAdministrationTranslatorTest {

	private final MedicationAdministrationTranslator t = new MedicationAdministrationTranslator();

	private AdministrationRecord record() {
		AdministrationRecord r = new AdministrationRecord();
		r.uuid = "group-1";
		r.encounterUuid = "enc-1";
		r.patient = new Ref("pat-1", "Ana HTEST");
		r.orderUuid = "order-1";
		r.medication = new Ref("drug-1", "Ketorolac 30 mg/mL");
		r.status = AdministrationStatus.COMPLETED;
		r.effectiveDateTime = new Date(1_800_000_000_000L);
		r.recordedDateTime = new Date(1_800_000_060_000L);
		r.dose = 1.0;
		r.doseUnit = new Ref("unit-ml", "milliliter");
		r.route = new Ref("route-im", "Intramuscular");
		r.performer = new Ref("prov-1", "Nurse HTEST");
		r.type = AdministrationType.SCHEDULED;
		r.countersign = CountersignStatus.PENDING;
		r.lotNumber = "L-1";
		r.previousVersionUuid = "group-0";
		r.correctedFields.add(CorrectedField.DOSE);
		return r;
	}

	@Test
	void toFhirStatusReferencesAndReadableDose() {
		MedicationAdministration ma = t.toFhir(record());
		assertEquals("group-1", ma.getIdElement().getIdPart());
		assertEquals(MedicationAdministrationStatus.COMPLETED, ma.getStatus());
		assertEquals("MedicationRequest/order-1", ma.getRequest().getReference());
		assertEquals("Patient/pat-1", ma.getSubject().getReference());
		assertEquals("Encounter/enc-1", ma.getContext().getReference());
		assertEquals("Medication/drug-1", ma.getMedicationReference().getReference());
		assertEquals("Practitioner/prov-1", ma.getPerformerFirstRep().getActor().getReference());
		assertEquals("performer", ma.getPerformerFirstRep().getFunction().getCodingFirstRep().getCode());
		Quantity q = ma.getDosage().getDose();
		assertEquals(1.0, q.getValue().doubleValue());
		assertEquals("milliliter", q.getUnit(), "readable unit, not an internal id");
		assertEquals("unit-ml", q.getCode());
		assertEquals("route-im", ma.getDosage().getRoute().getCodingFirstRep().getCode());
		assertEquals("pending", ma.getExtensionByUrl(EXT_COUNTERSIGN_STATUS).getValue().primitiveValue());
		assertEquals("L-1", ma.getExtensionByUrl(EXT_LOT_NUMBER).getValue().primitiveValue());
		assertEquals("MedicationAdministration/group-0",
		    ((Reference) ma.getExtensionByUrl(EXT_PREVIOUS_VERSION).getValue()).getReference());
		assertEquals("dose", ma.getExtensionByUrl(EXT_CORRECTED_FIELD).getValue().primitiveValue());
		assertTrue(ma.getMeta().getSecurity().isEmpty());
	}

	@Test
	void ucumWhenTheConceptIsMapped() {
		AdministrationRecord r = record();
		r.doseUnitUcum = "mL";
		Quantity q = t.toFhir(r).getDosage().getDose();
		assertEquals(UCUM_SYSTEM, q.getSystem());
		assertEquals("mL", q.getCode());
	}

	@Test
	void restrictedWithoutNameAndWithRestrictedLabel() {
		AdministrationRecord r = record();
		r.restricted = true;
		r.medication = new Ref(null, DEFAULT_RESTRICTED_MEDICATION_LABEL);
		MedicationAdministration ma = t.toFhir(r);
		assertFalse(ma.hasMedicationReference());
		assertEquals(DEFAULT_RESTRICTED_MEDICATION_LABEL, ma.getMedicationCodeableConcept().getText());
		assertEquals("R", ma.getMeta().getSecurityFirstRep().getCode());
	}

	@Test
	void notDoneWithReason() {
		AdministrationRecord r = record();
		r.status = AdministrationStatus.NOT_DONE;
		r.reasonNotGiven = new Ref("reason-1", "Patient refused");
		r.reasonDetail = "Afraid";
		MedicationAdministration ma = t.toFhir(r);
		assertEquals(MedicationAdministrationStatus.NOTDONE, ma.getStatus());
		assertEquals("reason-1", ma.getStatusReasonFirstRep().getCodingFirstRep().getCode());
		assertEquals("Afraid", ma.getStatusReasonFirstRep().getText());
	}

	@Test
	void toRequestAdHocWithExtensions() {
		MedicationAdministration ma = new MedicationAdministration();
		ma.setStatus(MedicationAdministrationStatus.COMPLETED);
		ma.setSubject(new Reference("Patient/pat-1"));
		ma.setMedication(new Reference("Medication/drug-1"));
		ma.setEffective(new DateTimeType("2026-10-23T10:20:00-05:00"));
		ma.addReasonCode(new CodeableConcept().setText("Asthma attack"));
		ma.getDosage().setDose(new Quantity().setValue(2).setCode("unit-puff"))
		        .setRoute(new CodeableConcept(new Coding(null, "route-inh", null)));
		ma.addExtension(new Extension(EXT_ADMINISTRATION_TYPE, new CodeType("ad-hoc")));
		ma.addExtension(new Extension(EXT_AD_HOC_MODALITY, new CodeType("verbal")));
		ma.addExtension(new Extension(EXT_ORDERER, new Reference("Practitioner/prov-phys")));
		ma.addExtension(new Extension(EXT_LATE_ENTRY_REASON, new StringType("Simultaneous emergency")));
		AdministrationRequest s = t.toRequest(ma);
		assertEquals("pat-1", s.patientUuid);
		assertNull(s.orderUuid);
		assertEquals("drug-1", s.medicationUuid);
		assertEquals(AdministrationStatus.COMPLETED, s.status);
		assertEquals(AdministrationType.AD_HOC, s.type);
		assertEquals(AdHocModality.VERBAL, s.adHocModality);
		assertEquals("prov-phys", s.ordererUuid);
		assertEquals("Asthma attack", s.adHocReason);
		assertEquals(2.0, s.dose);
		assertEquals("unit-puff", s.doseUnitUuid);
		assertEquals("route-inh", s.routeUuid);
		assertEquals("Simultaneous emergency", s.lateEntryReason);
		assertEquals(new DateTimeType("2026-10-23T10:20:00-05:00").getValue(), s.effectiveDateTime);
	}

	@Test
	void malformedRequestsAre400() {
		MedicationAdministration ma = new MedicationAdministration();
		ma.setStatus(MedicationAdministrationStatus.COMPLETED);
		assertEquals(EmarException.Type.BAD_REQUEST, assertThrows(EmarException.class, () -> t.toRequest(ma)).getType(),
		    "without subject");
		ma.setSubject(new Reference("Practitioner/x"));
		assertThrows(EmarException.class, () -> t.toRequest(ma), "subject of another type");
		ma.setSubject(new Reference("Patient/pat-1"));
		ma.setMedication(new CodeableConcept().setText("something"));
		assertThrows(EmarException.class, () -> t.toRequest(ma), "medicationCodeableConcept not supported");
		ma.setMedication(new Reference("Medication/drug-1"));
		ma.addExtension(new Extension(EXT_ADMINISTRATION_TYPE, new CodeType("made-up")));
		assertThrows(EmarException.class, () -> t.toRequest(ma), "unsupported type");
	}

	@Test
	void enteredInErrorIsTranslatedSoThatTheServiceRejectsIt() {
		MedicationAdministration ma = new MedicationAdministration();
		ma.setStatus(MedicationAdministrationStatus.ENTEREDINERROR);
		ma.setSubject(new Reference("Patient/pat-1"));
		assertEquals(AdministrationStatus.ENTERED_IN_ERROR, t.toRequest(ma).status);
	}
}

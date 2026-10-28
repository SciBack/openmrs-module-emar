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
import static org.openmrs.module.emar.EmarConstants.*;

import java.util.Collections;
import java.util.Date;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.openmrs.Concept;
import org.openmrs.Obs;
import org.openmrs.api.APIAuthenticationException;
import org.openmrs.module.emar.api.model.AdHocModality;
import org.openmrs.module.emar.api.model.AdministrationRecord;
import org.openmrs.module.emar.api.model.AdministrationRequest;
import org.openmrs.module.emar.api.model.AdministrationStatus;
import org.openmrs.module.emar.api.model.AdministrationType;
import org.openmrs.module.emar.api.model.AdrNotificationStatus;
import org.openmrs.module.emar.api.model.AdrSeverity;
import org.openmrs.module.emar.api.model.CorrectedField;
import org.openmrs.module.emar.api.model.CorrectionRequest;
import org.openmrs.module.emar.api.model.CountersignStatus;
import org.openmrs.module.emar.api.model.RegularizationStatus;
import org.openmrs.module.emar.api.model.SuspectedAdr;

class EmarServiceImplTest {

	private Scenario s;

	@BeforeEach
	void setUp() {
		s = new Scenario();
		s.with(PRIV_VIEW, PRIV_RECORD, PRIV_RECORD_AD_HOC, PRIV_CORRECT, PRIV_COUNTERSIGN, PRIV_REGULARIZE,
		    PRIV_MANAGE_PHARMACOVIGILANCE, PRIV_VIEW_RESTRICTED);
	}

	private AdministrationRequest withOrder() {
		AdministrationRequest r = new AdministrationRequest();
		r.patientUuid = "pat-99999901";
		r.orderUuid = "order-1";
		r.status = AdministrationStatus.COMPLETED;
		r.effectiveDateTime = new Date(s.now.getTime() - 5 * Scenario.MIN);
		r.note = "HTEST";
		return r;
	}

	private AdministrationRequest adHoc() {
		AdministrationRequest r = new AdministrationRequest();
		r.patientUuid = "pat-99999901";
		r.medicationUuid = "drug-ketorolac";
		r.status = AdministrationStatus.COMPLETED;
		r.ordererUuid = "prov-phys";
		r.adHocModality = AdHocModality.VERBAL;
		r.adHocReason = "Acute pain in the treatment room (HTEST)";
		r.dose = 1.0;
		return r;
	}

	private static String code(Runnable r) {
		return assertThrows(EmarException.class, r::run).getCode();
	}

	@Test
	void recordsAgainstTheOrderWithTheOrdersDoseAndRoute() {
		AdministrationRecord r = s.service.record(withOrder());
		assertTrue(s.writeAllowedWhenSaving, "saving happens with the module's permission open");
		assertFalse(EmarWriteContext.isActive(), "the permission is closed at the end");
		assertEquals("order-1", r.orderUuid);
		assertEquals(AdministrationStatus.COMPLETED, r.status);
		assertEquals(1.0, r.dose);
		assertEquals("unit-ml", r.doseUnit.uuid);
		assertEquals("route-im", r.route.uuid);
		assertEquals("drug-ketorolac", r.medication.uuid);
		assertEquals(AdministrationType.SCHEDULED, r.type);
		assertEquals(CountersignStatus.NOT_REQUIRED, r.countersign);
		assertEquals("prov-nurse", r.performer.uuid);
		assertEquals("loc-ward", r.location.uuid);
		Obs g = s.savedObs.get(r.uuid);
		assertSame(s.order, g.getOrder(), "obs.order = DrugOrder");
		assertSame(s.visit, g.getEncounter().getVisit());
		for (Obs m : g.getGroupMembers()) {
			assertSame(s.order, m.getOrder());
			assertSame(s.ward, m.getLocation());
		}
	}

	@Test
	void withoutPrivilegesIs403() {
		s.with(PRIV_VIEW);
		assertThrows(APIAuthenticationException.class, () -> s.service.record(withOrder()));
		s.with();
		assertThrows(APIAuthenticationException.class, () -> s.service.get("x"));
	}

	@Test
	void technicianStaysPendingCountersignatureAndTheNurseCountersigns() {
		s.with(PRIV_VIEW, PRIV_RECORD_WITH_COUNTERSIGN);
		s.me = s.technician;
		AdministrationRecord r = s.service.record(withOrder());
		assertEquals(CountersignStatus.PENDING, r.countersign);
		assertEquals("prov-tech", r.performer.uuid);

		assertThrows(APIAuthenticationException.class, () -> s.service.countersign(r.uuid, null),
		    "without eMAR: Countersign");
		s.with(PRIV_VIEW, PRIV_COUNTERSIGN);
		assertEquals("EMAR_COUNTERSIGN_OWN_RECORD", code(() -> s.service.countersign(r.uuid, null)));

		s.me = s.nurse;
		AdministrationRecord cs = s.service.countersign(r.uuid, "Checked (HTEST)");
		assertEquals(CountersignStatus.COUNTERSIGNED, cs.countersign);
		assertEquals("prov-nurse", cs.countersigner.uuid);
		assertEquals("Checked (HTEST)", cs.countersignNote);
		assertEquals(r.uuid, cs.uuid, "countersigning does not create a new version");
		assertEquals("EMAR_COUNTERSIGN_NOT_PENDING", code(() -> s.service.countersign(r.uuid, null)));
	}

	@Test
	void notDoneRequiresACodedReason() {
		AdministrationRequest r = withOrder();
		r.status = AdministrationStatus.NOT_DONE;
		assertEquals("EMAR_NOT_DONE_REASON_REQUIRED", code(() -> s.service.record(r)));
		r.reasonNotGivenUuid = ConceptKey.REASON_PATIENT_REFUSED.defaultUuid();
		r.reasonDetail = "Afraid of needles (HTEST)";
		AdministrationRecord rec = s.service.record(r);
		assertEquals(AdministrationStatus.NOT_DONE, rec.status);
		assertEquals(ConceptKey.REASON_PATIENT_REFUSED.defaultUuid(), rec.reasonNotGiven.uuid);
		r.reasonNotGivenUuid = ConceptKey.LOT_NUMBER.defaultUuid();
		assertEquals("EMAR_INVALID_CONCEPT", code(() -> s.service.record(r)), "not an answer of reason not given");
	}

	@Test
	void notDoneCarriesNoDoseOrRouteNotEvenFromTheOrder() {
		AdministrationRequest r = withOrder();
		r.status = AdministrationStatus.NOT_DONE;
		r.reasonNotGivenUuid = ConceptKey.REASON_PATIENT_UNAVAILABLE.defaultUuid();
		r.siteUuid = "route-im";
		r.lotNumber = "L-1";
		AdministrationRecord rec = s.service.record(r);
		assertNull(rec.dose);
		assertNull(rec.doseUnit);
		assertNull(rec.route);
		assertNull(rec.site);
		assertNull(rec.lotNumber);
		assertTrue(s.mapper.members(s.savedObs.get(rec.uuid), ConceptKey.DOSE).isEmpty());
		assertTrue(s.mapper.members(s.savedObs.get(rec.uuid), ConceptKey.ROUTE).isEmpty());

		CorrectionRequest c = new CorrectionRequest();
		c.reason = "It was not administered";
		c.correctedFields.add(CorrectedField.STATUS);
		c.status = AdministrationStatus.NOT_DONE;
		c.reasonNotGivenUuid = ConceptKey.REASON_PATIENT_UNAVAILABLE.defaultUuid();
		AdministrationRecord v2 = s.service.correct(s.service.record(withOrder()).uuid, c);
		assertNull(v2.dose, "correcting to not-done removes dose and route");
		assertNull(v2.route);
	}

	@Test
	void lateEntryRequiresAReasonAndIsFlagged() {
		AdministrationRequest r = withOrder();
		r.effectiveDateTime = new Date(s.now.getTime() - 45 * Scenario.MIN);
		assertEquals("EMAR_LATE_ENTRY_REASON_REQUIRED", code(() -> s.service.record(r)));
		r.lateEntryReason = "Simultaneous emergency";
		assertEquals("Simultaneous emergency", s.service.record(r).lateEntryReason);
	}

	@Test
	void futureTimeAndInactiveOrder() {
		AdministrationRequest r = withOrder();
		r.effectiveDateTime = new Date(s.now.getTime() + 10 * Scenario.MIN);
		assertEquals("EMAR_FUTURE_DATETIME", code(() -> s.service.record(r)));
		s.order.setAutoExpireDate(new Date(s.now.getTime() - 60 * Scenario.MIN));
		assertEquals("EMAR_ORDER_NOT_ACTIVE", code(() -> s.service.record(withOrder())));
	}

	@Test
	void noActiveVisitIsNotRecorded() {
		Mockito.when(s.core.activeVisits(s.patient)).thenReturn(Collections.emptyList());
		assertEquals("EMAR_NO_ACTIVE_VISIT", code(() -> s.service.record(withOrder())));
		Mockito.when(s.core.globalProperty(GP_REQUIRE_ACTIVE_VISIT)).thenReturn("false");
		AdministrationRecord r = s.service.record(withOrder());
		assertNull(s.savedObs.get(r.uuid).getEncounter().getVisit(), "with requireActiveVisit=false there is no visit");
	}

	@Test
	void performerIsAlwaysTheUsersProvider() {
		AdministrationRequest r = withOrder();
		r.performerUuid = "prov-phys";
		assertEquals("EMAR_PERFORMER_MISMATCH", code(() -> s.service.record(r)));
		s.me = null;
		assertEquals("EMAR_USER_WITHOUT_PROVIDER", code(() -> s.service.record(withOrder())));
	}

	@Test
	void adHocRequiresOrdererModalityAndReasonAndIsPendingRegularization() {
		AdministrationRequest r = adHoc();
		r.ordererUuid = null;
		assertEquals("EMAR_AD_HOC_ORDERER_REQUIRED", code(() -> s.service.record(r)));
		AdministrationRequest r2 = adHoc();
		r2.adHocModality = null;
		assertEquals("EMAR_AD_HOC_MODALITY_REQUIRED", code(() -> s.service.record(r2)));
		AdministrationRequest r3 = adHoc();
		r3.adHocReason = " ";
		assertEquals("EMAR_AD_HOC_REASON_REQUIRED", code(() -> s.service.record(r3)));

		s.with(PRIV_VIEW, PRIV_RECORD);
		assertThrows(APIAuthenticationException.class, () -> s.service.record(adHoc()), "missing eMAR: Record Ad Hoc");
		s.with(PRIV_VIEW, PRIV_RECORD, PRIV_RECORD_AD_HOC, PRIV_REGULARIZE);

		AdministrationRecord rec = s.service.record(adHoc());
		assertEquals(AdministrationType.AD_HOC, rec.type);
		assertEquals(AdHocModality.VERBAL, rec.adHocModality);
		assertEquals("prov-phys", rec.orderer.uuid);
		assertEquals(RegularizationStatus.PENDING, rec.regularization);
		assertEquals(new Date(s.now.getTime() + 24 * 60 * Scenario.MIN), rec.regularizationDue);
		assertNull(rec.orderUuid);

		// the regularizing order: same drug, after the administration
		s.order.setDateActivated(new Date(s.now.getTime() + Scenario.MIN));
		AdministrationRecord reg = s.service.regularize(rec.uuid, "order-1");
		assertEquals(RegularizationStatus.REGULARIZED, reg.regularization);
		assertEquals("order-1", reg.regularizingOrderUuid);
		assertEquals("EMAR_NOT_AD_HOC", code(() -> s.service.regularize(rec.uuid, "order-1")));
	}

	@Test
	void regularizationDoesNotAcceptAnEarlierOrder() {
		AdministrationRecord rec = s.service.record(adHoc());
		assertEquals("EMAR_INVALID_ORDER", code(() -> s.service.regularize(rec.uuid, "order-1")),
		    "the scenario's order is 2 h old: it does not regularize");
	}

	@Test
	void correctionCreatesANewVersionAndVoidsThePreviousOneWithTheReason() {
		AdministrationRecord r = s.service.record(withOrder());
		CorrectionRequest c = new CorrectionRequest();
		c.dose = 0.5;
		assertEquals("EMAR_CORRECTION_REASON_REQUIRED", code(() -> s.service.correct(r.uuid, c)));
		c.reason = "Typed 1 mL; 0.5 mL was given";
		assertEquals("EMAR_CORRECTION_FIELD_REQUIRED", code(() -> s.service.correct(r.uuid, c)));
		c.correctedFields.add(CorrectedField.DOSE);

		AdministrationRecord v2 = s.service.correct(r.uuid, c);
		assertNotEquals(r.uuid, v2.uuid);
		assertEquals(r.uuid, v2.previousVersionUuid);
		assertEquals(0.5, v2.dose);
		assertEquals("route-im", v2.route.uuid, "what is not corrected is kept");
		assertEquals(c.reason, v2.correctionReason);
		assertEquals(Collections.singletonList(CorrectedField.DOSE), v2.correctedFields);
		Obs old = s.savedObs.get(r.uuid);
		assertTrue(old.getVoided(), "the previous version is voided, not deleted");
		assertTrue(old.getVoidReason().contains(c.reason));
		assertEquals("EMAR_RECORD_NOT_CURRENT", code(() -> s.service.correct(r.uuid, c)));

		CorrectionRequest err = new CorrectionRequest();
		err.reason = "Wrong patient";
		err.correctedFields.add(CorrectedField.STATUS);
		err.status = AdministrationStatus.ENTERED_IN_ERROR;
		assertEquals(AdministrationStatus.ENTERED_IN_ERROR, s.service.correct(v2.uuid, err).status);
	}

	@Test
	void suspectedAdrWithDeadlineBySeverity() {
		AdministrationRecord r = s.service.record(withOrder());
		SuspectedAdr adr = new SuspectedAdr();
		adr.description = "Urticaria (HTEST)";
		adr.severity = AdrSeverity.SEVERE;
		assertEquals("EMAR_ADR_INCOMPLETE", code(() -> s.service.recordSuspectedAdr(r.uuid, adr)));
		adr.identifiedDate = new Date(s.now.getTime() - 10 * Scenario.MIN);
		SuspectedAdr saved = s.service.recordSuspectedAdr(r.uuid, adr);
		assertEquals(new Date(adr.identifiedDate.getTime() + 24 * 60 * Scenario.MIN), saved.dueDate);
		assertEquals(r.uuid, saved.recordUuid);
		assertEquals("drug-ketorolac", saved.medication.uuid);
		assertEquals(AdrNotificationStatus.PENDING, saved.notification);
		Obs adrGroup = s.savedObs.get(saved.uuid);
		assertSame(s.savedObs.get(r.uuid).getEncounter(), adrGroup.getEncounter(), "same encounter");
		assertNull(adrGroup.getObsGroup(), "not nested: survives corrections of the record");
	}

	@Test
	void restrictedMedicationIsMaskedWithoutViewRestricted() {
		Concept set = s.catalog.concept(ConceptKey.RESTRICTED_MEDICATIONS);
		set.setSet(true);
		set.addSetMember(s.drugConcept);
		AdministrationRecord visible = s.service.record(withOrder());
		assertTrue(visible.restricted);
		assertEquals("drug-ketorolac", visible.medication.uuid);

		s.with(PRIV_VIEW);
		AdministrationRecord masked = s.service.get(visible.uuid);
		assertTrue(masked.restricted);
		assertNull(masked.medication.uuid);
		assertEquals(DEFAULT_RESTRICTED_MEDICATION_LABEL, masked.medication.display);
	}

	@Test
	void adrReportingDeadlinesAreConfigurable() {
		Mockito.when(s.core.globalProperty(GP_ADR_SEVERE_REPORTING_HOURS)).thenReturn("48");
		Mockito.when(s.core.globalProperty(GP_ADR_NON_SEVERE_REPORTING_HOURS)).thenReturn("120");
		AdministrationRecord r = s.service.record(withOrder());
		SuspectedAdr adr = new SuspectedAdr();
		adr.description = "Rash (HTEST)";
		adr.identifiedDate = new Date(s.now.getTime() - 10 * Scenario.MIN);
		adr.severity = AdrSeverity.SEVERE;
		assertEquals(new Date(adr.identifiedDate.getTime() + 48 * 60 * Scenario.MIN),
		    s.service.recordSuspectedAdr(r.uuid, adr).dueDate);
		adr.severity = AdrSeverity.MODERATE;
		assertEquals(new Date(adr.identifiedDate.getTime() + 120 * 60 * Scenario.MIN),
		    s.service.recordSuspectedAdr(r.uuid, adr).dueDate);
		@SuppressWarnings("unchecked")
		java.util.Map<String, Object> parameters = (java.util.Map<String, Object>) s.service.configuration().get("parameters");
		assertEquals(48, parameters.get("adrSevereReportingDeadlineHours"));
		assertEquals(120, parameters.get("adrNonSevereReportingDeadlineHours"));
	}

	@Test
	void defaultsKeepTheShippedValues() {
		@SuppressWarnings("unchecked")
		java.util.Map<String, Object> parameters = (java.util.Map<String, Object>) s.service.configuration().get("parameters");
		assertEquals(30, parameters.get("lateEntryWindowMinutes"));
		assertEquals(24, parameters.get("regularizationDeadlineHours"));
		assertEquals(true, parameters.get("requireActiveVisit"));
		assertEquals(24, parameters.get("adrSevereReportingDeadlineHours"));
		assertEquals(72, parameters.get("adrNonSevereReportingDeadlineHours"));
	}

	@Test
	void historyReturnsEveryVersionInOrder() {
		AdministrationRecord r = s.service.record(withOrder());
		CorrectionRequest c = new CorrectionRequest();
		c.reason = "Note";
		c.correctedFields.add(CorrectedField.OTHER);
		c.note = "Corrected (HTEST)";
		AdministrationRecord v2 = s.service.correct(r.uuid, c);
		s.savedObs.get(v2.uuid).setDateCreated(new Date(s.now.getTime() + 1000));
		List<AdministrationRecord> h = s.service.history(r.uuid);
		assertEquals(2, h.size());
		assertFalse(h.get(0).current);
		assertEquals("HTEST", h.get(0).note, "the voided version keeps its data");
		assertTrue(h.get(1).current);
		assertEquals("Corrected (HTEST)", h.get(1).note);
	}
}

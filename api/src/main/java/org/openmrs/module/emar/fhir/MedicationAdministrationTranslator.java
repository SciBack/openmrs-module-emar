/**
 * This Source Code Form is subject to the terms of the Mozilla Public License,
 * v. 2.0. If a copy of the MPL was not distributed with this file, You can
 * obtain one at http://mozilla.org/MPL/2.0/. eMAR is also distributed under
 * the terms of the Healthcare Disclaimer located at http://openmrs.org/license.
 *
 * Copyright (C) SciBack and the eMAR contributors.
 */
package org.openmrs.module.emar.fhir;

import static org.openmrs.module.emar.EmarConstants.*;

import java.util.ArrayList;
import java.util.List;

import org.hl7.fhir.r4.model.Annotation;
import org.hl7.fhir.r4.model.CodeType;
import org.hl7.fhir.r4.model.CodeableConcept;
import org.hl7.fhir.r4.model.Coding;
import org.hl7.fhir.r4.model.DateTimeType;
import org.hl7.fhir.r4.model.DateType;
import org.hl7.fhir.r4.model.Extension;
import org.hl7.fhir.r4.model.IdType;
import org.hl7.fhir.r4.model.MedicationAdministration;
import org.hl7.fhir.r4.model.MedicationAdministration.MedicationAdministrationDosageComponent;
import org.hl7.fhir.r4.model.MedicationAdministration.MedicationAdministrationPerformerComponent;
import org.hl7.fhir.r4.model.MedicationAdministration.MedicationAdministrationStatus;
import org.hl7.fhir.r4.model.Meta;
import org.hl7.fhir.r4.model.Quantity;
import org.hl7.fhir.r4.model.Reference;
import org.hl7.fhir.r4.model.StringType;
import org.hl7.fhir.r4.model.Type;
import org.openmrs.module.emar.api.EmarException;
import org.openmrs.module.emar.api.model.AdHocModality;
import org.openmrs.module.emar.api.model.AdministrationRecord;
import org.openmrs.module.emar.api.model.AdministrationRequest;
import org.openmrs.module.emar.api.model.AdministrationStatus;
import org.openmrs.module.emar.api.model.AdministrationType;
import org.openmrs.module.emar.api.model.Coded;
import org.openmrs.module.emar.api.model.CorrectedField;
import org.openmrs.module.emar.api.model.Ref;
import org.springframework.stereotype.Component;

/**
 * {@link AdministrationRecord} ⇄ FHIR R4 {@code MedicationAdministration}. Pure (no OpenMRS, no database): references
 * are built as {@code Type/uuid} and coded concepts travel with their uuid as {@code code} (as fhir2 does for concepts
 * without a reference mapping). Does not use fhir2's internal translators.
 */
@Component("emarFhirTranslator")
public class MedicationAdministrationTranslator {

	// ======================================================================= OpenMRS → FHIR

	public MedicationAdministration toFhir(AdministrationRecord r) {
		MedicationAdministration ma = new MedicationAdministration();
		ma.setId(r.uuid);
		Meta meta = new Meta();
		meta.setLastUpdated(r.recordedDateTime);
		if (r.restricted) {
			meta.addSecurity(new Coding(CONFIDENTIALITY_SYSTEM, "R", "restricted"));
		}
		ma.setMeta(meta);
		ma.setStatus(fhirStatus(r.status));
		if (r.medication != null) {
			if (r.medication.uuid == null) {
				ma.setMedication(new CodeableConcept().setText(r.medication.display));
			} else {
				ma.setMedication(ref("Medication", r.medication));
			}
		}
		if (r.patient != null) {
			ma.setSubject(ref("Patient", r.patient));
		}
		if (r.encounterUuid != null) {
			ma.setContext(new Reference("Encounter/" + r.encounterUuid));
		}
		ma.setEffective(new DateTimeType(r.effectiveDateTime));
		if (r.performer != null) {
			MedicationAdministrationPerformerComponent p = new MedicationAdministrationPerformerComponent(
			        ref("Practitioner", r.performer));
			p.setFunction(new CodeableConcept(new Coding(PERFORMER_FUNCTION_SYSTEM, "performer", "Performer")));
			ma.addPerformer(p);
		}
		if (r.orderUuid != null) {
			ma.setRequest(new Reference("MedicationRequest/" + r.orderUuid));
		}
		if (r.reasonNotGiven != null || r.reasonDetail != null) {
			CodeableConcept cc = new CodeableConcept();
			if (r.reasonNotGiven != null) {
				cc.addCoding(new Coding(null, r.reasonNotGiven.uuid, r.reasonNotGiven.display));
			}
			cc.setText(r.reasonDetail);
			ma.addStatusReason(cc);
		}
		if (r.adHocReason != null) {
			ma.addReasonCode(new CodeableConcept().setText(r.adHocReason));
		}
		MedicationAdministrationDosageComponent dosage = new MedicationAdministrationDosageComponent();
		if (r.dose != null) {
			Quantity q = new Quantity().setValue(r.dose);
			if (r.doseUnit != null) {
				q.setUnit(r.doseUnit.display);
				if (r.doseUnitUcum != null) {
					q.setSystem(UCUM_SYSTEM).setCode(r.doseUnitUcum);
				} else {
					q.setCode(r.doseUnit.uuid);
				}
			}
			dosage.setDose(q);
		}
		if (r.route != null) {
			dosage.setRoute(cc(r.route));
		}
		if (r.site != null) {
			dosage.setSite(cc(r.site));
		}
		if (!dosage.isEmpty()) {
			ma.setDosage(dosage);
		}
		if (r.note != null) {
			ma.addNote(new Annotation().setText(r.note));
		}
		ext(ma, EXT_ADMINISTRATION_TYPE, r.type == null ? null : new CodeType(r.type.code()));
		ext(ma, EXT_AD_HOC_MODALITY, r.adHocModality == null ? null : new CodeType(r.adHocModality.code()));
		ext(ma, EXT_ORDERER, r.orderer == null ? null : ref("Practitioner", r.orderer));
		ext(ma, EXT_LOT_NUMBER, r.lotNumber == null ? null : new StringType(r.lotNumber));
		ext(ma, EXT_EXPIRATION_DATE, r.expirationDate == null ? null : new DateType(r.expirationDate));
		ext(ma, EXT_LOCATION, r.location == null ? null : ref("Location", r.location));
		ext(ma, EXT_LATE_ENTRY_REASON, r.lateEntryReason == null ? null : new StringType(r.lateEntryReason));
		ext(ma, EXT_COUNTERSIGN_STATUS, r.countersign == null ? null : new CodeType(r.countersign.code()));
		ext(ma, EXT_COUNTERSIGNER, r.countersigner == null ? null : ref("Practitioner", r.countersigner));
		ext(ma, EXT_COUNTERSIGN_DATE, r.countersignDate == null ? null : new DateTimeType(r.countersignDate));
		ext(ma, EXT_REGULARIZATION_STATUS, r.regularization == null ? null : new CodeType(r.regularization.code()));
		ext(ma, EXT_REGULARIZING_ORDER,
		    r.regularizingOrderUuid == null ? null : new Reference("MedicationRequest/" + r.regularizingOrderUuid));
		ext(ma, EXT_PREVIOUS_VERSION,
		    r.previousVersionUuid == null ? null : new Reference("MedicationAdministration/" + r.previousVersionUuid));
		ext(ma, EXT_CORRECTION_REASON, r.correctionReason == null ? null : new StringType(r.correctionReason));
		for (CorrectedField f : r.correctedFields) {
			ext(ma, EXT_CORRECTED_FIELD, new CodeType(f.code()));
		}
		return ma;
	}

	static MedicationAdministrationStatus fhirStatus(AdministrationStatus s) {
		if (s == null) {
			return MedicationAdministrationStatus.UNKNOWN;
		}
		switch (s) {
			case COMPLETED:
				return MedicationAdministrationStatus.COMPLETED;
			case NOT_DONE:
				return MedicationAdministrationStatus.NOTDONE;
			default:
				return MedicationAdministrationStatus.ENTEREDINERROR;
		}
	}

	private static Reference ref(String type, Ref r) {
		Reference ref = new Reference(type + "/" + r.uuid);
		ref.setDisplay(r.display);
		return ref;
	}

	private static CodeableConcept cc(Ref r) {
		return new CodeableConcept(new Coding(null, r.uuid, r.display)).setText(r.display);
	}

	private static void ext(MedicationAdministration ma, String url, Type value) {
		if (value != null) {
			ma.addExtension(new Extension(url, value));
		}
	}

	// ======================================================================= FHIR → OpenMRS

	public AdministrationRequest toRequest(MedicationAdministration ma) {
		AdministrationRequest s = new AdministrationRequest();
		s.patientUuid = id(ma.getSubject(), "Patient", "subject", true);
		s.orderUuid = ma.hasRequest() ? id(ma.getRequest(), "MedicationRequest", "request", false) : null;
		if (ma.hasMedicationCodeableConcept()) {
			throw EmarException.badRequest("emar.error.useMedicationReference",
			    "medication: use medicationReference (Medication/<Drug uuid>)");
		}
		s.medicationUuid = ma.hasMedicationReference()
		        ? id(ma.getMedicationReference(), "Medication", "medicationReference", false)
		        : null;
		if (ma.getStatus() == null) {
			throw EmarException.badRequest("emar.error.statusRequired", "status is required (completed | not-done)");
		}
		switch (ma.getStatus()) {
			case COMPLETED:
				s.status = AdministrationStatus.COMPLETED;
				break;
			case NOTDONE:
				s.status = AdministrationStatus.NOT_DONE;
				break;
			case ENTEREDINERROR:
				s.status = AdministrationStatus.ENTERED_IN_ERROR;
				break;
			default:
				s.status = null;
		}
		if (ma.hasStatusReason()) {
			CodeableConcept cc = ma.getStatusReasonFirstRep();
			s.reasonNotGivenUuid = cc.hasCoding() ? cc.getCodingFirstRep().getCode() : null;
			s.reasonDetail = cc.getText();
		}
		if (ma.hasEffectiveDateTimeType()) {
			s.effectiveDateTime = ma.getEffectiveDateTimeType().getValue();
		} else if (ma.hasEffectivePeriod()) {
			s.effectiveDateTime = ma.getEffectivePeriod().getStart();
		}
		if (ma.hasDosage()) {
			MedicationAdministrationDosageComponent d = ma.getDosage();
			if (d.hasDose()) {
				if (d.getDose().hasValue()) {
					s.dose = d.getDose().getValue().doubleValue();
				}
				if (d.getDose().hasCode() && !UCUM_SYSTEM.equals(d.getDose().getSystem())) {
					s.doseUnitUuid = d.getDose().getCode();
				}
			}
			s.routeUuid = code(d.getRoute());
			s.siteUuid = code(d.getSite());
		}
		if (ma.hasNote()) {
			List<String> notes = new ArrayList<>();
			for (Annotation a : ma.getNote()) {
				if (a.hasText()) {
					notes.add(a.getText());
				}
			}
			s.note = notes.isEmpty() ? null : String.join("\n", notes);
		}
		if (ma.hasReasonCode()) {
			CodeableConcept rc = ma.getReasonCodeFirstRep();
			s.adHocReason = rc.hasText() ? rc.getText() : rc.getCodingFirstRep().getDisplay();
		}
		if (ma.hasPerformer() && ma.getPerformerFirstRep().hasActor()) {
			s.performerUuid = id(ma.getPerformerFirstRep().getActor(), "Practitioner", "performer.actor", false);
		}
		s.type = enumExtension(ma, EXT_ADMINISTRATION_TYPE, AdministrationType.class);
		s.adHocModality = enumExtension(ma, EXT_AD_HOC_MODALITY, AdHocModality.class);
		Extension e = ma.getExtensionByUrl(EXT_ORDERER);
		if (e != null && e.getValue() instanceof Reference) {
			s.ordererUuid = id((Reference) e.getValue(), "Practitioner", "orderer extension", false);
		}
		e = ma.getExtensionByUrl(EXT_LOCATION);
		if (e != null && e.getValue() instanceof Reference) {
			s.locationUuid = id((Reference) e.getValue(), "Location", "location extension", false);
		}
		e = ma.getExtensionByUrl(EXT_LOT_NUMBER);
		s.lotNumber = e == null || e.getValue() == null ? null : e.getValue().primitiveValue();
		e = ma.getExtensionByUrl(EXT_EXPIRATION_DATE);
		if (e != null && e.getValue() instanceof DateType) {
			s.expirationDate = ((DateType) e.getValue()).getValue();
		} else if (e != null && e.getValue() instanceof DateTimeType) {
			s.expirationDate = ((DateTimeType) e.getValue()).getValue();
		}
		e = ma.getExtensionByUrl(EXT_LATE_ENTRY_REASON);
		s.lateEntryReason = e == null || e.getValue() == null ? null : e.getValue().primitiveValue();
		return s;
	}

	private static String code(CodeableConcept cc) {
		return cc != null && cc.hasCoding() && cc.getCodingFirstRep().hasCode() ? cc.getCodingFirstRep().getCode() : null;
	}

	private static <E extends Enum<E> & Coded> E enumExtension(MedicationAdministration ma, String url, Class<E> type) {
		Extension e = ma.getExtensionByUrl(url);
		if (e == null || e.getValue() == null) {
			return null;
		}
		try {
			return Coded.fromCode(type, e.getValue().primitiveValue());
		}
		catch (IllegalArgumentException x) {
			throw EmarException.badRequest("emar.error.unsupportedExtensionValue", "Unsupported value in {0}: {1}", url,
			    e.getValue().primitiveValue());
		}
	}

	/** uuid of a {@code Type/uuid} reference (relative or absolute). */
	static String id(Reference r, String type, String field, boolean required) {
		if (r == null || !r.hasReference()) {
			if (required) {
				throw EmarException.badRequest("emar.error.referenceRequired", "{0} is required ({1}/<uuid>)", field, type);
			}
			return null;
		}
		IdType id = new IdType(r.getReference());
		if (!type.equals(id.getResourceType()) || !id.hasIdPart()) {
			throw EmarException.badRequest("emar.error.referenceType", "{0} must be {1}/<uuid>", field, type);
		}
		return id.getIdPart();
	}
}

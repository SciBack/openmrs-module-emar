/**
 * This Source Code Form is subject to the terms of the Mozilla Public License,
 * v. 2.0. If a copy of the MPL was not distributed with this file, You can
 * obtain one at http://mozilla.org/MPL/2.0/. eMAR is also distributed under
 * the terms of the Healthcare Disclaimer located at http://openmrs.org/license.
 *
 * Copyright (C) SciBack and the eMAR contributors.
 */
package org.openmrs.module.emar.api;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Objects;
import java.util.Set;

import org.openmrs.Concept;
import org.openmrs.ConceptMap;
import org.openmrs.Drug;
import org.openmrs.Encounter;
import org.openmrs.EncounterProvider;
import org.openmrs.Location;
import org.openmrs.Obs;
import org.openmrs.Order;
import org.openmrs.Patient;
import org.openmrs.PatientIdentifier;
import org.openmrs.Person;
import org.openmrs.Provider;
import org.openmrs.User;
import org.openmrs.module.emar.api.model.AdHocModality;
import org.openmrs.module.emar.api.model.AdministrationRecord;
import org.openmrs.module.emar.api.model.AdministrationStatus;
import org.openmrs.module.emar.api.model.AdministrationType;
import org.openmrs.module.emar.api.model.AdrNotificationStatus;
import org.openmrs.module.emar.api.model.AdrSeverity;
import org.openmrs.module.emar.api.model.Coded;
import org.openmrs.module.emar.api.model.CorrectedField;
import org.openmrs.module.emar.api.model.CountersignStatus;
import org.openmrs.module.emar.api.model.Ref;
import org.openmrs.module.emar.api.model.RegularizationStatus;
import org.openmrs.module.emar.api.model.SuspectedAdr;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * «Medication administration record» obs group (and «Suspected adverse drug reaction») ⇄ model objects. Saves nothing:
 * builds obs in memory and reads them. Every obs carries the group's person, encounter, time, location and order.
 */
@Component("emarObsGroupMapper")
public class ObsGroupMapper {

	private final MetadataCatalog catalog;

	@Autowired
	public ObsGroupMapper(MetadataCatalog catalog) {
		this.catalog = catalog;
	}

	/** Content of one version of the group, with entities already resolved. */
	public static class GroupData {

		public Order order;

		public Drug medication;

		public AdministrationStatus status;

		public Concept reasonNotGiven;

		public String reasonDetail;

		public Date effectiveDateTime;

		public Double dose;

		public Concept doseUnit;

		public Concept route;

		public Concept site;

		public String lotNumber;

		public Date expirationDate;

		public String note;

		public AdministrationType type;

		public AdHocModality adHocModality;

		public String adHocReason;

		public RegularizationStatus regularization;

		public Order regularizingOrder;

		public String lateEntryReason;

		public CountersignStatus countersign = CountersignStatus.NOT_REQUIRED;

		public Date countersignDate;

		public String countersignNote;

		public String correctionReason;

		public List<CorrectedField> correctedFields = new ArrayList<>();

		public Location location;
	}

	// ======================================================================= writing

	public Obs buildGroup(GroupData d, Person person, Encounter enc) {
		Obs g = newObs(catalog.concept(ConceptKey.ADMINISTRATION_RECORD), person, d.effectiveDateTime, enc, d.order,
		    d.location);
		Obs med = member(g, ConceptKey.MEDICATION);
		med.setValueCoded(d.medication.getConcept());
		med.setValueDrug(d.medication);
		coded(g, ConceptKey.STATUS, d.status);
		concept(g, ConceptKey.REASON_NOT_GIVEN, d.reasonNotGiven);
		text(g, ConceptKey.REASON_DETAIL, d.reasonDetail);
		if (d.dose != null) {
			member(g, ConceptKey.DOSE).setValueNumeric(d.dose);
		}
		concept(g, ConceptKey.DOSE_UNIT, d.doseUnit);
		concept(g, ConceptKey.ROUTE, d.route);
		concept(g, ConceptKey.SITE, d.site);
		text(g, ConceptKey.LOT_NUMBER, d.lotNumber);
		if (d.expirationDate != null) {
			member(g, ConceptKey.EXPIRATION_DATE).setValueDatetime(d.expirationDate);
		}
		text(g, ConceptKey.NOTE, d.note);
		coded(g, ConceptKey.ADMINISTRATION_TYPE, d.type);
		coded(g, ConceptKey.AD_HOC_MODALITY, d.adHocModality);
		text(g, ConceptKey.AD_HOC_REASON, d.adHocReason);
		coded(g, ConceptKey.REGULARIZATION_STATUS, d.regularization);
		if (d.regularizingOrder != null) {
			addRegularizingOrder(g, d.regularizingOrder, d.effectiveDateTime);
		}
		text(g, ConceptKey.LATE_ENTRY_REASON, d.lateEntryReason);
		if (d.countersign != null && d.countersign != CountersignStatus.NOT_REQUIRED) {
			Obs c = coded(g, ConceptKey.COUNTERSIGN_STATUS, d.countersign);
			if (d.countersign == CountersignStatus.COUNTERSIGNED && d.countersignDate != null) {
				c.setObsDatetime(d.countersignDate);
			}
		}
		text(g, ConceptKey.COUNTERSIGN_NOTE, d.countersignNote);
		text(g, ConceptKey.CORRECTION_REASON, d.correctionReason);
		for (CorrectedField f : d.correctedFields) {
			coded(g, ConceptKey.CORRECTED_FIELD, f);
		}
		return g;
	}

	/** Adds a coded member to an existing group (countersignature, regularization, notification). */
	public Obs addCoded(Obs group, ConceptKey question, Coded value, Date date) {
		Obs m = coded(group, question, value);
		m.setObsDatetime(date);
		return m;
	}

	public Obs addText(Obs group, ConceptKey question, String value, Date date) {
		Obs m = text(group, question, value);
		if (m != null) {
			m.setObsDatetime(date);
		}
		return m;
	}

	public Obs addDate(Obs group, ConceptKey question, Date value, Date date) {
		Obs m = member(group, question);
		m.setValueDatetime(value);
		m.setObsDatetime(date);
		return m;
	}

	public Obs addRegularizingOrder(Obs group, Order order, Date date) {
		Obs m = member(group, ConceptKey.REGULARIZING_ORDER);
		m.setValueText(order.getUuid());
		m.setOrder(order);
		m.setObsDatetime(date);
		return m;
	}

	/** Non-voided members of the group with that question. */
	public List<Obs> members(Obs group, ConceptKey question) {
		List<Obs> r = new ArrayList<>();
		for (Obs m : membersOf(group, false)) {
			if (catalog.keyOf(m.getConcept()) == question) {
				r.add(m);
			}
		}
		return r;
	}

	public Obs buildSuspectedAdr(SuspectedAdr s, Obs recordGroup, Date now) {
		Obs g = newObs(catalog.concept(ConceptKey.SUSPECTED_ADR), recordGroup.getPerson(), s.identifiedDate,
		    recordGroup.getEncounter(), recordGroup.getOrder(), recordGroup.getLocation());
		text(g, ConceptKey.ADR_DESCRIPTION, s.description);
		if (s.onsetDate != null) {
			member(g, ConceptKey.ADR_ONSET).setValueDatetime(s.onsetDate);
		}
		member(g, ConceptKey.ADR_IDENTIFIED).setValueDatetime(s.identifiedDate);
		coded(g, ConceptKey.ADR_SEVERITY, s.severity);
		text(g, ConceptKey.ADR_ACTION, s.action);
		coded(g, ConceptKey.ADR_NOTIFICATION_STATUS, AdrNotificationStatus.PENDING);
		text(g, ConceptKey.ADR_RELATED_RECORD, recordGroup.getUuid());
		return g;
	}

	private Obs newObs(Concept c, Person person, Date date, Encounter enc, Order order, Location location) {
		Obs o = new Obs();
		o.setConcept(c);
		o.setPerson(person);
		o.setObsDatetime(date);
		o.setEncounter(enc);
		o.setOrder(order);
		o.setLocation(location);
		return o;
	}

	private Obs member(Obs group, ConceptKey question) {
		Obs m = newObs(catalog.concept(question), group.getPerson(), group.getObsDatetime(), group.getEncounter(),
		    group.getOrder(), group.getLocation());
		group.addGroupMember(m);
		return m;
	}

	private Obs coded(Obs group, ConceptKey question, Coded value) {
		if (value == null || value.conceptKey() == null) {
			return null;
		}
		Obs m = member(group, question);
		m.setValueCoded(catalog.concept(value.conceptKey()));
		return m;
	}

	private void concept(Obs group, ConceptKey question, Concept value) {
		if (value != null) {
			member(group, question).setValueCoded(value);
		}
	}

	private Obs text(Obs group, ConceptKey question, String value) {
		if (value == null || value.trim().isEmpty()) {
			return null;
		}
		Obs m = member(group, question);
		m.setValueText(value.trim());
		return m;
	}

	// ======================================================================= reading

	/**
	 * Members that belong to this version: the non-voided ones and, if the group is voided, those voided together with
	 * it (not those replaced earlier, such as a «pending countersignature» that was already countersigned).
	 */
	public List<Obs> membersOfVersion(Obs g) {
		List<Obs> r = new ArrayList<>();
		for (Obs m : membersOf(g, true)) {
			if (!m.getVoided() || (g.getVoided() && (Objects.equals(m.getVoidReason(), g.getVoidReason())
			        || Objects.equals(m.getDateVoided(), g.getDateVoided())))) {
				r.add(m);
			}
		}
		return r;
	}

	public GroupData readData(Obs g) {
		GroupData d = new GroupData();
		d.order = g.getOrder();
		d.effectiveDateTime = g.getObsDatetime();
		d.location = g.getLocation();
		for (Obs m : membersOfVersion(g)) {
			ConceptKey k = catalog.keyOf(m.getConcept());
			if (k == null) {
				continue;
			}
			switch (k) {
				case MEDICATION:
					d.medication = m.getValueDrug();
					break;
				case STATUS:
					d.status = enumOf(AdministrationStatus.class, m.getValueCoded());
					break;
				case REASON_NOT_GIVEN:
					d.reasonNotGiven = m.getValueCoded();
					break;
				case REASON_DETAIL:
					d.reasonDetail = m.getValueText();
					break;
				case DOSE:
					d.dose = m.getValueNumeric();
					break;
				case DOSE_UNIT:
					d.doseUnit = m.getValueCoded();
					break;
				case ROUTE:
					d.route = m.getValueCoded();
					break;
				case SITE:
					d.site = m.getValueCoded();
					break;
				case LOT_NUMBER:
					d.lotNumber = m.getValueText();
					break;
				case EXPIRATION_DATE:
					d.expirationDate = m.getValueDatetime();
					break;
				case NOTE:
					d.note = m.getValueText();
					break;
				case ADMINISTRATION_TYPE:
					d.type = enumOf(AdministrationType.class, m.getValueCoded());
					break;
				case AD_HOC_MODALITY:
					d.adHocModality = enumOf(AdHocModality.class, m.getValueCoded());
					break;
				case AD_HOC_REASON:
					d.adHocReason = m.getValueText();
					break;
				case REGULARIZATION_STATUS:
					d.regularization = enumOf(RegularizationStatus.class, m.getValueCoded());
					break;
				case REGULARIZING_ORDER:
					d.regularizingOrder = m.getOrder();
					break;
				case LATE_ENTRY_REASON:
					d.lateEntryReason = m.getValueText();
					break;
				case COUNTERSIGN_STATUS:
					d.countersign = enumOf(CountersignStatus.class, m.getValueCoded());
					if (d.countersign == CountersignStatus.COUNTERSIGNED) {
						d.countersignDate = m.getObsDatetime();
					}
					break;
				case COUNTERSIGN_NOTE:
					d.countersignNote = m.getValueText();
					break;
				default:
					// correction reason and corrected fields belong to the version: not inherited
					break;
			}
		}
		return d;
	}

	public AdministrationRecord toRecord(Obs g) {
		AdministrationRecord r = new AdministrationRecord();
		Encounter enc = g.getEncounter();
		r.uuid = g.getUuid();
		r.encounterUuid = enc == null ? null : enc.getUuid();
		r.patient = person(enc != null && enc.getPatient() != null ? enc.getPatient() : g.getPerson());
		r.patientIdentifier = identifier(enc == null ? null : enc.getPatient());
		r.orderUuid = g.getOrder() == null ? null : g.getOrder().getUuid();
		r.effectiveDateTime = g.getObsDatetime();
		r.recordedDateTime = g.getDateCreated();
		r.recordedBy = user(g.getCreator());
		r.current = !Boolean.TRUE.equals(g.getVoided());
		r.voidReason = g.getVoidReason();
		r.previousVersionUuid = g.getPreviousVersion() == null ? null : g.getPreviousVersion().getUuid();
		Location loc = g.getLocation() != null ? g.getLocation() : enc == null ? null : enc.getLocation();
		r.location = loc == null ? null : new Ref(loc.getUuid(), loc.getName());
		for (Obs m : membersOfVersion(g)) {
			ConceptKey k = catalog.keyOf(m.getConcept());
			if (k == null) {
				continue;
			}
			switch (k) {
				case MEDICATION:
					Drug dr = m.getValueDrug();
					r.medication = dr == null ? ref(m.getValueCoded())
					        : new Ref(dr.getUuid(), dr.getName() != null ? dr.getName() : catalog.name(dr.getConcept()));
					break;
				case STATUS:
					r.status = enumOf(AdministrationStatus.class, m.getValueCoded());
					break;
				case REASON_NOT_GIVEN:
					r.reasonNotGiven = ref(m.getValueCoded());
					break;
				case REASON_DETAIL:
					r.reasonDetail = m.getValueText();
					break;
				case DOSE:
					r.dose = m.getValueNumeric();
					break;
				case DOSE_UNIT:
					r.doseUnit = ref(m.getValueCoded());
					r.doseUnitUcum = ucum(m.getValueCoded());
					break;
				case ROUTE:
					r.route = ref(m.getValueCoded());
					break;
				case SITE:
					r.site = ref(m.getValueCoded());
					break;
				case LOT_NUMBER:
					r.lotNumber = m.getValueText();
					break;
				case EXPIRATION_DATE:
					r.expirationDate = m.getValueDatetime();
					break;
				case NOTE:
					r.note = m.getValueText();
					break;
				case ADMINISTRATION_TYPE:
					r.type = enumOf(AdministrationType.class, m.getValueCoded());
					break;
				case AD_HOC_MODALITY:
					r.adHocModality = enumOf(AdHocModality.class, m.getValueCoded());
					break;
				case AD_HOC_REASON:
					r.adHocReason = m.getValueText();
					break;
				case REGULARIZATION_STATUS:
					r.regularization = enumOf(RegularizationStatus.class, m.getValueCoded());
					break;
				case REGULARIZING_ORDER:
					r.regularizingOrderUuid = m.getValueText();
					break;
				case LATE_ENTRY_REASON:
					r.lateEntryReason = m.getValueText();
					break;
				case COUNTERSIGN_STATUS:
					r.countersign = enumOf(CountersignStatus.class, m.getValueCoded());
					if (r.countersign == CountersignStatus.COUNTERSIGNED) {
						r.countersignDate = m.getObsDatetime();
					}
					break;
				case COUNTERSIGN_NOTE:
					r.countersignNote = m.getValueText();
					break;
				case CORRECTION_REASON:
					r.correctionReason = m.getValueText();
					break;
				case CORRECTED_FIELD:
					CorrectedField f = enumOf(CorrectedField.class, m.getValueCoded());
					if (f != null) {
						r.correctedFields.add(f);
					}
					break;
				default:
					break;
			}
		}
		if (r.countersign == null) {
			r.countersign = CountersignStatus.NOT_REQUIRED;
		}
		if (enc != null) {
			for (EncounterProvider ep : enc.getActiveEncounterProviders()) {
				if (ep.getEncounterRole() == null) {
					continue;
				}
				String role = ep.getEncounterRole().getUuid();
				Ref p = provider(ep.getProvider());
				if (role.equals(catalog.roleUuid(EmarEncounterRole.PERFORMER))) {
					r.performer = p;
				} else if (role.equals(catalog.roleUuid(EmarEncounterRole.ORDERER))) {
					r.orderer = p;
				} else if (role.equals(catalog.roleUuid(EmarEncounterRole.COUNTERSIGNER))) {
					r.countersigner = p;
				}
			}
			for (Obs o : enc.getObsAtTopLevel(false)) {
				if (catalog.keyOf(o.getConcept()) == ConceptKey.SUSPECTED_ADR) {
					r.suspectedAdrs.add(o.getUuid());
				}
			}
		}
		return r;
	}

	/** Suspected ADR from its group. The due date depends on configuration: the service sets it. */
	public SuspectedAdr toSuspectedAdr(Obs g) {
		SuspectedAdr s = new SuspectedAdr();
		Encounter enc = g.getEncounter();
		s.uuid = g.getUuid();
		s.encounterUuid = enc == null ? null : enc.getUuid();
		s.patient = person(enc != null && enc.getPatient() != null ? enc.getPatient() : g.getPerson());
		s.patientIdentifier = identifier(enc == null ? null : enc.getPatient());
		s.recordedBy = user(g.getCreator());
		for (Obs m : membersOf(g, false)) {
			ConceptKey k = catalog.keyOf(m.getConcept());
			if (k == null) {
				continue;
			}
			switch (k) {
				case ADR_DESCRIPTION:
					s.description = m.getValueText();
					break;
				case ADR_ONSET:
					s.onsetDate = m.getValueDatetime();
					break;
				case ADR_IDENTIFIED:
					s.identifiedDate = m.getValueDatetime();
					break;
				case ADR_SEVERITY:
					s.severity = enumOf(AdrSeverity.class, m.getValueCoded());
					break;
				case ADR_ACTION:
					s.action = m.getValueText();
					break;
				case ADR_NOTIFICATION_STATUS:
					s.notification = enumOf(AdrNotificationStatus.class, m.getValueCoded());
					break;
				case ADR_NOTIFICATION_DATE:
					s.notificationDate = m.getValueDatetime();
					break;
				case ADR_RELATED_RECORD:
					s.recordUuid = m.getValueText();
					break;
				default:
					break;
			}
		}
		return s;
	}

	/** Members of the group; {@code Obs.getGroupMembers} returns null when there are none. */
	public static Set<Obs> membersOf(Obs group, boolean includeVoided) {
		Set<Obs> m = group == null ? null : group.getGroupMembers(includeVoided);
		return m == null ? Collections.<Obs> emptySet() : m;
	}

	private <E extends Enum<E> & Coded> E enumOf(Class<E> type, Concept value) {
		return Coded.fromConceptKey(type, catalog.keyOf(value));
	}

	private Ref ref(Concept c) {
		return c == null ? null : new Ref(c.getUuid(), catalog.name(c));
	}

	/** UCUM code if the concept is mapped to a source named «UCUM». */
	static String ucum(Concept c) {
		if (c == null || c.getConceptMappings() == null) {
			return null;
		}
		for (ConceptMap cm : c.getConceptMappings()) {
			if (cm.getConceptReferenceTerm() != null && cm.getConceptReferenceTerm().getConceptSource() != null
			        && "UCUM".equalsIgnoreCase(cm.getConceptReferenceTerm().getConceptSource().getName())) {
				return cm.getConceptReferenceTerm().getCode();
			}
		}
		return null;
	}

	static Ref person(Person p) {
		if (p == null) {
			return null;
		}
		return new Ref(p.getUuid(), p.getPersonName() == null ? null : p.getPersonName().getFullName());
	}

	static String identifier(Patient p) {
		if (p == null) {
			return null;
		}
		PatientIdentifier pi = p.getPatientIdentifier();
		return pi == null ? null : pi.getIdentifier();
	}

	static Ref provider(Provider p) {
		if (p == null) {
			return null;
		}
		String name = p.getPerson() != null && p.getPerson().getPersonName() != null
		        ? p.getPerson().getPersonName().getFullName()
		        : p.getIdentifier();
		return new Ref(p.getUuid(), name);
	}

	static Ref user(User u) {
		if (u == null) {
			return null;
		}
		String name = u.getPerson() != null && u.getPerson().getPersonName() != null
		        ? u.getPerson().getPersonName().getFullName()
		        : u.getUsername();
		return new Ref(u.getUuid(), name);
	}
}

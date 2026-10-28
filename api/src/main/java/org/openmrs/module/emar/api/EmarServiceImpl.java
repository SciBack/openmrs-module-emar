/**
 * This Source Code Form is subject to the terms of the Mozilla Public License,
 * v. 2.0. If a copy of the MPL was not distributed with this file, You can
 * obtain one at http://mozilla.org/MPL/2.0/. eMAR is also distributed under
 * the terms of the Healthcare Disclaimer located at http://openmrs.org/license.
 *
 * Copyright (C) SciBack and the eMAR contributors.
 */
package org.openmrs.module.emar.api;

import static org.openmrs.module.emar.EmarConstants.*;
import static org.openmrs.module.emar.api.EmarRules.isBlank;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.Date;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

import org.openmrs.Concept;
import org.openmrs.ConceptAnswer;
import org.openmrs.Drug;
import org.openmrs.DrugOrder;
import org.openmrs.Encounter;
import org.openmrs.EncounterRole;
import org.openmrs.EncounterType;
import org.openmrs.Location;
import org.openmrs.Obs;
import org.openmrs.Order;
import org.openmrs.Patient;
import org.openmrs.Provider;
import org.openmrs.ProviderAttribute;
import org.openmrs.Visit;
import org.openmrs.api.APIAuthenticationException;
import org.openmrs.module.emar.EmarConstants;
import org.openmrs.module.emar.api.ObsGroupMapper.GroupData;
import org.openmrs.module.emar.api.model.AdHocModality;
import org.openmrs.module.emar.api.model.AdministrationRecord;
import org.openmrs.module.emar.api.model.AdministrationRequest;
import org.openmrs.module.emar.api.model.AdministrationStatus;
import org.openmrs.module.emar.api.model.AdministrationType;
import org.openmrs.module.emar.api.model.AdrNotificationStatus;
import org.openmrs.module.emar.api.model.AdrSeverity;
import org.openmrs.module.emar.api.model.Coded;
import org.openmrs.module.emar.api.model.CorrectedField;
import org.openmrs.module.emar.api.model.CorrectionRequest;
import org.openmrs.module.emar.api.model.CountersignStatus;
import org.openmrs.module.emar.api.model.Ref;
import org.openmrs.module.emar.api.model.RegularizationStatus;
import org.openmrs.module.emar.api.model.SuspectedAdr;
import org.openmrs.module.emar.lock.EmarIndex;
import org.openmrs.util.PrivilegeConstants;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * eMAR implementation on top of encounter + obs group. Pattern of every operation:
 * <ol>
 * <li>check the {@code eMAR: ...} privilege (403 if missing);</li>
 * <li>open the module's write permission ({@link EmarWriteContext}) and core proxy privileges, so that clinical roles
 * only need the eMAR privileges;</li>
 * <li>validate, write with core services and flush the session <b>inside</b> the permission (otherwise the commit
 * flush would happen once it is closed and the Hibernate record lock would reject it).</li>
 * </ol>
 */
@Component("emarService")
@Transactional
public class EmarServiceImpl implements EmarService {

	static final List<String> READ_PROXIES = Arrays.asList(PrivilegeConstants.GET_OBS, PrivilegeConstants.GET_ENCOUNTERS,
	    PrivilegeConstants.GET_ORDERS, PrivilegeConstants.GET_PATIENTS, PrivilegeConstants.GET_PERSONS,
	    PrivilegeConstants.GET_PROVIDERS, PrivilegeConstants.GET_CONCEPTS, PrivilegeConstants.GET_LOCATIONS,
	    PrivilegeConstants.GET_ENCOUNTER_TYPES, PrivilegeConstants.GET_ENCOUNTER_ROLES, PrivilegeConstants.GET_VISITS,
	    PrivilegeConstants.GET_GLOBAL_PROPERTIES, PrivilegeConstants.GET_PATIENT_IDENTIFIERS, PrivilegeConstants.GET_USERS);

	static final List<String> WRITE_PROXIES;
	static {
		List<String> l = new ArrayList<>(READ_PROXIES);
		l.addAll(Arrays.asList(PrivilegeConstants.ADD_ENCOUNTERS, PrivilegeConstants.EDIT_ENCOUNTERS,
		    PrivilegeConstants.ADD_OBS, PrivilegeConstants.EDIT_OBS));
		WRITE_PROXIES = l;
	}

	static final Set<ConceptKey> REASONS_NOT_GIVEN = EnumSet.of(ConceptKey.REASON_PATIENT_REFUSED,
	    ConceptKey.REASON_PATIENT_UNAVAILABLE, ConceptKey.REASON_MEDICATION_UNAVAILABLE, ConceptKey.REASON_CONTRAINDICATION,
	    ConceptKey.REASON_OTHER);

	private final CoreGateway core;

	private final MetadataCatalog catalog;

	private final ObsGroupMapper mapper;

	@Autowired
	public EmarServiceImpl(CoreGateway core, MetadataCatalog catalog, ObsGroupMapper mapper) {
		this.core = core;
		this.catalog = catalog;
		this.mapper = mapper;
	}

	// ======================================================================= infrastructure

	private boolean has(String privilege) {
		return core.hasPrivilege(privilege);
	}

	private APIAuthenticationException deny(String resource, String... privileges) {
		String list = String.join(" | ", privileges);
		AuditLog.event("denied", resource, null, "denied", "missing " + list);
		return new APIAuthenticationException(
		        EmarMessages.text("emar.error.privilegeRequired", "Privilege required: {0}", list));
	}

	private void require(String resource, String privilege) {
		if (!has(privilege)) {
			throw deny(resource, privilege);
		}
	}

	private <T> T read(Supplier<T> f) {
		core.addProxyPrivileges(READ_PROXIES);
		try {
			return f.get();
		}
		finally {
			core.removeProxyPrivileges(READ_PROXIES);
		}
	}

	private <T> T write(Supplier<T> f) {
		EmarWriteContext.enter();
		core.addProxyPrivileges(WRITE_PROXIES);
		try {
			EmarIndex.ensureLoaded();
			T r = f.get();
			core.flushSession();
			return r;
		}
		finally {
			core.removeProxyPrivileges(WRITE_PROXIES);
			EmarWriteContext.exit();
		}
	}

	private int intProperty(String gp, int defaultValue) {
		String v = core.globalProperty(gp);
		try {
			return isBlank(v) ? defaultValue : Integer.parseInt(v.trim());
		}
		catch (NumberFormatException e) {
			return defaultValue;
		}
	}

	private boolean booleanProperty(String gp, boolean defaultValue) {
		String v = core.globalProperty(gp);
		return isBlank(v) ? defaultValue : Boolean.parseBoolean(v.trim());
	}

	/** Reporting deadline (hours) of the health professional for a suspected ADR of this severity. */
	int adrReportingHours(AdrSeverity severity) {
		return severity.isSevere() ? intProperty(GP_ADR_SEVERE_REPORTING_HOURS, DEFAULT_ADR_SEVERE_REPORTING_HOURS)
		        : intProperty(GP_ADR_NON_SEVERE_REPORTING_HOURS, DEFAULT_ADR_NON_SEVERE_REPORTING_HOURS);
	}

	private Concept optionalConcept(String uuid, String field) {
		if (isBlank(uuid)) {
			return null;
		}
		Concept c = core.concept(uuid.trim());
		if (c == null) {
			throw EmarException.validation("EMAR_INVALID_CONCEPT", "emar.error.conceptNotFound",
			    "{0}: concept {1} does not exist", field, uuid);
		}
		return c;
	}

	private Concept validReasonNotGiven(String uuid) {
		Concept c = optionalConcept(uuid, "reasonNotGiven");
		ConceptKey k = catalog.keyOf(c);
		if (k != null && REASONS_NOT_GIVEN.contains(k)) {
			return c;
		}
		for (ConceptAnswer ca : catalog.concept(ConceptKey.REASON_NOT_GIVEN).getAnswers(false)) {
			if (ca.getAnswerConcept() != null && ca.getAnswerConcept().getUuid().equals(c.getUuid())) {
				return c;
			}
		}
		throw EmarException.validation("EMAR_INVALID_CONCEPT", "emar.error.notAReasonNotGiven",
		    "reasonNotGiven: {0} is not an answer of «reason not given»", uuid);
	}

	private Provider ownProvider() {
		Provider p = core.currentProvider();
		if (p == null) {
			throw EmarException.validation("EMAR_USER_WITHOUT_PROVIDER", "emar.error.userWithoutProvider",
			    "The user has no associated provider");
		}
		return p;
	}

	/** Provider attributes required to record without countersignature; empty = no control. */
	boolean credentialsComplete(Provider p) {
		String gp = core.globalProperty(GP_REQUIRED_PROVIDER_ATTRIBUTE_TYPES);
		if (isBlank(gp)) {
			return true;
		}
		for (String type : gp.split(",")) {
			if (isBlank(type)) {
				continue;
			}
			boolean ok = false;
			for (ProviderAttribute a : p.getActiveAttributes()) {
				if (a.getAttributeType() != null && type.trim().equals(a.getAttributeType().getUuid())
				        && a.getValue() != null && !isBlank(String.valueOf(a.getValue()))) {
					ok = true;
					break;
				}
			}
			if (!ok) {
				return false;
			}
		}
		return true;
	}

	/**
	 * A medication that was not administered carries no dose, unit, route, site, lot number or expiration date (not even
	 * inherited from the order): on a printed administration chart it would read as administered.
	 */
	static void withoutAdministrationData(GroupData d) {
		if (d.status == AdministrationStatus.NOT_DONE) {
			d.dose = null;
			d.doseUnit = null;
			d.route = null;
			d.site = null;
			d.lotNumber = null;
			d.expirationDate = null;
		}
	}

	/** eMAR group by uuid (any version) or 404. */
	private Obs emarGroup(String uuid) {
		Obs o = core.obs(uuid);
		if (o == null || catalog.keyOf(o.getConcept()) != ConceptKey.ADMINISTRATION_RECORD) {
			throw EmarException.notFound("emar.error.recordNotFound", "Administration record {0} does not exist", uuid);
		}
		return o;
	}

	/** Current version for an action; a uuid of a voided version → 422. */
	private Obs groupForAction(String uuid) {
		Obs o = emarGroup(uuid);
		if (Boolean.TRUE.equals(o.getVoided())) {
			throw EmarException.validation("EMAR_RECORD_NOT_CURRENT", "emar.error.recordNotCurrent",
			    "Version {0} was corrected or voided; use the current one (see the history)", uuid);
		}
		return o;
	}

	private Visit visit(Patient p, Date date) {
		Visit chosen = null;
		for (Visit v : core.activeVisits(p)) {
			if (v.getStartDatetime() != null && !v.getStartDatetime().after(date)
			        && (chosen == null || v.getStartDatetime().after(chosen.getStartDatetime()))) {
				chosen = v;
			}
		}
		return chosen;
	}

	/** Concept ids of medications with reinforced confidentiality (e.g. HIV, mental health). */
	Set<Integer> restrictedConceptIds() {
		Set<Integer> ids = new HashSet<>();
		String gp = core.globalProperty(GP_RESTRICTED_MEDICATION_CONCEPTS);
		String list = isBlank(gp) ? catalog.uuid(ConceptKey.RESTRICTED_MEDICATIONS) : gp;
		for (String u : list.split(",")) {
			Concept c = isBlank(u) ? null : core.concept(u.trim());
			if (c == null) {
				continue;
			}
			if (c.getSetMembers() != null && !c.getSetMembers().isEmpty()) {
				for (Concept m : c.getSetMembers()) {
					ids.add(m.getConceptId());
					if (m.getSetMembers() != null) {
						for (Concept n : m.getSetMembers()) {
							ids.add(n.getConceptId());
						}
					}
				}
			} else {
				ids.add(c.getConceptId());
			}
		}
		return ids;
	}

	private boolean isRestricted(Drug d, Set<Integer> restricted) {
		return d != null && d.getConcept() != null && restricted.contains(d.getConcept().getConceptId());
	}

	private static String restrictedLabel() {
		return EmarMessages.text(MSG_RESTRICTED_MEDICATION, DEFAULT_RESTRICTED_MEDICATION_LABEL);
	}

	private AdministrationRecord present(Obs g, Set<Integer> restricted) {
		AdministrationRecord r = mapper.toRecord(g);
		if (r.regularization == RegularizationStatus.PENDING) {
			r.regularizationDue = EmarRules.plusHours(r.recordedDateTime,
			    intProperty(GP_REGULARIZATION_DEADLINE_HOURS, DEFAULT_REGULARIZATION_DEADLINE_HOURS));
		}
		Drug d = r.medication == null ? null : core.drug(r.medication.uuid);
		r.restricted = isRestricted(d, restricted);
		if (r.restricted && !has(PRIV_VIEW_RESTRICTED)) {
			r.medication = new Ref(null, restrictedLabel());
		}
		return r;
	}

	private SuspectedAdr presentAdr(Obs adr, Set<Integer> restricted) {
		SuspectedAdr s = mapper.toSuspectedAdr(adr);
		if (s.identifiedDate != null && s.severity != null) {
			s.dueDate = EmarRules.plusHours(s.identifiedDate, adrReportingHours(s.severity));
		}
		Encounter enc = adr.getEncounter();
		if (enc != null) {
			for (Obs o : enc.getObsAtTopLevel(false)) {
				if (catalog.keyOf(o.getConcept()) == ConceptKey.ADMINISTRATION_RECORD) {
					for (Obs m : mapper.members(o, ConceptKey.MEDICATION)) {
						Drug d = m.getValueDrug();
						s.restricted = isRestricted(d, restricted);
						s.medication = d == null ? null : new Ref(d.getUuid(), d.getName());
					}
				}
			}
		}
		if (s.restricted && !has(PRIV_VIEW_RESTRICTED)) {
			s.medication = new Ref(null, restrictedLabel());
		}
		return s;
	}

	// ======================================================================= record

	@Override
	public AdministrationRecord record(AdministrationRequest s) {
		boolean canRecord = has(PRIV_RECORD);
		boolean withCountersign = has(PRIV_RECORD_WITH_COUNTERSIGN);
		if (!canRecord && !withCountersign) {
			throw deny("MedicationAdministration", PRIV_RECORD, PRIV_RECORD_WITH_COUNTERSIGN);
		}
		boolean adHoc = isBlank(s.orderUuid);
		if (adHoc && !has(PRIV_RECORD_AD_HOC)) {
			throw deny("MedicationAdministration", PRIV_RECORD_AD_HOC);
		}
		return write(() -> {
			Date now = core.now();
			Patient p = core.patient(s.patientUuid);
			if (p == null) {
				throw EmarException.validation("EMAR_PATIENT_NOT_FOUND", "emar.error.patientNotFound",
				    "Patient {0} does not exist", s.patientUuid);
			}
			Date date = s.effectiveDateTime != null ? s.effectiveDateTime : now;
			if (EmarRules.isFuture(date, now)) {
				throw EmarException.validation("EMAR_FUTURE_DATETIME", "emar.error.futureDateTime",
				    "The administration time cannot be in the future");
			}
			if (s.status == null || s.status == AdministrationStatus.ENTERED_IN_ERROR) {
				throw EmarException.validation("EMAR_INVALID_STATUS", "emar.error.invalidStatus",
				    "When recording, the status is completed or not-done (entered-in-error only through a correction)");
			}
			Provider performer = ownProvider();
			if (!isBlank(s.performerUuid) && !s.performerUuid.equals(performer.getUuid())) {
				throw EmarException.validation("EMAR_PERFORMER_MISMATCH", "emar.error.performerMismatch",
				    "The performer is always the provider of the user who records");
			}
			GroupData d = new GroupData();
			d.effectiveDateTime = date;
			d.status = s.status;
			d.countersign = EmarRules.countersignStatus(canRecord, withCountersign, credentialsComplete(performer));
			Provider orderer = null;
			Drug drug;
			if (!adHoc) {
				Order o = core.order(s.orderUuid);
				if (!(o instanceof DrugOrder) || Boolean.TRUE.equals(o.getVoided())
				        || !o.getPatient().getUuid().equals(p.getUuid())) {
					throw EmarException.validation("EMAR_INVALID_ORDER", "emar.error.invalidOrder",
					    "request: not an active medication order of this patient");
				}
				if (!o.isActive(date)) {
					throw EmarException.validation("EMAR_ORDER_NOT_ACTIVE", "emar.error.orderNotActive",
					    "The order was stopped or expired at that time: record it as ad hoc");
				}
				DrugOrder dor = (DrugOrder) o;
				d.order = o;
				drug = dor.getDrug();
				if (!isBlank(s.medicationUuid)) {
					Drug requested = core.drug(s.medicationUuid);
					if (requested == null) {
						throw EmarException.validation("EMAR_MEDICATION_REQUIRED", "emar.error.medicationNotFound",
						    "Medication {0} does not exist", s.medicationUuid);
					}
					if (drug != null && !drug.getUuid().equals(requested.getUuid())) {
						throw EmarException.validation("EMAR_MEDICATION_ORDER_MISMATCH",
						    "emar.error.medicationOrderMismatch", "The medication is not the one in the order");
					}
					drug = requested;
				}
				if (s.type == AdministrationType.AD_HOC) {
					throw EmarException.validation("EMAR_INVALID_TYPE", "emar.error.adHocWithOrder",
					    "A record with an order is not ad hoc");
				}
				d.type = s.type != null ? s.type : AdministrationType.SCHEDULED;
				// the order's values are only inherited if it was administered (see withoutAdministrationData)
				d.dose = s.dose != null ? s.dose : dor.getDose();
				d.doseUnit = !isBlank(s.doseUnitUuid) ? optionalConcept(s.doseUnitUuid, "doseUnit") : dor.getDoseUnits();
				d.route = !isBlank(s.routeUuid) ? optionalConcept(s.routeUuid, "route") : dor.getRoute();
			} else {
				drug = core.drug(s.medicationUuid);
				if (s.type != null && s.type != AdministrationType.AD_HOC) {
					throw EmarException.validation("EMAR_INVALID_TYPE", "emar.error.typeWithoutOrder",
					    "Without an order, the type is ad-hoc");
				}
				if (isBlank(s.ordererUuid) || (orderer = core.provider(s.ordererUuid)) == null
				        || Boolean.TRUE.equals(orderer.getRetired())) {
					throw EmarException.validation("EMAR_AD_HOC_ORDERER_REQUIRED", "emar.error.adHocOrdererRequired",
					    "Ad hoc: the ordering clinician (provider) is required");
				}
				if (s.adHocModality == null) {
					throw EmarException.validation("EMAR_AD_HOC_MODALITY_REQUIRED", "emar.error.adHocModalityRequired",
					    "Ad hoc: indicate verbal or emergency");
				}
				if (isBlank(s.adHocReason)) {
					throw EmarException.validation("EMAR_AD_HOC_REASON_REQUIRED", "emar.error.adHocReasonRequired",
					    "Ad hoc: the reason is required");
				}
				d.type = AdministrationType.AD_HOC;
				d.adHocModality = s.adHocModality;
				d.adHocReason = s.adHocReason;
				d.regularization = RegularizationStatus.PENDING;
				d.dose = s.dose;
				d.doseUnit = optionalConcept(s.doseUnitUuid, "doseUnit");
				d.route = optionalConcept(s.routeUuid, "route");
			}
			if (drug == null) {
				throw EmarException.validation("EMAR_MEDICATION_REQUIRED", "emar.error.medicationRequired",
				    "The medication is missing (medicationReference)");
			}
			d.medication = drug;
			d.site = optionalConcept(s.siteUuid, "site");
			if (s.status == AdministrationStatus.NOT_DONE) {
				if (isBlank(s.reasonNotGivenUuid)) {
					throw EmarException.validation("EMAR_NOT_DONE_REASON_REQUIRED", "emar.error.notDoneReasonRequired",
					    "«Not done» requires the coded reason (statusReason)");
				}
				d.reasonNotGiven = validReasonNotGiven(s.reasonNotGivenUuid);
			}
			d.reasonDetail = s.reasonDetail;
			if (EmarRules.isLate(date, now, intProperty(GP_LATE_ENTRY_WINDOW_MINUTES, DEFAULT_LATE_ENTRY_WINDOW_MINUTES))) {
				if (isBlank(s.lateEntryReason)) {
					throw EmarException.validation("EMAR_LATE_ENTRY_REASON_REQUIRED", "emar.error.lateEntryReasonRequired",
					    "Late entry: give the reason");
				}
				d.lateEntryReason = s.lateEntryReason;
			}
			d.lotNumber = s.lotNumber;
			d.expirationDate = s.expirationDate;
			d.note = s.note;
			withoutAdministrationData(d);

			Visit v = visit(p, date);
			if (v == null && booleanProperty(GP_REQUIRE_ACTIVE_VISIT, true)) {
				throw EmarException.validation("EMAR_NO_ACTIVE_VISIT", "emar.error.noActiveVisit",
				    "The patient has no active visit started before the administration time");
			}
			Location loc;
			if (!isBlank(s.locationUuid)) {
				loc = core.location(s.locationUuid);
				if (loc == null) {
					throw EmarException.badRequest("emar.error.locationNotFound", "Location {0} does not exist",
					    s.locationUuid);
				}
			} else if (v != null && v.getLocation() != null) {
				loc = v.getLocation();
			} else {
				loc = d.order != null && d.order.getEncounter() != null ? d.order.getEncounter().getLocation() : null;
			}
			d.location = loc;

			EncounterType type = core.encounterType(catalog.encounterTypeUuid());
			EncounterRole performerRole = core.encounterRole(catalog.roleUuid(EmarEncounterRole.PERFORMER));
			EncounterRole ordererRole = adHoc ? core.encounterRole(catalog.roleUuid(EmarEncounterRole.ORDERER)) : null;
			if (type == null || performerRole == null || (adHoc && ordererRole == null)) {
				throw EmarException.validation("EMAR_CONFIGURATION_INCOMPLETE", "emar.error.encounterMetadataMissing",
				    "The eMAR encounter type or encounter role is missing: install the Initializer configuration");
			}
			Encounter enc = new Encounter();
			enc.setPatient(p);
			enc.setEncounterType(type);
			enc.setEncounterDatetime(date);
			enc.setLocation(loc);
			enc.setVisit(v);
			core.addProvider(enc, performerRole, performer);
			if (orderer != null) {
				core.addProvider(enc, ordererRole, orderer);
			}
			Obs g = mapper.buildGroup(d, p, enc);
			enc.addObs(g);
			core.saveEncounter(enc);
			AuditLog.event("record", "MedicationAdministration/" + g.getUuid(), p.getUuid(), "ok",
			    d.type.code() + (d.countersign == CountersignStatus.PENDING ? " pending-countersign" : ""));
			return present(g, restrictedConceptIds());
		});
	}

	// ======================================================================= reading

	@Override
	@Transactional(readOnly = true)
	public AdministrationRecord get(String uuid) {
		require("MedicationAdministration/" + uuid, PRIV_VIEW);
		return read(() -> {
			Obs g = emarGroup(uuid);
			if (Boolean.TRUE.equals(g.getVoided())) {
				throw EmarException.notFound("emar.error.recordVoided",
				    "Record {0} was corrected or voided: see its history", uuid);
			}
			AdministrationRecord r = present(g, restrictedConceptIds());
			AuditLog.event("read", "MedicationAdministration/" + uuid, r.patient == null ? null : r.patient.uuid, "ok",
			    null);
			return r;
		});
	}

	@Override
	@Transactional(readOnly = true)
	public List<AdministrationRecord> search(String patientUuid, String orderUuid, Set<AdministrationStatus> statuses,
	        Date from, Date to) {
		require("MedicationAdministration?", PRIV_VIEW);
		if (isBlank(patientUuid) && isBlank(orderUuid)) {
			throw EmarException.badRequest("emar.error.patientOrRequestRequired", "Give patient or request");
		}
		return read(() -> {
			Patient p = null;
			if (!isBlank(orderUuid)) {
				Order o = core.order(orderUuid);
				if (o == null) {
					return new ArrayList<AdministrationRecord>();
				}
				p = o.getPatient();
				if (!isBlank(patientUuid) && !patientUuid.equals(p.getUuid())) {
					return new ArrayList<AdministrationRecord>();
				}
			} else {
				p = core.patient(patientUuid);
				if (p == null) {
					return new ArrayList<AdministrationRecord>();
				}
			}
			Set<Integer> restricted = restrictedConceptIds();
			List<AdministrationRecord> r = new ArrayList<>();
			for (Obs g : core.groups(p, catalog.concept(ConceptKey.ADMINISTRATION_RECORD), from, to)) {
				if (!isBlank(orderUuid) && (g.getOrder() == null || !orderUuid.equals(g.getOrder().getUuid()))) {
					continue;
				}
				AdministrationRecord ar = present(g, restricted);
				if (statuses == null || statuses.isEmpty() || statuses.contains(ar.status)) {
					r.add(ar);
				}
			}
			r.sort(Comparator.comparing((AdministrationRecord x) -> x.effectiveDateTime).reversed());
			AuditLog.event("search", "MedicationAdministration?patient=" + p.getUuid(), p.getUuid(), "ok",
			    r.size() + " results");
			return r;
		});
	}

	@Override
	@Transactional(readOnly = true)
	public List<AdministrationRecord> history(String uuid) {
		require("emar/history/" + uuid, PRIV_VIEW);
		return read(() -> {
			Obs o = emarGroup(uuid);
			Set<Integer> restricted = restrictedConceptIds();
			List<AdministrationRecord> r = new ArrayList<>();
			Encounter enc = o.getEncounter();
			Collection<Obs> all = enc == null ? Arrays.asList(o) : enc.getObsAtTopLevel(true);
			for (Obs g : all) {
				if (catalog.keyOf(g.getConcept()) == ConceptKey.ADMINISTRATION_RECORD) {
					r.add(present(g, restricted));
				}
			}
			r.sort(Comparator.comparing((AdministrationRecord x) -> x.recordedDateTime));
			AuditLog.event("history", "emar/administration/" + uuid,
			    r.isEmpty() || r.get(0).patient == null ? null : r.get(0).patient.uuid, "ok", r.size() + " versions");
			return r;
		});
	}

	// ======================================================================= correction

	@Override
	public AdministrationRecord correct(String uuid, CorrectionRequest c) {
		require("emar/correction/" + uuid, PRIV_CORRECT);
		if (isBlank(c.reason)) {
			throw EmarException.validation("EMAR_CORRECTION_REASON_REQUIRED", "emar.error.correctionReasonRequired",
			    "A correction requires a reason");
		}
		if (c.correctedFields == null || c.correctedFields.isEmpty() || c.hasNoChanges()) {
			throw EmarException.validation("EMAR_CORRECTION_FIELD_REQUIRED", "emar.error.correctionFieldRequired",
			    "Indicate which field is corrected (correctedFields) and the change");
		}
		return write(() -> {
			Date now = core.now();
			Obs old = groupForAction(uuid);
			GroupData d = mapper.readData(old);
			if (c.dose != null) {
				d.dose = c.dose;
			}
			if (c.doseUnitUuid != null) {
				d.doseUnit = optionalConcept(c.doseUnitUuid, "doseUnit");
			}
			if (c.routeUuid != null) {
				d.route = optionalConcept(c.routeUuid, "route");
			}
			if (c.siteUuid != null) {
				d.site = optionalConcept(c.siteUuid, "site");
			}
			if (c.effectiveDateTime != null) {
				if (EmarRules.isFuture(c.effectiveDateTime, now)) {
					throw EmarException.validation("EMAR_FUTURE_DATETIME", "emar.error.futureDateTime",
					    "The administration time cannot be in the future");
				}
				d.effectiveDateTime = c.effectiveDateTime;
			}
			if (c.medicationUuid != null) {
				Drug requested = core.drug(c.medicationUuid);
				if (requested == null) {
					throw EmarException.validation("EMAR_MEDICATION_REQUIRED", "emar.error.medicationNotFound",
					    "Medication {0} does not exist", c.medicationUuid);
				}
				if (d.order instanceof DrugOrder && ((DrugOrder) d.order).getDrug() != null
				        && !((DrugOrder) d.order).getDrug().getUuid().equals(requested.getUuid())) {
					throw EmarException.validation("EMAR_MEDICATION_ORDER_MISMATCH", "emar.error.medicationOrderMismatch",
					    "The medication is not the one in the order");
				}
				d.medication = requested;
			}
			if (c.status != null) {
				d.status = c.status;
			}
			if (c.reasonNotGivenUuid != null) {
				d.reasonNotGiven = validReasonNotGiven(c.reasonNotGivenUuid);
			}
			if (d.status == AdministrationStatus.NOT_DONE && d.reasonNotGiven == null) {
				throw EmarException.validation("EMAR_NOT_DONE_REASON_REQUIRED", "emar.error.notDoneReasonRequiredShort",
				    "«Not done» requires the coded reason");
			}
			if (d.status != AdministrationStatus.NOT_DONE) {
				d.reasonNotGiven = null;
			}
			withoutAdministrationData(d);
			if (c.reasonDetail != null) {
				d.reasonDetail = c.reasonDetail;
			}
			if (c.lotNumber != null) {
				d.lotNumber = c.lotNumber;
			}
			if (c.expirationDate != null) {
				d.expirationDate = c.expirationDate;
			}
			if (c.note != null) {
				d.note = c.note;
			}
			d.correctionReason = c.reason;
			d.correctedFields = new ArrayList<>(new LinkedHashSet<>(c.correctedFields));

			Encounter enc = old.getEncounter();
			Obs updated = mapper.buildGroup(d, old.getPerson(), enc);
			updated.setPreviousVersion(old);
			String reason = EmarMessages.text("emar.voidReason.correction", "eMAR correction: {0}", c.reason);
			core.voidObs(old, reason);
			for (Obs m : ObsGroupMapper.membersOf(old, false)) {
				core.voidObs(m, reason);
			}
			if (enc != null) {
				enc.addObs(updated);
			}
			core.saveObs(updated);
			AuditLog.event("correct", "MedicationAdministration/" + updated.getUuid(), old.getPerson().getUuid(), "ok",
			    "previous " + uuid);
			return present(updated, restrictedConceptIds());
		});
	}

	// ======================================================================= countersignature

	@Override
	public AdministrationRecord countersign(String uuid, String note) {
		require("emar/countersign/" + uuid, PRIV_COUNTERSIGN);
		return write(() -> {
			Date now = core.now();
			Obs g = groupForAction(uuid);
			AdministrationRecord r = mapper.toRecord(g);
			if (r.countersign != CountersignStatus.PENDING) {
				throw EmarException.validation("EMAR_COUNTERSIGN_NOT_PENDING", "emar.error.countersignNotPending",
				    "The record is not pending countersignature");
			}
			Provider me = ownProvider();
			if (r.performer != null && me.getUuid().equals(r.performer.uuid)) {
				throw EmarException.validation("EMAR_COUNTERSIGN_OWN_RECORD", "emar.error.countersignOwnRecord",
				    "You cannot countersign your own record");
			}
			EncounterRole role = core.encounterRole(catalog.roleUuid(EmarEncounterRole.COUNTERSIGNER));
			if (role == null) {
				throw EmarException.validation("EMAR_CONFIGURATION_INCOMPLETE", "emar.error.countersignerRoleMissing",
				    "The «Countersigner» encounter role is missing");
			}
			for (Obs m : mapper.members(g, ConceptKey.COUNTERSIGN_STATUS)) {
				core.voidObs(m, "eMAR: countersigned");
			}
			core.saveObs(mapper.addCoded(g, ConceptKey.COUNTERSIGN_STATUS, CountersignStatus.COUNTERSIGNED, now));
			Obs n = mapper.addText(g, ConceptKey.COUNTERSIGN_NOTE, note, now);
			if (n != null) {
				core.saveObs(n);
			}
			// No saveEncounter: on an existing encounter it triggers other modules' validations (in the RefApp,
			// bedmanagement requires «Get Beds»). The EncounterProvider is cascaded (Encounter.java:109) on flush.
			core.addProvider(g.getEncounter(), role, me);
			AuditLog.event("countersign", "MedicationAdministration/" + uuid, g.getPerson().getUuid(), "ok", null);
			return present(g, restrictedConceptIds());
		});
	}

	// ======================================================================= regularization

	@Override
	public AdministrationRecord regularize(String uuid, String orderUuid) {
		require("emar/regularization/" + uuid, PRIV_REGULARIZE);
		return write(() -> {
			Date now = core.now();
			Obs g = groupForAction(uuid);
			AdministrationRecord r = mapper.toRecord(g);
			if (r.type != AdministrationType.AD_HOC || r.regularization != RegularizationStatus.PENDING) {
				throw EmarException.validation("EMAR_NOT_AD_HOC", "emar.error.notAdHocPending",
				    "The record is not an ad hoc administration pending regularization");
			}
			Order o = core.order(orderUuid);
			if (!(o instanceof DrugOrder) || Boolean.TRUE.equals(o.getVoided())
			        || !o.getPatient().getUuid().equals(g.getPerson().getUuid())) {
				throw EmarException.validation("EMAR_INVALID_ORDER", "emar.error.regularizingOrderInvalid",
				    "order: not a medication order of this patient");
			}
			Drug administered = null;
			for (Obs m : mapper.members(g, ConceptKey.MEDICATION)) {
				administered = m.getValueDrug();
			}
			DrugOrder dor = (DrugOrder) o;
			Concept orderConcept = dor.getDrug() != null ? dor.getDrug().getConcept() : dor.getConcept();
			if (administered != null && orderConcept != null
			        && !administered.getConcept().getUuid().equals(orderConcept.getUuid())) {
				throw EmarException.validation("EMAR_MEDICATION_ORDER_MISMATCH", "emar.error.regularizingOrderMismatch",
				    "The order is not for the administered medication");
			}
			Date activated = o.getDateActivated();
			if (activated != null && activated.getTime() < r.effectiveDateTime.getTime() - 60_000L) {
				throw EmarException.validation("EMAR_INVALID_ORDER", "emar.error.regularizingOrderEarlier",
				    "The regularizing order is earlier than the administration: it is not a regularization");
			}
			for (Obs m : mapper.members(g, ConceptKey.REGULARIZATION_STATUS)) {
				core.voidObs(m, "eMAR: regularized");
			}
			core.saveObs(mapper.addCoded(g, ConceptKey.REGULARIZATION_STATUS, RegularizationStatus.REGULARIZED, now));
			core.saveObs(mapper.addRegularizingOrder(g, o, now));
			AuditLog.event("regularize", "MedicationAdministration/" + uuid, g.getPerson().getUuid(), "ok",
			    "order " + orderUuid);
			return present(g, restrictedConceptIds());
		});
	}

	// ======================================================================= suspected ADR

	@Override
	public SuspectedAdr recordSuspectedAdr(String uuid, SuspectedAdr s) {
		if (!has(PRIV_RECORD) && !has(PRIV_RECORD_WITH_COUNTERSIGN)) {
			throw deny("emar/suspected-adr/" + uuid, PRIV_RECORD, PRIV_RECORD_WITH_COUNTERSIGN);
		}
		if (isBlank(s.description) || s.severity == null || s.identifiedDate == null) {
			throw EmarException.validation("EMAR_ADR_INCOMPLETE", "emar.error.adrIncomplete",
			    "Suspected ADR: description, severity and identification date are required");
		}
		return write(() -> {
			Date now = core.now();
			if (EmarRules.isFuture(s.identifiedDate, now) || (s.onsetDate != null && s.onsetDate.after(s.identifiedDate))) {
				throw EmarException.validation("EMAR_ADR_INCOMPLETE", "emar.error.adrInvalidDates",
				    "Invalid suspected ADR dates (identification in the future or onset after identification)");
			}
			Obs g = groupForAction(uuid);
			Obs adr = mapper.buildSuspectedAdr(s, g, now);
			if (g.getEncounter() != null) {
				g.getEncounter().addObs(adr);
			}
			core.saveObs(adr);
			AuditLog.event("record-adr", "emar/suspected-adr/" + adr.getUuid(), g.getPerson().getUuid(), "ok",
			    s.severity.code());
			return presentAdr(adr, restrictedConceptIds());
		});
	}

	private Obs currentAdr(String adrUuid) {
		Obs adr = core.obs(adrUuid);
		if (adr == null || Boolean.TRUE.equals(adr.getVoided())
		        || catalog.keyOf(adr.getConcept()) != ConceptKey.SUSPECTED_ADR) {
			throw EmarException.notFound("emar.error.adrNotFound", "Suspected ADR {0} does not exist", adrUuid);
		}
		return adr;
	}

	@Override
	public SuspectedAdr notifySuspectedAdr(String adrUuid, Date date) {
		require("emar/suspected-adr/" + adrUuid, PRIV_MANAGE_PHARMACOVIGILANCE);
		return write(() -> {
			Date now = core.now();
			Date when = date != null ? date : now;
			if (EmarRules.isFuture(when, now)) {
				throw EmarException.validation("EMAR_FUTURE_DATETIME", "emar.error.notificationInFuture",
				    "The notification date cannot be in the future");
			}
			Obs adr = currentAdr(adrUuid);
			if (mapper.toSuspectedAdr(adr).notification != AdrNotificationStatus.PENDING) {
				throw EmarException.validation("EMAR_ADR_ALREADY_NOTIFIED", "emar.error.adrAlreadyNotified",
				    "The suspected ADR was already notified");
			}
			for (Obs m : mapper.members(adr, ConceptKey.ADR_NOTIFICATION_STATUS)) {
				core.voidObs(m, "eMAR: notified");
			}
			core.saveObs(mapper.addCoded(adr, ConceptKey.ADR_NOTIFICATION_STATUS, AdrNotificationStatus.NOTIFIED, now));
			core.saveObs(mapper.addDate(adr, ConceptKey.ADR_NOTIFICATION_DATE, when, now));
			AuditLog.event("notify-adr", "emar/suspected-adr/" + adrUuid, adr.getPerson().getUuid(), "ok", null);
			return presentAdr(adr, restrictedConceptIds());
		});
	}

	// ======================================================================= worklists

	@Override
	@Transactional(readOnly = true)
	public List<AdministrationRecord> pendingCountersign(String patientUuid, String locationUuid) {
		require("emar/pending/countersign", PRIV_COUNTERSIGN);
		return read(() -> {
			Set<Integer> restricted = restrictedConceptIds();
			List<AdministrationRecord> r = new ArrayList<>();
			for (Obs g : groupsWithStatus(ConceptKey.COUNTERSIGN_STATUS, ConceptKey.COUNTERSIGN_PENDING, patientUuid,
			    locationUuid)) {
				r.add(present(g, restricted));
			}
			AuditLog.event("worklist", "emar/pending/countersign", patientUuid, "ok", r.size() + " results");
			return r;
		});
	}

	@Override
	@Transactional(readOnly = true)
	public List<AdministrationRecord> pendingRegularization(String patientUuid, String ordererUuid) {
		require("emar/pending/regularization", PRIV_REGULARIZE);
		return read(() -> {
			Set<Integer> restricted = restrictedConceptIds();
			List<AdministrationRecord> r = new ArrayList<>();
			for (Obs g : groupsWithStatus(ConceptKey.REGULARIZATION_STATUS, ConceptKey.REGULARIZATION_PENDING, patientUuid,
			    null)) {
				AdministrationRecord ar = present(g, restricted);
				if (isBlank(ordererUuid) || (ar.orderer != null && ordererUuid.equals(ar.orderer.uuid))) {
					r.add(ar);
				}
			}
			AuditLog.event("worklist", "emar/pending/regularization", patientUuid, "ok", r.size() + " results");
			return r;
		});
	}

	@Override
	@Transactional(readOnly = true)
	public List<SuspectedAdr> pendingAdrs(String patientUuid) {
		require("emar/pending/adr", PRIV_MANAGE_PHARMACOVIGILANCE);
		return read(() -> {
			Set<Integer> restricted = restrictedConceptIds();
			List<SuspectedAdr> r = new ArrayList<>();
			Patient p = isBlank(patientUuid) ? null : core.patient(patientUuid);
			if (!isBlank(patientUuid) && p == null) {
				return r;
			}
			for (Obs m : core.obsWithAnswer(catalog.concept(ConceptKey.ADR_NOTIFICATION_STATUS),
			    catalog.concept(ConceptKey.ADR_NOTIFICATION_PENDING), p, null)) {
				Obs adr = m.getObsGroup();
				if (adr != null && !Boolean.TRUE.equals(adr.getVoided())) {
					r.add(presentAdr(adr, restricted));
				}
			}
			r.sort(Comparator.comparing((SuspectedAdr s) -> s.dueDate == null ? new Date(Long.MAX_VALUE) : s.dueDate));
			AuditLog.event("worklist", "emar/pending/adr", patientUuid, "ok", r.size() + " results");
			return r;
		});
	}

	private List<Obs> groupsWithStatus(ConceptKey question, ConceptKey answer, String patientUuid, String locationUuid) {
		List<Obs> r = new ArrayList<>();
		Patient p = isBlank(patientUuid) ? null : core.patient(patientUuid);
		Location l = isBlank(locationUuid) ? null : core.location(locationUuid);
		if ((!isBlank(patientUuid) && p == null) || (!isBlank(locationUuid) && l == null)) {
			return r;
		}
		for (Obs m : core.obsWithAnswer(catalog.concept(question), catalog.concept(answer), p, l)) {
			Obs g = m.getObsGroup();
			if (g != null && !Boolean.TRUE.equals(g.getVoided())
			        && catalog.keyOf(g.getConcept()) == ConceptKey.ADMINISTRATION_RECORD) {
				r.add(g);
			}
		}
		return r;
	}

	// ======================================================================= configuration

	@Override
	@Transactional(readOnly = true)
	public Map<String, Object> configuration() {
		require("emar/configuration", PRIV_VIEW);
		return read(() -> {
			Map<String, Object> m = new LinkedHashMap<>();
			m.put("encounterType", catalog.encounterTypeUuid());
			Map<String, Object> roles = new LinkedHashMap<>();
			roles.put("performer", catalog.roleUuid(EmarEncounterRole.PERFORMER));
			roles.put("orderer", catalog.roleUuid(EmarEncounterRole.ORDERER));
			roles.put("countersigner", catalog.roleUuid(EmarEncounterRole.COUNTERSIGNER));
			m.put("encounterRoles", roles);
			Map<String, Object> par = new LinkedHashMap<>();
			par.put("lateEntryWindowMinutes", intProperty(GP_LATE_ENTRY_WINDOW_MINUTES, DEFAULT_LATE_ENTRY_WINDOW_MINUTES));
			par.put("regularizationDeadlineHours",
			    intProperty(GP_REGULARIZATION_DEADLINE_HOURS, DEFAULT_REGULARIZATION_DEADLINE_HOURS));
			par.put("requireActiveVisit", booleanProperty(GP_REQUIRE_ACTIVE_VISIT, true));
			par.put("adrSevereReportingDeadlineHours", adrReportingHours(AdrSeverity.SEVERE));
			par.put("adrNonSevereReportingDeadlineHours", adrReportingHours(AdrSeverity.MILD));
			m.put("parameters", par);
			List<Map<String, Object>> reasons = new ArrayList<>();
			Concept q = core.concept(catalog.uuid(ConceptKey.REASON_NOT_GIVEN));
			if (q != null) {
				List<ConceptAnswer> answers = new ArrayList<>(q.getAnswers(false));
				answers.sort(Comparator.comparing(a -> a.getSortWeight() == null ? 0.0 : a.getSortWeight()));
				for (ConceptAnswer a : answers) {
					Concept c = a.getAnswerConcept();
					Map<String, Object> e = new LinkedHashMap<>();
					e.put("uuid", c.getUuid());
					e.put("display", catalog.name(c));
					e.put("notifyPrescriber", catalog.keyOf(c) == ConceptKey.REASON_PATIENT_REFUSED);
					reasons.add(e);
				}
			}
			m.put("reasonsNotGiven", reasons);
			m.put("administrationTypes", list(AdministrationType.values()));
			m.put("adHocModalities", list(AdHocModality.values()));
			m.put("correctableFields", list(CorrectedField.values()));
			List<Map<String, Object>> severities = list(AdrSeverity.values());
			for (int i = 0; i < severities.size(); i++) {
				severities.get(i).put("reportingDeadlineHours", adrReportingHours(AdrSeverity.values()[i]));
			}
			m.put("adrSeverities", severities);
			Map<String, Object> u = new LinkedHashMap<>();
			Provider p = core.currentProvider();
			u.put("provider", p == null ? null : ObsGroupMapper.provider(p));
			Map<String, Object> priv = new LinkedHashMap<>();
			priv.put("view", has(PRIV_VIEW));
			priv.put("record", has(PRIV_RECORD));
			priv.put("recordWithCountersign", has(PRIV_RECORD_WITH_COUNTERSIGN));
			priv.put("recordAdHoc", has(PRIV_RECORD_AD_HOC));
			priv.put("correct", has(PRIV_CORRECT));
			priv.put("countersign", has(PRIV_COUNTERSIGN));
			priv.put("regularize", has(PRIV_REGULARIZE));
			priv.put("managePharmacovigilance", has(PRIV_MANAGE_PHARMACOVIGILANCE));
			priv.put("viewRestricted", has(PRIV_VIEW_RESTRICTED));
			u.put("privileges", priv);
			u.put("recordsWithCountersign",
			    p != null && (!has(PRIV_RECORD) || !credentialsComplete(p)) && has(PRIV_RECORD_WITH_COUNTERSIGN));
			m.put("user", u);
			return m;
		});
	}

	private List<Map<String, Object>> list(Coded[] values) {
		List<Map<String, Object>> r = new ArrayList<>();
		for (Coded v : values) {
			Map<String, Object> e = new LinkedHashMap<>();
			e.put("code", v.code());
			e.put("uuid", v.conceptKey() == null ? null : catalog.uuid(v.conceptKey()));
			Concept c = v.conceptKey() == null ? null : core.concept(catalog.uuid(v.conceptKey()));
			e.put("display", c == null ? null : catalog.name(c));
			r.add(e);
		}
		return r;
	}

	/** For the activator: the module's privileges. */
	public static List<String> modulePrivileges() {
		return Arrays.asList(EmarConstants.PRIVILEGES);
	}
}

/**
 * This Source Code Form is subject to the terms of the Mozilla Public License,
 * v. 2.0. If a copy of the MPL was not distributed with this file, You can
 * obtain one at http://mozilla.org/MPL/2.0/. eMAR is also distributed under
 * the terms of the Healthcare Disclaimer located at http://openmrs.org/license.
 *
 * Copyright (C) SciBack and the eMAR contributors.
 */
package org.openmrs.module.emar.fhir;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.function.Supplier;

import javax.servlet.http.HttpServletRequest;

import ca.uhn.fhir.rest.annotation.Create;
import ca.uhn.fhir.rest.annotation.IdParam;
import ca.uhn.fhir.rest.annotation.OptionalParam;
import ca.uhn.fhir.rest.annotation.Read;
import ca.uhn.fhir.rest.annotation.ResourceParam;
import ca.uhn.fhir.rest.annotation.Search;
import ca.uhn.fhir.rest.api.MethodOutcome;
import ca.uhn.fhir.rest.param.DateRangeParam;
import ca.uhn.fhir.rest.param.ReferenceParam;
import ca.uhn.fhir.rest.param.TokenOrListParam;
import ca.uhn.fhir.rest.param.TokenParam;
import ca.uhn.fhir.rest.server.IResourceProvider;
import ca.uhn.fhir.rest.server.exceptions.AuthenticationException;
import ca.uhn.fhir.rest.server.exceptions.BaseServerResponseException;
import ca.uhn.fhir.rest.server.exceptions.ForbiddenOperationException;
import ca.uhn.fhir.rest.server.exceptions.InvalidRequestException;
import ca.uhn.fhir.rest.server.exceptions.ResourceNotFoundException;
import ca.uhn.fhir.rest.server.exceptions.UnprocessableEntityException;
import org.hl7.fhir.instance.model.api.IBaseResource;
import org.hl7.fhir.r4.model.CodeableConcept;
import org.hl7.fhir.r4.model.Coding;
import org.hl7.fhir.r4.model.IdType;
import org.hl7.fhir.r4.model.MedicationAdministration;
import org.hl7.fhir.r4.model.OperationOutcome;
import org.openmrs.api.APIAuthenticationException;
import org.openmrs.api.context.Context;
import org.openmrs.api.context.ContextAuthenticationException;
import org.openmrs.module.emar.EmarConstants;
import org.openmrs.module.emar.api.AuditLog;
import org.openmrs.module.emar.api.EmarException;
import org.openmrs.module.emar.api.EmarMessages;
import org.openmrs.module.emar.api.EmarService;
import org.openmrs.module.emar.api.model.AdministrationRecord;
import org.openmrs.module.emar.api.model.AdministrationStatus;
import org.openmrs.module.fhir2.api.annotations.R4Provider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * FHIR R4 {@code MedicationAdministration} contributed to fhir2 through the {@link R4Provider} qualifier (fhir2 4.3.0
 * picks up every {@link IResourceProvider} bean with that qualifier from the shared context:
 * {@code FhirRestServlet.java:341-346, 383-395}). The only point of contact with fhir2. Maps errors to the contract's
 * HTTP codes: privilege → 403 (fhir2 4.3.0 does not, and would answer 500), rule → 422, missing → 404, malformed → 400.
 */
@Component("emarMedicationAdministrationFhirR4ResourceProvider")
@R4Provider
public class MedicationAdministrationFhirResourceProvider implements IResourceProvider {

	@Autowired
	private EmarService emar;

	@Autowired
	private MedicationAdministrationTranslator translator;

	@Override
	public Class<? extends IBaseResource> getResourceType() {
		return MedicationAdministration.class;
	}

	@Read
	public MedicationAdministration read(@IdParam IdType id, HttpServletRequest req) {
		return withErrors(req, () -> translator.toFhir(emar.get(id.getIdPart())));
	}

	@Create
	public MethodOutcome create(@ResourceParam MedicationAdministration ma, HttpServletRequest req) {
		return withErrors(req, () -> {
			MedicationAdministration created = translator.toFhir(emar.record(translator.toRequest(ma)));
			MethodOutcome r = new MethodOutcome(new IdType("MedicationAdministration", created.getIdElement().getIdPart()),
			        true);
			r.setResource(created);
			return r;
		});
	}

	@Search
	public List<MedicationAdministration> search(
	        @OptionalParam(name = MedicationAdministration.SP_PATIENT) ReferenceParam patient,
	        @OptionalParam(name = MedicationAdministration.SP_REQUEST) ReferenceParam order,
	        @OptionalParam(name = MedicationAdministration.SP_STATUS) TokenOrListParam status,
	        @OptionalParam(name = MedicationAdministration.SP_EFFECTIVE_TIME) DateRangeParam effective,
	        HttpServletRequest req) {
		return withErrors(req, () -> {
			Set<AdministrationStatus> statuses = null;
			if (status != null) {
				statuses = EnumSet.noneOf(AdministrationStatus.class);
				for (TokenParam t : status.getValuesAsQueryTokens()) {
					AdministrationStatus s = null;
					for (AdministrationStatus x : AdministrationStatus.values()) {
						if (x.code().equals(t.getValue())) {
							s = x;
						}
					}
					if (s == null) {
						throw EmarException.badRequest("emar.error.unsupportedStatus", "Unsupported status: {0}",
						    t.getValue());
					}
					statuses.add(s);
				}
			}
			List<MedicationAdministration> r = new ArrayList<>();
			for (AdministrationRecord ar : emar.search(patient == null ? null : patient.getIdPart(),
			    order == null ? null : order.getIdPart(), statuses,
			    effective == null ? null : effective.getLowerBoundAsInstant(),
			    effective == null ? null : effective.getUpperBoundAsInstant())) {
				r.add(translator.toFhir(ar));
			}
			return r;
		});
	}

	private <T> T withErrors(HttpServletRequest req, Supplier<T> f) {
		AuditLog.setOrigin(req == null ? null : req.getRemoteAddr());
		try {
			return f.get();
		}
		catch (BaseServerResponseException e) {
			throw e;
		}
		catch (EmarException e) {
			throw translate(e);
		}
		catch (APIAuthenticationException | ContextAuthenticationException e) {
			if (!Context.isAuthenticated()) {
				throw new AuthenticationException(e.getMessage());
			}
			throw new ForbiddenOperationException(e.getMessage());
		}
		finally {
			AuditLog.setOrigin(null);
		}
	}

	static BaseServerResponseException translate(EmarException e) {
		String message = EmarMessages.localize(e);
		OperationOutcome oo = new OperationOutcome();
		oo.addIssue().setSeverity(OperationOutcome.IssueSeverity.ERROR)
		        .setCode(e.getType() == EmarException.Type.NOT_FOUND ? OperationOutcome.IssueType.NOTFOUND
		                : e.getType() == EmarException.Type.BAD_REQUEST ? OperationOutcome.IssueType.INVALID
		                        : OperationOutcome.IssueType.BUSINESSRULE)
		        .setDetails(new CodeableConcept(new Coding(EmarConstants.ERROR_CODE_SYSTEM, e.getCode(), null)))
		        .setDiagnostics(message);
		switch (e.getType()) {
			case NOT_FOUND:
				return new ResourceNotFoundException(message, oo);
			case BAD_REQUEST:
				return new InvalidRequestException(message, oo);
			default:
				return new UnprocessableEntityException(message, oo);
		}
	}
}

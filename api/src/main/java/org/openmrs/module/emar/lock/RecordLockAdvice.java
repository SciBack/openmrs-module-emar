/**
 * This Source Code Form is subject to the terms of the Mozilla Public License,
 * v. 2.0. If a copy of the MPL was not distributed with this file, You can
 * obtain one at http://mozilla.org/MPL/2.0/. eMAR is also distributed under
 * the terms of the Healthcare Disclaimer located at http://openmrs.org/license.
 *
 * Copyright (C) SciBack and the eMAR contributors.
 */
package org.openmrs.module.emar.lock;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

import org.aopalliance.intercept.MethodInterceptor;
import org.aopalliance.intercept.MethodInvocation;
import org.apache.commons.logging.Log;
import org.apache.commons.logging.LogFactory;
import org.openmrs.Encounter;
import org.openmrs.Obs;
import org.openmrs.api.APIAuthenticationException;
import org.openmrs.api.EncounterService;
import org.openmrs.api.ObsService;
import org.openmrs.api.PatientService;
import org.openmrs.api.context.Context;
import org.openmrs.module.emar.api.AuditLog;
import org.openmrs.module.emar.api.EmarMessages;
import org.openmrs.module.emar.api.EmarWriteContext;

/**
 * Service-level record lock (AOP advice declared in config.xml on ObsService, EncounterService and PatientService).
 * <ul>
 * <li>Rejects creating, editing, voiding, unvoiding or purging eMAR obs and encounters when the call does not come from
 * the module (REST /obs, /encounter, FHIR Observation update, legacy UI, other modules).</li>
 * <li>Allows, marking and auditing them, the administrative patient operations that carry their encounters along
 * (patient merge and patient void/unvoid).</li>
 * </ul>
 * Direct purges through Hibernate or a DAO (e.g. fhir2 FHIR DELETE) are stopped by {@link RecordLockInterceptor}.
 */
public class RecordLockAdvice implements MethodInterceptor {

	private static final Log log = LogFactory.getLog(RecordLockAdvice.class);

	static final Set<String> OBS_WRITES = new HashSet<>(Arrays.asList("saveObs", "voidObs", "unvoidObs", "purgeObs"));

	static final Set<String> ENCOUNTER_WRITES = new HashSet<>(
	        Arrays.asList("saveEncounter", "voidEncounter", "unvoidEncounter", "purgeEncounter"));

	static final Set<String> PATIENT_ADMIN = new HashSet<>(Arrays.asList("mergePatients", "voidPatient", "unvoidPatient"));

	@Override
	public Object invoke(MethodInvocation inv) throws Throwable {
		String method = inv.getMethod().getName();
		Class<?> type = inv.getMethod().getDeclaringClass();
		Object[] args = inv.getArguments();

		if (PatientService.class.isAssignableFrom(type) && PATIENT_ADMIN.contains(method)) {
			EmarWriteContext.enter();
			try {
				Object r = inv.proceed();
				Context.flushSession();
				AuditLog.event("lock-patient-exception", "PatientService." + method, null, "allowed", null);
				return r;
			}
			finally {
				EmarWriteContext.exit();
			}
		}
		if (EmarWriteContext.isActive() || args.length == 0) {
			return inv.proceed();
		}
		boolean isEmar = false;
		if (ObsService.class.isAssignableFrom(type) && OBS_WRITES.contains(method) && args[0] instanceof Obs) {
			EmarIndex.ensureLoaded();
			isEmar = EmarIndex.isEmarObs((Obs) args[0]);
		} else if (EncounterService.class.isAssignableFrom(type) && ENCOUNTER_WRITES.contains(method)
		        && args[0] instanceof Encounter) {
			EmarIndex.ensureLoaded();
			isEmar = EmarIndex.isEmarEncounter((Encounter) args[0]);
		}
		if (isEmar) {
			String uuid = args[0] instanceof Obs ? ((Obs) args[0]).getUuid() : ((Encounter) args[0]).getUuid();
			AuditLog.event("lock-rejected", type.getSimpleName() + "." + method, null, "denied", uuid);
			log.warn("eMAR: rejected " + type.getSimpleName() + "." + method + " on " + uuid);
			throw new APIAuthenticationException(EmarMessages.text("emar.error.recordLocked",
			    "Medication administration records cannot be modified this way: use the eMAR correction with a reason"));
		}
		return inv.proceed();
	}
}

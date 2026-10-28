/**
 * This Source Code Form is subject to the terms of the Mozilla Public License,
 * v. 2.0. If a copy of the MPL was not distributed with this file, You can
 * obtain one at http://mozilla.org/MPL/2.0/. eMAR is also distributed under
 * the terms of the Healthcare Disclaimer located at http://openmrs.org/license.
 *
 * Copyright (C) SciBack and the eMAR contributors.
 */
package org.openmrs.module.emar.lock;

import java.io.Serializable;

import org.hibernate.CallbackException;
import org.hibernate.EmptyInterceptor;
import org.hibernate.type.Type;
import org.openmrs.Encounter;
import org.openmrs.Obs;
import org.openmrs.module.emar.api.AuditLog;
import org.openmrs.module.emar.api.EmarWriteContext;
import org.springframework.stereotype.Component;

/**
 * Last line of the record locks, at Hibernate level: detects writes of eMAR obs (by concept) and encounters (by type)
 * that bypass the services (e.g. fhir2 DELETE of FHIR Observation/Encounter, which voids through the DAO,
 * {@code BaseFhirDao.delete}). The core picks up every {@link org.hibernate.Interceptor} bean of the context
 * ({@code HibernateSessionFactoryBean.interceptors}, ordered by bean name; hence the «zz» prefix).
 * <ul>
 * <li>Insert or update outside the module → rejected.</li>
 * <li>Delete (purge) → always rejected: the health record is retained.</li>
 * </ul>
 * Does not query the database: compares ids against {@link EmarIndex}.
 */
@Component("zzEmarRecordLockInterceptor")
public class RecordLockInterceptor extends EmptyInterceptor {

	private static final long serialVersionUID = 1L;

	private static boolean isEmar(Object entity) {
		if (entity instanceof Obs) {
			return EmarIndex.isEmarConcept(((Obs) entity).getConcept());
		}
		if (entity instanceof Encounter) {
			return EmarIndex.isEmarEncounterType(((Encounter) entity).getEncounterType());
		}
		return false;
	}

	private static void reject(String action, Object entity) {
		String uuid = entity instanceof Obs ? ((Obs) entity).getUuid() : ((Encounter) entity).getUuid();
		AuditLog.event("lock-rejected", "hibernate." + action, null, "denied", uuid);
		throw new CallbackException("eMAR: " + action + " of a medication administration record outside the eMAR module ("
		        + uuid + ")");
	}

	@Override
	public boolean onSave(Object entity, Serializable id, Object[] state, String[] propertyNames, Type[] types) {
		if (!EmarWriteContext.isActive() && isEmar(entity)) {
			reject("insert", entity);
		}
		return false;
	}

	@Override
	public boolean onFlushDirty(Object entity, Serializable id, Object[] currentState, Object[] previousState,
	        String[] propertyNames, Type[] types) {
		if (!EmarWriteContext.isActive() && isEmar(entity)) {
			reject("update", entity);
		}
		return false;
	}

	@Override
	public void onDelete(Object entity, Serializable id, Object[] state, String[] propertyNames, Type[] types) {
		if (isEmar(entity)) {
			reject("purge", entity);
		}
	}
}

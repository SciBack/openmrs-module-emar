/**
 * This Source Code Form is subject to the terms of the Mozilla Public License,
 * v. 2.0. If a copy of the MPL was not distributed with this file, You can
 * obtain one at http://mozilla.org/MPL/2.0/. eMAR is also distributed under
 * the terms of the Healthcare Disclaimer located at http://openmrs.org/license.
 *
 * Copyright (C) SciBack and the eMAR contributors.
 */
package org.openmrs.module.emar.lock;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.lang.reflect.Method;

import org.aopalliance.intercept.MethodInvocation;
import org.hibernate.CallbackException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.openmrs.Concept;
import org.openmrs.Encounter;
import org.openmrs.EncounterType;
import org.openmrs.Obs;
import org.openmrs.api.APIAuthenticationException;
import org.openmrs.api.EncounterService;
import org.openmrs.api.ObsService;
import org.openmrs.module.emar.api.ConceptKey;
import org.openmrs.module.emar.api.EmarWriteContext;
import org.openmrs.module.emar.api.FakeMetadataCatalog;

class RecordLockTest {

	private final FakeMetadataCatalog catalog = new FakeMetadataCatalog();

	private final RecordLockInterceptor interceptor = new RecordLockInterceptor();

	private final RecordLockAdvice advice = new RecordLockAdvice();

	@BeforeEach
	void index() {
		EmarIndexTestSupport.setFrom(catalog);
	}

	private Obs emarObs() {
		Obs g = new Obs();
		g.setConcept(catalog.concept(ConceptKey.ADMINISTRATION_RECORD));
		return g;
	}

	private Obs foreignConceptMemberOfEmarGroup() {
		Obs g = emarObs();
		Obs m = new Obs();
		m.setConcept(new Concept(5));
		g.addGroupMember(m);
		return m;
	}

	private Obs foreignObs() {
		Obs o = new Obs();
		o.setConcept(new Concept(5));
		return o;
	}

	private Encounter emarEncounter() {
		Encounter e = new Encounter();
		e.setEncounterType(new EncounterType(EmarIndexTestSupport.ENCOUNTER_TYPE_ID));
		return e;
	}

	private static MethodInvocation invocation(Class<?> service, String method, Object arg) throws Throwable {
		Method m = null;
		for (Method x : service.getMethods()) {
			if (x.getName().equals(method)) {
				m = x;
				break;
			}
		}
		MethodInvocation inv = mock(MethodInvocation.class);
		when(inv.getMethod()).thenReturn(m);
		when(inv.getArguments()).thenReturn(new Object[] { arg, "reason" });
		when(inv.proceed()).thenReturn("ok");
		return inv;
	}

	@Test
	void hibernateRejectsInsertAndUpdateOutsideTheModule() {
		assertThrows(CallbackException.class, () -> interceptor.onSave(emarObs(), 1, null, null, null));
		assertThrows(CallbackException.class, () -> interceptor.onFlushDirty(emarObs(), 1, null, null, null, null));
		assertThrows(CallbackException.class, () -> interceptor.onFlushDirty(emarEncounter(), 1, null, null, null, null));
		assertFalse(interceptor.onSave(foreignObs(), 1, null, null, null), "non-eMAR data passes");
	}

	@Test
	void hibernateAllowsTheModuleButNeverAPurge() {
		EmarWriteContext.enter();
		try {
			assertFalse(interceptor.onSave(emarObs(), 1, null, null, null));
			assertFalse(interceptor.onFlushDirty(emarObs(), 1, null, null, null, null));
			assertThrows(CallbackException.class, () -> interceptor.onDelete(emarObs(), 1, null, null, null),
			    "purge: never");
		}
		finally {
			EmarWriteContext.exit();
		}
		assertFalse(EmarWriteContext.isActive());
	}

	@Test
	void adviceRejectsRestObsAndPurgeObs() throws Throwable {
		for (String m : new String[] { "saveObs", "voidObs", "unvoidObs", "purgeObs" }) {
			MethodInvocation inv = invocation(ObsService.class, m, emarObs());
			assertThrows(APIAuthenticationException.class, () -> advice.invoke(inv), m);
			verify(inv, never()).proceed();
		}
		MethodInvocation member = invocation(ObsService.class, "saveObs", foreignConceptMemberOfEmarGroup());
		assertThrows(APIAuthenticationException.class, () -> advice.invoke(member), "member inside an eMAR group");
		Obs inEmarEncounter = foreignObs();
		inEmarEncounter.setEncounter(emarEncounter());
		MethodInvocation inEnc = invocation(ObsService.class, "saveObs", inEmarEncounter);
		assertThrows(APIAuthenticationException.class, () -> advice.invoke(inEnc), "foreign obs added to an eMAR encounter");
		assertEquals("ok", advice.invoke(invocation(ObsService.class, "saveObs", foreignObs())));
	}

	@Test
	void adviceRejectsEmarEncountersAndAllowsTheModule() throws Throwable {
		for (String m : new String[] { "saveEncounter", "voidEncounter", "unvoidEncounter", "purgeEncounter" }) {
			MethodInvocation inv = invocation(EncounterService.class, m, emarEncounter());
			assertThrows(APIAuthenticationException.class, () -> advice.invoke(inv), m);
		}
		EmarWriteContext.enter();
		try {
			assertEquals("ok", advice.invoke(invocation(ObsService.class, "voidObs", emarObs())));
		}
		finally {
			EmarWriteContext.exit();
		}
	}
}

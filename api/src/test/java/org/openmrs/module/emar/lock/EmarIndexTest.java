/**
 * This Source Code Form is subject to the terms of the Mozilla Public License,
 * v. 2.0. If a copy of the MPL was not distributed with this file, You can
 * obtain one at http://mozilla.org/MPL/2.0/. eMAR is also distributed under
 * the terms of the Healthcare Disclaimer located at http://openmrs.org/license.
 *
 * Copyright (C) SciBack and the eMAR contributors.
 */
package org.openmrs.module.emar.lock;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.hibernate.FlushMode;
import org.hibernate.Session;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;

/** The index may be reloaded in the middle of saving someone's obs: it must not flush them. */
class EmarIndexTest {

	private final Session session = mock(Session.class);

	private final Runnable load = mock(Runnable.class);

	@BeforeEach
	void auto() {
		when(session.getHibernateFlushMode()).thenReturn(FlushMode.AUTO);
	}

	@Test
	void loadsWithTheFlushSuspendedAndRestoresIt() {
		EmarIndex.withoutFlush(session, load);
		InOrder o = inOrder(session, load);
		o.verify(session).setHibernateFlushMode(FlushMode.MANUAL);
		o.verify(load).run();
		o.verify(session).setHibernateFlushMode(FlushMode.AUTO);
		verify(session, never()).flush();
	}

	@Test
	void restoresTheFlushModeIfTheLoadFails() {
		org.mockito.Mockito.doThrow(new IllegalStateException("x")).when(load).run();
		assertThrows(IllegalStateException.class, () -> EmarIndex.withoutFlush(session, load));
		verify(session).setHibernateFlushMode(FlushMode.AUTO);
	}
}

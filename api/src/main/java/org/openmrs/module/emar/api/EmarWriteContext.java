/**
 * This Source Code Form is subject to the terms of the Mozilla Public License,
 * v. 2.0. If a copy of the MPL was not distributed with this file, You can
 * obtain one at http://mozilla.org/MPL/2.0/. eMAR is also distributed under
 * the terms of the Healthcare Disclaimer located at http://openmrs.org/license.
 *
 * Copyright (C) SciBack and the eMAR contributors.
 */
package org.openmrs.module.emar.api;

/**
 * Per-thread marker that the write in progress is performed by the module itself (or by an allowed administrative
 * patient operation: merge, void). The record locks ({@code org.openmrs.module.emar.lock}) reject any write of eMAR obs
 * or encounters outside this marker. Re-entrant (counter).
 */
public final class EmarWriteContext {

	private static final ThreadLocal<int[]> DEPTH = ThreadLocal.withInitial(() -> new int[1]);

	private EmarWriteContext() {
	}

	public static void enter() {
		DEPTH.get()[0]++;
	}

	public static void exit() {
		int[] d = DEPTH.get();
		if (d[0] > 0) {
			d[0]--;
		}
		if (d[0] == 0) {
			DEPTH.remove();
		}
	}

	public static boolean isActive() {
		return DEPTH.get()[0] > 0;
	}
}

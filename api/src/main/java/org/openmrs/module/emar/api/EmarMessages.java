/**
 * This Source Code Form is subject to the terms of the Mozilla Public License,
 * v. 2.0. If a copy of the MPL was not distributed with this file, You can
 * obtain one at http://mozilla.org/MPL/2.0/. eMAR is also distributed under
 * the terms of the Healthcare Disclaimer located at http://openmrs.org/license.
 *
 * Copyright (C) SciBack and the eMAR contributors.
 */
package org.openmrs.module.emar.api;

import org.openmrs.api.context.Context;

/**
 * Localized texts from the module's {@code messages*.properties} (the core message source adds every started module's
 * {@code messages} bundle: MutableResourceBundleMessageSource.setBasenames). Falls back to the English default when
 * there is no context (unit tests) or no translation.
 */
public final class EmarMessages {

	private EmarMessages() {
	}

	/** Text of {@code key} in the user's locale, or {@code defaultMessage} formatted with {@code args}. */
	public static String text(String key, String defaultMessage, Object... args) {
		try {
			String m = Context.getMessageSourceService().getMessage(key, args, defaultMessage, Context.getLocale());
			if (m != null && !m.equals(key)) {
				return m;
			}
		}
		catch (RuntimeException | LinkageError e) {
			// no OpenMRS context (unit tests, early startup): English default
		}
		return EmarException.format(defaultMessage, args);
	}

	public static String localize(EmarException e) {
		return text(e.getMessageKey(), e.getDefaultMessage(), e.getArgs());
	}
}

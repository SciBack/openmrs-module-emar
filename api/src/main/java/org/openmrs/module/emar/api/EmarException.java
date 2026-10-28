/**
 * This Source Code Form is subject to the terms of the Mozilla Public License,
 * v. 2.0. If a copy of the MPL was not distributed with this file, You can
 * obtain one at http://mozilla.org/MPL/2.0/. eMAR is also distributed under
 * the terms of the Healthcare Disclaimer located at http://openmrs.org/license.
 *
 * Copyright (C) SciBack and the eMAR contributors.
 */
package org.openmrs.module.emar.api;

import java.text.MessageFormat;

import org.openmrs.api.APIException;

/**
 * eMAR business error with a stable code (frontend contract, see docs/API.md). The type decides the HTTP status:
 * VALIDATION → 422, NOT_FOUND → 404, BAD_REQUEST → 400.
 * <p>
 * The message is carried as a message key ({@code messages*.properties} of the omod), its English default and its
 * arguments; {@link #getMessage()} is the English text and {@link EmarMessages#localize(EmarException)} resolves it in
 * the user's locale at the web boundary.
 */
public class EmarException extends APIException {

	private static final long serialVersionUID = 1L;

	public enum Type {
		VALIDATION(422),
		NOT_FOUND(404),
		BAD_REQUEST(400);

		public final int http;

		Type(int http) {
			this.http = http;
		}
	}

	private final String code;

	private final Type type;

	private final String messageKey;

	private final String defaultMessage;

	private final Object[] args;

	public EmarException(Type type, String code, String messageKey, String defaultMessage, Object... args) {
		super(format(defaultMessage, args));
		this.type = type;
		this.code = code;
		this.messageKey = messageKey;
		this.defaultMessage = defaultMessage;
		this.args = args == null ? new Object[0] : args;
	}

	/**
	 * @param code stable error code ({@code EMAR_*})
	 * @param messageKey key in messages.properties ({@code emar.error.*})
	 * @param defaultMessage English text; {0}, {1}… are replaced by the arguments (no apostrophes: MessageFormat)
	 */
	public static EmarException validation(String code, String messageKey, String defaultMessage, Object... args) {
		return new EmarException(Type.VALIDATION, code, messageKey, defaultMessage, args);
	}

	public static EmarException notFound(String messageKey, String defaultMessage, Object... args) {
		return new EmarException(Type.NOT_FOUND, "EMAR_NOT_FOUND", messageKey, defaultMessage, args);
	}

	public static EmarException badRequest(String messageKey, String defaultMessage, Object... args) {
		return new EmarException(Type.BAD_REQUEST, "EMAR_BAD_REQUEST", messageKey, defaultMessage, args);
	}

	static String format(String pattern, Object[] args) {
		return args == null || args.length == 0 ? pattern : MessageFormat.format(pattern, args);
	}

	public String getCode() {
		return code;
	}

	public Type getType() {
		return type;
	}

	public String getMessageKey() {
		return messageKey;
	}

	public String getDefaultMessage() {
		return defaultMessage;
	}

	public Object[] getArgs() {
		return args.clone();
	}
}

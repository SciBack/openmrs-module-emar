/**
 * This Source Code Form is subject to the terms of the Mozilla Public License,
 * v. 2.0. If a copy of the MPL was not distributed with this file, You can
 * obtain one at http://mozilla.org/MPL/2.0/. eMAR is also distributed under
 * the terms of the Healthcare Disclaimer located at http://openmrs.org/license.
 *
 * Copyright (C) SciBack and the eMAR contributors.
 */
package org.openmrs.module.emar;

import java.util.ArrayList;
import java.util.List;

import org.apache.commons.logging.Log;
import org.apache.commons.logging.LogFactory;
import org.openmrs.api.context.Context;
import org.openmrs.module.BaseModuleActivator;
import org.openmrs.module.emar.lock.EmarIndex;
import org.openmrs.util.PrivilegeConstants;

/**
 * Creates no metadata and does not touch the schema (metadata ships as Initializer configuration). Loads the record
 * lock index and logs a warning if eMAR privileges are missing.
 */
public class EmarActivator extends BaseModuleActivator {

	private static final Log log = LogFactory.getLog(EmarActivator.class);

	@Override
	public void started() {
		EmarIndex.reload();
		warnAboutPrivileges();
		log.info("eMAR started: MedicationAdministration (FHIR R4) and /ws/rest/v1/emar; record locks active");
	}

	@Override
	public void contextRefreshed() {
		EmarIndex.reload();
	}

	@Override
	public void stopped() {
		log.info("eMAR stopped: administration records remain in the health record as encounters and obs");
	}

	private void warnAboutPrivileges() {
		Context.addProxyPrivilege(PrivilegeConstants.GET_PRIVILEGES);
		try {
			List<String> missing = new ArrayList<>();
			for (String p : EmarConstants.PRIVILEGES) {
				if (Context.getUserService().getPrivilege(p) == null) {
					missing.add(p);
				}
			}
			if (!missing.isEmpty()) {
				log.warn("eMAR: missing privileges " + missing
				        + " (install initializer-config/privileges); until then only a superuser can use the eMAR");
			}
		}
		catch (RuntimeException e) {
			log.warn("eMAR: could not check privileges: " + e.getMessage());
		}
		finally {
			Context.removeProxyPrivilege(PrivilegeConstants.GET_PRIVILEGES);
		}
	}
}

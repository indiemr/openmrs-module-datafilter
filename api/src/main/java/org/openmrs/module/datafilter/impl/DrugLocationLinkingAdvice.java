/**
 * This Source Code Form is subject to the terms of the Mozilla Public License,
 * v. 2.0. If a copy of the MPL was not distributed with this file, You can
 * obtain one at http://mozilla.org/MPL/2.0/. OpenMRS is also distributed under
 * the terms of the Healthcare Disclaimer located at http://openmrs.org/license.
 *
 * Copyright (C) OpenMRS Inc. OpenMRS is a registered trademark and the OpenMRS
 * graphic logo is a trademark of OpenMRS Inc.
 */
package org.openmrs.module.datafilter.impl;

import java.util.Collection;
import java.util.List;
import java.util.stream.Collectors;

import org.aopalliance.intercept.MethodInterceptor;
import org.aopalliance.intercept.MethodInvocation;
import org.openmrs.Drug;
import org.openmrs.Location;
import org.openmrs.OpenmrsObject;
import org.openmrs.User;
import org.openmrs.api.context.Context;
import org.openmrs.api.context.Daemon;
import org.openmrs.module.datafilter.impl.api.DataFilterService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Links a newly created Drug to the locations (workspace) of the non-superuser who created it, so
 * that the location based drug filter restricts it to that workspace. Drugs created by superusers
 * or daemon stay unlinked and therefore remain visible to everyone.
 */
public class DrugLocationLinkingAdvice implements MethodInterceptor {
	
	private static final Logger log = LoggerFactory.getLogger(DrugLocationLinkingAdvice.class);
	
	@Override
	public Object invoke(MethodInvocation invocation) throws Throwable {
		if (!"saveDrug".equals(invocation.getMethod().getName())) {
			return invocation.proceed();
		}
		
		Object[] args = invocation.getArguments();
		boolean isNew = args.length > 0 && args[0] instanceof Drug && ((Drug) args[0]).getDrugId() == null;
		
		Object result = invocation.proceed();
		
		if (isNew && result instanceof Drug && shouldLink()) {
			linkToUserLocations((Drug) result);
		}
		
		return result;
	}
	
	private boolean shouldLink() {
		return Context.isAuthenticated() && !Daemon.isDaemonThread() && !Context.getAuthenticatedUser().isSuperUser();
	}
	
	private void linkToUserLocations(Drug drug) {
		User user = Context.getAuthenticatedUser();
		DataFilterService service = Context.getService(DataFilterService.class);
		Collection<EntityBasisMap> maps = service.getEntityBasisMaps(user, Location.class.getName());
		
		if (maps.isEmpty()) {
			log.warn("User {} has no location mapping, drug {} will be visible to everyone", user.getUserId(),
			    drug.getDrugId());
			return;
		}
		
		List<OpenmrsObject> locations = maps.stream()
		        .map(m -> (OpenmrsObject) new Location(Integer.valueOf(m.getBasisIdentifier())))
		        .collect(Collectors.toList());
		
		if (log.isDebugEnabled()) {
			log.debug("Linking new drug {} to locations {}", drug.getDrugId(),
			    maps.stream().map(EntityBasisMap::getBasisIdentifier).collect(Collectors.toList()));
		}
		
		service.grantAccess(drug, locations);
	}
}

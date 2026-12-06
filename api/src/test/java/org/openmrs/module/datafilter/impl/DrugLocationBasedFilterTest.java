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

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.Collection;

import org.junit.Test;
import org.openmrs.Drug;
import org.openmrs.Location;
import org.openmrs.api.ConceptService;
import org.openmrs.api.context.Context;
import org.openmrs.module.datafilter.impl.api.DataFilterService;
import org.openmrs.test.TestUtil;
import org.openmrs.util.PrivilegeConstants;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.beans.factory.annotation.Autowired;

public class DrugLocationBasedFilterTest extends BaseFilterTest {
	
	/**
	 * Kept as a literal so that a rename of the constant in code fails a test instead of silently
	 * orphaning a config seed row, a missing row means the filter is enforcing.
	 */
	private static final String DRUG_FILTER_DISABLED_GP = "datafilter_locationBasedDrugFilter.disabled";
	
	@Autowired
	private ConceptService conceptService;
	
	@Autowired
	private DataFilterService service;
	
	private Collection<Drug> getDrugs() {
		return conceptService.getAllDrugs(true);
	}
	
	/**
	 * Wraps the concept service with the advice the same way config.xml does at module startup.
	 */
	private ConceptService advisedConceptService() {
		ProxyFactory factory = new ProxyFactory(conceptService);
		factory.setInterfaces(ConceptService.class);
		factory.addAdvice(new DrugLocationLinkingAdvice());
		return (ConceptService) factory.getProxy();
	}
	
	private Drug newDrug(String name) {
		Drug drug = new Drug();
		drug.setName(name);
		drug.setConcept(conceptService.getConcept(88));
		drug.setCombination(false);
		return drug;
	}
	
	/**
	 * Same call the REST /drug?q= search makes, it runs as a lucene full text query.
	 */
	private Collection<Drug> searchDrugs(String phrase) {
		return conceptService.getDrugs(phrase, null, true, true, true, null, null);
	}
	
	@Test
	public void gpName_shouldMatchTheConfigSeedName() {
		assertEquals(DRUG_FILTER_DISABLED_GP, ImplConstants.GP_LOCATION_BASED_FILTER_NAME_DRUG);
		assertEquals("datafilter_locationBasedDrugFullTextFilter.disabled",
		    ImplConstants.GP_LOCATION_BASED_FULL_TEXT_FILTER_DRUG);
	}
	
	@Test
	public void getDrugs_shouldExcludeSearchResultsLinkedToLocationsTheUserCannotAccess() {
		updateSearchIndex();
		reloginAs("dyorke", "test");
		assertTrue(TestUtil.containsId(searchDrugs("ASPIRIN"), 3));
		
		service.grantAccess(new Drug(3), new Location(4001));
		assertFalse(TestUtil.containsId(searchDrugs("ASPIRIN"), 3));
		
		service.grantAccess(Context.getAuthenticatedUser(), new Location(4001));
		assertTrue(TestUtil.containsId(searchDrugs("ASPIRIN"), 3));
	}
	
	@Test
	public void getDrugs_shouldReturnSearchResultsLinkedToAnyLocationForTheSuperUser() {
		updateSearchIndex();
		service.grantAccess(new Drug(3), new Location(4001));
		assertTrue(TestUtil.containsId(searchDrugs("ASPIRIN"), 3));
	}
	
	@Test
	public void getAllDrugs_shouldReturnUnlinkedDrugsToEveryone() {
		Context.addProxyPrivilege(PrivilegeConstants.GET_CONCEPTS);
		int total = getDrugs().size();
		
		reloginAs("dBeckham", "test");
		assertEquals(total, getDrugs().size());
	}
	
	@Test
	public void getAllDrugs_shouldHideDrugsLinkedToLocationsTheUserCannotAccess() {
		Context.addProxyPrivilege(PrivilegeConstants.GET_CONCEPTS);
		int total = getDrugs().size();
		
		reloginAs("dyorke", "test");
		service.grantAccess(new Drug(3), new Location(4001));
		Collection<Drug> drugs = getDrugs();
		assertEquals(total - 1, drugs.size());
		assertFalse(TestUtil.containsId(drugs, 3));
		
		service.grantAccess(Context.getAuthenticatedUser(), new Location(4001));
		drugs = getDrugs();
		assertEquals(total, drugs.size());
		assertTrue(TestUtil.containsId(drugs, 3));
	}
	
	@Test
	public void getAllDrugs_shouldReturnAllDrugsForTheSuperUser() {
		int total = getDrugs().size();
		service.grantAccess(new Drug(3), new Location(4001));
		assertEquals(total, getDrugs().size());
	}
	
	@Test
	public void saveDrug_shouldLinkANewDrugToTheCreatorsLocations() {
		reloginAs("dyorke", "test");
		Context.addProxyPrivilege(PrivilegeConstants.MANAGE_CONCEPTS);
		Drug drug = advisedConceptService().saveDrug(newDrug("Workspace drug"));
		
		assertTrue(service.hasAccess(drug, new Location(4000)));
		assertTrue(TestUtil.containsId(getDrugs(), drug.getDrugId()));
		
		reloginAs("dBeckham", "test");
		assertFalse(TestUtil.containsId(getDrugs(), drug.getDrugId()));
	}
	
	@Test
	public void saveDrug_shouldNotLinkADrugCreatedByTheSuperUser() {
		Drug drug = advisedConceptService().saveDrug(newDrug("Global drug"));
		
		assertTrue(service.getEntityBasisMaps(drug, Location.class.getName()).isEmpty());
		
		reloginAs("dBeckham", "test");
		assertTrue(TestUtil.containsId(getDrugs(), drug.getDrugId()));
	}
	
	@Test
	public void saveDrug_shouldNotLinkAnExistingDrugWhenEdited() {
		reloginAs("dyorke", "test");
		Context.addProxyPrivilege(PrivilegeConstants.MANAGE_CONCEPTS);
		Drug drug = conceptService.getDrug(3);
		drug.setStrength("500mg");
		advisedConceptService().saveDrug(drug);
		
		assertTrue(service.getEntityBasisMaps(drug, Location.class.getName()).isEmpty());
	}
}

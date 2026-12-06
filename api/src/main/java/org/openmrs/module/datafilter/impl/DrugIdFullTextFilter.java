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

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import org.apache.lucene.queries.TermsQuery;
import org.apache.lucene.search.BooleanClause;
import org.apache.lucene.search.BooleanQuery;
import org.apache.lucene.search.Filter;
import org.apache.lucene.search.MatchAllDocsQuery;
import org.apache.lucene.search.QueryWrapperFilter;
import org.apache.lucene.util.BytesRef;
import org.hibernate.search.annotations.Factory;

/**
 * Full text filter for drug searches, it excludes the drugs linked to locations the user can't
 * access. Every other drug, including unlinked (global) drugs, passes through.
 */
public class DrugIdFullTextFilter {
	
	/**
	 * The index field of the drug's document id
	 */
	private static final String DRUG_ID_FIELD = "drugId";
	
	private Set<String> hiddenDrugIds;
	
	/**
	 * Sets the hiddenDrugIds
	 *
	 * @param hiddenDrugIds the hiddenDrugIds to set
	 */
	public void setHiddenDrugIds(Set<String> hiddenDrugIds) {
		this.hiddenDrugIds = hiddenDrugIds;
	}
	
	@Factory
	public Filter getFilter() {
		BooleanQuery.Builder builder = new BooleanQuery.Builder();
		builder.add(new MatchAllDocsQuery(), BooleanClause.Occur.MUST);
		if (hiddenDrugIds != null && !hiddenDrugIds.isEmpty()) {
			List<BytesRef> ids = hiddenDrugIds.stream().map(BytesRef::new).collect(Collectors.toList());
			builder.add(new TermsQuery(DRUG_ID_FIELD, ids), BooleanClause.Occur.MUST_NOT);
		}
		
		return new QueryWrapperFilter(builder.build());
	}
	
}

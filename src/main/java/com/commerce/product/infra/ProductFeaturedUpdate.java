package com.commerce.product.infra;

import java.util.List;

import com.commerce.product.domain.row.FeaturedItem;

// Spring Data fragment. 구현은 ProductFeaturedUpdateImpl(JDBC)
public interface ProductFeaturedUpdate {

	void updateFeaturedBatch(List<FeaturedItem> items);
}

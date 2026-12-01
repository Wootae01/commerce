package com.commerce.product.presentation.dto;

import java.util.ArrayList;
import java.util.List;

import lombok.Getter;
import lombok.Setter;
import com.commerce.product.domain.row.FeaturedItem;
@Getter
@Setter
public class FeaturedUpdateForm {

	private List<FeaturedItem> items = new ArrayList<>();

}

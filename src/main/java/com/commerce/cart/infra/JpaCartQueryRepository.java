package com.commerce.cart.infra;

import java.util.List;

import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

import com.commerce.cart.application.CartQueryRepository;
import com.commerce.cart.application.row.CartProductDTO;
import com.commerce.cart.domain.CartProduct;

// application CartQueryRepository의 구현. 저장소(JpaCartProductRepository)와 빈을 나눈다(#78과 같은 방식)
public interface JpaCartQueryRepository extends Repository<CartProduct, Long>, CartQueryRepository {

	@Override
	@Query("""
		select new com.commerce.cart.application.row.CartProductDTO (
			cp.id,
			cp.isChecked,
			cp.quantity,
			p.price + po.additionalPrice,
			mi.storeFileName,
			p.name,
			po.name
		)
		from CartProduct cp
		join cp.product p
		left join p.mainImage mi
		join cp.productOption po
		where cp.cart.id = :cartId
		and cp.deletedAt is null and p.deletedAt is null and po.deletedAt is null
		""")
	List<CartProductDTO> findCartRows(@Param("cartId") Long cartId);
}

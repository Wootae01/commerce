package com.commerce.cart.infra;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.commerce.cart.domain.CartProduct;
import com.commerce.cart.domain.CartProductRepository;
import com.commerce.user.domain.User;

// domain CartProductRepository의 구현
public interface JpaCartProductRepository extends JpaRepository<CartProduct, Long>, CartProductRepository {

	// JpaRepository와 domain에 같은 메서드가 있어 Jpa 타입으로 부르면 모호하다. 여기서 하나로 합친다
	@Override
	CartProduct save(CartProduct cartProduct);

	@Override
	@Modifying
	@Query("""
		update CartProduct cp
		set cp.deletedAt = CURRENT_TIMESTAMP, cp.deletedBy = :deletedBy
		where cp.id in :ids and cp.cart.user.id = :userId and cp.deletedAt is null
		""")
	int deleteSelectedFromUserCart(@Param("ids") List<Long> ids, @Param("userId") Long userId,
		@Param("deletedBy") String deletedBy);

	@Override
	@Query("select cp from CartProduct cp where cp.id = :id and cp.cart.user.id = :userId and cp.deletedAt is null")
	Optional<CartProduct> findByIdAndUserId(@Param("id") Long id, @Param("userId") Long userId);

	@Override
	@Query("""
		select cp from CartProduct cp
		join fetch cp.product p
		left join fetch p.mainImage
		join fetch cp.productOption
		where cp.id in (:cartProductIds) and cp.cart.user.id = :userId
		and cp.deletedAt is null
		""")
	List<CartProduct> findAllByIdWithProductAndUserId(@Param("cartProductIds") List<Long> cartProductIds,
		@Param("userId") Long userId);

	@Override
	@Query("""
		select cp from CartProduct cp
		join fetch cp.product p
		join fetch cp.productOption po
		where cp.cart.id = :cartId
		and cp.deletedAt is null and p.deletedAt is null and po.deletedAt is null
		""")
	List<CartProduct> findByCartIdWithProductAndOption(@Param("cartId") Long cartId);

	@Override
	@Query("""
		select cp from CartProduct cp
		join fetch cp.product p
		join fetch cp.productOption po
		where cp.cart.user = :user and cp.isChecked = true
		and cp.deletedAt is null and p.deletedAt is null and po.deletedAt is null
		""")
	List<CartProduct> findCheckedByUser(@Param("user") User user);
}

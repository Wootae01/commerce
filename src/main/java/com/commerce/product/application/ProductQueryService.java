package com.commerce.product.application;

import com.commerce.product.application.row.AdminProductListDTO;
import com.commerce.global.domain.GeneralResponseCode;
import com.commerce.order.domain.OrderStatus;
import com.commerce.product.domain.ProductSortType;
import com.commerce.global.domain.ApiException;
import com.commerce.global.domain.FileStorage;
import com.commerce.global.domain.CacheTemplate;
import com.commerce.order.application.OrderQueryRepository;
import com.commerce.product.domain.Product;
import com.commerce.product.domain.ProductOption;
import com.commerce.product.application.row.ProductHomeDTO;
import com.commerce.product.application.row.ProductMainImageRow;
import com.commerce.product.application.dto.ProductSearchRequest;
import com.commerce.product.application.row.ProductSoldRow;
import com.commerce.product.domain.ProductOptionRepository;
import com.commerce.product.domain.ProductRepository;
import com.fasterxml.jackson.core.type.TypeReference;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static com.commerce.product.application.ProductCachePolicy.*;

/**
 * 상품 조회. 홈 추천·인기·검색과 그 캐시, 장바구니·주문이 쓸 상품·옵션 조회, 관리자 목록·수정 화면 조회를 맡는다.
 */
@Service
@RequiredArgsConstructor
public class ProductQueryService {

    private final ProductRepository productRepository;
    private final ProductQueryRepository productQueryRepository;
    private final OrderQueryRepository orderQueryRepository;
    private final ProductOptionRepository productOptionRepository;

    private final CacheTemplate cacheTemplate;

    private final ProductImageUtil imageUtil;
    private final FileStorage fileStorage;

    @Value("${app.image.default-path}")
    private String defaultImagePath;

   /**
    * 관리자가 등록한 home product 반환
    * */
    public List<ProductHomeDTO> findFeaturedProducts() {

        // 캐시에서 조회
        List<ProductHomeDTO> dtoList = cacheTemplate.execute(
                FEATURED_KEY, FEATURED_LOCK_KEY, FEATURED_LOCK_TTL_MS, FEATURED_TTL,
                new TypeReference<List<ProductHomeDTO>>() {},
                productQueryRepository::findHomeProductsByFeatured);


        // 이미지 url 처리
        for (ProductHomeDTO dto : dtoList) {
            dto.setMainImageUrl(imageUtil.getImageUrl(dto.getMainImageUrl()));
        }

        return dtoList;
    }

    /**
     * 인기 상품 찾기 판매량 기준
     * @param days 최근 며칠간의 판매량인지
     * @param limit 상품 제한 개수
     * @return 인기 상품
     */
    public List<ProductHomeDTO> findPopularProductHome(int days, int limit) {

        List<OrderStatus> statuses = List.of(OrderStatus.PAID, OrderStatus.PREPARING, OrderStatus.SHIPPING,
            OrderStatus.DELIVERED);
        LocalDateTime since = LocalDateTime.now().minusDays(days);

        String cacheKey = PREFIX_POPULAR_KEY + ":days" + days + ":top" + limit;
        String lockKey = PREFIX_POPULAR_LOCK_KEY + ":days" + days + ":top" + limit;

        // 캐시에서 조회

        List<ProductHomeDTO> dtoList = cacheTemplate.execute(cacheKey, lockKey, POPULAR_LOCK_TTL_MS, POPULAR_TTL,
                new TypeReference<List<ProductHomeDTO>>() {},
                () -> {
                    // 인기 상품 조회
                    List<ProductSoldRow> popularProducts = orderQueryRepository.findPopularProducts(
                            statuses, since, PageRequest.of(0, limit));

                    // 상품 id만 뽑고
                    List<Long> productIds = popularProducts.stream().map(ProductSoldRow::productId).toList();
                    if (productIds.isEmpty()) return List.of();

                    Map<Long, Long> quantityMap = new HashMap<>();
                    for (ProductSoldRow row : popularProducts) {
                        quantityMap.put(row.productId(), row.quantity());
                    }
                    // 홈화면 상품 조회 후 판매량 순 정렬
                    return productQueryRepository.findHomeProductsByIds(productIds).stream()
                            .sorted(Comparator.<ProductHomeDTO>comparingLong(
                                    dto -> quantityMap.getOrDefault(dto.getId(), 0L)
                            ).reversed())
                            .toList();
                });

        // 이미지 url 처리
        for (ProductHomeDTO dto : dtoList) {
            dto.setMainImageUrl(imageUtil.getImageUrl(dto.getMainImageUrl()));
        }

        return dtoList;
    }

    public Page<ProductHomeDTO> searchProducts(ProductSearchRequest request, Pageable pageable) {
        String keyword = request.hasKeyword()  ? request.getKeyword() : null;
        Integer minPrice = request.hasMinPrice() ? request.getMinPrice() : null;
        Integer maxPrice = request.hasMaxPrice() ? request.getMaxPrice() : null;

        Page<ProductHomeDTO> page;
        // 판매량 순 정렬
        if (request.getSortType() == ProductSortType.BEST_SELLING) {
            List<OrderStatus> statuses = List.of(OrderStatus.PAID, OrderStatus.PREPARING,
                    OrderStatus.SHIPPING, OrderStatus.DELIVERED);
            page = productQueryRepository.searchProductBySales(
                    keyword, minPrice, maxPrice, request.getSalesPeriod().getStartDate(),
                    statuses, pageable);

        } else {
            // 일반 정렬
            Pageable sortedPageable = PageRequest.of(
                    pageable.getPageNumber(),
                    pageable.getPageSize(),
                    request.getSortType().getSort()
            );
            page = productQueryRepository.searchProducts(keyword, minPrice, maxPrice, sortedPageable);

        }
        // 이미지 url 처리
        return page.map(dto -> {
            dto.setMainImageUrl(imageUtil.getImageUrl(dto.getMainImageUrl()));
            return dto;
        });
    }

    // id로 상품 검색. 삭제된 상품은 없는 상품으로 본다.
    public Product findById(Long id) {
        return productRepository.findById(id)
                .filter(p -> !p.isDeleted())
                .orElseThrow(() -> new ApiException(GeneralResponseCode.PRODUCT_NOT_FOUND));
    }

    public Product findByIdWithImage(Long id) {
        return productRepository.findByIdWithImage(id)
                .orElseThrow(() -> new ApiException(GeneralResponseCode.PRODUCT_NOT_FOUND));
    }

    public Product findByIdWithOptions(Long id) {
        return productRepository.findByIdWithOptions(id)
                .orElseThrow(() -> new ApiException(GeneralResponseCode.PRODUCT_NOT_FOUND));
    }

    // 관리자 상품 목록
    public Page<AdminProductListDTO> findAdminProductListDTO(Pageable pageable) {
        Page<AdminProductListDTO> page = productQueryRepository.findAdminProductListDTO(pageable);
        List<AdminProductListDTO> content = page.getContent();

        // 이미지 url 변경. s3, 로컬에 맞게
        // default 이미지 경로면 그대로 유지
        for (AdminProductListDTO dto : content) {

            if (!dto.getMainImageUrl().equals(defaultImagePath)) {
                String imageUrl = fileStorage.getImageUrl(dto.getMainImageUrl());
                dto.setMainImageUrl(imageUrl);
            }
        }
        return page;
    }

    public List<ProductOption> findOptionsByProductId(Long id) {
        return productOptionRepository.findByProductId(id);
    }

    /**
     * 장바구니 담기, 주문에 사용할 옵션을 찾는다. 재고와 추가 금액이 옵션에 있으므로 모든 상품은 옵션을 골라야 한다.
     */
    public ProductOption resolveOption(Long productId, Long optionId) {
        if (optionId == null) {
            throw new ApiException(GeneralResponseCode.PRODUCT_OPTION_REQUIRED);
        }

        ProductOption option = productOptionRepository.findById(optionId)
                .filter(o -> !o.isDeleted())
                .orElseThrow(() -> new ApiException(GeneralResponseCode.PRODUCT_OPTION_NOT_FOUND));
        // 다른 상품의 옵션이면 가격과 재고가 그 옵션 기준으로 계산되므로 막는다.
        if (!option.getProduct().getId().equals(productId)) {
            throw new ApiException(GeneralResponseCode.PRODUCT_OPTION_MISMATCH);
        }
        return option;
    }

    /**
     * 여러 상품의 대표 이미지 URL을 한 번에 찾는다. 주문 목록처럼 상품마다 이미지를 보여 줄 때 쓴다.
     * @return 상품 id → 대표 이미지 URL
     */
    public Map<Long, String> findMainImageUrls(List<Long> productIds) {
        List<ProductMainImageRow> mainImages = productQueryRepository.findMainImages(productIds);

        return mainImages.stream()
                .collect(Collectors.toMap(
                        ProductMainImageRow::productId,
                        r -> imageUtil.getImageUrl(r.storeFileName()),
                        (a, b) -> a // 혹시 중복 키 나오면 첫 값 유지
                ));
    }
}

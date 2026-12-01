package com.commerce.product.application;

import com.commerce.product.application.dto.ProductOptionDTO;
import com.commerce.global.domain.GeneralResponseCode;
import com.commerce.global.domain.ApiException;
import com.commerce.global.domain.FileStorage;
import com.commerce.global.domain.UploadFile;
import com.commerce.global.domain.CacheTemplate;
import com.commerce.global.application.CurrentUsername;
import com.commerce.product.domain.Image;
import com.commerce.product.domain.Product;
import com.commerce.product.domain.ProductOption;
import com.commerce.product.domain.row.FeaturedItem;
import com.commerce.product.application.dto.ProductResponseDTO;
import com.commerce.product.domain.ProductRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static com.commerce.product.application.ProductCachePolicy.FEATURED_KEY;
import static com.commerce.product.application.ProductCachePolicy.PREFIX_POPULAR_KEY;

/**
 * 상품 변경. 등록·수정·삭제와 이미지 파일 처리, 홈 노출 상품 변경을 맡는다.
 */
@Service
@RequiredArgsConstructor
public class ProductCommandService {

    private final ProductRepository productRepository;

    private final CacheTemplate cacheTemplate;

    private final FileStorage fileStorage;

    @Value("${app.image.default-path}")
    private String defaultImagePath;

    // 홈에 보여줄 상품 업데이트 featured update
    @Transactional
    public void updateFeatured(List<FeaturedItem> items) {
        productRepository.updateFeaturedBatch(items);
        evictFeaturedCacheAfterCommit();
    }

    // 트랜잭션 커밋 후 홈 노출 상품 캐시 무효화
    private void evictFeaturedCacheAfterCommit() {
        TransactionSynchronizationManager.registerSynchronization(
                new TransactionSynchronization() {
                    @Override
                    public void afterCommit() {
                        cacheTemplate.delete(FEATURED_KEY);
                    }
                }
        );
    }

    // 홈 캐시(홈 노출 상품 + 인기 상품 전부)를 지운다. 지운 키 개수를 돌려준다
    public long clearHomeCache() {
        long deleted = cacheTemplate.delete(FEATURED_KEY) ? 1 : 0;
        return deleted + cacheTemplate.deleteByPrefix(PREFIX_POPULAR_KEY);
    }

    // 삭제된 상품은 없는 상품으로 본다.
    private Product findById(Long id) {
        return productRepository.findById(id)
                .filter(p -> !p.isDeleted())
                .orElseThrow(() -> new ApiException(GeneralResponseCode.PRODUCT_NOT_FOUND));
    }

    private Product findByIdWithOptions(Long id) {
        return productRepository.findByIdWithOptions(id)
                .orElseThrow(() -> new ApiException(GeneralResponseCode.PRODUCT_NOT_FOUND));
    }

    // 상품 등록
    @Transactional
    public void saveProduct(Product product, MultipartFile mainFile, List<MultipartFile> files) throws IOException {

        // 대표 이미지 등록
        if (mainFile != null && !mainFile.isEmpty()) {
            UploadFile uploadFile = fileStorage.storeImage(mainFile);

            Image mainImage = Image.createMainImage(uploadFile);
            product.setMainImage(mainImage);
        } else {
            Image mainImage = Image.createMainImage(new UploadFile("", defaultImagePath));
            product.setMainImage(mainImage);
        }

        // 서브 이미지 등록
        if (files != null && !files.isEmpty()) {

            // 서브 이미지 저장
            List<UploadFile> uploadFiles = new ArrayList<>();
            for (MultipartFile file : files) {
                if (file == null || file.isEmpty()) continue;
                uploadFiles.add(fileStorage.storeImage(file));
            }

            // 이미지, 상품 연관관계
            int order = 1;
            for (UploadFile uploadFile : uploadFiles) {
                Image image = Image.createSubImage(uploadFile, order++);
                product.addImage(image);
            }
        }

        productRepository.save(product);
    }

    // 상품 삭제. 지난 주문이 상품·옵션·이미지를 참조하므로 행과 이미지 파일은 남기고 soft delete한다.
    @Transactional
    public void deleteProduct(Long id) {
        Product product = findById(id);

        product.softDelete(CurrentUsername.get());

        // 홈 노출 상품이면 캐시에 남지 않도록 커밋 후 무효화
        if (product.isFeatured()) {
            evictFeaturedCacheAfterCommit();
        }
    }

    // 상품 수정
    @Transactional
    public void updateProduct(Long id, ProductResponseDTO updatedProduct, List<Long> deleteImageIds,
                              MultipartFile mainFile, List<MultipartFile> files) throws IOException {

        Product product = findByIdWithOptions(id);
        product.update(
            updatedProduct.getPrice(),
            updatedProduct.getName(),
            updatedProduct.getDescription()
        );

        List<ProductOptionDTO> optionDTOList = updatedProduct.getProductOptionDTOList() == null
            ? List.of()
            : updatedProduct.getProductOptionDTOList().stream()
                .filter(o -> o.getName() != null && !o.getName().isBlank())
                .toList();

        // 재고가 옵션에 있으므로 옵션을 모두 지울 수 없다.
        if (optionDTOList.isEmpty()) {
            throw new ApiException(GeneralResponseCode.PRODUCT_OPTION_REQUIRED);
        }
        updateOptions(product, optionDTOList);

        // 서브 이미지 삭제. 이 상품의 이미지만 지울 수 있다.
        if (deleteImageIds != null && !deleteImageIds.isEmpty()) {
            String deletedBy = CurrentUsername.get();
            product.getActiveImages().stream()
                .filter(image -> deleteImageIds.contains(image.getId()))
                .forEach(image -> image.softDelete(deletedBy));
        }

        // 기존 대표 이미지 교체
        if (mainFile != null && !mainFile.isEmpty()) {
            replaceMainImage(mainFile, product);
        }

        // 서브 이미지 추가
        if (files != null && !files.isEmpty()) {
            addExtraImages(files, product);
        }
        productRepository.save(product);
    }

    // 입력한 옵션으로 갱신한다. 기존 옵션은 수정하고, 새 옵션은 추가하고, 빠진 옵션은 지운다.
    private void updateOptions(Product product, List<ProductOptionDTO> optionDTOList) {
        Map<Long, ProductOption> existingOptions = product.getActiveOptions().stream()
            .collect(Collectors.toMap(ProductOption::getId, o -> o));

        Set<Long> incomingIds = new HashSet<>();
        for (ProductOptionDTO dto : optionDTOList) {
            // 기존에 있는 옵션이면 업데이트, 아니면 옵션 추가
            if (dto.getId() != null && existingOptions.containsKey(dto.getId())) {
                int stock = dto.getStock() != null ? dto.getStock() : 0;
                int additionalPrice = dto.getAdditionalPrice() != null ? dto.getAdditionalPrice() : 0;
                existingOptions.get(dto.getId()).update(dto.getName(), stock, additionalPrice);
                incomingIds.add(dto.getId());
            } else {
                product.addOption(ProductOption.createOption(dto.getName(), dto.getStock(), dto.getAdditionalPrice()));
            }
        }
        // DTO에 없는 기존 옵션 삭제. 주문·장바구니가 참조하므로 soft delete한다.
        String deletedBy = CurrentUsername.get();
        existingOptions.values().stream()
            .filter(o -> !incomingIds.contains(o.getId()))
            .forEach(o -> o.softDelete(deletedBy));
    }

    private void addExtraImages(List<MultipartFile> files, Product product) throws IOException {

        // 여러 이미지 저장
        List<UploadFile> uploadFiles = new ArrayList<>();
        for (MultipartFile file : files) {
            if (file == null || file.isEmpty()) continue;
            uploadFiles.add(fileStorage.storeImage(file));
        }

        // 이미지 객체 생성, 연관관계 설정
        int order = product.getImages().size() + 1;  // 서브 이미지는 1부터 시작
        for (UploadFile uploadFile : uploadFiles) {
            Image image = Image.createSubImage(uploadFile, order++);
            product.addImage(image);
        }
    }

    private void replaceMainImage(MultipartFile mainFile, Product product) throws IOException {
        // 기존 대표 이미지 삭제. 지난 주문 내역이 이미지를 보여줄 수 있도록 파일은 남긴다.
        Image oldMainImage = product.getMainImage();
        if (oldMainImage != null) {
            oldMainImage.softDelete(CurrentUsername.get());
        }

        // 새 대표 이미지 저장
        UploadFile uploadFile = fileStorage.storeImage(mainFile);
        Image newMainImage = Image.createMainImage(uploadFile);
        product.setMainImage(newMainImage);
    }
}

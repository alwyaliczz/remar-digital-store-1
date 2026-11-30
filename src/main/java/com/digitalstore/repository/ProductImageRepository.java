
package com.digitalstore.repository;

import com.digitalstore.entity.ProductImage;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ProductImageRepository
        extends JpaRepository<ProductImage, Long> {

    List<ProductImage> findByProductIdOrderBySortOrderAscIdAsc(
            Long productId
    );

    long countByProductId(Long productId);

    Optional<ProductImage> findByIdAndProductId(
            Long id,
            Long productId
    );
}

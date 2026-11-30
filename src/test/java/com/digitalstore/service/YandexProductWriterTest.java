
package com.digitalstore.service;

import com.digitalstore.entity.Category;
import com.digitalstore.entity.Product;
import com.digitalstore.entity.ProductVariant;
import com.digitalstore.repository.CategoryRepository;
import com.digitalstore.repository.ProductRepository;
import com.digitalstore.repository.ProductVariantRepository;
import com.digitalstore.service.YandexProductWriter.AppendResult;
import com.digitalstore.service.YandexProductWriter.ImportedProduct;
import com.digitalstore.service.YandexProductWriter.ImportedVariant;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Сохранение карточек импорта: одна строка выгрузки — тариф,
 * повторный импорт не создаёт дублей.
 */
@ExtendWith(MockitoExtension.class)
class YandexProductWriterTest {

    @Mock
    private ProductRepository productRepository;

    @Mock
    private CategoryRepository categoryRepository;

    @Mock
    private ProductVariantRepository variantRepository;

    private YandexProductWriter writer;

    private Category category;

    @BeforeEach
    void setUp() {

        writer = new YandexProductWriter(
                productRepository,
                categoryRepository,
                variantRepository
        );

        category = new Category();
        category.setId(7L);
        category.setName("Подписки");
        category.setSlug("subscriptions");
    }

    @Test
    void saveDeduplicatesVariantsAndFillsGallery() {

        when(categoryRepository.findById(7L))
                .thenReturn(Optional.of(category));

        when(productRepository.save(any(Product.class)))
                .thenAnswer(invocation -> {

                    Product product = invocation.getArgument(0);

                    product.setId(11L);

                    return product;
                });

        when(variantRepository.save(any(ProductVariant.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        Product saved = writer.save(new ImportedProduct(
                7L,
                "iMazing",
                "imazing",
                "Краткое описание",
                "<p>Подробное описание</p>",
                "SEO-заголовок",
                "SEO-описание",
                List.of("a.jpg", "b.jpg"),
                List.of(
                        new ImportedVariant(
                                "1 год на 5 устройств",
                                price("1990")
                        ),
                        new ImportedVariant(
                                "1  год  на 5 устройств ",
                                price("1890")
                        ),
                        new ImportedVariant("  ", price("990")),
                        new ImportedVariant("Бессрочный", null)
                ),
                true
        ));

        assertThat(saved.getId()).isEqualTo(11L);
        assertThat(saved.getName()).isEqualTo("iMazing");
        assertThat(saved.getPublished()).isTrue();
        assertThat(saved.getActive()).isTrue();
        assertThat(saved.getImageUrl()).isEqualTo("a.jpg");
        assertThat(saved.getImages())
                .extracting(image -> image.getUrl())
                .containsExactly("a.jpg", "b.jpg");

        ArgumentCaptor<ProductVariant> captor =
                ArgumentCaptor.forClass(ProductVariant.class);

        verify(variantRepository, times(2)).save(captor.capture());

        List<ProductVariant> variants = captor.getAllValues();

        // Дубль по названию и тариф без цены не сохраняются
        assertThat(variants)
                .extracting(ProductVariant::getName)
                .containsExactly(
                        "1 год на 5 устройств",
                        "Стандарт"
                );

        assertThat(variants)
                .extracting(ProductVariant::getPrice)
                .containsExactly(price("1990"), price("990"));

        assertThat(variants)
                .allSatisfy(variant -> {

                    assertThat(variant.getProduct()).isSameAs(saved);
                    assertThat(variant.getActive()).isTrue();
                });
    }

    @Test
    void saveCreatesProductWithoutTariffsWhenNoPrices() {

        when(categoryRepository.findById(7L))
                .thenReturn(Optional.of(category));

        when(productRepository.save(any(Product.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        Product saved = writer.save(new ImportedProduct(
                7L,
                "Freepik Premium",
                "freepik-premium",
                "Краткое описание",
                null,
                null,
                null,
                List.of(),
                List.of(),
                false
        ));

        assertThat(saved.getPublished()).isFalse();
        assertThat(saved.getActive()).isFalse();
        assertThat(saved.getImageUrl()).isNull();
        assertThat(saved.getImages()).isEmpty();

        verify(variantRepository, never()).save(any(ProductVariant.class));
    }

    @Test
    void appendAddsMissingTariffsAndIgnoresKnownOnes() {

        Product product = new Product();
        product.setId(5L);

        ProductVariant known = existingVariant(
                product,
                "1 год на 5 устройств",
                price("1990")
        );

        when(productRepository.findById(5L))
                .thenReturn(Optional.of(product));

        when(variantRepository.findByProductIdOrderByIdAsc(5L))
                .thenReturn(List.of(known));

        when(variantRepository.save(any(ProductVariant.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        AppendResult result = writer.append(5L, List.of(
                new ImportedVariant(
                        "1 год  на 5 устройств",
                        price("1990")
                ),
                new ImportedVariant("Бессрочный", price("2990")),
                new ImportedVariant(null, price("990")),
                new ImportedVariant("Бессрочный", price("2990")),
                new ImportedVariant("Без цены", null)
        ));

        assertThat(result.added()).isEqualTo(2);
        assertThat(result.priceUpdated()).isZero();
        assertThat(result.hasChanges()).isTrue();

        assertThat(known.getPrice()).isEqualTo(price("1990"));

        ArgumentCaptor<ProductVariant> captor =
                ArgumentCaptor.forClass(ProductVariant.class);

        verify(variantRepository, times(2)).save(captor.capture());

        assertThat(captor.getAllValues())
                .extracting(ProductVariant::getName)
                .containsExactly("Бессрочный", "Стандарт");
    }

    @Test
    void appendUpdatesChangedPrice() {

        Product product = new Product();
        product.setId(5L);

        ProductVariant known = existingVariant(
                product,
                "Бессрочный",
                price("1990")
        );

        when(productRepository.findById(5L))
                .thenReturn(Optional.of(product));

        when(variantRepository.findByProductIdOrderByIdAsc(5L))
                .thenReturn(List.of(known));

        AppendResult result = writer.append(5L, List.of(
                new ImportedVariant("Бессрочный", price("2490"))
        ));

        assertThat(result.added()).isZero();
        assertThat(result.priceUpdated()).isEqualTo(1);
        assertThat(known.getPrice()).isEqualTo(price("2490"));

        verify(variantRepository, never()).save(any(ProductVariant.class));
    }

    @Test
    void appendReportsNoChangesForRepeatedImport() {

        Product product = new Product();
        product.setId(5L);

        ProductVariant known = existingVariant(
                product,
                "Бессрочный",
                price("1990")
        );

        when(productRepository.findById(5L))
                .thenReturn(Optional.of(product));

        when(variantRepository.findByProductIdOrderByIdAsc(5L))
                .thenReturn(List.of(known));

        AppendResult result = writer.append(5L, List.of(
                new ImportedVariant("бессрочный ", price("1990.00"))
        ));

        assertThat(result.hasChanges()).isFalse();

        verify(variantRepository, never()).save(any(ProductVariant.class));
    }

    private static ProductVariant existingVariant(
            Product product,
            String name,
            BigDecimal price
    ) {

        ProductVariant variant = new ProductVariant();

        variant.setProduct(product);
        variant.setName(name);
        variant.setPrice(price);
        variant.setActive(true);

        return variant;
    }

    private static BigDecimal price(String value) {
        return new BigDecimal(value);
    }
}

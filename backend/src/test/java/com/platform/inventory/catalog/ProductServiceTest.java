package com.platform.inventory.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.platform.inventory.audit.AuditService;
import com.platform.inventory.catalog.ProductDto.CreateProductRequest;
import com.platform.inventory.catalog.ProductDto.ProductResponse;
import com.platform.inventory.common.error.ConflictException;
import com.platform.inventory.common.error.ResourceNotFoundException;
import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

@ExtendWith(MockitoExtension.class)
class ProductServiceTest {

    @Mock
    private ProductRepository productRepository;

    @Mock
    private CategoryService categoryService;

    @Mock
    private AuditService auditService;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    @InjectMocks
    private ProductService productService;

    @Test
    void createNormalizesSkuAndSavesProduct() {
        UUID categoryId = UUID.randomUUID();
        Category category = new Category("Electronics", null);
        CreateProductRequest request = new CreateProductRequest(
                "  sku-el-9999 ",
                "Smart Desk Lamp",
                "LED dimmable lamp",
                categoryId,
                "unit",
                new BigDecimal("450.00"),
                new BigDecimal("999.00"),
                10,
                25
        );

        when(productRepository.existsBySkuIgnoreCase("SKU-EL-9999")).thenReturn(false);
        when(categoryService.getEntityOrThrow(categoryId)).thenReturn(category);
        when(productRepository.save(any(Product.class))).thenAnswer(inv -> inv.getArgument(0));

        ProductResponse response = productService.create(request);

        assertThat(response.sku()).isEqualTo("SKU-EL-9999");
        assertThat(response.unitOfMeasure()).isEqualTo("UNIT");
        assertThat(response.categoryName()).isEqualTo("Electronics");
        assertThat(response.active()).isTrue();
    }

    @Test
    void createRejectsDuplicateSku() {
        CreateProductRequest request = new CreateProductRequest(
                "SKU-EL-1001",
                "Duplicate Item",
                null,
                UUID.randomUUID(),
                "UNIT",
                new BigDecimal("100.00"),
                new BigDecimal("200.00"),
                5,
                10
        );
        when(productRepository.existsBySkuIgnoreCase("SKU-EL-1001")).thenReturn(true);

        assertThatThrownBy(() -> productService.create(request))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("SKU-EL-1001");

        verify(productRepository, never()).save(any(Product.class));
    }

    @Test
    void getByIdThrowsNotFoundWhenMissing() {
        UUID id = UUID.randomUUID();
        when(productRepository.findByIdWithCategory(id)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> productService.getById(id))
                .isInstanceOf(ResourceNotFoundException.class);
    }
}

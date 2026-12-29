package com.platform.inventory.inventory;

import static org.assertj.core.api.Assertions.assertThat;

import com.platform.inventory.catalog.Category;
import com.platform.inventory.catalog.CategoryRepository;
import com.platform.inventory.catalog.Product;
import com.platform.inventory.catalog.ProductRepository;
import com.platform.inventory.warehouse.Warehouse;
import com.platform.inventory.warehouse.WarehouseRepository;
import java.math.BigDecimal;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * Real PostgreSQL 16 integration test proving:
 * 1) Flyway V1-V4 migrations + Hibernate ddl-auto: validate pass on a fresh database.
 * 2) Two concurrent stock updates racing on the same row NEVER cause a lost update
 *    (optimistic locking @Version guarantees 1 succeeds and 1 fails with conflict!).
 *
 * Uses disabledWithoutDocker=true so unit tests still pass on machines without Docker.
 */
@SpringBootTest
@Testcontainers(disabledWithoutDocker = true)
@TestPropertySource(properties = {
        "spring.profiles.active=test",
        "app.auth.jwt-secret=testcontainers-secret-key-at-least-32-bytes-long-999999",
        "app.ai-service.token=testcontainers-ai-token",
        "spring.flyway.locations=classpath:db/migration"
})
class StockConcurrencyIntegrationTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");

    @Autowired
    private CategoryRepository categoryRepository;
    @Autowired
    private ProductRepository productRepository;
    @Autowired
    private WarehouseRepository warehouseRepository;
    @Autowired
    private InventoryBalanceRepository balanceRepository;
    @Autowired
    private TransactionTemplate txTemplate;

    @Test
    void optimisticLockPreventsLostUpdateUnderConcurrentWrites() throws Exception {
        // Seed one isolated (product, warehouse, balance=10)
        InventoryBalance seeded = txTemplate.execute(status -> {
            Category cat = categoryRepository.save(new Category("RaceCat-" + System.nanoTime(), null));
            Product product = productRepository.save(new Product(
                    "SKU-RACE-" + (System.nanoTime() % 100000),
                    "Concurrent Widget",
                    null,
                    cat,
                    "UNIT",
                    new BigDecimal("10.00"),
                    new BigDecimal("25.00"),
                    5,
                    20
            ));
            Warehouse wh = warehouseRepository.save(new Warehouse(
                    "WH-R" + (System.nanoTime() % 10000),
                    "Race Hub",
                    "Test",
                    "India",
                    "UTC"
            ));
            InventoryBalance bal = new InventoryBalance(product, wh);
            bal.applyOnHandDelta(10);
            return balanceRepository.saveAndFlush(bal);
        });

        assertThat(seeded).isNotNull();
        var balanceId = seeded.getId();

        // Barrier forces both threads to read version=0 BEFORE either writes!
        CountDownLatch bothRead = new CountDownLatch(2);
        AtomicInteger successes = new AtomicInteger();
        AtomicInteger conflicts = new AtomicInteger();

        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            List<Future<?>> futures = List.of(
                    pool.submit(() -> attemptDecrement(balanceId, bothRead, successes, conflicts)),
                    pool.submit(() -> attemptDecrement(balanceId, bothRead, successes, conflicts))
            );
            for (Future<?> f : futures) {
                f.get();
            }
        } finally {
            pool.shutdown();
        }

        assertThat(successes.get()).isEqualTo(1);
        assertThat(conflicts.get()).isEqualTo(1);

        InventoryBalance finalBalance = balanceRepository.findById(balanceId).orElseThrow();
        // Exactly ONE -3 deduction committed (10 - 3 = 7), proving ZERO lost update!
        assertThat(finalBalance.getOnHandQty()).isEqualTo(7);
        assertThat(finalBalance.getVersion()).isEqualTo(1L);
    }

    private void attemptDecrement(
            java.util.UUID balanceId,
            CountDownLatch bothRead,
            AtomicInteger successes,
            AtomicInteger conflicts) {
        try {
            txTemplate.executeWithoutResult(status -> {
                InventoryBalance b = balanceRepository.findById(balanceId).orElseThrow();
                bothRead.countDown();
                try {
                    bothRead.await();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
                b.applyOnHandDelta(-3);
                balanceRepository.saveAndFlush(b);
            });
            successes.incrementAndGet();
        } catch (ObjectOptimisticLockingFailureException ex) {
            conflicts.incrementAndGet();
        }
    }
}

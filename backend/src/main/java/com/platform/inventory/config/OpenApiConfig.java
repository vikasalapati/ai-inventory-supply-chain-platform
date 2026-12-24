package com.platform.inventory.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI inventoryOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("AI-Powered Cloud Inventory & Supply Chain API")
                        .version("v1")
                        .description("Core modular-monolith REST API (Milestone 1: Catalog, Warehouses, Suppliers & Inventory Balances)."));
    }
}

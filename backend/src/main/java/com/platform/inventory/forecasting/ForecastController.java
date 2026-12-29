package com.platform.inventory.forecasting;

import com.platform.inventory.forecasting.ForecastDto.AnomalyResponse;
import com.platform.inventory.forecasting.ForecastDto.ForecastResponse;
import com.platform.inventory.forecasting.ForecastDto.GenerateForecastRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/forecasts")
@Tag(name = "AI Demand Forecasts", description = "Forecasting & anomaly detection powered by internal Python FastAPI service")
public class ForecastController {

    private final ForecastService forecastService;

    public ForecastController(ForecastService forecastService) {
        this.forecastService = forecastService;
    }

    @GetMapping
    @Operation(summary = "Get cached or fresh demand forecast (gracefully degrades if AI service is down)")
    public ForecastResponse getForecast(
            @RequestParam UUID productId,
            @RequestParam UUID warehouseId,
            @RequestParam(defaultValue = "30") int horizonDays) {
        return forecastService.getForecast(productId, warehouseId, horizonDays);
    }

    @PostMapping("/generate")
    @PreAuthorize("hasAnyRole('ADMIN', 'PROCUREMENT', 'ANALYST')")
    @Operation(summary = "Force live AI forecast + anomaly detection run via FastAPI")
    public ForecastResponse generate(@Valid @RequestBody GenerateForecastRequest request) {
        return forecastService.generateLive(request.productId(), request.warehouseId(), request.horizonDays());
    }

    @GetMapping("/anomalies")
    @Operation(summary = "List detected demand spikes and drops")
    public List<AnomalyResponse> listAnomalies(@RequestParam(required = false) UUID warehouseId) {
        return forecastService.listAnomalies(warehouseId);
    }
}

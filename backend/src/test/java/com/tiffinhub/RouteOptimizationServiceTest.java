package com.tiffinhub;

import com.tiffinhub.dto.Dtos.DepotDto;
import com.tiffinhub.dto.Dtos.DeliveryRouteResponse;
import com.tiffinhub.dto.Dtos.RouteStopDto;
import com.tiffinhub.service.RouteOptimizationService;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class RouteOptimizationServiceTest {
    private final RouteOptimizationService service = new RouteOptimizationService();

    @Test
    void exactHeldKarpOptimizesSmallBatch() {
        DepotDto depot = new DepotDto("Kitchen", "Center", 23.03, 72.56);
        List<RouteStopDto> stops = List.of(
            stop(1L, "Far", 23.07, 72.51),
            stop(2L, "Near", 23.035, 72.562),
            stop(3L, "Mid", 23.05, 72.54)
        );
        DeliveryRouteResponse res = service.optimize("2026-12-12", "All", depot, stops, true);
        assertEquals("exact_held_karp", res.algorithm());
        assertEquals(3, res.totalStops());
        assertTrue(res.totalDistanceKm() <= res.naiveDistanceKm() + 0.01);
    }

    @Test
    void twoOptOptimizesLargeBatch() {
        DepotDto depot = new DepotDto("Kitchen", "Center", 23.03, 72.56);
        List<RouteStopDto> stops = new ArrayList<>();
        for (int i = 1; i <= 14; i++) {
            stops.add(stop((long) i, "Cust " + i, 23.00 + ((i * 7) % 13) * 0.006, 72.52 + ((i * 5) % 11) * 0.007));
        }
        DeliveryRouteResponse res = service.optimize("2026-12-12", "All", depot, stops, true);
        assertEquals("nearest_neighbor_2opt", res.algorithm());
        assertEquals(14, res.totalStops());
        assertTrue(res.totalDistanceKm() <= res.naiveDistanceKm() + 0.01);
    }

    private RouteStopDto stop(Long id, String name, double lat, double lng) {
        return new RouteStopDto(id, name, "123", "Addr", "", lat, lng, 1, List.of(), List.of(id), false, 0, 0, 0, 0);
    }
}

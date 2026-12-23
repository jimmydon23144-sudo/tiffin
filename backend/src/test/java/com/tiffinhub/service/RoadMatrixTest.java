package com.tiffinhub.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tiffinhub.dto.Dtos.*;
import org.junit.jupiter.api.Test;
import java.time.Instant;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class RoadMatrixTest {
    @Test void directionalTimeControlsOrderAndEta() {
        var roads = mock(RoadMatrixService.class);
        when(roads.host()).thenReturn("localhost");
        when(roads.fetch(any(),any())).thenReturn(new RoadMatrixService.Matrix(
            new double[][]{{0,1,4},{2,0,2},{4,3,0}},
            new double[][]{{0,600,120},{60,0,600},{600,180,0}}, "ROAD", Instant.EPOCH));
        var optimizer = new RouteOptimizationService(roads);
        var depot = new DepotDto("Kitchen","",43,-79);
        var stops = List.of(stop(1),stop(2));
        var plan = optimizer.optimize("2026-12-21","All",depot,stops,true,List.of(),false,"ROAD");
        assertEquals(2L,plan.stops().get(0).userId());
        assertEquals(8,plan.stops().get(1).etaMinutes());
        assertEquals(12,plan.estimatedDurationMinutes());
        assertEquals(9,plan.totalDistanceKm());
        assertEquals("ROAD",plan.routingSource());
        assertEquals(11,optimizer.optimize("","All",depot,stops,false,List.of(),false,"ROAD").estimatedDurationMinutes());
        when(roads.fetch(any(),any())).thenReturn(null);
        assertEquals("UNAVAILABLE",optimizer.optimize("","All",depot,stops,false,List.of(),false,"ROAD").routingSource());
        assertEquals("LIMIT",optimizer.optimize("","All",depot,java.util.Collections.nCopies(25,stop(1)),false,List.of(),false,"ROAD").routingSource());
    }

    private RouteStopDto stop(long id) {
        return new RouteStopDto(id,"Test","","","",43+id*.01,-79,1,List.of(),List.of(id),false,0,0,0,0);
    }

    @Test void directedRoadTimesAndMissingLegs() throws Exception {
        var mapper = new ObjectMapper();
        var rows = mapper.readTree("""
            {"code":"Ok","distances":[[0,2200],[1000,0]],"durations":[[0,120],[80.5,0]]}
            """);
        var matrix = RoadMatrixService.parse(rows,2,Instant.EPOCH);
        assertEquals(80.5,matrix.seconds()[1][0]);
        assertEquals(2.2,matrix.km()[0][1]);
        assertNull(RoadMatrixService.parse(rows,3,Instant.EPOCH));
        ((com.fasterxml.jackson.databind.node.ArrayNode) rows.get("durations").get(0)).set(1,mapper.nullNode());
        assertNull(RoadMatrixService.parse(rows,2,Instant.EPOCH));
    }
}

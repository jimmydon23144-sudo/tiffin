package com.tiffinhub.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tiffinhub.model.CustomerUser;
import com.tiffinhub.controller.GlobalExceptionHandler.ApiException;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class GeocodingServiceTest {
    @Test void bindNumberAndTenantAndClearStaleCoordinates() throws Exception {
        var json=new ObjectMapper();
        var geo=new GeocodingService(json);
        var rows=json.readTree("""
            [
              {"key":"locate","category":"Street","name":"100 Queen Street West, City Of Toronto, Ontario","lat":43.65175,"lng":-79.3824,"tag":["INTERPOLATED_POSITION"]},
              {"key":"locate","category":"Street","name":"100 Queen Street West, Toronto","lat":43.9,"lng":-79.2,"tag":["INTERPOLATED_CENTROID"]},
              {"key":"locate","category":"Street","name":"101 Queen Street West, Toronto","lat":43.9,"lng":-79.2},
              {"key":"locate","category":"Intersection","name":"100 Queen Street West, Toronto","lat":43.9,"lng":-79.2}
            ]
            """);
        var results=geo.suggestions(1L,"100 Queen St W Toronto M5H 2N2",rows);
        assertEquals(1,results.size());
        var choice=results.get(0);
        assertTrue(choice.label().endsWith("M5H 2N2"));
        var u=new CustomerUser();
        u.setTenantId(2L);
        assertThrows(ApiException.class,()->geo.apply(u,choice.label(),choice.token()));
        u.setTenantId(1L);
        assertThrows(ApiException.class,()->geo.apply(u,"Other street",choice.token()));
        geo.apply(u,choice.label(),choice.token());
        geo.apply(u,choice.label(),null);
        assertEquals(43.65175,u.getLat());
        assertEquals(-79.3824,u.getLng());
        assertEquals("NRCAN",u.getAddressSource());
        geo.apply(u,"Unknown location",null);
        assertNull(u.getAddressSource());
        assertEquals(0,u.getLat());
        assertEquals(0,u.getLng());
    }
}

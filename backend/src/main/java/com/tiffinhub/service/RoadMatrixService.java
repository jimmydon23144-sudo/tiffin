package com.tiffinhub.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.net.URI;
import java.net.http.*;
import java.time.*;
import java.util.StringJoiner;

@Service
public class RoadMatrixService {
    public record Matrix(double[][] km, double[][] seconds, String source, Instant checkedAt) {}
    private final HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(4)).build();
    private final ObjectMapper mapper;
    private final String endpoint;
    private Instant nextRequest = Instant.MIN;

    public RoadMatrixService(ObjectMapper mapper, @Value("${OSRM_LOCAL_PORT:0}") int port) {
        this.mapper = mapper;
        this.endpoint = port > 0 && port <= 65535 ? "http://127.0.0.1:" + port : null;
    }

    public String host() { return endpoint == null ? null : URI.create(endpoint).getHost(); }

    private synchronized boolean reserve(Instant now) {
        if (now.isBefore(nextRequest)) return false;
        nextRequest = now.plusSeconds(5);
        return true;
    }

    public Matrix fetch(double[] lat, double[] lng) {
        Instant now = Instant.now();
        if (!reserve(now)) return new Matrix(null,null,"COOLDOWN",null);
        var points = new StringJoiner(";");
        for (int i=0; i<lat.length; i++) points.add(lng[i]+","+lat[i]);
        try {
            var uri = URI.create(endpoint+"/table/v1/driving/"+points+"?annotations=distance,duration");
            var request = HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(12))
                .header("User-Agent","TiffinHubCanada/1.0 (delivery route planner)")
                .header("Accept","application/json").GET().build();
            var response = client.send(request,HttpResponse.BodyHandlers.ofString());
            if (response.statusCode()==200) return parse(mapper.readTree(response.body()),lat.length,now);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (IOException | IllegalArgumentException ignored) {
            // Fall back locally without logging the coordinates.
        }
        return null;
    }

    static Matrix parse(JsonNode data, int n, Instant now) {
        if (data==null || !"Ok".equals(data.path("code").asText()) ||
            !data.path("fallback_speed_cells").isEmpty()) return null;
        JsonNode distances=data.path("distances"), durations=data.path("durations");
        if (distances.size()!=n || durations.size()!=n) return null;
        double[][] km = new double[n][n], seconds = new double[n][n];
        for (int i=0; i<n; i++) {
            if (distances.path(i).size()!=n || durations.path(i).size()!=n) return null;
            for (int j=0; j<n; j++) {
                JsonNode d = distances.path(i).path(j), t = durations.path(i).path(j);
                if (!d.isNumber() || !t.isNumber() || !Double.isFinite(d.asDouble()) ||
                    !Double.isFinite(t.asDouble()) || d.asDouble()<0 || t.asDouble()<0) return null;
                seconds[i][j] = t.asDouble();
                km[i][j] = d.asDouble()/1000;
            }
        }
        return new Matrix(km, seconds, "ROAD", now);
    }
}

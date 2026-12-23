package com.tiffinhub.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tiffinhub.controller.GlobalExceptionHandler.ApiException;
import com.tiffinhub.model.CustomerUser;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.Semaphore;
import java.util.regex.Pattern;
import static java.nio.charset.StandardCharsets.UTF_8;

@Service
public class GeocodingService {
    private static final Pattern NUMBER = Pattern.compile("^([0-9]{1,7}[a-zA-Z]?)\\s+");
    private static final Pattern POSTAL = Pattern.compile("(?i)\\b[A-Z]\\d[A-Z] ?\\d[A-Z]\\d$");
    private final HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(4)).build();
    private final ObjectMapper mapper;
    private final Semaphore slots = new Semaphore(6);
    private final Map<String, Match> matches = new LinkedHashMap<>();
    private record Match(Long tenant, String label, double lat, double lng, Instant expires) {}
    public record Suggestion(String label, String token) {}

    public GeocodingService(ObjectMapper mapper) { this.mapper=mapper; }

    public List<Suggestion> search(Long tenant,String input) {
        String query = input==null ? "" : input.strip().replaceAll("\\s+", " ");
        if (query.length()<6 || query.length()>180 || !NUMBER.matcher(query).find()) return List.of();
        String street = POSTAL.matcher(query).replaceFirst("").replaceFirst("[, ]+$","");
        if (!slots.tryAcquire()) throw unavailable();
        try {
            URI uri=URI.create("https://geolocator.api.geo.ca/?q="+URLEncoder.encode(street,UTF_8).replace("+","%20")+"&lang=en&keys=locate");
            var request=HttpRequest.newBuilder(uri).header("Accept","application/json")
                .timeout(Duration.ofSeconds(7)).build();
            var response=client.send(request,HttpResponse.BodyHandlers.ofString(UTF_8));
            if (response.statusCode()!=200) throw unavailable();
            return suggestions(tenant, query,mapper.readTree(response.body()));
        } catch (IOException ex) {
            throw unavailable();
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw unavailable();
        } finally { slots.release(); }
    }

    private ApiException unavailable() {
        return new ApiException(HttpStatus.SERVICE_UNAVAILABLE,"Address search is unavailable. Retry or enter the full address manually.");
    }

    // Only server-side matches can supply route coordinates. Reject intersections,
    // street centroids, postal prefixes and nearby house numbers.
    synchronized List<Suggestion> suggestions(Long tenant, String query, JsonNode rows) {
        if (rows==null || !rows.isArray()) throw unavailable();
        var number=NUMBER.matcher(query);
        if (!number.find()) return List.of();
        var postal=POSTAL.matcher(query);
        String suffix=postal.find() ? " "+postal.group().toUpperCase(Locale.CANADA) : "";
        Instant now=Instant.now();
        matches.values().removeIf(m->!m.expires().isAfter(now));
        List<Suggestion> results=new ArrayList<>();
        Set<String> seen=new HashSet<>();
        for (var row:rows) {
            String address=row.path("name").asText("").trim();
            var candidate=NUMBER.matcher(address);
            double lat=row.path("lat").asDouble(Double.NaN), lng=row.path("lng").asDouble(Double.NaN);
            if (!"locate".equals(row.path("key").asText()) || !"Street".equals(row.path("category").asText())
                || !candidate.find() || !number.group(1).equalsIgnoreCase(candidate.group(1))
                || !address.contains(",") || row.path("tag").toString().contains("CENTROID")
                || !(lat>=41 && lat<=84 && lng>=-142 && lng<=-52) || !seen.add(address)) continue;
            String token=UUID.randomUUID().toString();
            String label=address+suffix;
            if (matches.size()>=4096) matches.remove(matches.keySet().iterator().next());
            matches.put(token,new Match(tenant,label,lat,lng,now.plusSeconds(1800)));
            results.add(new Suggestion(label,token));
            if (results.size()==6) break;
        }
        return results;
    }

    public synchronized void apply(CustomerUser user,String address,String token) {
        if (address.length()>500) throw new ApiException(HttpStatus.BAD_REQUEST,"Please shorten the street address");
        if (token==null || token.isBlank()) {
            if (address.equals(user.getAddress())) return;
            user.setLat(0);
            user.setLng(0);
            user.setAddressSource(null);
        } else {
            var match=matches.get(token);
            if (match==null || !match.tenant().equals(user.getTenantId()) || !match.label().equals(address)
                || !match.expires().isAfter(Instant.now()))
                throw new ApiException(HttpStatus.BAD_REQUEST,"Select your street address again or use manual entry.");
            user.setLat(match.lat());
            user.setLng(match.lng());
            user.setAddressSource("NRCAN");
        }
        user.setAddress(address);
    }
}

package com.tiffinhub.service;

import com.tiffinhub.dto.Dtos.*;
import org.springframework.stereotype.Service;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.*;

@Service
public class RouteOptimizationService {
    private final RoadMatrixService roads;

    @org.springframework.beans.factory.annotation.Autowired
    public RouteOptimizationService(RoadMatrixService roads) { this.roads = roads; }

    public RouteOptimizationService() { this(null); }

    private static final double ROAD_FACTOR = 1.22;
    private static final double AVG_SPEED_KMH = 24.0;
    private static final double STOP_SERVICE_MIN = 3.0;

    public static double haversineKm(double lat1, double lng1, double lat2, double lng2) {
        double r = 6371.0;
        double phi1 = Math.toRadians(lat1);
        double phi2 = Math.toRadians(lat2);
        double dPhi = Math.toRadians(lat2 - lat1);
        double dLambda = Math.toRadians(lng2 - lng1);
        double a = Math.pow(Math.sin(dPhi / 2.0), 2)
            + Math.cos(phi1) * Math.cos(phi2) * Math.pow(Math.sin(dLambda / 2.0), 2);
        double c = 2.0 * Math.atan2(Math.sqrt(a), Math.sqrt(Math.max(0.0, 1.0 - a)));
        return r * c * ROAD_FACTOR;
    }

    public DeliveryRouteResponse optimize(
        String date,
        String slot,
        DepotDto depot,
        List<RouteStopDto> rawStops,
        boolean returnToDepot
    ) {
        return optimize(date,slot,depot,rawStops,returnToDepot,List.of(),false,"ESTIMATE");
    }

    public DeliveryRouteResponse optimize(String date,String slot,DepotDto depot,List<RouteStopDto> rawStops,
                                          boolean returnToDepot,List<UnmatchedStop> unmatched,boolean demo,String mode) {
        String host = roads==null ? null : roads.host();
        String source = "ESTIMATE";
        if (rawStops.isEmpty()) {
            return new DeliveryRouteResponse(
                date, slot, depot, returnToDepot, List.of(), 0, 0,
                0.0, 0.0, 0.0, 0.0, 0.0, 0, "none", "", unmatched, demo, host, source, null
            );
        }

        int n = rawStops.size() + 1;
        double[] lats = new double[n];
        double[] lngs = new double[n];
        lats[0] = depot.lat();
        lngs[0] = depot.lng();
        for (int i = 0; i < rawStops.size(); i++) {
            lats[i + 1] = rawStops.get(i).lat();
            lngs[i + 1] = rawStops.get(i).lng();
        }

        double[][] mat = new double[n][n];
        for (int i = 0; i < n; i++) {
            for (int j = i + 1; j < n; j++) {
                double d = haversineKm(lats[i], lngs[i], lats[j], lngs[j]);
                mat[i][j] = d;
                mat[j][i] = d;
            }
        }

        RoadMatrixService.Matrix result = null;
        if (!"ESTIMATE".equals(mode)) {
            if (host==null) source = "UNAVAILABLE";
            else if (n>25) source = "LIMIT";
            else {
                result = roads.fetch(lats,lngs);
                source = result==null ? "UNAVAILABLE" : result.source();
            }
        }
        boolean driving = result!=null && result.seconds()!=null;
        if (driving) mat = result.km();
        double[][] cost = driving ? result.seconds() : mat;

        List<Integer> naiveOrder = new ArrayList<>();
        for (int i = 1; i < n; i++) naiveOrder.add(i);
        double naiveDist = tourLength(naiveOrder, mat, returnToDepot);

        List<Integer> bestOrder;
        String algo;
        if (rawStops.size() <= 10) {
            bestOrder = exactHeldKarp(cost, returnToDepot);
            algo = "exact_held_karp";
        } else {
            bestOrder = nearestNeighbor2Opt(cost, returnToDepot);
            algo = "nearest_neighbor_2opt";
        }

        if (tourLength(bestOrder,cost,returnToDepot)>tourLength(naiveOrder,cost,returnToDepot))
            bestOrder = naiveOrder;
        double driveSeconds = 0;
        List<RouteStopDto> ordered = new ArrayList<>();
        double cumDist = 0.0;
        int prevIdx = 0;
        int totalTiffins = 0;

        for (int seq = 1; seq <= bestOrder.size(); seq++) {
            int nodeIdx = bestOrder.get(seq - 1);
            double legDist = mat[prevIdx][nodeIdx];
            cumDist += legDist;
            driveSeconds += driving ? cost[prevIdx][nodeIdx] : legDist * 3600 / AVG_SPEED_KMH;
            int etaMin = (int) Math.round(driveSeconds / 60 + (seq - 1) * STOP_SERVICE_MIN);
            RouteStopDto s = rawStops.get(nodeIdx - 1);
            totalTiffins += s.totalTiffins();
            ordered.add(new RouteStopDto(
                s.userId(), s.customerName(), s.phone(), s.address(), s.landmark(),
                s.lat(), s.lng(), s.totalTiffins(), s.items(), s.orderItemIds(),
                s.allDelivered(), seq, round2(legDist), round2(cumDist), etaMin
            ));
            prevIdx = nodeIdx;
        }

        double returnLegKm = returnToDepot ? mat[prevIdx][0] : 0.0;
        double totalDist = cumDist + returnLegKm;
        double savedKm = Math.max(0.0, naiveDist - totalDist);
        double savedPct = naiveDist > 0 ? (savedKm / naiveDist) * 100.0 : 0.0;
        if (returnToDepot) driveSeconds += driving ? cost[prevIdx][0] : returnLegKm * 3600 / AVG_SPEED_KMH;
        int totalMin = (int) Math.round(driveSeconds / 60 + ordered.size() * STOP_SERVICE_MIN);

        String gmapsUrl = buildGoogleMapsUrl(depot, ordered, returnToDepot);

        return new DeliveryRouteResponse(
            date, slot, depot, returnToDepot, ordered,
            ordered.size(), totalTiffins,
            round2(totalDist), round2(returnLegKm), round2(naiveDist),
            round2(savedKm), round1(savedPct), totalMin, algo, gmapsUrl, unmatched, demo, host, source, driving ? result.checkedAt() : null
        );
    }

    private double tourLength(List<Integer> order, double[][] mat, boolean returnToDepot) {
        if (order.isEmpty()) return 0.0;
        double dist = mat[0][order.get(0)];
        for (int i = 0; i < order.size() - 1; i++) {
            dist += mat[order.get(i)][order.get(i + 1)];
        }
        if (returnToDepot) {
            dist += mat[order.get(order.size() - 1)][0];
        }
        return dist;
    }

    private List<Integer> exactHeldKarp(double[][] mat, boolean returnToDepot) {
        int m = mat.length - 1;
        if (m == 0) return List.of();
        if (m == 1) return List.of(1);

        int fullMask = (1 << m) - 1;
        double inf = Double.POSITIVE_INFINITY;
        double[][] dp = new double[1 << m][m];
        int[][] parent = new int[1 << m][m];
        for (int mask = 0; mask < (1 << m); mask++) {
            Arrays.fill(dp[mask], inf);
            Arrays.fill(parent[mask], -1);
        }
        for (int i = 0; i < m; i++) {
            dp[1 << i][i] = mat[0][i + 1];
        }

        for (int mask = 1; mask <= fullMask; mask++) {
            for (int last = 0; last < m; last++) {
                if ((mask & (1 << last)) == 0) continue;
                double cur = dp[mask][last];
                if (Double.isInfinite(cur)) continue;
                for (int nxt = 0; nxt < m; nxt++) {
                    if ((mask & (1 << nxt)) != 0) continue;
                    int nmask = mask | (1 << nxt);
                    double cand = cur + mat[last + 1][nxt + 1];
                    if (cand < dp[nmask][nxt]) {
                        dp[nmask][nxt] = cand;
                        parent[nmask][nxt] = last;
                    }
                }
            }
        }

        double bestCost = inf;
        int bestLast = 0;
        for (int last = 0; last < m; last++) {
            double cost = dp[fullMask][last] + (returnToDepot ? mat[last + 1][0] : 0.0);
            if (cost < bestCost) {
                bestCost = cost;
                bestLast = last;
            }
        }

        List<Integer> route = new ArrayList<>();
        int mask = fullMask;
        int curr = bestLast;
        while (curr != -1) {
            route.add(curr + 1);
            int prev = parent[mask][curr];
            mask ^= (1 << curr);
            curr = prev;
        }
        Collections.reverse(route);
        return route;
    }

    private List<Integer> nearestNeighbor2Opt(double[][] mat, boolean returnToDepot) {
        int m = mat.length - 1;
        Set<Integer> unvisited = new LinkedHashSet<>();
        for (int i = 1; i <= m; i++) unvisited.add(i);
        List<Integer> route = new ArrayList<>();
        int curr = 0;
        while (!unvisited.isEmpty()) {
            int best = -1;
            double bestD = Double.POSITIVE_INFINITY;
            for (int cand : unvisited) {
                if (mat[curr][cand] < bestD) {
                    bestD = mat[curr][cand];
                    best = cand;
                }
            }
            route.add(best);
            unvisited.remove(best);
            curr = best;
        }

        boolean improved = true;
        double bestLen = tourLength(route, mat, returnToDepot);
        while (improved) {
            improved = false;
            for (int i = 0; i < route.size() - 1; i++) {
                for (int j = i + 1; j < route.size(); j++) {
                    List<Integer> cand = new ArrayList<>(route.subList(0, i));
                    List<Integer> mid = new ArrayList<>(route.subList(i, j + 1));
                    Collections.reverse(mid);
                    cand.addAll(mid);
                    cand.addAll(route.subList(j + 1, route.size()));
                    double candLen = tourLength(cand, mat, returnToDepot);
                    if (candLen + 1e-9 < bestLen) {
                        route = cand;
                        bestLen = candLen;
                        improved = true;
                    }
                }
            }
        }
        return route;
    }

    private String buildGoogleMapsUrl(DepotDto depot, List<RouteStopDto> stops, boolean returnToDepot) {
        String origin = depot.lat() + "," + depot.lng();
        String destination = returnToDepot
            ? origin
            : stops.get(stops.size() - 1).lat() + "," + stops.get(stops.size() - 1).lng();
        List<RouteStopDto> waypoints = returnToDepot ? stops : stops.subList(0, stops.size() - 1);
        StringBuilder wp = new StringBuilder();
        for (int i = 0; i < Math.min(20, waypoints.size()); i++) {
            if (i > 0) wp.append("|");
            wp.append(waypoints.get(i).lat()).append(",").append(waypoints.get(i).lng());
        }
        String url = "https://www.google.com/maps/dir/?api=1"
            + "&origin=" + URLEncoder.encode(origin, StandardCharsets.UTF_8)
            + "&destination=" + URLEncoder.encode(destination, StandardCharsets.UTF_8)
            + "&travelmode=driving";
        if (!wp.isEmpty()) {
            url += "&waypoints=" + URLEncoder.encode(wp.toString(), StandardCharsets.UTF_8);
        }
        return url;
    }

    private static double round2(double v) {
        return Math.round(v * 100.0) / 100.0;
    }

    private static double round1(double v) {
        return Math.round(v * 10.0) / 10.0;
    }
}

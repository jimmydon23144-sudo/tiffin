const point = ({lat, lng}) => lat + "," + lng;

export function directions(destination, origin, via = []) {
  const params = new URLSearchParams({api: "1", travelmode: "driving", destination: point(destination)});
  if (origin) params.set("origin", point(origin));
  if (via.length) params.set("waypoints", via.map(point).join("|"));
  return "https://www.google.com/maps/dir/?" + params;
}

export function routeLinks({depot, stops, returnToDepot}) {
  if (!stops.length) return [];
  const path = [depot, ...stops];
  if (returnToDepot) path.push(depot);
  const links = [];
  // Mobile browsers support three intermediate waypoints plus a destination.
  for (let start = 0; start < path.length - 1; start += 4) {
    const end = Math.min(start + 4, path.length - 1);
    const last = Math.min(end, stops.length);
    let label = start === last ? "Return to kitchen" :
      start + 1 === last ? "Stop " + last : "Stops " + (start + 1) + "–" + last;
    if (end > last && start < last) label += " + return";
    links.push({label, url: directions(path[end], path[start], path.slice(start + 1, end))});
  }
  return links;
}

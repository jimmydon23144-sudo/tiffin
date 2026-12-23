import test from "node:test";
import assert from "node:assert/strict";
import {routeLinks} from "./routeLinks.js";

test("mobile links preserve every stop and the optional kitchen return", () => {
  const depot = {lat:43, lng:-79};
  for (let count=0; count<=35; count++) {
    const stops = Array.from({length:count}, (_, i)=>({lat:43+(i+1)/100, lng:-79}));
    for (const returnToDepot of [true,false]) {
      const points=["43,-79"];
      for (const link of routeLinks({depot,stops,returnToDepot})) {
        const params=new URL(link.url).searchParams;
        assert.equal(params.get("origin"),points.at(-1));
        const via=params.get("waypoints")?.split("|") || [];
        assert.ok(via.length<=3);
        points.push(...via,params.get("destination"));
      }
      const expected=["43,-79",...stops.map(s=>s.lat+","+s.lng)];
      if (returnToDepot && count) expected.push("43,-79");
      assert.deepEqual(points,expected);
    }
  }
});

import React from "react";

// Decorative overhead thali. Deterministic placement keeps the garnish still on re-render.
function scatter(count, radius, draw) {
  return Array.from({length:count}, (_,i)=>
    <g key={i} transform={`rotate(${i*137.51}) translate(${Math.sqrt(i/count)*radius} 0) rotate(${i*41})`}>{draw(i)}</g>);
}
function mint(x,y) {
  return <g transform={`translate(${x} ${y})`}>
    {[0,100,215].map(a=><path key={a} transform={`rotate(${a})`} fill="#245f37" d="M0 0Q-14-9 0-22Q13-8 0 0"/>)}
  </g>;
}
function Bowl({x,y,color,children}) {
  return <g transform={`translate(${x} ${y})`}>
    <circle cy="6" r="52" fill="#142210" opacity=".25"/>
    <circle r="48" fill={color} stroke="#fffcdf" strokeWidth="6"/>
    {children}{mint(4,-6)}
  </g>;
}
export default React.memo(function Thali() {
  return <svg className="thali" viewBox="-200 -200 400 400" aria-hidden="true">
    <circle r="186" fill="#eab04f"/>
    <circle r="178" fill="#ffedc3" stroke="#fffae5" strokeWidth="6"/>
    <circle r="166" fill="#fff6df" stroke="#edbe77" strokeWidth="2"/>
    <g transform="translate(-54 64)">
      <circle r="81" fill="#f2ddac"/>
      {scatter(340,77,i=><ellipse rx="6" ry="2.6" fill={i%6 ? "#fffef4":"#d9af69"}/>)}
      {mint(-9,12)}
    </g>
    {[0,1,2].map(i=><g key={i} transform={`translate(${100-i*9} ${38+i*24}) rotate(${i*38})`}>
      <circle r="60" fill="#efb758" stroke="#ba6928" strokeWidth="3"/>
      {scatter(42,55,j=><ellipse rx={2+j%5} ry={2+j%3} fill={j%3?"#ce7d30":"#9d4c1b"}/>)}
    </g>)}
    <Bowl x={-104} y={-39} color="#ed9e18">
      {scatter(60,41,i=><circle r={i%2?2:4} fill={i%3?"#ffd352":"#a85a15"}/>)}
      <path d="M-25 23q42 5 52-23q-4 38-52 23" fill="#a12e14"/>
    </Bowl>
    <Bowl x={-12} y={-106} color="#b83a17">
      {scatter(14,37,i=><rect x="-9" y="-9" width="18" height="18" rx="4" fill={i%2?"#ffda85":"#ed7a27"}/>)}
      <path d="M-33 1Q-23 42 25 19" stroke="#fff3ba" strokeWidth="3" fill="none"/>
    </Bowl>
    <Bowl x={89} y={-66} color="#427638">
      {scatter(30,40,i=><circle r="6" fill={i%3?"#78a535":"#ffdb80"}/>)}
    </Bowl>
    {[-16,0,16].map(x=><circle key={x} cx={x} cy="-6" r="19" fill="#fff1e2" stroke="#c36c8b" strokeWidth="4"/>)}
    <path d="M-4 26h54a27 27 0 0 1-54 0" fill="#ffd132" stroke="#fff7c6" strokeWidth="4"/>
    {mint(25,112)}
  </svg>;
});

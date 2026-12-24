// The sky of the website: where the Sun and the Moon stand over a place, and the colours that go with it.
// Everything is worked out here in the browser; nothing is asked of any server.
// The limits of the phases are the app's own (LightingDefinitions in SolarDataTypes.kt).
(function () {
  "use strict";
  var RAD = Math.PI / 180, DAY = 86400000;
  var PLACES = [
    { id: "regina", name: "Regina", lat: 50.4501, lon: -104.6178, zone: "America/Regina", prairie: true },
    { id: "whitehorse", name: "Whitehorse", lat: 60.7161, lon: -135.0538, zone: "America/Whitehorse" },
    { id: "halifax", name: "Halifax", lat: 44.6454, lon: -63.5767, zone: "America/Halifax" },
    { id: "london", name: "London", lat: 51.5074, lon: -0.1278, zone: "Europe/London" },
    { id: "tromso", name: "Tromsø", lat: 69.6496, lon: 18.956, zone: "Europe/Oslo" },
    { id: "sydney", name: "Sydney", lat: -33.8688, lon: 151.2093, zone: "Australia/Sydney" }
  ];
  // From the top of the sky down to the horizon, at each altitude of the Sun.
  var INKS = [
    [-18, "070f24 0a1430 0d1a3c 101f46 13244f 162a58 1a3062"],
    [-12, "0b1736 10204a 16295c 1d336d 26407e 30508f 3e619c"],
    [-6, "14296b 1b3580 244493 3359a6 4b73b5 7391bf b0a3b3"],
    [-3, "1f3f86 2c5299 4669a9 6f83b2 a591ae db9c94 f5b06f"],
    [-0.8, "2a5594 4070a8 6a8bb4 a09db3 d9a59b f7a565 ffc45a"],
    [6, "2a69a8 4b88be 74a4c9 a4bdc9 d3cdb4 f6d28a ffe08a"],
    [20, "1d6db3 3385c6 4a97d0 67aad9 88bde1 abd0e9 cfe3f1"]
  ].map(function (row) {
    return [row[0], row[1].split(" ").map(function (h) {
      return [0, 2, 4].map(function (i) { return parseInt(h.substr(i, 2), 16); });
    })];
  });
  var PHASES = {
    night: { name: "Night", ink: "#0a1430", text: "The Sun is far enough below the horizon that only the Moon can hide the faintest stars." },
    astro: { name: "Astronomical Twilight", ink: "#1b2f66", text: "The sky looks dark already, but sunlight still hides the faintest stars and the Milky Way." },
    nautical: { name: "Nautical Twilight", ink: "#2b4c93", text: "The bright stars are out, and the horizon is still just visible against the sky." },
    blue: { name: "Blue Hour", ink: "#4a78d0", text: "The sky turns a deep blue, about as bright as street lamps and lit windows." },
    civil: { name: "Civil Twilight", ink: "#e58f86", text: "There is enough light left to read outside without a lamp." },
    golden: { name: "Golden Hour", ink: "#ffb43d", text: "The Sun is low, so its light is warm and the shadows are long." },
    day: { name: "Daytime", ink: "#a9d6f5", text: "The Sun is high enough for its light to look white." }
  };

  function phaseAt(altitude) {
    if (altitude < -18) return "night";
    if (altitude < -12) return "astro";
    if (altitude < -8) return "nautical";
    if (altitude < -4) return "blue";
    if (altitude < -0.8333) return "civil";
    if (altitude < 6) return "golden";
    return "day";
  }

  function horizontal(ra, dec, time, place) {
    var d = time / DAY + 2440587.5 - 2451545;
    var hour = (280.46061837 + 360.98564736629 * d + place.lon) * RAD - ra, lat = place.lat * RAD;
    return Math.asin(Math.sin(lat) * Math.sin(dec) + Math.cos(lat) * Math.cos(dec) * Math.cos(hour)) / RAD;
  }

  function equatorial(lon, lat, d) {
    var e = (23.4393 - 3.563e-7 * d) * RAD;
    return [
      Math.atan2(Math.sin(lon) * Math.cos(e) - Math.tan(lat) * Math.sin(e), Math.cos(lon)),
      Math.asin(Math.sin(lat) * Math.cos(e) + Math.cos(lat) * Math.sin(e) * Math.sin(lon))
    ];
  }

  function sunLongitude(d) {
    var g = (357.52911 + 0.98560028 * d) * RAD;
    return (280.46646 + 0.98564736 * d + 1.914602 * Math.sin(g) + 0.019993 * Math.sin(2 * g) - 0.00569) * RAD;
  }

  function days(time) { return time / DAY + 2440587.5 + 69.2 / 86400 - 2451545; }

  function sun(time, place) {
    var e = equatorial(sunLongitude(days(time)), 0, days(time));
    return horizontal(e[0], e[1], time, place);
  }

  // The Moon to about a third of a degree: enough to draw it. The app itself uses all 180 terms of Meeus.
  function moon(time, place) {
    var d = days(time), L = 218.316 + 13.176396 * d, M = (134.963 + 13.064993 * d) * RAD, F = (93.272 + 13.22935 * d) * RAD;
    var D = (297.85 + 12.190749 * d) * RAD, S = (357.529 + 0.985600 * d) * RAD;
    var lon = (L + 6.289 * Math.sin(M) + 1.274 * Math.sin(2 * D - M) + 0.658 * Math.sin(2 * D) + 0.214 * Math.sin(2 * M) - 0.186 * Math.sin(S)) * RAD;
    var lat = 5.128 * Math.sin(F) * RAD, e = equatorial(lon, lat, d);
    var away = Math.acos(Math.cos(lat) * Math.cos(lon - sunLongitude(d)));
    var altitude = horizontal(e[0], e[1], time, place);
    return { altitude: altitude - 0.95 * Math.cos(altitude * RAD), lit: (1 - Math.cos(away)) / 2, waxing: Math.sin(lon - sunLongitude(d)) > 0 };
  }

  function colours(altitude) {
    var i = 0;
    while (i < INKS.length - 2 && altitude > INKS[i + 1][0]) i++;
    var a = INKS[i], b = INKS[i + 1], t = Math.min(1, Math.max(0, (altitude - a[0]) / (b[0] - a[0])));
    return a[1].map(function (c, k) {
      return "rgb(" + c.map(function (v, n) { return Math.round(v + (b[1][k][n] - v) * t); }).join(",") + ")";
    });
  }

  function paint(element, altitude) {
    colours(altitude).forEach(function (c, i) { element.style.setProperty("--sky-" + i, c); });
  }

  // How far the clock of a zone is ahead of UTC at a moment, in milliseconds.
  function offset(time, zone) {
    var p = {};
    new Intl.DateTimeFormat("en-US", { timeZone: zone, hourCycle: "h23", year: "numeric", month: "numeric", day: "numeric", hour: "numeric", minute: "numeric", second: "numeric" })
      .formatToParts(new Date(time)).forEach(function (x) { p[x.type] = +x.value; });
    return Date.UTC(p.year, p.month - 1, p.day, p.hour, p.minute, p.second) - Math.floor(time / 1000) * 1000;
  }

  function clock(minutes) {
    var m = Math.round(minutes) % 1440;
    return Math.floor(m / 60) + ":" + ("0" + m % 60).slice(-2);
  }

  window.Sky = { places: PLACES, sun: sun, moon: moon, phaseAt: phaseAt, phases: PHASES, offset: offset, clock: clock };

  var head = document.querySelector("[data-sky]");
  if (!head) return;
  paint(head, sun(Date.now(), PLACES[0]));

  // The contents beside a text are open; above it, on a phone, they open when asked.
  var contents = document.querySelector(".contents details");
  if (contents) contents.open = window.matchMedia("(min-width: 60rem)").matches;

  var stage = document.getElementById("stage");
  if (!stage) return;

  var NS = "http://www.w3.org/2000/svg", svg = document.getElementById("chart"), slider = document.getElementById("time");
  var picker = document.getElementById("place"), nowButton = document.getElementById("now"), say = function (id, text) { document.getElementById(id).textContent = text; };
  var place = PLACES[0], live = true, day, sunDot, moonDot, moonLit, W, H, horizon, perDegree;

  PLACES.forEach(function (p) { picker.add(new Option(p.name, p.id)); });

  function make(name, attributes, parent, text) {
    var node = document.createElementNS(NS, name);
    for (var k in attributes) node.setAttribute(k, attributes[k]);
    if (text) node.textContent = text;
    (parent || svg).appendChild(node);
    return node;
  }

  // The day of the place that holds this moment: its midnight, the Sun at every second minute, and the crossings.
  function readDay() {
    var now = Date.now(), ahead = offset(now, place.zone), local = now + ahead;
    var start = local - (local % DAY + DAY) % DAY - ahead, altitudes = [], rise = null, set = null, m;
    for (m = 0; m <= 1440; m += 2) altitudes.push(sun(start + m * 60000, place));
    for (m = 0; m < 720; m++) {
      var a = altitudes[m] + 0.8333, b = altitudes[m + 1] + 0.8333;
      if (a < 0 && b >= 0) rise = 2 * (m + a / (a - b));
      if (a >= 0 && b < 0) set = 2 * (m + a / (a - b));
    }
    day = { start: start, altitudes: altitudes, rise: rise, set: set, now: (now - start) / 60000, date: new Date(start + ahead) };
  }

  function x(minutes) { return minutes / 1440 * W; }
  function y(altitude) { return horizon - altitude * perDegree; }

  function draw() {
    svg.textContent = "";
    W = svg.clientWidth; H = svg.clientHeight; horizon = H * 0.7; perDegree = horizon / 84;
    svg.setAttribute("viewBox", "0 0 " + W + " " + H);
    var line = day.altitudes.map(function (a, i) { return (i ? "L" : "M") + x(i * 2).toFixed(1) + " " + y(a).toFixed(1); }).join("");
    var defs = make("defs", {}), above = make("clipPath", { id: "above" }, defs), below = make("clipPath", { id: "below" }, defs);
    make("rect", { x: 0, y: -40, width: W, height: horizon + 40 }, above);
    make("rect", { x: 0, y: horizon, width: W, height: H - horizon }, below);
    make("path", { d: line, "class": "path", "clip-path": "url(#above)" });
    moonDot = make("g", { "clip-path": "url(#above)" });
    make("circle", { r: 13, "class": "moon-dark" }, moonDot);
    moonLit = make("path", { "class": "moon-lit" }, moonDot);
    sunDot = make("circle", { r: 19, "class": "sun", "clip-path": "url(#above)" });
    make("rect", { x: 0, y: horizon, width: W, height: H - horizon + 1, "class": "ground" });
    scenery(W < 620 ? 0.8 : 1.15);
    make("path", { d: line, "class": "path under", "clip-path": "url(#below)" });
    [[-6, "Civil twilight ends"], [-12, "Nautical twilight ends"], [-18, "Night begins"]].forEach(function (t) {
      make("line", { x1: 0, x2: W, y1: y(t[0]), y2: y(t[0]), "class": "depth" });
      make("text", { x: W - Math.max(20, (W - 1184) / 2), y: y(t[0]) + 13, "text-anchor": "end", "class": "depth-name" }, svg, t[1] + ", " + -t[0] + "° down");
    });
    svg.appendChild(sunUnder = make("circle", { r: 7, "class": "sun-under", "clip-path": "url(#below)" }));
    var stops = [], last = null;
    day.altitudes.forEach(function (a, i) {
      var p = phaseAt(a);
      if (p === last) return;
      var at = (i / 7.2).toFixed(2) + "%";
      if (last) stops.push(PHASES[last].ink + " " + at);
      stops.push(PHASES[p].ink + " " + at);
      last = p;
    });
    slider.style.setProperty("--ruler", "linear-gradient(90deg," + stops.join(",") + "," + PHASES[last].ink + " 100%)");
  }
  var sunUnder;

  // A photographer who is early, and on the prairie a grain elevator.
  function scenery(scale) {
    var g = make("g", { "class": "ground", transform: "translate(" + W * (W < 620 ? 0.8 : 0.72) + " " + (horizon + 1) + ") scale(" + scale + ")" });
    make("path", { d: "M-1 0 L9 -27 L19 0 L16.6 0 L9.8 -19 L9.8 0 L8.2 0 L8.2 -19 L1.4 0Z M2 -35 H14 V-27 H2Z M14 -33.5 H19 V-28.5 H14Z" }, g);
    make("path", { d: "M-15 0 L-14 -17 L-16 -31 Q-15 -36 -10 -35 L-1 -31 L-1.6 -28.4 L-9 -29 L-8.4 -17 L-7 0 L-10 0 L-11.4 -15 L-12.4 0Z" }, g);
    make("circle", { cx: -10.6, cy: -40, r: 4.3 }, g);
    if (!place.prairie) return;
    var e = make("g", { "class": "ground", transform: "translate(" + W * 0.09 + " " + (horizon + 1) + ") scale(" + scale * 1.25 + ")" });
    make("path", { d: "M0 0 V-52 L6 -58 V-72 L13 -78 L20 -72 V-58 L26 -52 V0Z M26 0 V-24 L44 -18 V0Z M-34 0 V-15 L-24 -21 L-14 -15 V0Z" }, e);
  }

  function litShape(m) {
    var r = 13, k = r * (1 - 2 * m.lit), side = m.waxing === place.lat > 0 ? 1 : 0;
    return "M0 " + -r + " A" + r + " " + r + " 0 0 " + side + " 0 " + r + " A" + Math.abs(k) + " " + r + " 0 0 " + (k > 0 ? 1 - side : side) + " 0 " + -r + "Z";
  }

  // The lowest band ends at the horizon, wherever the page puts it.
  function settle() {
    head.querySelector(".bands").style.bottom = head.getBoundingClientRect().bottom - svg.getBoundingClientRect().top - horizon + "px";
  }

  function show(minutes) {
    var time = day.start + minutes * 60000, altitude = sun(time, place), m = moon(time, place), phase = PHASES[phaseAt(altitude)];
    paint(head, altitude);
    sunDot.setAttribute("cx", x(minutes)); sunDot.setAttribute("cy", y(altitude));
    sunUnder.setAttribute("cx", x(minutes)); sunUnder.setAttribute("cy", Math.min(y(altitude), H - 12));
    sunUnder.style.opacity = altitude < -0.8333 ? 1 : 0;
    // The Moon stands beside the Sun's line, at its own true height.
    moonDot.firstChild.setAttribute("cx", 0);
    var mx = Math.min(W - 40, Math.max(40, x(minutes))), my = y(m.altitude);
    [].forEach.call(moonDot.children, function (c) { c.setAttribute("transform", "translate(" + mx + " " + my + ")"); });
    moonLit.setAttribute("d", litShape(m));
    moonDot.style.opacity = altitude < 0 ? 1 : 0.35;
    say("clock", clock(minutes)); say("phase", phase.name); say("phase-text", phase.text);
    var up = m.altitude > 0 ? "up" : "down";
    say("height", "Sun " + Math.abs(Math.round(altitude)) + "° " + (altitude < 0 ? "below" : "above") + " the horizon. Moon " + up + ", " + Math.round(m.lit * 100) + "% lit.");
    slider.value = Math.round(minutes);
    slider.setAttribute("aria-valuetext", clock(minutes) + ", " + phase.name);
    nowButton.hidden = live;
    settle();
  }

  function showDay() {
    readDay(); draw();
    var date = day.date.toLocaleDateString("en-CA", { timeZone: "UTC", weekday: "long", month: "long", day: "numeric" });
    var text;
    if (day.rise === null && day.set === null) text = Math.max.apply(null, day.altitudes) < 0 ? "The Sun does not rise here today." : "The Sun does not set here today.";
    else {
      text = [day.rise === null ? "" : "Sunrise\u00a0" + clock(day.rise), day.set === null ? "" : "sunset\u00a0" + clock(day.set)].filter(Boolean).join(", ");
      if (day.rise !== null && day.set > day.rise) { var l = Math.round(day.set) - Math.round(day.rise); text += ", " + Math.floor(l / 60) + "\u00a0h\u00a0" + l % 60 + "\u00a0min of daylight."; } else text += ".";
    }
    say("today", date + ". " + text);
  }

  slider.addEventListener("input", function () { live = false; show(+slider.value); });
  nowButton.addEventListener("click", function () { live = true; showDay(); show(day.now); slider.focus(); });
  picker.addEventListener("change", function () {
    place = PLACES.filter(function (p) { return p.id === picker.value; })[0];
    live = true; showDay(); show(day.now);
  });
  var size = "";
  function fit() {
    var fresh = svg.clientWidth + "x" + svg.clientHeight;
    if (fresh === size) return;
    size = fresh;
    var at = live ? null : +slider.value; 
    showDay(); show(at === null ? day.now : at);
  }
  window.addEventListener("resize", fit);
  setInterval(function () { if (live) { showDay(); show(day.now); } }, 60000);
  stage.hidden = document.getElementById("reading").hidden = false;
  fit();
})();

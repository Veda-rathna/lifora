// Movement on the page: petals and changing themes at the top, and the circle of themes further down.
// Without this file the page shows the same pictures, standing still.
(() => {
  const LOOKS = [ // file name, colour of the light behind the pictures, colour of the petals
    ["lines-dark-blue-gradient", "#2b3566", [141, 180, 255]],
    ["flat-dark-orange-plain", "#633413", [255, 164, 92]],
    ["glass-light-purple-gradient", "#47307d", [183, 156, 255]],
    ["glass-dark-teal-gradient", "#12504c", [95, 220, 203]],
    ["flat-light-pink-plain", "#6b1f45", [244, 143, 184]],
    ["lines-dark-green-plain", "#1d4a27", [132, 217, 147]],
  ];
  const EVERY = 4500; // ms between two themes
  const calm = matchMedia("(prefers-reduced-motion: reduce)");
  let moving = !calm.matches;

  const hero = document.getElementById("hero"), canvas = hero.querySelector("canvas"), g = canvas.getContext("2d");
  const phone = hero.querySelector(".phone"), screens = [...hero.querySelectorAll(".screens")];
  const looks = document.getElementById("looks"), ring = looks.querySelector(".strip"), cards = [...ring.children];
  const seen = new Map([[hero, true], [ring, false]]);

  /* ---- the theme at the top: the new one spreads as a circle from the phone, over the computer too ---- */
  let at = 0, since = 0, busy = false;
  const pictures = screens.map(s => [s.querySelector("img")]);
  const file = (i, computer) => `img/${computer ? "computer-" : ""}look-${LOOKS[i][0]}.webp`;

  async function next() {
    busy = true;
    const to = (at + 1) % LOOKS.length;
    const fresh = screens.map((s, k) => {
      if (!pictures[k][to]) {
        const img = new Image(); img.src = file(to, k === 0); img.alt = "";
        pictures[k][to] = img;
      }
      return pictures[k][to];
    });
    try { await Promise.all(fresh.map(i => i.decode())); } catch { busy = false; since = 0; return; } // no connection: keep what is there
    const p = phone.getBoundingClientRect(), cx = p.left + p.width / 2, cy = p.top + p.height / 2;
    const grow = screens.map((s, k) => {
      const r = s.getBoundingClientRect(), x = cx - r.left, y = cy - r.top;
      const far = Math.hypot(Math.max(x, r.width - x), Math.max(y, r.height - y));
      s.append(fresh[k]);
      return fresh[k].animate([{ clipPath: `circle(0px at ${x}px ${y}px)` }, { clipPath: `circle(${far}px at ${x}px ${y}px)` }],
        { duration: k ? 700 : 1200, easing: "cubic-bezier(.3,0,.2,1)", fill: "backwards" }).finished;
    });
    hero.style.setProperty("--glow", LOOKS[to][1]);
    const h = hero.getBoundingClientRect();
    for (const f of petals) f.wait = Math.hypot(f.x - (cx - h.left), f.y - (cy - h.top)) * 1.1; // the colour travels outwards
    colour = LOOKS[to][2];
    await Promise.all(grow);
    screens.forEach((s, k) => {
      for (const img of [...s.children]) if (img !== fresh[k]) { fresh[k].alt = img.alt || fresh[k].alt; img.remove(); }
    });
    at = to; since = 0; busy = false;
  }

  /* ---- petals of the Lifora sign ---- */
  const petal = new Path2D("M0 5C-3.4 2-3-2 0-5C3-2 3.4 2 0 5Z");
  let petals = [], colour = LOOKS[0][2], wide = 0, high = 0, mouse = null;

  function size() {
    const w = hero.clientWidth, h = hero.clientHeight, dpr = Math.min(devicePixelRatio || 1, 2);
    canvas.width = w * dpr; canvas.height = h * dpr; g.setTransform(dpr, 0, 0, dpr, 0, 0);
    if (w !== wide || !petals.length) {
      petals = Array.from({ length: Math.min(130, Math.round(w * h / 7000)) }, () => {
        const near = Math.random() ** 2.4;
        return { x: Math.random() * w, y: Math.random() * h, near, scale: .7 + near * 2.6, turn: Math.random() * 6.3,
          spin: (Math.random() - .5) * .7, up: 7 + near * 20, sway: Math.random() * 6.3, vx: 0, vy: 0, wait: 0, c: [...colour] };
      });
    }
    wide = w; high = h;
    draw(0);
  }

  function draw(dt) {
    g.clearRect(0, 0, wide, high);
    const beside = wide > 820; // the words are at the left there, else above the pictures
    for (const f of petals) {
      f.sway += dt * .6; f.turn += f.spin * dt;
      if (mouse) {
        const dx = f.x - mouse.x, dy = f.y - mouse.y, d = Math.hypot(dx, dy) || 1;
        if (d < 130) { const push = (130 - d) * 2.2 * dt; f.vx += dx / d * push; f.vy += dy / d * push; }
      }
      f.vx *= 1 - Math.min(1, dt * 1.6); f.vy *= 1 - Math.min(1, dt * 1.6);
      f.x += (Math.sin(f.sway) * 7 + f.vx) * dt; f.y += (f.vy - f.up) * dt;
      if (f.y < -20) { f.y = high + 20; f.x = Math.random() * wide; }
      if (f.x < -20) f.x = wide + 20; else if (f.x > wide + 20) f.x = -20;
      if (f.wait > 0) f.wait -= dt * 1000;
      else for (let i = 0; i < 3; i++) f.c[i] += (colour[i] - f.c[i]) * Math.min(1, dt * 5);
      const edge = Math.min(1, Math.max(0, f.y / 110), Math.max(0, (high - f.y) / 50));
      const words = beside ? Math.min(1, .3 + Math.max(0, f.x / wide - .35) * 3) : Math.min(1, .3 + Math.max(0, f.y / high - .5) * 3);
      g.save(); g.translate(f.x, f.y); g.rotate(f.turn); g.scale(f.scale, f.scale);
      g.globalAlpha = (.6 + f.near * .4) * edge * words;
      const ink = `rgb(${f.c.map(Math.round)})`;
      if (f.near > .3) { g.strokeStyle = ink; g.lineWidth = 1.5 / f.scale; g.stroke(petal); } else { g.fillStyle = ink; g.fill(petal); }
      g.restore();
    }
  }
  hero.addEventListener("pointermove", e => {
    if (e.pointerType === "touch") return;
    const r = hero.getBoundingClientRect(); mouse = { x: e.clientX - r.left, y: e.clientY - r.top };
  });
  hero.addEventListener("pointerleave", () => { mouse = null; });

  /* ---- the circle of themes: turns by itself, or with a finger, the mouse or the arrow keys ---- */
  const STEP = Math.PI * 2 / cards.length, SPEED = .2; // radians a second
  let angle = 0, push = 0, held = null, goal = null, front = -1;
  ring.classList.add("ring");
  ring.setAttribute("aria-label", ring.getAttribute("aria-label") + ". The arrow keys turn them");

  function place() {
    const w = cards[0].offsetWidth, far = Math.min(ring.clientWidth * .36, w * 1.95), eye = far * 3.2;
    let best = 0;
    cards.forEach((card, i) => {
      const a = angle + i * STEP, deep = 1 - Math.cos(a), k = eye / (eye + far * deep);
      card.style.transform = `translate3d(${Math.sin(a) * far * k - w / 2}px,${-deep * 22}px,0) scale(${k})`;
      card.style.zIndex = Math.round(100 - deep * 50);
      card.firstElementChild.style.opacity = 1 - deep * .36;
      if (Math.cos(a) > Math.cos(angle + best * STEP)) best = i;
    });
    if (best !== front) {
      front = best;
      const src = cards[best].firstElementChild.getAttribute("src");
      looks.style.setProperty("--glow", LOOKS.find(l => src.includes(l[0]))[1]);
    }
  }
  function turn(dt) {
    if (held) return;
    if (goal !== null) {
      angle += (goal - angle) * Math.min(1, dt * 7);
      if (Math.abs(goal - angle) < .002) { angle = goal; goal = null; }
    } else {
      push *= 1 - Math.min(1, dt * 2.2);
      if (Math.abs(push) < .01) push = 0;
      angle += (push - (moving ? SPEED : 0)) * dt;
    }
    place();
  }
  ring.addEventListener("pointerdown", e => {
    if (e.button) return;
    held = { x: e.clientX, t: e.timeStamp }; goal = null; push = 0;
    ring.setPointerCapture(e.pointerId); ring.classList.add("held");
  });
  ring.addEventListener("pointermove", e => {
    if (!held) return;
    const by = (e.clientX - held.x) / (cards[0].offsetWidth * 1.8), dt = Math.max(1, e.timeStamp - held.t) / 1000;
    angle += by; push = Math.max(-5, Math.min(5, push * .6 + by / dt * .4));
    held = { x: e.clientX, t: e.timeStamp }; place();
  });
  const letGo = e => {
    if (!held) return;
    if (e.timeStamp - held.t > 80 || calm.matches) push = 0;
    held = null; ring.classList.remove("held"); wake();
  };
  ring.addEventListener("pointerup", letGo); ring.addEventListener("pointercancel", letGo);
  ring.addEventListener("keydown", e => {
    const by = { ArrowRight: -1, ArrowLeft: 1 }[e.key];
    if (!by) return;
    e.preventDefault(); push = 0;
    goal = (Math.round((goal ?? angle) / STEP) + by) * STEP;
    if (calm.matches) { angle = goal; goal = null; place(); } else wake();
  });

  /* ---- one clock for everything; it rests when nothing moves or nothing is in sight ---- */
  let last = 0, running = false;
  function wake() { if (!running) { running = true; last = 0; requestAnimationFrame(tick); } }
  function tick(now) {
    const dt = last ? Math.min(.05, (now - last) / 1000) : 0; last = now;
    const top = moving && seen.get(hero), round = seen.get(ring) && (moving || push || goal !== null || held);
    if (top) { draw(dt); since += dt * 1000; if (since > EVERY && !busy) next(); }
    if (round) turn(dt);
    if (top || round) requestAnimationFrame(tick); else running = false;
  }
  const watch = new IntersectionObserver(list => { for (const e of list) seen.set(e.target, e.isIntersecting); wake(); });
  watch.observe(hero); watch.observe(ring);

  const buttons = [...document.querySelectorAll(".pause")];
  const say = () => buttons.forEach(b => { b.hidden = false; b.textContent = moving ? "Pause movement" : "Play movement"; });
  buttons.forEach(b => b.addEventListener("click", () => { moving = !moving; say(); wake(); }));
  calm.addEventListener("change", () => { moving = !calm.matches; say(); wake(); });

  new ResizeObserver(size).observe(hero);
  new ResizeObserver(place).observe(ring);
  say(); size(); place();
})();

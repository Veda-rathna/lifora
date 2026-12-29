// Everything that moves. Without this file the page shows the same pictures and words, standing still.
(() => {
  const LOOKS = [ // file name, colour of the light, colour of the petals and the button
    ["lines-dark-blue-gradient", [44, 79, 184], [141, 180, 255]],
    ["flat-dark-orange-plain", [150, 74, 18], [255, 164, 92]],
    ["glass-light-purple-gradient", [106, 69, 196], [183, 156, 255]],
    ["glass-dark-teal-gradient", [18, 128, 122], [95, 220, 203]],
    ["flat-light-pink-plain", [168, 42, 104], [244, 143, 184]],
    ["lines-dark-green-plain", [31, 122, 56], [132, 217, 147]],
  ];
  const STAY = 5500; // ms a theme stays on the computer
  const calm = matchMedia("(prefers-reduced-motion: reduce)");
  let moving = !calm.matches;
  const $ = s => document.querySelector(s), $$ = s => [...document.querySelectorAll(s)];
  const near = (from, to, dt, pace) => from + (to - from) * (1 - Math.exp(-pace * dt)); // the same pace at any number of frames

  const hero = $("#hero"), ring = $(".strip"), cards = [...ring.children], computer = $("#computer"), desk = $(".desk .screens");
  const seen = new Map([[hero, true], [desk, false]]);

  /* ---- one picture runs into the next, with a soft edge that grows from a point ---- */
  async function melt(box, img, x, y, ms) {
    try { await img.decode(); } catch { return false; } // no connection: keep what is there
    box.append(img);
    if (!calm.matches) {
      const soft = r => `radial-gradient(circle farthest-corner at ${x} ${y}, #000 calc(${r} - 30%), transparent ${r})`;
      img.style.maskImage = img.style.webkitMaskImage = soft("var(--r)");
      await img.animate([{ "--r": "0%", opacity: 0 }, { opacity: 1, offset: .35 }, { "--r": "130%", opacity: 1 }], { duration: ms, easing: "cubic-bezier(.45,0,.25,1)" }).finished;
      img.style.maskImage = img.style.webkitMaskImage = "";
    }
    if (img.parentNode === box) while (box.firstElementChild !== img) box.firstElementChild.remove();
    return true;
  }

  /* ---- the computer goes through the themes ---- */
  const first = desk.firstElementChild, windows = [first];
  let theme = 0, since = 0, busy = false;
  async function nextTheme() {
    busy = true;
    const to = (theme + 1) % LOOKS.length;
    if (!windows[to]) { const i = windows[to] = new Image(1600, 1000); i.src = `img/computer-look-${LOOKS[to][0]}.webp`; i.alt = first.alt; }
    const done = melt(desk, windows[to], "20%", "30%", 2600);
    theme = to; await done;
    since = 0; busy = false;
  }

  /* ---- the light behind the page and the petals take the colour of the part in the middle of the screen ---- */
  const parts = $$("[data-light]"), blobs = $$(".aura i"), petal = new Path2D("M0 5C-3.4 2-3-2 0-5C3-2 3.4 2 0 5Z");
  const canvas = $(".petals"), g = canvas.getContext("2d");
  let light = [...LOOKS[0][1]], ink = [...LOOKS[0][2]], front = 0, goalLight = light, goalInk = ink;
  function choose() {
    const mid = innerHeight * .55, part = parts.find(p => { const r = p.getBoundingClientRect(); return r.top <= mid && r.bottom > mid; });
    const look = !part ? (parts[0].getBoundingClientRect().top > mid ? front : -1) : part.dataset.light === "theme" ? theme : -1;
    if (look >= 0) { goalLight = LOOKS[look][1]; goalInk = LOOKS[look][2]; }
    else {
      const hex = (part || parts.at(-1)).dataset.light;
      goalLight = [0, 2, 4].map(i => parseInt(hex.slice(i, i + 2), 16)); goalInk = goalLight.map(v => Math.round(v + (255 - v) * .5));
    }
  }
  let painted = "";
  function shine(dt, now) {
    let left = 0;
    for (let i = 0; i < 3; i++) { light[i] = near(light[i], goalLight[i], dt, 1.7); ink[i] = near(ink[i], goalInk[i], dt, 1.7); left += Math.abs(light[i] - goalLight[i]); }
    const paint = `rgb(${light.map(Math.round)})`;
    if (paint !== painted) for (const b of blobs) b.style.setProperty("--c", paint);
    painted = paint;
    const big = Math.max(innerWidth, innerHeight) * 1.2 / 320, s = scrollY / innerHeight, t = now / 9000;
    blobs[0].style.transform = `translate(${Math.sin(s * .8 + t) * 24 + 8}vw,${30 + Math.cos(s * .6 + t) * 14}vh) scale(${big})`;
    blobs[1].style.transform = `translate(${Math.cos(s * .5 + t * .8) * -38}vw,${-26 + Math.sin(s * .7) * 18}vh) scale(${big * .7})`;
    return left > 2;
  }

  let petals = [], wide = 0, high = 0, lastY = scrollY, mouse = null;
  function size() {
    const w = canvas.clientWidth, h = canvas.clientHeight, dpr = Math.min(devicePixelRatio || 1, 1.5);
    if (w === wide && h === high) return;
    canvas.width = w * dpr; canvas.height = h * dpr; g.setTransform(dpr, 0, 0, dpr, 0, 0);
    if (Math.abs(w - wide) > 40 || !petals.length) petals = Array.from({ length: Math.min(34, Math.round(w * h / 34000) + 7) }, () => {
      const close = Math.random() ** 2;
      return { x: Math.random() * w, y: Math.random() * h, close, scale: .8 + close * 2.6, turn: Math.random() * 6.3, spin: (Math.random() - .5) * .5, up: 5 + close * 14, sway: Math.random() * 6.3, vx: 0, vy: 0 };
    });
    wide = w; high = h; draw(0);
  }
  function draw(dt) {
    const by = scrollY - lastY; lastY = scrollY;
    g.clearRect(0, 0, wide, high);
    const paint = `rgb(${ink.map(Math.round)})`;
    for (const f of petals) {
      f.sway += dt * .5; f.turn += f.spin * dt + by * .0006 * (1 + f.close);
      if (mouse) {
        const dx = f.x - mouse.x, dy = f.y - mouse.y, d = Math.hypot(dx, dy) || 1;
        if (d < 150) { const push = (150 - d) * 1.8 * dt; f.vx += dx / d * push; f.vy += dy / d * push; }
      }
      const slow = Math.exp(-1.4 * dt); f.vx *= slow; f.vy *= slow;
      f.x += (Math.sin(f.sway) * 8 + f.vx) * dt; f.y += (f.vy - f.up) * dt - by * (.08 + f.close * .4); // near ones pass faster than far ones
      const H = high + 60, W = wide + 60; f.y = ((f.y + 30) % H + H) % H - 30; f.x = ((f.x + 30) % W + W) % W - 30;
      const edge = Math.min(1, (f.y + 30) / 120, (high + 30 - f.y) / 120);
      g.save(); g.translate(f.x, f.y); g.rotate(f.turn); g.scale(f.scale, f.scale); g.globalAlpha = Math.max(0, edge) * (.24 + f.close * .26);
      if (f.close > .3) { g.strokeStyle = paint; g.lineWidth = 1.4 / f.scale; g.stroke(petal); } else { g.fillStyle = paint; g.fill(petal); }
      g.restore();
    }
  }
  addEventListener("pointermove", e => { mouse = e.pointerType === "touch" ? null : { x: e.clientX, y: e.clientY }; }, { passive: true });
  document.documentElement.addEventListener("pointerleave", () => { mouse = null; });

  /* ---- the circle of themes: turns by itself, or with a finger, the mouse or the arrow keys ---- */
  const STEP = Math.PI * 2 / cards.length, SPEED = .17; // radians a second
  let angle = 0, push = 0, pace = moving ? SPEED : 0, held = null, goal = null;
  ring.classList.add("ring");
  ring.setAttribute("aria-label", ring.getAttribute("aria-label") + ". The arrow keys turn them");
  const lookOf = cards.map(c => LOOKS.findIndex(l => c.firstElementChild.getAttribute("src").includes(l[0])));
  function place() {
    const w = cards[0].offsetWidth, far = Math.min(ring.clientWidth * .4, w * 2.1), eye = far * 3.2;
    let best = 0;
    cards.forEach((card, i) => {
      const a = angle + i * STEP, deep = 1 - Math.cos(a), k = eye / (eye + far * deep);
      card.style.transform = `translate3d(${Math.sin(a) * far * k - w / 2}px,${-deep * 18}px,0) scale(${k})`;
      card.style.zIndex = Math.round(100 - deep * 50);
      card.firstElementChild.style.opacity = 1 - deep * .38;
      if (Math.cos(a) > Math.cos(angle + best * STEP)) best = i;
    });
    if (lookOf[best] !== front || !place.done) { place.done = true; front = lookOf[best]; document.documentElement.style.setProperty("--accent", `rgb(${LOOKS[front][2]})`); }
  }
  function turn(dt) {
    pace = near(pace, moving && !held && goal === null ? SPEED : 0, dt, 1.6); if (pace < .003 && !(moving && !held && goal === null)) pace = 0; // starts and stops softly
    if (held) return;
    if (goal !== null) { angle = near(angle, goal, dt, 5); if (Math.abs(goal - angle) < .002) { angle = goal; goal = null; } }
    push *= Math.exp(-1.9 * dt); if (Math.abs(push) < .005) push = 0;
    angle += (push - pace) * dt;
    place();
  }
  ring.addEventListener("pointerdown", e => {
    if (e.button) return;
    held = { x: e.clientX, t: e.timeStamp }; goal = null; push = 0; pace = 0;
    ring.setPointerCapture(e.pointerId); ring.classList.add("held"); wake();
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
    e.preventDefault(); push = 0; pace = 0;
    goal = (Math.round((goal ?? angle) / STEP) + by) * STEP;
    if (calm.matches) { angle = goal; goal = null; place(); } else wake();
  });

  /* ---- each part moves with the page: --p and --i in the style sheet ---- */
  // where a part lies is measured without its own movement, so it never pulls at itself
  const flows = $$(".flow").map(el => ({ el, top: 0, tall: 0, p: -1, i: -1 }));
  function measure() {
    for (const f of flows) { let y = 0, n = f.el; f.tall = n.offsetHeight; while (n) { y += n.offsetTop; n = n.offsetParent; } f.top = y; }
    stir();
  }
  const button = $(".hero .button");
  function flow(dt) {
    const h = innerHeight; let more = false;
    document.documentElement.classList.toggle("at-start", button.getBoundingClientRect().bottom > 60);
    for (const f of flows) {
      const top = f.top - scrollY;
      let p = Math.max(0, Math.min(1, (h - top) / (h + f.tall))), i = Math.max(0, Math.min(1, (h - top) / (h * .32)));
      i = i * i * (3 - 2 * i);
      if (calm.matches) { p = .5; i = 1; }
      f.p = f.p < 0 || calm.matches ? p : near(f.p, p, dt, 9); f.i = f.i < 0 || calm.matches ? i : near(f.i, i, dt, 9); // a little behind, like something that floats
      if (Math.abs(p - f.p) > .0005 || Math.abs(i - f.i) > .002) more = true; else { f.p = p; f.i = i; }
      const set = f.p.toFixed(4) + f.i.toFixed(3);
      if (set !== f.set) { f.set = set; f.el.style.setProperty("--p", f.p.toFixed(4)); f.el.style.setProperty("--i", f.i.toFixed(3)); }
    }
    return more;
  }

  /* ---- smooth scrolling: the wheel and the links glide (lenis.js); a finger glides by itself ---- */
  let glide = null;
  function smooth() {
    if (glide) { glide.destroy(); glide = null; }
    if (window.Lenis && !calm.matches) glide = new Lenis({ autoRaf: true, lerp: .07 });
  }
  smooth();
  document.addEventListener("click", e => {
    const link = e.target.closest('a[href^="#"]'), to = link && document.getElementById(link.hash.slice(1));
    if (!to || !glide || e.ctrlKey || e.metaKey || e.shiftKey || e.button) return;
    e.preventDefault();
    const y = to.getBoundingClientRect().top + scrollY, far = Math.abs(y - scrollY) / innerHeight;
    glide.scrollTo(y, { duration: Math.min(2.4, 1.1 + far * .1), easing: t => t < .5 ? 4 * t ** 3 : 1 - (2 - 2 * t) ** 3 / 2 });
    history.pushState(null, "", link.hash);
    to.tabIndex = -1; to.focus({ preventScroll: true }); // the keyboard goes on from there
  });

  /* ---- the things you forget: the phone shows the page whose name was pressed ---- */
  const inside = $(".more .screens"), names = $$(".picks details");
  let latest = 0;
  for (const d of names) d.addEventListener("toggle", async () => {
    if (!d.open) return;
    const now = ++latest, img = new Image(620, 1325);
    for (const o of names) if (o !== d) o.open = false; // older browsers do not close the others themselves
    if (inside.lastElementChild.getAttribute("src") === `img/${d.dataset.img}.webp`) return;
    img.src = `img/${d.dataset.img}.webp`; img.alt = `${d.firstElementChild.textContent} on a phone`;
    await img.decode().catch(() => {});
    if (now === latest) melt(inside, img, "50%", "100%", 1300);
  });

  /* ---- one clock for everything; it rests when nothing moves ---- */
  let last = 0, running = false, scrolled = true;
  function wake() { if (!running) { running = true; last = 0; requestAnimationFrame(tick); } }
  function stir() { scrolled = true; wake(); }
  function tick(now) {
    const dt = last ? Math.min(.05, (now - last) / 1000) : 0; last = now;
    const round = seen.get(hero) && (moving || push || pace > .001 || goal !== null || held);
    if (round) turn(dt);
    if (moving && seen.get(desk)) { since += dt * 1000; if (since > STAY && !busy) nextTheme(); }
    choose();
    const shining = shine(dt, moving ? now : 0);
    if (moving || scrolled) draw(moving ? dt : 0);
    if (scrolled) scrolled = flow(dt);
    if (moving || round || scrolled || shining) requestAnimationFrame(tick); else running = false;
  }
  const watch = new IntersectionObserver(list => { for (const e of list) seen.set(e.target, e.isIntersecting); wake(); });
  watch.observe(hero); watch.observe(desk);
  addEventListener("scroll", stir, { passive: true });

  const buttons = $$(".pause");
  const icon = on => `<svg viewBox="0 0 16 16" aria-hidden="true"><path d="${on ? "M3 2h3.5v12H3zM9.5 2H13v12H9.5z" : "M3.5 1.5v13L14 8z"}"/></svg>`;
  const say = () => buttons.forEach(b => { b.hidden = false; b.innerHTML = icon(moving); b.setAttribute("aria-label", b.title = moving ? "Pause movement" : "Play movement"); });
  buttons.forEach(b => b.addEventListener("click", () => { moving = !moving; say(); wake(); }));
  calm.addEventListener("change", () => { moving = !calm.matches; smooth(); say(); stir(); });

  new ResizeObserver(size).observe(canvas);
  new ResizeObserver(place).observe(ring);
  new ResizeObserver(measure).observe(document.body);
  say(); size(); place(); measure();
})();

// Puts the screens drawn by the two ReadmeShots (phone and computer) into phone, tablet and window frames and writes the README pictures.
//   node tools/readme-images/compose.cjs        (needs Playwright with Chromium, see docs/BUILD.md); with names after it, only those pictures
const fs = require('fs'), path = require('path')
const { chromium } = require('playwright')

const root = path.resolve(__dirname, '../..')
const shots = path.join(root, 'app/build/outputs/roborazzi/readme')
const deskShots = path.join(root, 'desktop/build/shots')
const out = path.join(root, 'docs/screenshots')
const data = (file, type) => `data:${type};base64,${fs.readFileSync(file).toString('base64')}`
const font = data(path.join(root, 'app/src/main/res/font/inter.ttf'), 'font/ttf')
const icon = data(path.join(out, 'icon.png'), 'image/png')

/** Pictures: glow colour, then screens from left to right. `down` moves a phone lower. */
const panels = {
  plan: { glow: '#3b5bdb', phones: ['home', 'tasks', 'calendar-3-days', 'calendar-month'] },
  money: { glow: '#1f9d63', phones: ['expenses', 'bills', 'budgets', 'net-worth'] },
  habits: { glow: '#7c4dff', phones: ['habits', 'focus', 'goals', 'insights'] },
  'lock-repeat-donuts': { glow: '#4a55c9', phones: ['lock', 'repeating', 'expenses'] },
  assets: { glow: '#d9822b', phones: ['asset', 'renewals', 'add-menu'] },
  'first-start': { glow: '#4a55c9', phones: ['../galaxy_360/first_features', '../galaxy_360/first_money', '../galaxy_360/first_look', '../galaxy_360/first_ready'] }, // DriveShots.firstLook
  'new-in-3.14': { glow: '#2f8f6b', phones: ['../galaxy_360/first_look', '../donuts/usual-choosing', '../galaxy_360/news_one'] }, // the release pages; DriveShots, DonutShots, NewsShots
}

/** Home side by side in these looks, from left to right. */
const LOOKS = ['glass-dark-teal-gradient', 'flat-light-pink-plain', 'lines-dark-green-plain', 'glass-light-purple-gradient', 'flat-dark-orange-plain', 'lines-dark-blue-gradient']

// the status bar carries on the colours of the first line of pixels under it
const statusBar = img => `<div class="status" style="background:url(${img}) 0 0 / 100% 30000%"><span>10:40</span><svg viewBox="0 0 62 18" width="62" height="18" fill="#fff">
  <path d="M2 16 18 16 18 1Z"/><rect x="28" y="2" width="28" height="13" rx="4" fill="none" stroke="#fff" stroke-width="2"/><rect x="31" y="5" width="18" height="7" rx="1.5"/><rect x="58" y="6" width="3" height="5" rx="1"/></svg></div>`
const phone = (name, w, down = 0) => {
  const img = data(path.join(shots, name + '.png'), 'image/png')
  return `<div class="phone" style="--w:${w}px;margin-top:${down}px"><div class="glass">${statusBar(img)}<img src="${img}"></div></div>`
}
const tablet = (name, w) => `<div class="tablet" style="--w:${w}px"><img src="${data(path.join(shots, name + '.png'), 'image/png')}"></div>`

const desk = (name, w) => `<div class="desk" style="width:${w}px"><img src="${data(path.join(deskShots, 'readme-' + name + '.png'), 'image/png')}"></div>`

const css = `
@font-face { font-family: Inter; src: url(${font}); font-weight: 100 900 }
* { box-sizing: border-box; margin: 0 }
body { background: transparent; font-family: Inter; color: #f4f4f6; width: 1800px }
.panel { position: relative; width: 1800px; border-radius: 44px; overflow: hidden; display: flex; align-items: flex-start; justify-content: center;
  background: radial-gradient(1100px 760px at 50% 108%, color-mix(in srgb, var(--glow) 46%, transparent), transparent 72%),
    radial-gradient(900px 520px at 12% -12%, color-mix(in srgb, var(--glow) 24%, transparent), transparent 70%), #101014 }
.phone { --b: calc(var(--w) * .026); width: var(--w); flex: none; padding: var(--b); border-radius: calc(var(--w) * .145);
  background: linear-gradient(145deg, #5b5b64, #26262b 28%, #1b1b1f 70%, #45454d); box-shadow: 0 40px 70px -18px #000c, 0 0 0 1px #0008 }
.glass { border-radius: calc(var(--w) * .12); overflow: hidden; background: #1c1d26; position: relative }
.glass img { width: 100%; display: block }
.status { height: calc(var(--w) * .088); display: flex; align-items: center; justify-content: space-between; padding: calc(var(--w) * .012) calc(var(--w) * .075) 0; font-weight: 600; font-size: calc(var(--w) * .038) }
.status svg { width: calc(var(--w) * .125); height: auto }
.tablet { width: var(--w); flex: none; padding: 15px; border-radius: 42px; background: linear-gradient(145deg, #5b5b64, #26262b 28%, #1b1b1f 70%, #45454d); box-shadow: 0 40px 70px -18px #000c, 0 0 0 1px #0008 }
.tablet img { width: 100%; display: block; border-radius: 28px }
.desk { flex: none; border-radius: 14px; overflow: hidden; box-shadow: 0 40px 70px -18px #000c, 0 0 0 1px #ffffff2e }
.desk img { width: 100%; display: block }
.hero { height: 900px; justify-content: flex-start }
.talk { gap: 40px; padding: 70px 0 80px }
.talk > div:first-child { width: 700px; align-self: center }
.side { position: absolute; left: 90px; top: 0; height: 100%; display: flex; flex-direction: column; justify-content: center }
h2 { font-size: 84px; font-weight: 700; letter-spacing: -.04em; line-height: 1.05 }
.small h2 { font-size: 76px }
.talk p, .side p { font-size: 35px; line-height: 1.4; color: #c3c3cc; margin-top: 30px; letter-spacing: -.01em }
.words { width: 560px; padding: 0 0 0 90px; align-self: center }
.words img { width: 132px; display: block; margin-bottom: 40px }
h1 { font-size: 124px; font-weight: 700; letter-spacing: -.045em; line-height: 1 }
.words p { font-size: 35px; line-height: 1.35; color: #c3c3cc; margin-top: 30px; letter-spacing: -.01em }
`
const page = body => `<!doctype html><meta charset="utf-8"><style>${css}</style>${body}`

async function main() {
  const look = name => { // Home in one look: LIFORA_LOOK=<name> with ReadmeShots
    const img = data(path.join(shots, '../looks', name, 'home.png'), 'image/png')
    return `<div style="width:270px;flex:none;border-radius:34px;overflow:hidden;box-shadow:0 40px 70px -18px #000c, 0 0 0 1px #ffffff2e"><img style="width:100%;display:block" src="${img}"></div>`
  }
  /** A few words at the left, screens at the right. */
  const talk = (glow, title, text, names) => `<div class="panel talk" style="--glow:${glow}"><div><h2>${title}</h2><p>${text}</p></div>${names.map((n, i) => phone(n, 384, i % 2 ? 44 : 0)).join('')}</div>`
  const float = (name, w, left, top) => `<img src="${data(path.join(deskShots, name + '.png'), 'image/png')}" style="position:absolute;width:${w}px;left:${left}px;top:${top}px;filter:drop-shadow(0 18px 30px #000c)">`
  const html = process.argv[2] ? {} : {
    timer: `<div class="panel" style="--glow:#7c4dff;height:860px">
      <div style="position:absolute;left:70px;top:80px">${desk('calendar', 1090)}</div>${float('focus-window', 470, 820, 560)}<div style="position:absolute;left:1380px;top:60px">${phone('timer-away', 350)}</div></div>`,
    colours: talk('#12a594', 'Any colour<br>you like', 'Pick a ready one, or make<br>your own on the colour wheel.', ['colours', 'colour-wheel']),
    'google-calendar-readme': talk('#3b6fdb', 'In Google<br>Calendar too', 'In a calendar of its own.<br>One button takes it all out.', ['../galaxy_360/google_calendar_off', '../galaxy_360/google_calendar_on']),
    'looks-readme': `<div class="panel" style="--glow:#6b5bdb;gap:22px;padding:64px 0 70px">${LOOKS.map(look).join('')}</div>`,
    'ai-assistants-readme': `<div class="panel" style="--glow:#b0603f;height:900px"><div class="side"><h2>Your AI<br>assistant,<br>your rules</h2><p>It plans in Lifora.<br>You choose what it sees,<br>and can undo its changes.</p></div>
      <div class="desk" style="position:absolute;left:660px;top:90px;width:1090px"><img src="${data(path.join(deskShots, 'assistants.png'), 'image/png')}"></div></div>`,
    shortcuts: `<div class="panel" style="--glow:#2f7d95;height:860px"><div class="side small"><h2>Every shortcut<br>at a glance</h2><p>In groups, side by side.</p></div>
      <div class="desk" style="position:absolute;left:720px;top:90px;width:1030px"><img src="${data(path.join(deskShots, 'shortcuts-1240.png'), 'image/png')}"></div></div>`,
    update: `<div class="panel" style="--glow:#2f8f6b;height:860px"><div class="side small"><h2>A new version<br>in one press</h2><p>Lifora downloads it, checks it<br>and installs it.</p></div>
      <div class="desk" style="position:absolute;left:890px;top:130px;width:850px"><img src="${data(path.join(deskShots, 'update-windows.png'), 'image/png')}"></div><div style="position:absolute;left:760px;top:60px">${phone('../galaxy_360/update_home', 335)}</div></div>`,
    hero: `<div class="panel hero" style="--glow:#4a55c9"><div class="words"><img src="${icon}"><h1>Lifora</h1><p>Tasks, bills, habits,<br>money and reminders<br>in one place.</p></div>
      <div style="position:absolute;left:570px;top:110px">${desk('home', 1090)}</div><div style="position:absolute;left:1440px;top:222px">${phone('money', 290)}</div></div>`,
    computer: `<div class="panel" style="--glow:#2f7d95;gap:36px;padding:70px 0 80px">${desk('calendar', 846)}${desk('money', 846)}</div>`,
    tablet: `<div class="panel" style="--glow:#3b5bdb;gap:40px;padding:70px 0 80px">${tablet('tablet-calendar', 830)}${tablet('tablet-money', 830)}</div>`,
  }
  const only = process.argv.slice(2)
  for (const [name, p] of Object.entries(panels)) {
    if (only.length ? !only.includes(name) : name.startsWith('new-in-')) continue // a release's picture only by its name
    const w = p.phones.length === 4 ? 384 : 400
    html[name] = `<div class="panel" style="--glow:${p.glow};gap:${p.phones.length === 4 ? 40 : 90}px;padding:70px 0 80px">${p.phones.map((s, i) => phone(s, w, i % 2 ? 44 : 0)).join('')}</div>`
  }
  // the release pages of 3.16
  if (only.includes('new-in-3.16')) html['new-in-3.16'] = talk('#1f9d63', 'Simpler,<br>tidier', 'Fewer pages to search,<br>only the ones you use,<br>and any currency.', ['money', 'renewals'])
  if (only.includes('new-in-3.17')) html['new-in-3.17'] = talk('#3b6fdb', 'The same on<br>every phone', 'Smaller phones show every<br>page as it is meant to look.<br>And a ticked step of a goal<br>can be taken back.', ['tasks', 'goals'])
  // DriveShots draws these
  if (only.includes('new-in-3.18')) html['new-in-3.18'] = talk('#7c4dff', 'Start with<br>what you need', 'Choose your features one page<br>at a time, then your theme<br>and colour.', ['../galaxy_360/first_features', '../galaxy_360/first_look'])
  if (only.includes('new-in-3.19')) html['new-in-3.19'] = talk('#5a5a66', 'Only you<br>and the timer', 'Leave the running timer alone,<br>and the time, your task and<br>what is left stay on the screen.', ['focus-running', 'focus-alone'])
  if (only.includes('new-in-3.20')) html['new-in-3.20'] = talk('#7c4dff', 'One day,<br>and every day', 'A bucket list for what you<br>dream of, and habits that<br>follow each other.', ['bucket', 'habits'])
  if (only.includes('new-in-3.21')) html['new-in-3.21'] = talk('#c2559c', 'See how far<br>you have come', 'Numbers and a weekly<br>score for each goal.', ['goals', 'goal-score'])
  if (only.includes('new-in-3.22')) html['new-in-3.22'] = talk('#4a7bd0', 'Your people,<br>in both apps', 'Connect Social Link, and<br>birthdays show in Lifora.<br>You choose what is shared.', ['social-home', 'social-settings'])
  if (only.includes('new-in-3.23')) html['new-in-3.23'] = talk('#4a7bd0', 'See it first<br>with sample data', 'What Social Link brings<br>to Lifora, before you<br>connect anything.', ['social-sample', 'social-sample-event'])
  const browser = await chromium.launch()
  const tab = await browser.newPage({ viewport: { width: 1800, height: 1100 } })
  for (const [name, body] of Object.entries(html)) {
    await tab.setContent(page(body))
    await tab.evaluate(() => Promise.all([document.fonts.ready, ...[...document.images].map(i => i.decode())]))
    const png = await tab.locator('.panel').screenshot({ omitBackground: true })
    const webp = await tab.evaluate(async src => { // a fifth of the size of the PNG
      const img = new Image(); img.src = src; await img.decode()
      const c = Object.assign(document.createElement('canvas'), { width: img.width, height: img.height })
      c.getContext('2d').drawImage(img, 0, 0)
      return c.toDataURL('image/webp', 0.93)
    }, 'data:image/png;base64,' + png.toString('base64'))
    fs.writeFileSync(path.join(out, name + '.webp'), Buffer.from(webp.split(',')[1], 'base64'))
  }
  await browser.close()
}
main().catch(e => { console.error(e); process.exit(1) })

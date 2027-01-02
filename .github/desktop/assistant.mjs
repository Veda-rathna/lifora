// Connects to the built program as an AI assistant does: starts Lifora with a key that is known here, then "Lifora --assistant=<key>", and talks to it over its
// input and output. Uses a data folder of its own; on a Mac, where the folder cannot be chosen, the one that is there is put aside for the time.
import { spawn, spawnSync } from 'node:child_process'
import { createHash, randomBytes } from 'node:crypto'
import { existsSync, mkdirSync, mkdtempSync, renameSync, rmSync, writeFileSync } from 'node:fs'
import { homedir, tmpdir } from 'node:os'
import { join } from 'node:path'
import { createInterface } from 'node:readline'

const exe = process.argv[2]
const mac = process.platform === 'darwin', windows = process.platform === 'win32'
const box = mkdtempSync(join(tmpdir(), 'lifora-assistant-'))
const data = mac ? join(homedir(), 'Library/Application Support/Lifora') : join(box, windows ? 'LiforaData' : 'lifora')
const env = { ...process.env, LOCALAPPDATA: windows ? box : process.env.LOCALAPPDATA, XDG_DATA_HOME: box }
const aside = data + '.aside'
if (existsSync(data)) renameSync(data, aside)
const key = randomBytes(32).toString('base64url')
mkdirSync(join(data, 'settings'), { recursive: true })
const settings = (name, o) => writeFileSync(join(data, 'settings', name + '.json'), JSON.stringify(o))
settings('lifora.session', { v: 2, user: JSON.stringify({ id: 'test', email: '', name: '' }) })
settings('lifora.ui', { 'assist.on': '1', 'assist.link.claude': `${createHash('sha256').update(key).digest('hex')} ${Date.now()}` })

let failed = 0
const check = (what, ok, more = '') => { console.log(`${ok ? 'ok    ' : 'FAILED'}  ${what}${ok ? '' : ' ' + more}`); if (!ok) failed++ }
const wait = ms => new Promise(r => setTimeout(r, ms))

function assistant() {
  const p = spawn(exe, [`--assistant=${key}`], { env, stdio: ['pipe', 'pipe', 'pipe'], windowsHide: true })
  const open = new Map(); let id = 0, noise = '', errors = ''
  p.on('error', e => { errors += e })
  p.stderr.on('data', d => { errors += d })
  createInterface({ input: p.stdout }).on('line', l => { try { const m = JSON.parse(l); open.get(m.id)?.(m) } catch { noise += l + '\n' } })
  const ended = new Promise(r => p.on('exit', r))
  return {
    ask: (method, params) => new Promise(r => {
      const n = ++id, end = setTimeout(() => r({ late: true }), 40_000)
      open.set(n, m => { clearTimeout(end); r(m) })
      p.stdin.write(JSON.stringify({ jsonrpc: '2.0', id: n, method, params }) + '\n')
    }),
    tell: method => p.stdin.write(JSON.stringify({ jsonrpc: '2.0', method }) + '\n'),
    call(name, args = {}) { return this.ask('tools/call', { name, arguments: args }).then(m => m.result ? { bad: m.result.isError, text: m.result.content[0].text } : { bad: true, text: JSON.stringify(m) }) },
    async end() { p.stdin.end(); const t = Date.now(); const done = await Promise.race([ended.then(() => true), wait(15_000).then(() => false)]); if (!done) p.kill(); return { done, ms: Date.now() - t } },
    noise: () => noise, errors: () => errors,
  }
}

let a = assistant(), start = Date.now()
const hello = await a.ask('initialize', { protocolVersion: '2025-06-18', capabilities: {}, clientInfo: { name: 'test', version: '1' } })
check(`answers (${Date.now() - start} ms after its start)`, hello.result?.serverInfo?.name === 'lifora', JSON.stringify(hello) + a.errors())
a.tell('notifications/initialized')
check('says what it can do', (await a.ask('tools/list')).result?.tools?.length > 10)
check('and that Lifora is closed', (await a.call('get_overview')).text.includes('not open'))

const app = spawn(exe, ['--quiet'], { env, stdio: 'ignore', detached: !windows })
app.on('error', e => check('Lifora starts', false, e))
for (let n = 0; n < 90 && !existsSync(join(data, 'assistant.door')); n++) await wait(1000)
check('Lifora listens', existsSync(join(data, 'assistant.door')))
const added = await a.call('add_tasks', { tasks: [{ title: 'Wasser für die Blumen \u{1F33B} தண்ணீர்', due_date: '2027-01-02' }] })
check('a task is added', !added.bad, added.text)
const listed = await a.call('list_tasks', { search: 'தண்ணீர்' })
check('and found, with every letter as it was', !listed.bad && listed.text.includes('Wasser für die Blumen \u{1F33B} தண்ணீர்'), listed.text)
const renewals = await a.call('list_renewals')
check('renewals and costs stay closed', renewals.bad && renewals.text.includes('not allowed'), renewals.text)
check('nothing else is written between the answers', a.noise() === '', a.noise())
const end = await a.end()
check(`it ends with the assistant (${end.ms} ms)`, end.done)

spawnSync(exe, ['--quit'], { env, timeout: 30_000 })
for (let n = 0; n < 15 && existsSync(join(data, 'assistant.door')); n++) await wait(500)
check('closed again, nothing listens', !existsSync(join(data, 'assistant.door')))
await wait(1500)
try { rmSync(mac ? data : box, { recursive: true, force: true }) } catch { /* Windows may still hold a file */ }
if (existsSync(aside)) renameSync(aside, data)
process.exit(failed ? 1 : 0)

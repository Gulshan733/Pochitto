import { useCallback, useEffect, useRef, useState, type FormEvent } from 'react'
import { Code2, Grid2x2, Home, Link2, Radio } from 'lucide-react'
import { applyTheme, call, panelOf, Unauthorized, type AppItem, type Button, type Page, type State } from './api'
import { appRef, Key } from './Key'
import Picker from './Picker'
import SidePanel from './SidePanel'
import { useKeySize } from './useKeySize'

/** Provided by the Android app. It lets one pairing work over both USB and Wi-Fi. */
declare global {
  interface Window { DeckNative?: { getToken(server: string): string; setToken(server: string, token: string): void; lost(): void; settings(): void; tick?(): void } }
}

const load = (k: string) => { try { return localStorage.getItem(k) ?? '' } catch { return '' } }
const buzz = (ms: number) => { if (window.DeckNative?.tick) window.DeckNative.tick(); else navigator.vibrate?.(ms) }
/** An icon for a page tab; pages of your own show their first letter. */
function tabIcon(p: Page) {
  const Icon = p.kind === 'apps' ? Grid2x2 : /cod|dev/i.test(p.name) ? Code2 : /stream|live/i.test(p.name) ? Radio : /general|home/i.test(p.name) ? Home : undefined
  return Icon ? <Icon size={19} strokeWidth={2} /> : <b>{p.name.slice(0, 1).toUpperCase()}</b>
}
const store = (k: string, v: string) => { try { localStorage.setItem(k, v) } catch { /* private mode */ } }

export default function Deck() {
  const [server, setServer] = useState('')
  const [token, setToken] = useState<string>()

  useEffect(() => {
    let timer = 0
    const hello = () => call<{ id: string }>('/api/hello', {}).then(r => {
      setServer(r.id)
      setToken(window.DeckNative ? window.DeckNative.getToken(r.id) : load('token'))
    }).catch(() => { window.DeckNative?.lost(); timer = window.setTimeout(hello, 3000) })
    hello()
    return () => clearTimeout(timer)
  }, [])

  const save = (t: string) => {
    if (window.DeckNative) window.DeckNative.setToken(server, t); else store('token', t)
    setToken(t)
  }
  if (token === undefined) return <div className="center">Connecting…</div>
  return token ? <Board token={token} onUnpaired={() => save('')} /> : <Pair onPaired={save} />
}

function Board({ token, onUnpaired }: { token: string; onUnpaired: () => void }) {
  const [state, setState] = useState<State>()
  const [pageId, setPageId] = useState('')
  const [online, setOnline] = useState(true)
  const [fired, setFired] = useState<{ id: string; ok: boolean; n: number }>()
  const [message, setMessage] = useState('')
  const [picking, setPicking] = useState('')
  const [idle, setIdle] = useState(false)
  const [shift, setShift] = useState(0)
  const idleTimer = useRef(0)
  const clearTimer = useRef(0)
  const hold = useRef(0)
  const held = useRef(false)
  const headers = { 'X-Token': token }

  const page = state?.config.pages.find(p => p.id === pageId) ?? state?.config.pages[0]
  const [portrait, setPortrait] = useState(window.innerHeight > window.innerWidth)
  useEffect(() => {
    const turned = () => setPortrait(window.innerHeight > window.innerWidth)
    window.addEventListener('resize', turned)
    return () => window.removeEventListener('resize', turned)
  }, [])
  const cols = portrait ? Math.min(3, page?.columns ?? 3) : page?.columns ?? 5
  const rows = portrait ? Math.max(4, Math.ceil((page?.buttons.length ?? 12) / cols)) : page?.rows ?? 3
  const [area, size] = useKeySize(cols, Math.min(rows, portrait ? 5 : rows), 10)

  const refresh = useCallback(async () => {
    try {
      const next = await call<State>('/api/state', { 'X-Token': token })
      applyTheme(next); setState(next); setOnline(true)
    } catch (e) {
      if (e instanceof Unauthorized) onUnpaired(); else setOnline(false)
    }
  }, [token])

  useEffect(() => {
    refresh()
    let failures = 0
    let events: EventSource
    const listen = () => {
      events = new EventSource('/api/events?token=' + encodeURIComponent(token))
      events.onmessage = () => { failures = 0; refresh() }
      events.onerror = () => setOnline(false)
    }
    listen()
    const retry = window.setInterval(() => {
      if (events.readyState === 1) { failures = 0; return }
      if (events.readyState === 2) listen()
      refresh()
      // Cable pulled or Wi-Fi changed: let the app find the other route.
      if (++failures === 3) { failures = 0; window.DeckNative?.lost() }
    }, 3000)
    return () => { events.close(); clearInterval(retry) }
  }, [token, refresh])

  // Dim after two idle minutes and nudge the layout each minute, to protect OLED screens.
  const wake = useCallback(() => {
    setIdle(false); clearTimeout(idleTimer.current)
    idleTimer.current = window.setTimeout(() => setIdle(true), 120_000)
  }, [])
  useEffect(() => {
    wake()
    const t = window.setInterval(() => setShift(s => (s + 1) % 4), 60_000)
    return () => clearInterval(t)
  }, [wake])

  if (!state || !page) return <div className="center">{online ? 'Connecting…' : 'Cannot reach your computer. Retrying…'}</div>

  function say(text: string) {
    setMessage(text); window.setTimeout(() => setMessage(''), 3000)
  }
  function fire(id: string, ok: boolean) {
    clearTimeout(clearTimer.current)
    setFired(f => ({ id, ok, n: (f?.n ?? 0) + 1 }))
    clearTimer.current = window.setTimeout(() => setFired(undefined), 700)
  }

  async function press(button: Button) {
    if (held.current) { held.current = false; return }
    if (button.empty) { if (page!.kind === 'apps') setPicking(button.id); else say('Set this button up in the editor on your PC'); return }
    fire(button.id, true)
    if (button.goTo) { window.setTimeout(() => setPageId(button.goTo!), 180); return }
    try {
      await call('/api/press', headers, { id: button.id })
      setOnline(true)
    } catch (e) {
      fire(button.id, false); say(e instanceof Error ? e.message : 'Failed')
    }
  }
  // Holding a tile on an Apps page changes its app.
  function down(button: Button) {
    held.current = false
    buzz(30)
    if (page!.kind === 'apps' && !button.empty) hold.current = window.setTimeout(() => {
      held.current = true; buzz(40); setPicking(button.id)
    }, 550)
  }
  const up = () => clearTimeout(hold.current)

  async function pick(app?: AppItem) {
    const id = picking
    setPicking('')
    try { await call('/api/assign', headers, { id, ref: app?.ref ?? '' }); refresh() }
    catch (e) { say(e instanceof Error ? e.message : 'Failed') }
  }

  const panel = panelOf(state.config)
  const side = panel.knob !== 'off' || panel.widget !== 'off'
  return (
    <div className={'deck' + (idle ? ' idle' : '') + (side ? ' with-side ' + panel.side : '')} onPointerDown={wake}
      style={{ transform: `translate(${shift % 2}px, ${shift > 1 ? 1 : 0}px)` }}>
      <div className="rail">
        <span className={online ? 'led' : 'led off'} title={online ? 'Connected' : 'Reconnecting'} />
        <nav>{state.config.pages.map(p => (
          <button key={p.id} className={p.id === page.id ? 'tab on' : 'tab'} onClick={() => setPageId(p.id)}>{tabIcon(p)}<span>{p.name}</span></button>
        ))}</nav>
        {window.DeckNative && <button className="tab link" onClick={() => window.DeckNative!.settings()}><Link2 size={18} /><span>Link</span></button>}
      </div>
      <main className="stage" ref={area}>
        <div className="grid" key={page.id} style={{ '--cols': cols, '--size': size + 'px' } as never}>
          {page.buttons.map((b, i) => (
            <Key key={b.id} button={b} auth={'token=' + encodeURIComponent(token)}
              state={fired?.id === b.id ? `${fired.ok ? 'done' : 'failed'} fire${fired.n % 2}` : ''}
              data-i={i} onClick={() => press(b)} onPointerDown={() => down(b)} onPointerUp={up}
              onPointerLeave={up} onPointerCancel={up} onContextMenu={e => e.preventDefault()} />
          ))}
        </div>
      </main>
      {side && <SidePanel panel={panel} token={token} buzz={buzz} />}
      {!online && <div className="toast">Reconnecting to your PC…</div>}
      {message && online && <div className="toast">{message}</div>}
      {picking && <Picker headers={headers} auth={'token=' + encodeURIComponent(token)} onPick={pick} onClose={() => setPicking('')} />}
    </div>
  )
}

function Pair({ onPaired }: { onPaired: (token: string) => void }) {
  const [code, setCode] = useState('')
  const [error, setError] = useState('')
  async function submit(e: FormEvent) {
    e.preventDefault()
    try { onPaired((await call<{ token: string }>('/api/pair', {}, { code })).token) }
    catch (err) { setError(err instanceof Error ? err.message : 'Could not pair') }
  }
  return (
    <form className="center pair" onSubmit={submit}>
      <h1>Pochitto</h1>
      <p>Enter the 6-digit code shown on your computer.</p>
      <input inputMode="numeric" maxLength={6} value={code} onChange={e => setCode(e.target.value.replace(/\D/g, ''))} aria-label="Pairing code" />
      <button className="primary" disabled={code.length !== 6}>Pair</button>
      <p className="error">{error}</p>
    </form>
  )
}

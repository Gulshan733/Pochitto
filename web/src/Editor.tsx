import { useEffect, useRef, useState, type ChangeEvent } from 'react'
import { applyTheme, call, panelOf, type Action, type AppItem, type Button, type Config, type Page, type Panel, type State } from './api'
import { icons } from './icons'
import { appRef, Key } from './Key'
import Picker from './Picker'

const key = (() => {
  const fromUrl = new URLSearchParams(location.hash.slice(1)).get('key')
  try {
    if (fromUrl) { sessionStorage.setItem('admin', fromUrl); history.replaceState(null, '', '/editor') }
    return fromUrl ?? sessionStorage.getItem('admin') ?? ''
  } catch { return fromUrl ?? '' }
})()
const auth = { 'X-Admin': key }
const PANEL: [keyof Panel, string, [string, string][]][] = [
  ['knob', 'Volume knob', [['dial', 'Dial'], ['wheel', 'Scroll wheel'], ['off', 'Off']]],
  ['widget', 'Widget', [['now', 'Now playing'], ['calendar', 'Calendar'], ['off', 'Off']]],
  ['side', 'Side', [['right', 'Right'], ['left', 'Left']]]
]
const uid = () => Math.random().toString(36).slice(2, 10)
const USB: Record<string, string> = {
  'connected': 'USB: phone connected', 'no-phone': 'USB: no phone plugged in', 'unauthorized': 'USB: tap Allow on the phone',
  'no-adb': 'USB: install platform-tools (winget install Google.PlatformTools)', 'error': 'USB: adb is not responding'
}

const TYPES: [string, string, string][] = [
  ['app', 'Open an app', ''],
  ['hotkey', 'Keyboard shortcut', 'ctrl+shift+m'],
  ['open', 'Open app, file or folder', 'C:\\Program Files\\obs-studio\\bin\\64bit\\obs64.exe'],
  ['url', 'Open website', 'https://github.com'],
  ['text', 'Type text', 'git status'],
  ['media', 'Media or volume', 'playpause'],
  ['page', 'Go to page', ''],
  ['command', 'Run a command', 'shutdown /s /t 60'],
  ['multi', 'Several steps', '']
]
const MEDIA = ['playpause', 'previous', 'next', 'stop', 'mute', 'volumedown', 'volumeup']

/** Actions in an imported file that can run programs or type into them. */
function risky(config: Config): string[] {
  const out: string[] = []
  const walk = (a: Action, label: string) => {
    if (a.type === 'multi') a.steps?.forEach(s => walk(s, label))
    else if (['command', 'open', 'text'].includes(a.type)) out.push(`${label}: ${a.type} → ${a.value} ${a.args ?? ''}`)
  }
  config.pages.forEach(p => p.buttons.forEach(b => b.action && walk(b.action, `${p.name} / ${b.label}`)))
  return out
}

export default function Editor() {
  const [state, setState] = useState<State>()
  const [pageId, setPageId] = useState('')
  const [buttonId, setButtonId] = useState('')
  const [status, setStatus] = useState('')
  const [pending, setPending] = useState<Config>()
  const [picking, setPicking] = useState(false)
  const latest = useRef<State>()
  const drag = useRef('')
  const timer = useRef(0)

  const reload = () => call<State>('/api/state', auth).then(s => { applyTheme(s); setState(s) })
    .catch(() => setStatus('Open the editor using the link shown in the Pochitto window on this computer.'))
  // Keep USB status current and pick up tiles assigned from the phone, unless an edit is still unsaved.
  useEffect(() => {
    reload()
    const t = window.setInterval(() => { if (!timer.current) reload() }, 4000)
    return () => clearInterval(t)
  }, [])

  if (!state) return <div className="center">{status || 'Loading…'}</div>
  const config = state.config
  const page = config.pages.find(p => p.id === pageId) ?? config.pages[0]
  const button = page.buttons.find(b => b.id === buttonId)

  // Changes save themselves shortly after the last edit.
  function update(next: Config) {
    const s = { ...state!, config: next }
    applyTheme(s); setState(s); setStatus('Saving…')
    clearTimeout(timer.current)
    timer.current = window.setTimeout(() => {
      call('/api/config', auth, next).then(() => setStatus('Saved')).catch(e => setStatus(e.message))
        .finally(() => { timer.current = 0 })
    }, 400)
  }
  const setPage = (p: Page) => update({ ...config, pages: config.pages.map(x => x.id === p.id ? p : x) })
  const setButton = (b: Button) => setPage({ ...page, buttons: page.buttons.map(x => x.id === b.id ? b : x) })

  function pickApp(app?: AppItem) {
    setPicking(false)
    if (!button) return
    setButton(app ? { ...button, label: app.name, icon: 'app', action: { type: 'app', value: app.ref } }
      : { ...button, label: '', action: undefined })
  }
  function select(b: Button) {
    setButtonId(b.id)
    if (page.kind === 'apps' && !b.action) setPicking(true)
  }

  function drop(target: string) {
    const list = [...page.buttons]
    const from = list.findIndex(b => b.id === drag.current), to = list.findIndex(b => b.id === target)
    if (from < 0 || to < 0 || from === to) return
    list.splice(to, 0, ...list.splice(from, 1))
    setPage({ ...page, buttons: list })
  }
  function addButton() {
    const b: Button = { id: uid(), label: 'New button', icon: 'zap', color: '#8b7cff', action: { type: 'hotkey', value: 'ctrl+c' } }
    setPage({ ...page, buttons: [...page.buttons, b] }); setButtonId(b.id)
  }
  function addPage() {
    const p: Page = { id: uid(), name: 'New page', columns: 5, rows: 3, buttons: [] }
    update({ ...config, pages: [...config.pages, p] }); setPageId(p.id); setButtonId('')
  }
  function deletePage() {
    if (config.pages.length < 2 || !confirm(`Delete the page "${page.name}" and its buttons?`)) return
    update({ ...config, pages: config.pages.filter(p => p.id !== page.id) }); setPageId('')
  }
  function exportConfig() {
    const a = document.createElement('a')
    a.href = URL.createObjectURL(new Blob([JSON.stringify(config, null, 2)], { type: 'application/json' }))
    a.download = 'pochitto-buttons.json'; a.click()
  }
  async function importConfig(e: ChangeEvent<HTMLInputElement>) {
    const file = e.target.files?.[0]; e.target.value = ''
    if (!file) return
    try {
      const next = JSON.parse(await file.text()) as Config
      if (!next.pages?.length || !next.pages.every(p => Array.isArray(p.buttons))) throw new Error()
      if (risky(next).length) setPending(next); else { update(next); setPageId('') }
    } catch { setStatus('That file is not a Pochitto export') }
  }

  return (
    <div className="editor">
      <header>
        <h1>Pochitto</h1>
        <span className="status">{status}</span>
        <div className="pairing"><span>{USB[state.usb ?? ''] ?? ''}</span>Wi-Fi address <b>{state.addresses?.join('  or  ') || 'no network found'}</b> Code <b>{state.code}</b></div>
      </header>

      <section className="themes">
        {state.themes.map(t => (
          <button key={t.id} className={t.id === config.theme ? 'swatch on' : 'swatch'} onClick={() => update({ ...config, theme: t.id })}>
            <i style={{ background: t.vars.screen ?? t.vars.bg }}><u style={{ background: t.vars.accent }} /></i>{t.name}
          </button>
        ))}
      </section>

      <section className="row panel-settings">
        {PANEL.map(([key, name, options]) => (
          <label key={key}>{name}
            <select value={panelOf(config)[key]} onChange={e => update({ ...config, panel: { ...panelOf(config), [key]: e.target.value } })}>
              {options.map(([v, text]) => <option key={v} value={v}>{text}</option>)}
            </select>
          </label>
        ))}
      </section>

      <div className="columns">
        <section>
          <div className="row">
            <nav>{config.pages.map(p => <button key={p.id} className={p.id === page.id ? 'tab on' : 'tab'} onClick={() => { setPageId(p.id); setButtonId('') }}>{p.name}</button>)}</nav>
            <button className="tab" onClick={addPage}>+ Page</button>
          </div>
          <div className="preview grid" style={{ '--cols': page.columns, '--size': '108px' } as never}>
            {page.buttons.map(b => (
              <Key key={b.id} editor button={b} auth={'key=' + encodeURIComponent(key)} className={b.id === buttonId ? 'selected' : ''} draggable
                onDragStart={e => { drag.current = b.id; e.dataTransfer.setData('text', b.id) }}
                onDragOver={e => e.preventDefault()} onDrop={e => { e.preventDefault(); drop(b.id) }}
                onClick={() => select(b)} />
            ))}
            <button className="add" onClick={addButton}>+ Add</button>
          </div>
          <div className="row settings">
            <label>Page name<input value={page.name} onChange={e => setPage({ ...page, name: e.target.value })} /></label>
            <label>Columns<input type="number" min={2} max={8} value={page.columns} onChange={e => setPage({ ...page, columns: Math.min(8, Math.max(2, +e.target.value || 5)) })} /></label>
            <label>Rows on screen<input type="number" min={1} max={6} value={page.rows} onChange={e => setPage({ ...page, rows: Math.min(6, Math.max(1, +e.target.value || 3)) })} /></label>
            <button className="tab danger" onClick={deletePage} disabled={config.pages.length < 2}>Delete page</button>
          </div>
          <div className="row">
            <button className="tab" onClick={exportConfig}>Export buttons</button>
            <label className="tab file">Import<input type="file" accept=".json" onChange={importConfig} /></label>
            <button className="tab danger" onClick={() => confirm('Unpair every phone?') && call('/api/forget', auth, {}).then(() => location.reload())}>Unpair all phones</button>
          </div>
        </section>

        <aside>
          {!button ? <p>{page.kind === 'apps' ? 'Click an empty tile to put an app on it. Drag tiles to reorder them.' : 'Select a button to edit it. Drag buttons to reorder them.'}</p> : <>
            <button className="primary" onClick={() => setPicking(true)}>{appRef(button) ? 'Change app' : 'Choose an app'}</button>
            <label>Label<input value={button.label} onChange={e => setButton({ ...button, label: e.target.value })} /></label>
            <label>Colour<input type="color" value={button.color} onChange={e => setButton({ ...button, color: e.target.value })} /></label>
            <div className="icons">{Object.entries(icons).map(([name, Icon]) => (
              <button key={name} title={name} className={name === button.icon ? 'on' : ''} onClick={() => setButton({ ...button, icon: name })}><Icon size={18} /></button>
            ))}</div>
            <ActionFields action={button.action ?? { type: 'hotkey', value: '' }} pages={config.pages} onChange={a => setButton({ ...button, action: a })} />
            <button className="tab danger" onClick={() => { setPage({ ...page, buttons: page.buttons.filter(b => b.id !== button.id) }); setButtonId('') }}>Delete button</button>
          </>}
        </aside>
      </div>

      {picking && <Picker headers={auth} auth={'key=' + encodeURIComponent(key)} onPick={pickApp} onClose={() => setPicking(false)} />}

      {pending && <div className="modal"><div>
        <h2>Check these before importing</h2>
        <p>These buttons can open programs, run commands or type text on your computer. Import only from someone you trust.</p>
        <pre>{risky(pending).join('\n')}</pre>
        <button className="tab" onClick={() => setPending(undefined)}>Cancel</button>
        <button className="primary" onClick={() => { update(pending); setPageId(''); setPending(undefined) }}>Import</button>
      </div></div>}
    </div>
  )
}

function ActionFields({ action, pages, onChange, nested }: { action: Action; pages: Page[]; onChange: (a: Action) => void; nested?: boolean }) {
  const hint = TYPES.find(t => t[0] === action.type)?.[2] ?? ''
  const types: [string, string, string][] = nested ? [...TYPES.filter(t => !['multi', 'page', 'app'].includes(t[0])), ['wait', 'Wait (milliseconds)', '500']] : TYPES
  const set = (value: string) => onChange({ ...action, value })
  return (
    <div className="action">
      <label>{nested ? 'Step' : 'When pressed'}
        <select value={action.type} onChange={e => {
          const type = e.target.value
          onChange(type === 'multi' ? { type, steps: [{ type: 'hotkey', value: '' }] } : { type, value: type === 'media' ? 'playpause' : type === 'page' ? pages[0].id : '' })
        }}>{types.map(([v, name]) => <option key={v} value={v}>{name}</option>)}</select>
      </label>
      {action.type === 'multi' ? <>
        {action.steps?.map((s, i) => <div className="step" key={i}>
          <ActionFields nested action={s} pages={pages} onChange={n => onChange({ ...action, steps: action.steps!.map((x, j) => j === i ? n : x) })} />
          <button className="tab danger" onClick={() => onChange({ ...action, steps: action.steps!.filter((_, j) => j !== i) })}>Remove step</button>
        </div>)}
        <button className="tab" onClick={() => onChange({ ...action, steps: [...(action.steps ?? []), { type: 'hotkey', value: '' }] })}>+ Step</button>
      </> : action.type === 'app' ? <p>{action.value ? 'Opens the app chosen above.' : 'Use “Choose an app” above.'}</p>
        : action.type === 'media' ? <select value={action.value} onChange={e => set(e.target.value)}>{MEDIA.map(m => <option key={m}>{m}</option>)}</select>
        : action.type === 'page' ? <select value={action.value} onChange={e => set(e.target.value)}>{pages.map(p => <option key={p.id} value={p.id}>{p.name}</option>)}</select>
        : action.type === 'text' ? <textarea rows={3} value={action.value ?? ''} placeholder={hint} onChange={e => set(e.target.value)} />
        : <input value={action.value ?? ''} placeholder={hint} onChange={e => set(e.target.value)} />}
      {action.type === 'open' && <input value={action.args ?? ''} placeholder="Arguments (optional)" onChange={e => onChange({ ...action, args: e.target.value })} />}
    </div>
  )
}

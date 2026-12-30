import { useEffect, useState } from 'react'
import { call, type AppItem } from './api'

export default function Picker({ headers, auth, onPick, onClose }: {
  headers: Record<string, string>; auth: string; onPick: (app?: AppItem) => void; onClose: () => void
}) {
  const [apps, setApps] = useState<AppItem[]>()
  const [query, setQuery] = useState('')
  const [error, setError] = useState('')
  useEffect(() => { call<{ apps: AppItem[] }>('/api/apps', headers).then(r => setApps(r.apps)).catch(e => setError(e.message)) }, [])

  const found = (apps ?? []).filter(a => a.name.toLowerCase().includes(query.trim().toLowerCase()))
  // Apps this PC can open come first in each group; the rest are shown, greyed, so people know they are supported.
  const groups = found.reduce<Record<string, AppItem[]>>((g, a) => { (g[a.category] ??= []).push(a); return g }, {})

  return (
    <div className="sheet" role="dialog" aria-label="Choose an app">
      <div className="sheet-box">
        <div className="sheet-head">
          <input placeholder="Search apps" value={query} onChange={e => setQuery(e.target.value)} />
          <button className="tab" onClick={() => onPick(undefined)}>Clear tile</button>
          <button className="tab" onClick={onClose}>Close</button>
        </div>
        <div className="sheet-list">
          {error && <p className="error">{error}</p>}
          {!apps && !error && <p>Looking for apps on your PC…</p>}
          {apps && !found.length && <p>No app matches “{query}”.</p>}
          {Object.entries(groups).map(([name, list]) => (
            <section key={name}>
              <h3>{name}</h3>
              <div className="app-list">
                {[...list].sort((a, b) => Number(b.available) - Number(a.available)).map(a => (
                  <button key={a.ref} className="app-row" disabled={!a.available} onClick={() => onPick(a)}>
                    <span className="app-icon">
                      <i>{a.name[0]}</i>
                      {a.installed && <img src={`/api/icon?ref=${encodeURIComponent(a.ref)}&${auth}`} alt="" loading="lazy"
                        onError={e => { e.currentTarget.style.display = 'none' }} />}
                    </span>
                    <span>{a.name}</span>
                    <small>{a.installed ? '' : a.available ? 'Website' : 'Not installed'}</small>
                  </button>
                ))}
              </div>
            </section>
          ))}
        </div>
      </div>
    </div>
  )
}

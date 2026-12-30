export type Action = { type: string; value?: string; args?: string; steps?: Action[] }
export type Button = { id: string; label: string; icon: string; color: string; action?: Action; goTo?: string; app?: string; empty?: boolean }
export type Page = { id: string; name: string; kind?: string; columns: number; rows: number; buttons: Button[] }
export type Panel = { knob: 'dial' | 'wheel' | 'off'; side: 'right' | 'left'; widget: 'now' | 'calendar' | 'off' }
export type Config = { theme: string; pages: Page[]; panel?: Partial<Panel> }
export const panelOf = (c: Config): Panel => ({ knob: 'dial', side: 'right', widget: 'now', ...c.panel })
export type Target = 'speaker' | 'music' | 'mic'
export type Volume = { level: number; muted: boolean } | null
export type Media = { title: string; artist: string; app: string; playing: boolean; position: number; duration: number } | null
export type Live = { speaker: Volume; music: Volume; mic: Volume; media: Media }
export type Theme = { id: string; name: string; style: string; vars: Record<string, string> }
export type State = { config: Config; themes: Theme[]; code?: string; addresses?: string[]; usb?: string }
export type AppItem = { ref: string; name: string; category: string; installed: boolean; available: boolean }

export class Unauthorized extends Error {}

export async function call<T>(path: string, auth: Record<string, string>, body?: unknown): Promise<T> {
  const res = await fetch(path, {
    method: body === undefined ? 'GET' : 'POST',
    headers: { 'X-Deck': '1', 'Content-Type': 'application/json', ...auth },
    body: body === undefined ? undefined : JSON.stringify(body)
  })
  const data = await res.json()
  if (res.status === 401) throw new Unauthorized(data.error)
  if (!res.ok) throw new Error(data.error || 'Request failed')
  return data as T
}

// Every variable a theme may set, so one theme never leaks into the next.
const VARS = ['bg', 'well', 'screen', 'bezel', 'text', 'muted', 'accent', 'radius', 'panel', 'glow', 'gloss']

export function applyTheme(state: State) {
  // The material themes of 0.3.0 map back to the ones they had replaced.
  const renamed: Record<string, string> = { aluminium: 'hardware', marble: 'frost', carbon: 'graphite', walnut: 'aurora', navy: 'neon' }
  const wanted = renamed[state.config.theme] ?? state.config.theme
  const theme = state.themes.find(t => t.id === wanted) ?? state.themes[0]
  const root = document.documentElement
  root.dataset.style = theme.style
  root.dataset.theme = theme.id
  for (const name of VARS) {
    // Older custom themes used "surface" and "border".
    const value = theme.vars[name] ?? (name === 'screen' ? theme.vars.surface : name === 'bezel' ? theme.vars.border : undefined)
    // Shared themes are data only: nothing that can load a remote file.
    if (value && !/url\s*\(|image-set|@import/i.test(value)) root.style.setProperty('--' + name, value)
    else root.style.removeProperty('--' + name)
  }
}

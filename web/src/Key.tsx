import { useEffect, useRef, useState, type ButtonHTMLAttributes, type CSSProperties } from 'react'
import type { Button } from './api'
import { icons } from './icons'

/** Which way each icon moves when pressed. */
const MOTION: Record<string, string> = {
  'skip-forward': 'right', 'skip-back': 'left', 'download': 'drop', 'clipboard-paste': 'right', 'undo': 'spin-back',
  'settings': 'spin', 'volume-1': 'ring', 'volume-2': 'ring', 'volume-x': 'shake', 'mic': 'ring', 'mic-off': 'shake',
  'radio': 'ring', 'bug': 'shake', 'camera': 'flash', 'square': 'flip', 'code': 'stretch', 'terminal': 'right'
}
export const appRef = (b: Button) => b.app ?? (b.action?.type === 'app' ? b.action.value : undefined)

function AppArt({ name, src }: { name: string; src: string }) {
  const [broken, setBroken] = useState(false)
  useEffect(() => setBroken(false), [src])
  if (!broken) return <img src={src} alt="" draggable={false} onError={() => setBroken(true)} />
  const initials = name.split(/\s+/).map(w => w[0]).join('').slice(0, 2).toUpperCase()
  return <span className="monogram">{initials}</span>
}

type Props = { button: Button; auth: string; state?: string; editor?: boolean } & ButtonHTMLAttributes<HTMLButtonElement>

export function Key({ button, auth, state = '', editor, className = '', ...rest }: Props) {
  const ref = appRef(button)
  // Phones never receive actions, so the computer marks empty tiles for them.
  const blank = editor ? !button.action : !!button.empty
  const Icon = icons[button.icon] ?? icons.zap
  const art = useRef<HTMLSpanElement>(null)
  // A path length of 1 lets the press animation redraw any icon's strokes.
  useEffect(() => { art.current?.querySelectorAll('svg *').forEach(s => s.setAttribute('pathLength', '1')) })
  return (
    <button {...rest} aria-label={blank ? 'Empty tile, choose an app' : button.label}
      className={`key ${ref ? 'app' : ''} ${blank ? 'blank' : ''} ${state} ${className}`}
      style={{ '--key': button.color } as CSSProperties}>
      <span className="cap">
        {blank ? <span className="plus" /> : <>
          <span className="art" ref={art} data-motion={ref ? 'launch' : MOTION[button.icon] ?? 'pop'}>
            {ref ? <AppArt name={button.label} src={`/api/icon?ref=${encodeURIComponent(ref)}&${auth}`} />
              : <Icon strokeWidth={1.75} />}
          </span>
          <span className="label">{button.label}</span>
        </>}
        <span className="ripple" />
        <span className="glass" />
      </span>
    </button>
  )
}

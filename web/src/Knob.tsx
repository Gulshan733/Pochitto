import { useEffect, useRef, useState, type KeyboardEvent, type PointerEvent, type WheelEvent } from 'react'
import { Mic, Music, Volume2, VolumeX } from 'lucide-react'
import type { Target, Volume } from './api'

const NAMES = { speaker: 'Speaker', music: 'Music', mic: 'Mic' }
const R = 76, ARC = 2 * Math.PI * R * 0.75

type Props = { style: 'dial' | 'wheel'; target: Target; volume: Volume | undefined; onLevel: (level: number) => void; onCycle: () => void; buzz: (ms: number) => void }

/** Turns the volume. Tap the middle of the dial (or the name under the wheel) to change what it controls. */
export default function Knob({ style, target, volume, onLevel, onCycle, buzz }: Props) {
  const known = !!volume
  const muted = !!volume?.muted
  // Fine-grained position for smooth turning; the computer only needs whole steps of 2.
  const [turn, setTurn] = useState(volume?.level ?? 0)
  const [rolled, setRolled] = useState(0)
  const value = useRef(turn)
  const drag = useRef<{ x: number; y: number; a: number; circle: boolean; centre: boolean; moved: number; v: number; t: number }>()
  const frame = useRef(0)
  const node = useRef<HTMLDivElement>(null)

  useEffect(() => {
    if (!drag.current && volume && Math.abs(volume.level - value.current) >= 1.5) { value.current = volume.level; setTurn(volume.level) }
  }, [volume?.level])
  useEffect(() => { cancelAnimationFrame(frame.current); value.current = volume?.level ?? 0; setTurn(value.current) }, [target, known])
  useEffect(() => () => cancelAnimationFrame(frame.current), [])

  const level = Math.round(turn / 2) * 2
  const Icon = muted || level === 0 ? VolumeX : target === 'mic' ? Mic : target === 'music' ? Music : Volume2

  /** Returns false at either end, so a flick stops there. */
  function move(delta: number) {
    if (!known) return false
    const before = Math.round(value.current / 2) * 2
    const next = Math.min(100, Math.max(0, value.current + delta))
    const used = next - value.current
    value.current = next
    setTurn(next)
    setRolled(r => r - used * 4)
    const step = Math.round(next / 2) * 2
    if (step !== before) { buzz(step === 0 || step === 100 ? 30 : 6); onLevel(step) }
    return used !== 0
  }

  function polar(e: PointerEvent) {
    const r = node.current!.getBoundingClientRect()
    const x = e.clientX - r.left - r.width / 2, y = e.clientY - r.top - r.height / 2
    return { angle: Math.atan2(y, x) * 180 / Math.PI, distance: Math.hypot(x, y) / (r.width / 2) }
  }
  function down(e: PointerEvent) {
    e.stopPropagation()
    cancelAnimationFrame(frame.current)
    node.current!.setPointerCapture(e.pointerId)
    const p = polar(e)
    drag.current = { x: e.clientX, y: e.clientY, a: p.angle, circle: style === 'dial' && p.distance > 0.46, centre: style === 'dial' && p.distance <= 0.55, moved: 0, v: 0, t: performance.now() }
  }
  function drive(e: PointerEvent) {
    const d = drag.current
    if (!d) return
    d.moved += Math.hypot(e.clientX - d.x, e.clientY - d.y)
    if (d.centre && d.moved < 8) return
    let delta: number
    if (d.circle) {
      const a = polar(e).angle
      let t = a - d.a
      if (t > 180) t -= 360
      if (t < -180) t += 360
      d.a = a
      delta = t / 2.7
    } else delta = style === 'dial' ? ((d.y - e.clientY) + (e.clientX - d.x)) * 0.4 : (d.y - e.clientY) / 3
    const now = performance.now()
    d.v = 0.6 * (delta / Math.max(8, now - d.t)) + 0.4 * d.v
    d.t = now; d.x = e.clientX; d.y = e.clientY
    move(delta)
  }
  function up(e: PointerEvent) {
    const d = drag.current
    drag.current = undefined
    if (!d) return
    if (d.centre && d.moved < 8 && e.type === 'pointerup') { buzz(20); onCycle(); return }
    if (style !== 'wheel' || performance.now() - d.t > 80) return
    let v = d.v * 16
    const spin = () => { v *= 0.93; if (Math.abs(v) > 0.12 && move(v)) frame.current = requestAnimationFrame(spin) }
    spin()
  }
  function scroll(e: WheelEvent) { cancelAnimationFrame(frame.current); move(e.deltaY < 0 ? 2 : -2) }
  function press(e: KeyboardEvent) {
    const step = ({ ArrowUp: 2, ArrowRight: 2, ArrowDown: -2, ArrowLeft: -2 } as Record<string, number>)[e.key]
    if (step) { e.preventDefault(); move(step) }
    if (e.key === 'Enter') onCycle()
  }

  const control = {
    ref: node, role: 'slider', tabIndex: 0, 'aria-label': `${NAMES[target]} volume`, 'aria-valuemin': 0, 'aria-valuemax': 100, 'aria-valuenow': level,
    onPointerDown: down, onPointerMove: drive, onPointerUp: up, onPointerCancel: up, onWheel: scroll, onKeyDown: press
  }
  const name = <><Icon size={12} strokeWidth={2.4} />{known ? NAMES[target] : target === 'music' ? 'No music' : 'No ' + NAMES[target].toLowerCase()}</>

  if (style === 'dial') return (
    <div className={'vol dial' + (muted ? ' muted' : '') + (known ? '' : ' unknown')}>
      <div className="knob" {...control}>
        <svg className="ring" viewBox="0 0 164 164"><g transform="rotate(135 82 82)">
          <circle className="track" cx="82" cy="82" r={R} strokeDasharray={`${ARC} 999`} />
          <circle className="fill" cx="82" cy="82" r={R} strokeDasharray={`${ARC} 999`} style={{ strokeDashoffset: ARC * (1 - level / 100), opacity: level ? 1 : 0 }} />
        </g></svg>
        <div className="body">
          <div className="knurl" style={{ transform: `rotate(${-135 + turn * 2.7}deg)` }} />
          <div className="face" />
          <div className="pointer" style={{ transform: `rotate(${-135 + turn * 2.7}deg)` }}><i /></div>
        </div>
        <div className="read"><b>{known ? level : '–'}</b><span>{name}</span></div>
      </div>
    </div>
  )
  return (
    <div className={'vol roller' + (muted ? ' muted' : '') + (known ? '' : ' unknown')}>
      <div className="meter"><i style={{ height: level + '%' }} /></div>
      <div className="roller-w" {...control}><div className="drum"><div className="ridges" style={{ backgroundPositionY: rolled }} /><div className="shade" /></div></div>
      <button className="stack" onClick={() => { buzz(20); onCycle() }}><b>{known ? level : '–'}</b><span>{name}</span></button>
    </div>
  )
}

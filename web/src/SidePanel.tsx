import { useEffect, useState } from 'react'
import { Pause, Play, SkipBack, SkipForward } from 'lucide-react'
import type { Media, Panel, Target } from './api'
import Knob from './Knob'
import { useLive } from './useLive'

const TARGETS: Target[] = ['speaker', 'music', 'mic']
const saved = (): Target => { try { return TARGETS.find(t => t === localStorage.getItem('knob')) ?? 'speaker' } catch { return 'speaker' } }

/** The column beside the tiles: the volume knob on top, one widget under it. */
export default function SidePanel({ panel, token, buzz }: { panel: Panel; token: string; buzz: (ms: number) => void }) {
  const { live, setVolume, media } = useLive(token, panel.knob !== 'off' || panel.widget === 'now')
  const [target, setTarget] = useState<Target>(saved)
  const cycle = () => setTarget(t => {
    const next = TARGETS[(TARGETS.indexOf(t) + 1) % TARGETS.length]
    try { localStorage.setItem('knob', next) } catch { /* private mode */ }
    return next
  })
  return (
    <aside className="side">
      {panel.knob !== 'off' && <Knob style={panel.knob} target={target} volume={live?.[target]} onLevel={l => setVolume(target, l)} onCycle={cycle} buzz={buzz} />}
      {panel.widget === 'now' && <NowPlaying media={live?.media ?? null} token={token} control={k => { buzz(30); media(k) }} />}
      {panel.widget === 'calendar' && <Calendar />}
    </aside>
  )
}

const clock = (s: number) => Math.floor(s / 60) + ':' + String(s % 60).padStart(2, '0')
function appName(id: string) {
  const known = ['Spotify', 'Chrome', 'Edge', 'Firefox', 'Brave', 'VLC'].find(n => id.toLowerCase().includes(n.toLowerCase()))
  return known ?? (id.toLowerCase().includes('msedge') ? 'Edge' : id.split('!')[0].replace(/\.exe$/i, ''))
}

function Cover({ src }: { src: string }) {
  const [broken, setBroken] = useState(false)
  useEffect(() => setBroken(false), [src])
  // The picture can follow the title by a moment, so try again shortly.
  useEffect(() => { if (broken) { const t = setTimeout(() => setBroken(false), 3000); return () => clearTimeout(t) } }, [broken])
  return <div className="cover">{src && !broken && <img src={src} alt="" onError={() => setBroken(true)} />}</div>
}

function NowPlaying({ media, token, control }: { media: Media; token: string; control: (key: 'playpause' | 'next' | 'previous') => void }) {
  const src = media ? `/api/art?token=${encodeURIComponent(token)}&track=${encodeURIComponent(media.title + '|' + media.artist)}` : ''
  return (
    <div className="widget np">
      <span className="src">{media ? 'Now playing on ' + appName(media.app) : 'Nothing playing'}</span>
      <div className="song">
        <Cover src={src} />
        <div className="meta"><b>{media?.title ?? 'Play something'}</b><span>{media?.artist ?? 'on your computer'}</span></div>
      </div>
      <div className="time">
        <div className="prog"><i style={{ transform: `scaleX(${media?.duration ? media.position / media.duration : 0})` }} /></div>
        <div className="times"><span>{clock(media?.position ?? 0)}</span><span>{clock(media?.duration ?? 0)}</span></div>
      </div>
      <div className="ctl">
        <button aria-label="Previous" onClick={() => control('previous')}><SkipBack size={18} /></button>
        <button className="pp" aria-label={media?.playing ? 'Pause' : 'Play'} onClick={() => control('playpause')}>{media?.playing ? <Pause size={18} /> : <Play size={18} />}</button>
        <button aria-label="Next" onClick={() => control('next')}><SkipForward size={18} /></button>
      </div>
    </div>
  )
}

function Calendar() {
  const [now, setNow] = useState(() => new Date())
  useEffect(() => { const t = setInterval(() => setNow(new Date()), 30_000); return () => clearInterval(t) }, [])
  const year = now.getFullYear(), month = now.getMonth()
  const lead = (new Date(year, month, 1).getDay() + 6) % 7
  const days = new Date(year, month + 1, 0).getDate()
  const monthName = now.toLocaleString(undefined, { month: 'long' })
  const dayName = now.toLocaleString(undefined, { weekday: 'long' })
  return (
    <div className="widget cal">
      <div className="calhead">{monthName}<span>{dayName}</span></div>
      <div className="month">
        {['M', 'T', 'W', 'T', 'F', 'S', 'S'].map((d, i) => <i key={i}>{d}</i>)}
        {Array.from({ length: lead }, (_, i) => <span key={'x' + i} />)}
        {Array.from({ length: days }, (_, i) => <span key={i} className={i + 1 === now.getDate() ? 'today' : ''}>{i + 1}</span>)}
      </div>
      <div className="bigdate"><span>{dayName}</span><b>{now.getDate()}</b><span>{monthName} {year}</span></div>
    </div>
  )
}

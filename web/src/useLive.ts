import { useCallback, useEffect, useRef, useState } from 'react'
import { call, type Live, type Target } from './api'

/** Volume levels and the current song, read once a second while the screen is visible. */
export function useLive(token: string, active: boolean) {
  const [live, setLive] = useState<Live>()
  const touched = useRef<{ target?: Target; at: number }>({ at: 0 })
  const queued = useRef<{ target: Target; level: number }>()
  const sending = useRef(false)

  const read = useCallback(async () => {
    try {
      const next = await call<Live>('/api/live', { 'X-Token': token })
      const { target, at } = touched.current
      // Do not let an older reading pull the knob back while it is being turned.
      setLive(old => old && target && Date.now() - at < 1500 ? { ...next, [target]: old[target] } : next)
    } catch { setLive(undefined) }
  }, [token])

  useEffect(() => {
    if (!active) return
    let timer = 0, stopped = false
    const loop = async () => {
      if (!document.hidden) await read()
      if (!stopped) timer = window.setTimeout(loop, 1000)
    }
    loop()
    return () => { stopped = true; clearTimeout(timer) }
  }, [active, read])

  // One request at a time; while it is on its way only the newest level is kept.
  const setVolume = useCallback(async (target: Target, level: number) => {
    touched.current = { target, at: Date.now() }
    setLive(old => old && { ...old, [target]: { level, muted: level === 0 && !!old[target]?.muted } })
    queued.current = { target, level }
    if (sending.current) return
    sending.current = true
    while (queued.current) {
      const next = queued.current
      queued.current = undefined
      try { await call('/api/volume', { 'X-Token': token }, next) } catch { /* the next reading shows the truth */ }
    }
    sending.current = false
  }, [token])

  const media = useCallback(async (key: 'playpause' | 'next' | 'previous') => {
    try { await call('/api/media', { 'X-Token': token }, { key }) } catch { return }
    window.setTimeout(read, 350)
  }, [token, read])

  return { live, setVolume, media }
}

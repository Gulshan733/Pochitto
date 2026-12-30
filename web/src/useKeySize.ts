import { useLayoutEffect, useState } from 'react'

/** Square keys, as large as the space allows. */
export function useKeySize(cols: number, rows: number, gap: number) {
  const [node, setNode] = useState<HTMLElement | null>(null)
  const [size, setSize] = useState(0)
  useLayoutEffect(() => {
    if (!node) return
    const fit = () => setSize(Math.floor(Math.min(
      (node.clientWidth - (cols - 1) * gap) / cols, (node.clientHeight - (rows - 1) * gap) / rows)))
    fit()
    const watch = new ResizeObserver(fit)
    watch.observe(node)
    return () => watch.disconnect()
  }, [node, cols, rows, gap])
  return [setNode, Math.max(56, Math.min(size, 190))] as const
}

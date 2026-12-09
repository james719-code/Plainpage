import type { CSSProperties, ReactNode } from "react"
import { cn } from "@/lib/utils"

/** A strip of masking tape. Place inside a `relative` parent and position with className. */
export function Tape({ className, style }: { className?: string; style?: CSSProperties }) {
  return <span aria-hidden="true" className={cn("tape", className)} style={style} />
}

/** clip-path polygon with a torn (jagged) bottom edge, and optionally a torn top edge. */
export function tornEdge({ top = false, teeth = 22, depth = 2.6, seed = 3 } = {}) {
  let n = seed
  const rand = () => {
    n = (n * 9301 + 49297) % 233280
    return n / 233280
  }
  const pts: string[] = []
  if (top) {
    for (let i = 0; i <= teeth; i++) {
      const y = (i % 2 ? depth : 0.4) * (0.6 + rand() * 0.8)
      pts.push(`${(i / teeth) * 100}% ${y.toFixed(2)}%`)
    }
  } else {
    pts.push("0 0", "100% 0")
  }
  for (let i = teeth; i >= 0; i--) {
    const y = 100 - (i % 2 ? depth : 0.4) * (0.6 + rand() * 0.8)
    pts.push(`${(i / teeth) * 100}% ${y.toFixed(2)}%`)
  }
  return `polygon(${pts.join(", ")})`
}

/** A short handwritten note, e.g. "saved in 2 s!". Decorative: repeat its meaning in real text nearby. */
export function HandNote({
  children,
  className,
  rotate = -3,
}: {
  children: ReactNode
  className?: string
  rotate?: number
}) {
  return (
    <span className={cn("hand inline-block text-2xl", className)} style={{ transform: `rotate(${rotate}deg)` }}>
      {children}
    </span>
  )
}

/** A loose marker loop drawn around its parent (parent must be `relative`). */
export function MarkerCircle({ className, color = "var(--marker)", on }: { className?: string; color?: string; on?: boolean }) {
  return (
    <svg
      aria-hidden="true"
      viewBox="0 0 200 80"
      preserveAspectRatio="none"
      className={cn("draw pointer-events-none absolute -inset-x-3 -inset-y-2 h-[calc(100%+1rem)] w-[calc(100%+1.5rem)] overflow-visible", on && "on", className)}
    >
      <path
        pathLength={1}
        d="M150 8 C 185 12, 199 30, 194 46 C 188 68, 140 78, 96 76 C 44 74, 6 62, 6 40 C 6 18, 44 6, 100 5 C 128 4, 160 8, 176 16"
        fill="none"
        stroke={color}
        strokeWidth="3.5"
        strokeLinecap="round"
        vectorEffect="non-scaling-stroke"
      />
    </svg>
  )
}

/** A hand-drawn underline under its parent's text (parent must be `relative`). */
export function MarkerUnderline({ className, color = "var(--marker)" }: { className?: string; color?: string }) {
  return (
    <svg
      aria-hidden="true"
      viewBox="0 0 200 14"
      preserveAspectRatio="none"
      className={cn("draw pointer-events-none absolute -bottom-2 left-0 h-3 w-full overflow-visible", className)}
    >
      <path
        pathLength={1}
        d="M3 9 C 40 4, 90 3, 130 6 S 185 11, 197 5"
        fill="none"
        stroke={color}
        strokeWidth="4"
        strokeLinecap="round"
        vectorEffect="non-scaling-stroke"
      />
    </svg>
  )
}

/** A hand-drawn arrow. `flip` mirrors it horizontally. */
export function MarkerArrow({ className, flip = false }: { className?: string; flip?: boolean }) {
  return (
    <svg
      aria-hidden="true"
      viewBox="0 0 60 44"
      className={cn("draw pointer-events-none h-11 w-14 overflow-visible text-ink", className)}
      style={flip ? { transform: "scaleX(-1)" } : undefined}
    >
      <path pathLength={1} d="M4 40 C 18 38, 38 28, 50 8" fill="none" stroke="currentColor" strokeWidth="2.6" strokeLinecap="round" />
      <path pathLength={1} d="M40 9 L 51 6 L 53 18" fill="none" stroke="currentColor" strokeWidth="2.6" strokeLinecap="round" strokeLinejoin="round" />
    </svg>
  )
}

/** Section eyebrow written in marker. */
export function Eyebrow({ children, className }: { children: ReactNode; className?: string }) {
  return (
    <p className={cn("hand relative inline-block text-[1.7rem]", className)} style={{ transform: "rotate(-2deg)" }}>
      {children}
      <MarkerUnderline className="-bottom-1.5" />
    </p>
  )
}

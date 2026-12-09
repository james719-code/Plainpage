import { useCallback, useEffect, useRef, useState } from "react"
import { Check, Hand, Hourglass, RotateCcw } from "lucide-react"
import { LogoMark } from "@/components/logo"
import { Eyebrow, HandNote, MarkerCircle, MarkerUnderline, Tape } from "@/components/paper"
import { useInView } from "@/hooks/use-in-view"
import { methodNote, race, speedStats } from "@/lib/site"
import { cn } from "@/lib/utils"

const US = race.plainpage.seconds
const THEM = race.camscanner.seconds
// CamScanner's run, in its real order: processing, then it waits for a ✓ tap, then it saves.
const THEM_TAP_AT = 5.3
const THEM_SAVE_AT = 5.6

function useRaceClock(running: boolean, runId: number) {
  const [t, setT] = useState(0)
  const start = useRef<number | null>(null)
  const raf = useRef(0)

  useEffect(() => {
    if (!running) return
    if (window.matchMedia("(prefers-reduced-motion: reduce)").matches) {
      setT(THEM + 0.5)
      return
    }
    start.current = null
    const tick = (now: number) => {
      if (start.current === null) start.current = now
      const s = (now - start.current) / 1000
      setT(s)
      if (s < THEM + 0.3) raf.current = requestAnimationFrame(tick)
    }
    raf.current = requestAnimationFrame(tick)
    return () => cancelAnimationFrame(raf.current)
  }, [running, runId])

  return [t, setT] as const
}

function Lane({
  name,
  icon,
  t,
  finish,
  status,
  ours,
}: {
  name: string
  icon: React.ReactNode
  t: number
  finish: number
  status: React.ReactNode
  ours?: boolean
}) {
  const done = t >= finish
  const pct = Math.min(1, t / finish) * 100
  const shown = Math.min(t, finish)

  return (
    <div className="py-4">
      <div className="flex items-center justify-between gap-3">
        <div className="flex min-w-0 items-center gap-3">
          {icon}
          <div className="min-w-0">
            <p className="font-semibold">{name}</p>
            <p className="truncate text-sm text-muted-foreground" aria-live="polite">
              {status}
            </p>
          </div>
        </div>
        <p className="relative mr-2 shrink-0 font-heading text-3xl font-semibold tabular-nums sm:text-4xl">
          {shown.toFixed(1)}
          <span className="ml-0.5 text-lg text-muted-foreground">s</span>
          {ours && <MarkerCircle on={done} color="var(--ink)" />}
        </p>
      </div>
      <div className="mt-3 h-4 overflow-hidden rounded-full border-2 border-line bg-secondary">
        <div
          className={cn("h-full", ours ? (done ? "bg-success" : "bg-primary") : "bg-[#9aa1b2]")}
          style={{ width: `${pct}%`, transition: "background-color .3s" }}
        />
      </div>
    </div>
  )
}

export function Speed() {
  const [ref, inView] = useInView<HTMLDivElement>(0.4)
  const [runId, setRunId] = useState(0)
  const [t, setT] = useRaceClock(inView, runId)

  const replay = useCallback(() => {
    setT(0)
    setRunId((n) => n + 1)
  }, [setT])

  const finished = t >= THEM

  const usStatus =
    t >= US ? (
      <span className="inline-flex items-center gap-1 font-medium text-success">
        <Check className="size-3.5" /> {race.plainpage.label}
      </span>
    ) : t > 0 ? (
      "Finding the page, cleaning it up…"
    ) : (
      "Ready"
    )

  const themStatus =
    t >= THEM ? (
      <span className="inline-flex items-center gap-1">
        <Check className="size-3.5" /> Saved
      </span>
    ) : t >= THEM_SAVE_AT ? (
      "Saving…"
    ) : t >= THEM_TAP_AT ? (
      <span className="inline-flex items-center gap-1 font-medium text-foreground">
        <Hand className="size-3.5" /> Waiting for you to tap ✓
      </span>
    ) : t > 0 ? (
      <span className="inline-flex items-center gap-1">
        <Hourglass className="size-3.5" /> Processing…
      </span>
    ) : (
      "Ready"
    )

  return (
    <section id="speed" className="graph relative border-y-2 border-line py-20 sm:py-28">
      <div className="relative mx-auto max-w-6xl px-4 sm:px-6">
        <div className="reveal max-w-2xl">
          <Eyebrow>head to head</Eyebrow>
          <h2 className="mt-4 text-4xl leading-[1.05] font-medium sm:text-5xl lg:text-6xl">
            Paper to PDF in about{" "}
            <span className="relative inline-block italic">
              2 seconds.
              <MarkerUnderline className="-bottom-1" />
            </span>
          </h2>
          <p className="mt-6 text-lg text-muted-foreground">
            We scanned the same receipt with Plainpage and CamScanner on the same budget phone. Plainpage
            finished in about a third of the time, and it didn’t stop to ask for a tap.
          </p>
        </div>

        <div
          ref={ref}
          className="reveal mt-12 grid items-start gap-8 lg:grid-cols-[1.4fr_1fr] lg:gap-10"
          style={{ "--delay": "100ms" } as React.CSSProperties}
        >
          {/* The test sheet */}
          <div className="paper ink relative rotate-[-0.6deg] rounded-md px-5 pt-6 pb-4 sm:px-7">
            <Tape className="-top-3 left-8 rotate-[-6deg]" />
            <Tape className="-top-3 right-8 rotate-[5deg]" />
            <div className="flex flex-wrap items-center justify-between gap-2 border-b-2 border-dashed border-border pb-3">
              <p className="font-mono text-xs tracking-wider text-muted-foreground uppercase">
                Speed test · photo → saved page
              </p>
              <button
                type="button"
                onClick={replay}
                className={cn(
                  "ink-sm inline-flex items-center gap-1.5 rounded-lg bg-card px-2.5 py-1 text-sm font-medium transition",
                  finished ? "opacity-100" : "pointer-events-none opacity-0",
                )}
                tabIndex={finished ? 0 : -1}
              >
                <RotateCcw className="size-3.5" /> Race again
              </button>
            </div>
            <div className="divide-y-2 divide-dashed divide-border" key={runId}>
              <Lane
                name="Plainpage"
                icon={<LogoMark className="size-10 shrink-0" />}
                t={t}
                finish={US}
                status={usStatus}
                ours
              />
              <Lane
                name="CamScanner"
                icon={
                  <span className="flex size-10 shrink-0 items-center justify-center rounded-[10px] border-2 border-line bg-secondary text-sm font-bold text-muted-foreground">
                    CS
                  </span>
                }
                t={t}
                finish={THEM}
                status={themStatus}
              />
            </div>
            <p className="pt-2 font-mono text-[11px] text-muted-foreground">Plays in real time · same phone · phone offline</p>
          </div>

          {/* Sticky note */}
          <div className="ink relative rotate-[2deg] bg-marker p-7 text-[#2b1f00] sm:p-8">
            <Tape className="-top-3 left-1/2 -translate-x-1/2 rotate-[-3deg] bg-white/55" />
            <p className="font-heading text-8xl leading-none font-semibold">3×</p>
            <p className="hand mt-2 text-4xl text-[#2b1f00]">faster!</p>
            <p className="mt-4 text-base leading-relaxed text-[#3d2e05]">
              Everything happens on the phone, so there’s no upload, no ad to wait through and no extra
              confirm step. Tap <em>Keep</em> and the page is ready instantly.
            </p>
          </div>
        </div>

        <div className="mt-10 grid grid-cols-2 gap-5 lg:grid-cols-4">
          {speedStats.map((s, i) => (
            <div
              key={s.title}
              className="reveal"
              style={{ "--delay": `${150 + i * 80}ms` } as React.CSSProperties}
            >
              <div
                className="paper ink ink-lift relative h-full rounded-md p-5 sm:p-6"
                style={{ transform: `rotate(${[-1.2, 0.8, -0.6, 1.1][i]}deg)` }}
              >
                {i % 2 === 0 && <Tape className="-top-3 left-1/2 w-16 -translate-x-1/2 rotate-[-4deg]" />}
                <p className="font-heading text-4xl font-semibold sm:text-5xl">
                  {s.big}
                  <span className="ml-1.5 font-sans text-base font-medium text-muted-foreground">{s.unit}</span>
                </p>
                <p className="mt-3 text-sm font-semibold">{s.title}</p>
                <dl className="mt-4 space-y-1.5 border-t-2 border-dashed border-border pt-3 text-xs sm:text-sm">
                  <div className="flex justify-between gap-2">
                    <dt className="text-muted-foreground">Plainpage</dt>
                    <dd className="font-bold text-success tabular-nums">{s.us}</dd>
                  </div>
                  <div className="flex justify-between gap-2">
                    <dt className="text-muted-foreground">CamScanner</dt>
                    <dd className="text-muted-foreground tabular-nums">{s.them}</dd>
                  </div>
                </dl>
              </div>
            </div>
          ))}
        </div>

        <div className="mt-10 flex flex-col gap-3 sm:flex-row sm:items-start sm:justify-between">
          <p className="max-w-3xl text-xs leading-relaxed text-muted-foreground">{methodNote}</p>
          <HandNote className="shrink-0 text-2xl" rotate={-4}>
            measured, not guessed
          </HandNote>
        </div>
      </div>
    </section>
  )
}

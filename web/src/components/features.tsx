import { FileText, Images, Layers, RotateCw, ScanLine, Search, Sparkles, Wand2 } from "lucide-react"
import type { ReactNode } from "react"
import { BeforeAfter } from "@/components/before-after"
import { Eyebrow, HandNote, MarkerArrow, Tape } from "@/components/paper"
import { cn } from "@/lib/utils"

function Tile({
  icon,
  title,
  children,
  className,
  delay = 0,
  tilt = 0,
  tape,
  visual,
}: {
  icon: ReactNode
  title: string
  children: ReactNode
  className?: string
  delay?: number
  tilt?: number
  tape?: "left" | "right" | "center"
  visual?: ReactNode
}) {
  return (
    <div className={cn("reveal", className)} style={{ "--delay": `${delay}ms` } as React.CSSProperties}>
      <article
        className="paper ink ink-lift relative flex h-full flex-col rounded-md p-6 sm:p-7"
        style={{ transform: `rotate(${tilt}deg)` }}
      >
        {tape === "left" && <Tape className="-top-3 left-6 rotate-[-8deg]" />}
        {tape === "right" && <Tape className="-top-3 right-6 rotate-[7deg]" />}
        {tape === "center" && <Tape className="-top-3 left-1/2 -translate-x-1/2 rotate-[-3deg]" />}
        <span className="flex size-11 items-center justify-center rounded-lg border-2 border-line bg-accent text-accent-foreground">
          {icon}
        </span>
        <h3 className="mt-5 text-2xl font-medium">{title}</h3>
        <p className="mt-2 leading-relaxed text-muted-foreground">{children}</p>
        {visual && <div className="mt-6 flex flex-1 flex-col *:flex-1">{visual}</div>}
      </article>
    </div>
  )
}

function MiniPage({ className }: { className?: string }) {
  return (
    <div className={cn("h-20 w-16 rounded-[3px] border-2 border-line bg-white p-2", className)}>
      <div className="h-1.5 w-7 rounded-sm bg-[#161b2e]" />
      <div className="mt-2 space-y-1">
        <div className="h-1 w-10 rounded-sm bg-[#161b2e]/50" />
        <div className="h-1 w-9 rounded-sm bg-[#161b2e]/50" />
        <div className="h-1 w-10 rounded-sm bg-[#161b2e]/50" />
        <div className="h-1 w-6 rounded-sm bg-[#161b2e]/50" />
      </div>
    </div>
  )
}

function StraightenVisual() {
  return (
    <div className="flex items-center justify-center gap-4 rounded-md border-2 border-dashed border-border bg-background py-6">
      <MiniPage className="rotate-[-24deg] opacity-80" />
      <MarkerArrow className="on h-8 w-12 rotate-[30deg]" />
      <MiniPage />
    </div>
  )
}

function PdfVisual() {
  return (
    <div className="flex items-center justify-center gap-5 rounded-md border-2 border-dashed border-border bg-background py-6">
      <div className="relative h-24 w-20 rounded-[3px] border-2 border-line bg-white p-2.5">
        <span className="absolute -top-2 -right-3 rounded border-2 border-line bg-[#d93a3a] px-1 text-[10px] font-bold text-white">
          PDF
        </span>
        <div className="mt-2 space-y-1.5">
          <div className="h-1 w-12 rounded-sm bg-[#161b2e]/50" />
          <div className="h-2.5 w-12 rounded-sm bg-[#2747c7]/25 ring-1 ring-[#2747c7]/50" />
          <div className="h-1 w-10 rounded-sm bg-[#161b2e]/50" />
          <div className="h-1 w-12 rounded-sm bg-[#161b2e]/50" />
        </div>
      </div>
      <HandNote className="text-2xl" rotate={-6}>
        select text!
      </HandNote>
    </div>
  )
}

function AutoCaptureVisual() {
  return (
    <div className="relative flex h-full min-h-48 items-center justify-center overflow-hidden rounded-md border-2 border-line bg-night">
      <div className="relative -mt-6 h-36 w-28 rotate-[-4deg] rounded-sm bg-[#ecebe6]">
        <div className="space-y-1.5 p-3">
          <div className="h-2 w-10 rounded-sm bg-[#3b3b3b]" />
          <div className="h-1 w-16 rounded-sm bg-[#3b3b3b]/60" />
          <div className="h-1 w-14 rounded-sm bg-[#3b3b3b]/60" />
          <div className="h-1 w-16 rounded-sm bg-[#3b3b3b]/60" />
        </div>
        <div className="scan-border absolute -inset-1.5 rounded-sm border-[2.5px]" />
      </div>
      <div className="absolute bottom-3 left-1/2 flex -translate-x-1/2 items-center gap-1.5 rounded-full bg-black/50 px-2.5 py-1 text-[11px] text-white">
        <span className="size-1.5 rounded-full bg-steady" /> Hold steady…
      </div>
    </div>
  )
}

function SearchVisual() {
  return (
    <div className="rounded-md border-2 border-dashed border-border bg-background p-4">
      <div className="flex items-center gap-2 rounded-lg border-2 border-line bg-card px-3 py-2 text-sm">
        <Search className="size-4 text-muted-foreground" />
        <span>invoice 2026</span>
        <span className="ml-0.5 h-4 w-px animate-pulse bg-foreground" />
      </div>
      <ul className="mt-3 space-y-2 text-sm">
        <li className="flex items-center gap-3 rounded-xl bg-card p-2.5">
          <FileText className="size-4 text-primary" />
          <span>
            Office supplies <span className="rounded bg-marker-soft px-1">invoice</span> ·{" "}
            <span className="rounded bg-marker-soft px-1">2026</span>
          </span>
        </li>
        <li className="flex items-center gap-3 rounded-xl p-2.5 text-muted-foreground">
          <FileText className="size-4" />
          Water bill, March <span className="rounded bg-marker-soft px-1 text-foreground">2026</span>
        </li>
      </ul>
    </div>
  )
}

export function Features() {
  return (
    <section id="features" className="relative py-20 sm:py-28">
      <div className="mx-auto max-w-6xl px-4 sm:px-6">
        <div className="reveal max-w-2xl">
          <Eyebrow>everything you need</Eyebrow>
          <h2 className="mt-4 text-4xl leading-[1.05] font-medium sm:text-5xl">
            A small app that does the <span className="italic">whole job.</span>
          </h2>
          <p className="mt-5 text-lg text-muted-foreground">
            Big buttons, plain words and smart help at every step. It all works without signal, so it
            works anywhere.
          </p>
        </div>

        <div className="mt-14 grid gap-7 md:grid-cols-6">
          <Tile
            className="md:col-span-3"
            tilt={-0.8}
            tape="left"
            icon={<ScanLine className="size-5" />}
            title="It takes the photo for you"
            visual={<AutoCaptureVisual />}
          >
            The outline finds the page and turns green. Hold still and it snaps. Batch mode keeps going, so a
            ten-page contract takes seconds.
          </Tile>
          <Tile
            className="md:col-span-3"
            delay={80}
            tilt={0.7}
            tape="right"
            icon={<Wand2 className="size-5" />}
            title="Shadows gone, paper white"
            visual={<BeforeAfter />}
          >
            Lamp shadows and yellow light are cleaned away, and the ink stays crisp. Drag to compare.
          </Tile>
          <Tile
            className="md:col-span-2"
            delay={0}
            tilt={0.6}
            icon={<Search className="size-5" />}
            title="Find any scan by its words"
            visual={<SearchVisual />}
          >
            Plainpage reads the text on every page. Copy it, or search all your scans.
          </Tile>
          <Tile
            className="md:col-span-2"
            delay={80}
            tilt={-0.5}
            tape="center"
            icon={<RotateCw className="size-5" />}
            title="Straightens itself"
            visual={<StraightenVisual />}
          >
            Crooked, sideways or upside down? It flattens the page and turns it the right way up for you.
          </Tile>
          <Tile
            className="md:col-span-2"
            delay={160}
            tilt={0.9}
            icon={<FileText className="size-5" />}
            title="PDFs anyone can open"
            visual={<PdfVisual />}
          >
            Share a clean PDF you can search and select text in. A4, Letter or fit to page, full quality or
            a smaller file.
          </Tile>
          <Tile className="md:col-span-2" delay={0} tilt={-0.7} icon={<Images className="size-5" />} title="Or save to your gallery">
            Save every page as a picture in your phone’s gallery, ready to send in any chat.
          </Tile>
          <Tile className="md:col-span-2" delay={80} tilt={0.5} tape="left" icon={<Layers className="size-5" />} title="Easy to fix later">
            Move corners with a magnifier, rotate, reorder pages, or undo a delete. The original photo is
            always kept.
          </Tile>
          <Tile className="md:col-span-2" delay={160} tilt={-0.6} icon={<Sparkles className="size-5" />} title="Five looks, one tap">
            Original, Enhanced, Bold, Gray or Black &amp; white, each with a live preview.
          </Tile>
        </div>
      </div>
    </section>
  )
}

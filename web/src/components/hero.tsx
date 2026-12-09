import { Download, Zap } from "lucide-react"
import { HandNote, MarkerArrow, Tape, tornEdge } from "@/components/paper"
import { PhoneScan } from "@/components/phone-scan"
import { buttonVariants } from "@/components/ui/button"
import { useRelease } from "@/hooks/use-release"
import { links } from "@/lib/site"
import { cn } from "@/lib/utils"

const receiptEdge = tornEdge({ teeth: 18, depth: 2.4, seed: 7 })

function Receipt() {
  return (
    <div aria-hidden="true" className="absolute bottom-6 -left-4 z-10 w-40 rotate-[-9deg] sm:-left-16 sm:w-44">
      <Tape className="-top-3 left-1/2 w-16 -translate-x-1/2 rotate-[4deg]" />
      <div className="ink-drop">
      <div className="paper relative px-4 pt-5 pb-8 font-mono text-[10px] leading-5" style={{ clipPath: receiptEdge }}>
        <p className="text-center text-xs font-bold tracking-[0.2em]">RECEIPT</p>
        <p className="mb-2 text-center text-[10px] opacity-60">#0042 · 09/12/2026</p>
        <div className="flex justify-between"><span>Notebook</span><span>45.00</span></div>
        <div className="flex justify-between"><span>Gel pens ×3</span><span>30.00</span></div>
        <div className="flex justify-between"><span>Masking tape</span><span>12.00</span></div>
        <div className="flex justify-between"><span>Stapler</span><span>98.00</span></div>
        <div className="mt-2 flex justify-between border-t border-dashed border-current/30 pt-2 font-bold">
          <span>TOTAL</span>
          <span>185.00</span>
        </div>
      </div>
      </div>
    </div>
  )
}

export function Hero() {
  const release = useRelease()

  return (
    <section id="top" className="graph relative overflow-hidden">
      <div
        aria-hidden="true"
        className="pointer-events-none absolute inset-x-0 bottom-0 h-24 bg-gradient-to-b from-transparent to-background"
      />

      <div className="relative mx-auto grid max-w-6xl items-center gap-14 px-4 pt-10 pb-20 sm:px-6 md:pt-16 lg:grid-cols-[1.1fr_0.9fr] lg:gap-8 lg:pb-28">
        <div>
          <a
            href="#speed"
            className="ink-sm ink-lift inline-flex rotate-[-1.5deg] items-center gap-2 rounded-lg bg-marker px-3 py-1.5 text-sm font-semibold text-[#2b1f00]"
          >
            <Zap className="size-4" /> 3× faster than CamScanner
          </a>

          <h1 className="mt-7 text-[2.75rem] leading-[1.02] font-medium sm:text-6xl lg:text-[4.5rem]">
            Clean scans.
            <br />
            No ads.
            <br />
            <span className="marker italic">Nothing leaves</span> <span className="italic">your phone.</span>
          </h1>

          <p className="mt-6 max-w-xl text-lg leading-relaxed text-muted-foreground sm:text-xl">
            Point your phone at a page. Plainpage takes the photo for you, straightens it, cleans it up
            and makes it searchable. No account, no watermark, no waiting.
          </p>

          <div className="mt-8 flex flex-col gap-4 sm:flex-row sm:items-center">
            <a href={links.apk} className={cn(buttonVariants({ variant: "ink", size: "xl" }))}>
              <Download />
              Download for Android
            </a>
            <a href="#speed" className={cn(buttonVariants({ variant: "paper", size: "xl" }))}>
              See how fast it is
            </a>
          </div>

          <p className="mt-5 text-sm text-muted-foreground">
            Free forever · Android 7.0+ · English &amp; Filipino
            {release ? (
              <>
                {" "}
                · Version {release.version}
                {release.sizeMb ? ` · ${release.sizeMb} MB` : ""}
              </>
            ) : (
              " · about 34 MB"
            )}
          </p>
        </div>

        <div className="relative mx-auto w-full max-w-[19rem] sm:max-w-[21rem] lg:max-w-[22rem]">
          <Receipt />

          <div className="sticker relative rotate-[3deg]">
            <PhoneScan />
          </div>
          <Tape className="-top-2 left-1/2 -translate-x-1/2 rotate-[-4deg]" />

          {/* Sticky note */}
          <div className="ink-sm absolute top-28 -right-3 rotate-[6deg] bg-marker px-3 pt-2 pb-3 text-[#2b1f00] sm:-right-10">
            <p className="hand text-4xl text-[#2b1f00]">0</p>
            <p className="hand text-xl text-[#2b1f00]">ads, ever</p>
          </div>

          {/* Marker note pointing at the saved page */}
          <div className="absolute -right-2 -bottom-12 hidden items-start gap-1 sm:flex lg:-right-20">
            <MarkerArrow className="on -mt-8" flip />
            <HandNote className="text-3xl" rotate={-6}>
              saved in 2 s!
            </HandNote>
          </div>
        </div>
      </div>
    </section>
  )
}

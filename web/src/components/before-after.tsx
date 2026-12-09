import { useId, useState } from "react"

function Page({ clean }: { clean: boolean }) {
  return (
    <div
      className="absolute inset-0 px-6 pt-14 pb-6 sm:px-8"
      style={{
        background: clean
          ? "#ffffff"
          : "radial-gradient(ellipse at 85% 95%, rgba(30,35,50,.45), transparent 60%), linear-gradient(160deg, #f3efdf 0%, #dcd8c8 55%, #aeada4 100%)",
      }}
    >
      <div className="h-3 w-20 rounded-sm" style={{ background: clean ? "#111" : "#4b4d52" }} />
      <div className="mt-4 space-y-2">
        {[92, 78, 86, 64].map((w, i) => (
          <div key={i} className="h-1.5 rounded-sm" style={{ width: `${w}%`, background: clean ? "#1c2230" : "#6a6c70" }} />
        ))}
      </div>
      <div className="mt-5 space-y-2">
        {[88, 95, 70].map((w, i) => (
          <div key={i} className="h-1.5 rounded-sm" style={{ width: `${w}%`, background: clean ? "#1c2230" : "#6a6c70" }} />
        ))}
      </div>
      <div className="mt-5 flex items-end justify-between">
        <div className="space-y-2">
          <div className="h-1.5 w-24 rounded-sm" style={{ background: clean ? "#1c2230" : "#6a6c70" }} />
          <div className="h-1.5 w-16 rounded-sm" style={{ background: clean ? "#1c2230" : "#6a6c70" }} />
        </div>
        <div
          className="size-12 rounded-full border-2"
          style={{ borderColor: clean ? "#c62828" : "rgba(150,50,40,.6)" }}
        />
      </div>
    </div>
  )
}

/** Drag to compare a lamp-lit photo with the Enhanced result. */
export function BeforeAfter() {
  const [pos, setPos] = useState(55)
  const id = useId()

  return (
    <div className="relative">
      <div className="relative aspect-[4/3] overflow-hidden rounded-md border-2 border-line select-none">
        <Page clean={false} />
        <div className="absolute inset-0" style={{ clipPath: `inset(0 0 0 ${pos}%)` }}>
          <Page clean />
        </div>
        <div className="pointer-events-none absolute inset-y-0" style={{ left: `${pos}%` }}>
          <div className="absolute inset-y-0 -left-px w-0.5 bg-white shadow-[0_0_0_1px_rgba(0,0,0,.15)]" />
          <div className="absolute top-1/2 -left-4 flex size-8 -translate-y-1/2 items-center justify-center rounded-full border-2 border-[#161b2e] bg-white text-[#161b2e] shadow-[2px_2px_0_#161b2e]">
            <svg viewBox="0 0 24 24" className="size-4" fill="none" stroke="currentColor" strokeWidth="2.2" strokeLinecap="round" aria-hidden="true">
              <path d="M9 6l-5 6 5 6M15 6l5 6-5 6" />
            </svg>
          </div>
        </div>
        <span className="absolute top-3 left-3 rounded-full bg-black/55 px-2.5 py-1 text-xs font-medium text-white">
          Photo
        </span>
        <span className="absolute top-3 right-3 rounded-full bg-primary px-2.5 py-1 text-xs font-medium text-primary-foreground">
          Enhanced
        </span>
      </div>
      <label htmlFor={id} className="sr-only">
        Compare the original photo with the cleaned-up scan
      </label>
      <input
        id={id}
        type="range"
        min={0}
        max={100}
        value={pos}
        onChange={(e) => setPos(Number(e.target.value))}
        className="absolute inset-0 h-full w-full cursor-ew-resize opacity-0"
      />
    </div>
  )
}

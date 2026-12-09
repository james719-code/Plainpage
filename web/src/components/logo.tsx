import { cn } from "@/lib/utils"

/** The Plainpage app icon: a page with a marker-highlighted line inside scan corners. */
export function LogoMark({ className }: { className?: string }) {
  return (
    <svg viewBox="18 18 72 72" aria-hidden="true" className={cn("size-8", className)}>
      <defs>
        <linearGradient id="pp-g" x1="0" y1="0" x2="1" y2="1">
          <stop offset="0" stopColor="#3355D6" />
          <stop offset=".6" stopColor="#2747C7" />
        </linearGradient>
      </defs>
      <rect x="18" y="18" width="72" height="72" rx="17" fill="url(#pp-g)" />
      <path
        d="M42.5 35h17.5l9 9v26.5a2.5 2.5 0 0 1-2.5 2.5h-24a2.5 2.5 0 0 1-2.5-2.5v-33a2.5 2.5 0 0 1 2.5-2.5z"
        fill="#fff"
      />
      <path d="M60 35v6.5a2.5 2.5 0 0 0 2.5 2.5h6.5z" fill="#C3CDF3" />
      <rect x="42" y="48.5" width="23" height="6.5" rx="2" fill="#F2C14E" />
      <path d="M45 51.75h16M45 59h18M45 65.5h11" stroke="#2747C7" strokeWidth="2.6" strokeLinecap="round" />
      <path
        d="M29 38v-6a3 3 0 0 1 3-3h6M70 29h6a3 3 0 0 1 3 3v6M79 70v6a3 3 0 0 1-3 3h-6M38 79h-6a3 3 0 0 1-3-3v-6"
        fill="none"
        stroke="#fff"
        strokeOpacity=".85"
        strokeWidth="3.2"
        strokeLinecap="round"
        strokeLinejoin="round"
      />
    </svg>
  )
}

export function Logo({ className }: { className?: string }) {
  return (
    <span className={cn("inline-flex items-center gap-2.5", className)}>
      <LogoMark />
      <span className="font-heading text-xl font-semibold tracking-tight">Plainpage</span>
    </span>
  )
}

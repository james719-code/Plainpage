import { useEffect, useState } from "react"
import { Download, Menu, X } from "lucide-react"
import { Logo } from "@/components/logo"
import { buttonVariants } from "@/components/ui/button"
import { links } from "@/lib/site"
import { cn } from "@/lib/utils"

const items = [
  { href: "#speed", label: "Speed" },
  { href: "#features", label: "Features" },
  { href: "#privacy", label: "Privacy" },
  { href: "#install", label: "Install" },
  { href: "#faq", label: "FAQ" },
]

export function Nav() {
  const [scrolled, setScrolled] = useState(false)
  const [open, setOpen] = useState(false)

  useEffect(() => {
    const onScroll = () => setScrolled(window.scrollY > 8)
    onScroll()
    window.addEventListener("scroll", onScroll, { passive: true })
    return () => window.removeEventListener("scroll", onScroll)
  }, [])

  return (
    <header
      className={cn(
        "sticky top-0 z-50 transition-[background-color,border-color,backdrop-filter] duration-300",
        scrolled || open
          ? "border-b-2 border-line bg-background/90 backdrop-blur-xl"
          : "border-b border-transparent",
      )}
    >
      <div className="mx-auto flex h-16 max-w-6xl items-center justify-between gap-4 px-4 sm:px-6">
        <a href="#top" aria-label="Plainpage home" className="rounded-lg">
          <Logo />
        </a>

        <nav aria-label="Sections" className="hidden items-center gap-1 md:flex">
          {items.map((i) => (
            <a
              key={i.href}
              href={i.href}
              className="rounded-lg px-3.5 py-2 text-sm font-medium text-muted-foreground transition-colors hover:bg-secondary hover:text-foreground"
            >
              {i.label}
            </a>
          ))}
        </nav>

        <div className="flex items-center gap-2">
          <a
            href={links.apk}
            className={cn(buttonVariants({ variant: "ink" }), "h-10 px-4 text-sm shadow-[3px_3px_0_var(--line)]")}
          >
            <Download className="size-4" />
            <span>Download</span>
          </a>
          <button
            type="button"
            className="inline-flex size-10 items-center justify-center rounded-full text-foreground hover:bg-secondary md:hidden"
            aria-label={open ? "Close menu" : "Open menu"}
            aria-expanded={open}
            aria-controls="mobile-nav"
            onClick={() => setOpen((o) => !o)}
          >
            {open ? <X className="size-5" /> : <Menu className="size-5" />}
          </button>
        </div>
      </div>

      {open && (
        <nav id="mobile-nav" aria-label="Sections" className="border-t border-border/70 px-4 pt-2 pb-4 md:hidden">
          {items.map((i) => (
            <a
              key={i.href}
              href={i.href}
              onClick={() => setOpen(false)}
              className="block rounded-xl px-3 py-3 text-base font-medium hover:bg-secondary"
            >
              {i.label}
            </a>
          ))}
        </nav>
      )}
    </header>
  )
}

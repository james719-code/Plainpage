import { Features } from "@/components/features"
import { Hero } from "@/components/hero"
import { Nav } from "@/components/nav"
import { Faq, Footer, Install, Privacy, Promises, Steps } from "@/components/sections"
import { Speed } from "@/components/speed"
import { useRevealAll } from "@/hooks/use-in-view"

export default function App() {
  useRevealAll()

  return (
    <div className="grain min-h-dvh">
      <a
        href="#main"
        className="sr-only z-[60] rounded-lg bg-card px-3 py-2 focus:not-sr-only focus:fixed focus:top-3 focus:left-3"
      >
        Skip to content
      </a>
      <Nav />
      <main id="main">
        <Hero />
        <Promises />
        <Speed />
        <Features />
        <Steps />
        <Privacy />
        <Install />
        <Faq />
      </main>
      <Footer />
    </div>
  )
}

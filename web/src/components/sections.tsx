import {
  BadgeCheck,
  Camera,
  Check,
  Code2,
  Download,
  Hand,
  Lock,
  MapPin,
  Mic,
  Share2,
  ShieldCheck,
  Smartphone,
  Wifi,
  WifiOff,
} from "lucide-react"
import { Logo } from "@/components/logo"
import { Eyebrow, HandNote, MarkerArrow, Tape } from "@/components/paper"
import { Accordion, AccordionContent, AccordionItem, AccordionTrigger } from "@/components/ui/accordion"
import { buttonVariants } from "@/components/ui/button"
import { links } from "@/lib/site"
import { cn } from "@/lib/utils"

/* ─── Promise strip: a row of label stickers ───────────────────────────────────── */

const promises = [
  "No ads, ever",
  "No account",
  "No watermark",
  "Works offline",
  "Only asks for the camera",
  "Free and open source",
  "English & Filipino",
  "Light and dark themes",
]

export function Promises() {
  const row = [...promises, ...promises]
  return (
    <section aria-label="What Plainpage promises" className="border-y-2 border-line bg-marker py-5 dark:bg-paper-2">
      <div className="relative overflow-hidden">
        <ul className="flex w-max animate-marquee items-center gap-4 py-1 hover:[animation-play-state:paused]">
          {row.map((p, i) => (
            <li
              key={i}
              aria-hidden={i >= promises.length}
              className="paper ink-sm flex items-center gap-2 rounded-md px-4 py-2 text-sm font-semibold whitespace-nowrap"
              style={{ transform: `rotate(${i % 3 === 0 ? -1.5 : i % 3 === 1 ? 1 : -0.5}deg)` }}
            >
              <Check className="size-4 text-success" strokeWidth={3} /> {p}
            </li>
          ))}
        </ul>
      </div>
    </section>
  )
}

/* ─── Three steps ───────────────────────────────────────────────────────────────── */

const steps = [
  {
    icon: Smartphone,
    title: "Point",
    text: "Open Plainpage and point it at any page: a receipt, a form, a whole contract.",
  },
  {
    icon: Hand,
    title: "Hold still",
    text: "The outline turns green and the photo is taken for you. Straightened and cleaned in about two seconds.",
  },
  {
    icon: Share2,
    title: "Share",
    text: "Send a clean PDF or pictures to any app. Or keep them and find them later by their words.",
  },
]

export function Steps() {
  return (
    <section className="graph border-y-2 border-line py-20 sm:py-24">
      <div className="mx-auto max-w-6xl px-4 sm:px-6">
        <div className="reveal mx-auto max-w-2xl text-center">
          <Eyebrow>how it works</Eyebrow>
          <h2 className="mt-4 text-4xl font-medium sm:text-5xl">
            Three steps. <span className="italic">No learning curve.</span>
          </h2>
        </div>
        <ol className="relative mt-14 grid gap-12 md:grid-cols-3 md:gap-6">
          <svg
            aria-hidden="true"
            viewBox="0 0 600 20"
            preserveAspectRatio="none"
            className="absolute top-7 right-[17%] left-[17%] hidden h-5 w-[66%] text-line md:block"
          >
            <path d="M0 10 C 100 2, 200 18, 300 10 S 500 2, 600 10" fill="none" stroke="currentColor" strokeWidth="2" strokeDasharray="7 7" vectorEffect="non-scaling-stroke" />
          </svg>
          {steps.map((s, i) => (
            <li
              key={s.title}
              className="reveal relative text-center"
              style={{ "--delay": `${i * 120}ms` } as React.CSSProperties}
            >
              <div
                className="paper ink relative mx-auto flex size-16 items-center justify-center rounded-lg"
                style={{ transform: `rotate(${[-4, 3, -2][i]}deg)` }}
              >
                <s.icon className="size-7 text-primary" />
                <span className="hand absolute -top-4 -right-4 flex size-9 items-center justify-center rounded-full border-2 border-line bg-marker text-2xl text-[#2b1f00]">
                  {i + 1}
                </span>
              </div>
              <h3 className="mt-6 text-2xl font-medium">{s.title}</h3>
              <p className="mx-auto mt-2 max-w-xs leading-relaxed text-muted-foreground">{s.text}</p>
            </li>
          ))}
        </ol>
      </div>
    </section>
  )
}

/* ─── Privacy ───────────────────────────────────────────────────────────────────── */

const perms = [
  { icon: Camera, name: "Camera", note: "To scan pages", on: true },
  { icon: Wifi, name: "Internet", note: "Not requested", on: false },
  { icon: MapPin, name: "Location", note: "Not requested", on: false },
  { icon: Mic, name: "Microphone & contacts", note: "Not requested", on: false },
]

export function Privacy() {
  return (
    <section id="privacy" className="py-20 sm:py-28">
      <div className="mx-auto grid max-w-6xl items-center gap-14 px-4 sm:px-6 lg:grid-cols-2 lg:gap-16">
        <div className="reveal">
          <Eyebrow>private by design</Eyebrow>
          <h2 className="mt-4 text-4xl leading-[1.05] font-medium sm:text-5xl">
            Your papers stay <span className="marker italic">on your phone.</span>
          </h2>
          <p className="mt-5 text-lg text-muted-foreground">
            Plainpage can’t go online, even if it wanted to. Your IDs, bills and contracts are never uploaded
            anywhere. They leave your phone only when you share them.
          </p>
          <ul className="mt-8 space-y-4">
            {[
              { icon: WifiOff, t: "No internet access at all, so nothing can be sent." },
              { icon: ShieldCheck, t: "No tracking, no analytics, no ad networks." },
              { icon: Lock, t: "Scans are kept in the app’s private space and left out of cloud backup." },
              { icon: BadgeCheck, t: "Open source: anyone can check what it does." },
            ].map(({ icon: I, t }) => (
              <li key={t} className="flex gap-3">
                <span className="mt-0.5 flex size-7 shrink-0 items-center justify-center rounded-md border-2 border-line bg-success-soft text-success">
                  <I className="size-4" />
                </span>
                <span className="leading-relaxed">{t}</span>
              </li>
            ))}
          </ul>
        </div>

        <div className="reveal relative mx-auto w-full max-w-md" style={{ "--delay": "120ms" } as React.CSSProperties}>
          <div className="paper ink relative rotate-[1.5deg] rounded-md p-3">
            <Tape className="-top-3 left-10 rotate-[-6deg]" />
            <Tape className="-top-3 right-10 rotate-[8deg]" />
            <div className="flex items-center gap-3 px-3 pt-4 pb-3">
              <span className="flex size-8 items-center justify-center rounded-md border-2 border-line bg-secondary">
                <Lock className="size-4" />
              </span>
              <div>
                <p className="font-semibold">App permissions</p>
                <p className="text-xs text-muted-foreground">Plainpage</p>
              </div>
            </div>
            <ul className="divide-y-2 divide-dashed divide-border rounded-md border-2 border-line bg-background">
              {perms.map((p) => (
                <li key={p.name} className="flex items-center gap-4 px-4 py-4">
                  <p.icon className={cn("size-5", p.on ? "text-foreground" : "text-muted-foreground/60")} />
                  <div className="flex-1">
                    <p className={cn("font-medium", !p.on && "text-muted-foreground")}>{p.name}</p>
                    <p className="text-sm text-muted-foreground">{p.note}</p>
                  </div>
                  <span
                    aria-hidden="true"
                    className={cn(
                      "relative h-6 w-11 rounded-full border-2 border-line",
                      p.on ? "bg-primary" : "bg-secondary",
                    )}
                  >
                    <span
                      className={cn(
                        "absolute top-[1px] size-[18px] rounded-full border-2 border-line bg-white",
                        p.on ? "left-[20px]" : "left-[1px]",
                      )}
                    />
                  </span>
                  <span className="sr-only">{p.on ? "Allowed" : "Not requested"}</span>
                </li>
              ))}
            </ul>
            <p className="px-3 py-3 text-center text-xs text-muted-foreground">
              CamScanner asks for 40 permissions. Plainpage asks for one.
            </p>
          </div>
          <div className="pointer-events-none absolute top-24 -left-4 hidden flex-col items-end sm:flex lg:-left-28">
            <HandNote className="text-3xl" rotate={-8}>
              just this one!
            </HandNote>
            <MarkerArrow className="on -mt-1 mr-2 rotate-[70deg]" />
          </div>
        </div>
      </div>
    </section>
  )
}

/* ─── Install ───────────────────────────────────────────────────────────────────── */

export function Install() {
  const items = [
    {
      title: "Download",
      body: (
        <>
          Tap <strong>Download for Android</strong> on your phone. For older phones, use the{" "}
          <a className="font-semibold text-primary underline underline-offset-2" href={links.apk32}>
            32-bit version
          </a>
          .
        </>
      ),
    },
    {
      title: "Allow the install",
      body: (
        <>
          Open the file. If Android asks, tap <em>Settings</em> and turn on <em>Allow from this source</em>, then
          go back.
        </>
      ),
    },
    {
      title: "Start scanning",
      body: <>Open Plainpage. A short tour shows you around, and you’re ready.</>,
    },
  ]

  return (
    <section id="install" className="py-20 sm:py-28">
      <div className="mx-auto max-w-6xl px-4 sm:px-6">
        <div className="reveal ink relative rounded-xl bg-[#2747c7] px-6 py-14 text-white sm:px-12 sm:py-16 dark:bg-[#1b2559]">
          <div
            aria-hidden="true"
            className="pointer-events-none absolute inset-0 rounded-xl opacity-[0.12] [background-image:linear-gradient(white_1px,transparent_1px),linear-gradient(90deg,white_1px,transparent_1px)] [background-size:24px_24px]"
          />
          <div className="relative grid gap-12 lg:grid-cols-[1fr_1.1fr] lg:items-center">
            <div>
              <h2 className="text-4xl leading-[1.05] font-medium sm:text-5xl">
                Install in <span className="italic text-marker">under a minute.</span>
              </h2>
              <p className="mt-4 max-w-md text-lg text-white/80">
                Plainpage comes straight from its makers on GitHub, so Android asks you to allow it once.
              </p>
              <div className="mt-8 flex flex-col gap-4 sm:flex-row">
                <a href={links.apk} className={cn(buttonVariants({ variant: "paper", size: "xl" }), "text-[#14246b]")}>
                  <Download /> Download for Android
                </a>
                <a
                  href={links.releases}
                  className="inline-flex h-13 items-center justify-center rounded-xl border-2 border-white/50 px-6 text-base font-semibold transition hover:bg-white/10"
                >
                  All versions
                </a>
              </div>
            </div>
            <ol className="space-y-5">
              {items.map((it, i) => (
                <li
                  key={it.title}
                  className="paper ink relative flex gap-4 rounded-md p-5"
                  style={{ transform: `rotate(${[-1, 0.8, -0.5][i]}deg)` }}
                >
                  {i === 0 && <Tape className="-top-3 right-8 rotate-[6deg]" />}
                  <span className="hand flex size-10 shrink-0 items-center justify-center rounded-full border-2 border-line bg-marker text-2xl text-[#2b1f00]">
                    {i + 1}
                  </span>
                  <div>
                    <h3 className="font-sans text-lg font-semibold tracking-normal">{it.title}</h3>
                    <p className="mt-1 text-muted-foreground">{it.body}</p>
                  </div>
                </li>
              ))}
            </ol>
          </div>
        </div>
      </div>
    </section>
  )
}

/* ─── FAQ: a notebook page ─────────────────────────────────────────────────────── */

const faqs = [
  {
    q: "Is it really free? What’s the catch?",
    a: "There isn’t one. Plainpage is an open-source project with no ads, no paid tier and no data collection. It’s light because it does one job well.",
  },
  {
    q: "Is it really faster than CamScanner?",
    a: "On our test it was. With the same receipt on the same budget phone, Plainpage went from photo to a saved page in about 2 seconds. CamScanner took about 6.5 seconds, including a tap to confirm. Plainpage also opens about twice as fast and is about a seventh of the download size.",
  },
  {
    q: "Does it work without internet?",
    a: "Yes, always. Plainpage has no internet access at all, so it works the same in a basement, on a plane or with mobile data off.",
  },
  {
    q: "Which languages can it read?",
    a: "Text search and copy work for languages written in the Latin alphabet, like English, Filipino, Spanish, French, German, Indonesian and Vietnamese. Scanning and PDFs work for any language. The app itself is in English and Filipino.",
  },
  {
    q: "Where are my scans kept?",
    a: "Only on your phone, inside the app. To keep a copy somewhere else, share the PDF to wherever you keep your files. Uninstalling the app deletes the scans.",
  },
  {
    q: "Why isn’t it on the Play Store?",
    a: "Sharing it on GitHub keeps the project simple and free. It doesn’t need Google services, so it also runs on phones without them.",
  },
  {
    q: "How do I update?",
    a: "Download the newest version from this page and install it over the old one. Your scans are kept.",
  },
]

export function Faq() {
  return (
    <section id="faq" className="graph border-t-2 border-line py-20 sm:py-28">
      <div className="mx-auto grid max-w-6xl gap-12 px-4 sm:px-6 lg:grid-cols-[0.8fr_1.2fr] lg:gap-16">
        <div className="reveal">
          <Eyebrow>questions</Eyebrow>
          <h2 className="mt-4 text-4xl leading-[1.05] font-medium sm:text-5xl">
            Good to <span className="italic">know.</span>
          </h2>
          <p className="mt-4 text-muted-foreground">
            Something else?{" "}
            <a className="font-medium text-primary underline underline-offset-2" href={links.issues}>
              Ask on GitHub
            </a>
            .
          </p>
        </div>
        <div className="reveal relative">
          <Tape className="-top-3 left-1/2 w-28 -translate-x-1/2 rotate-[-2deg]" />
          <div className="paper ink notebook rotate-[-0.5deg] rounded-md py-2 pr-3 pl-14 sm:pr-5">
            <Accordion>
              {faqs.map((f) => (
                <AccordionItem key={f.q} value={f.q} className="border-dashed border-border not-last:border-b-2">
                  <AccordionTrigger className="py-5 text-base font-semibold hover:no-underline sm:text-lg">
                    {f.q}
                  </AccordionTrigger>
                  <AccordionContent className="pb-5 text-base leading-relaxed text-muted-foreground">
                    <p>{f.a}</p>
                  </AccordionContent>
                </AccordionItem>
              ))}
            </Accordion>
          </div>
        </div>
      </div>
    </section>
  )
}

/* ─── Footer ────────────────────────────────────────────────────────────────────── */

export function Footer() {
  return (
    <footer className="border-t-2 border-line py-12">
      <div className="mx-auto grid max-w-6xl gap-10 px-4 sm:px-6 md:grid-cols-[1.3fr_1fr_1fr]">
        <div>
          <Logo />
          <p className="mt-3 max-w-xs text-muted-foreground">Clean scans. No ads. Nothing leaves your phone.</p>
          <a
            href={links.repo}
            className="mt-5 inline-flex items-center gap-2 text-sm font-medium text-muted-foreground hover:text-foreground"
          >
            <Code2 className="size-4" /> Source code
          </a>
        </div>
        <div>
          <h2 className="font-sans text-sm font-semibold tracking-normal">Project</h2>
          <ul className="mt-3 space-y-2 text-sm text-muted-foreground">
            <li>
              <a className="hover:text-foreground" href={links.releases}>
                Download &amp; release notes
              </a>
            </li>
            <li>
              <a className="hover:text-foreground" href={links.issues}>
                Report a problem
              </a>
            </li>
            <li>
              <a className="hover:text-foreground" href="#faq">
                FAQ
              </a>
            </li>
          </ul>
        </div>
        <div>
          <h2 className="font-sans text-sm font-semibold tracking-normal">Thanks to</h2>
          <p className="mt-3 text-sm leading-relaxed text-muted-foreground">
            Plainpage is built on open-source work from{" "}
            <a className="underline underline-offset-2 hover:text-foreground" href="https://github.com/DocsaidLab/DocAligner">
              DocAligner
            </a>
            ,{" "}
            <a className="underline underline-offset-2 hover:text-foreground" href="https://github.com/PaddlePaddle/PaddleOCR">
              PaddleOCR
            </a>{" "}
            and{" "}
            <a className="underline underline-offset-2 hover:text-foreground" href="https://github.com/microsoft/onnxruntime">
              ONNX Runtime
            </a>
            . Full credits are in the app under Settings → About.
          </p>
        </div>
      </div>
      <div className="mx-auto mt-10 flex max-w-6xl flex-col gap-2 px-4 text-xs text-muted-foreground sm:flex-row sm:items-center sm:justify-between sm:px-6">
        <span>CamScanner is a trademark of its owner. Plainpage is not affiliated with it.</span>
        <HandNote className="text-xl" rotate={-2}>
          made with care, not ads
        </HandNote>
      </div>
    </footer>
  )
}

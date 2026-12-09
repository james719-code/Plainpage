// The GitHub repository ("owner/name"). Set at build time by .github/workflows/pages.yml from
// GITHUB_REPOSITORY, so forks work without edits. Locally it stays a placeholder.
export const REPO: string = import.meta.env.VITE_REPO || "__REPO__"

const gh = `https://github.com/${REPO}`
export const links = {
  repo: gh,
  apk: `${gh}/releases/latest/download/Plainpage.apk`,
  apk32: `${gh}/releases/latest/download/Plainpage-32bit.apk`,
  releases: `${gh}/releases/latest`,
  issues: `${gh}/issues`,
}

/**
 * Head-to-head against CamScanner, measured on the same budget phone (Realme RMX3834) with the
 * same receipt photo, phone offline, December 2026. CamScanner 7.29.6, Plainpage 1.0 release build.
 * Times were read from screen recordings (±0.4 s). Keep these in sync with any new measurement.
 */
export const race = {
  plainpage: { seconds: 2.0, label: "Saved. No extra taps." },
  camscanner: { seconds: 6.5, label: "Preview, tap ✓, then save" },
}

export const speedStats = [
  {
    big: "3×",
    unit: "faster",
    title: "Photo to finished page",
    us: "2.0 s",
    them: "6.5 s",
  },
  {
    big: "2×",
    unit: "faster",
    title: "Open the app, ready to scan",
    us: "0.75 s",
    them: "1.7 s",
  },
  {
    big: "7×",
    unit: "smaller",
    title: "Download size",
    us: "34 MB",
    them: "239 MB",
  },
  {
    big: "0",
    unit: "ads",
    title: "Full-screen ads in 10 minutes",
    us: "none",
    them: "3",
  },
] as const

export const methodNote =
  "Measured in December 2026 on the same budget Android phone (Realme RMX3834), scanning the same receipt photo with the phone offline. CamScanner version 7.29.6. Times rounded. CamScanner is a trademark of its owner; Plainpage is an independent project and is not affiliated with it."

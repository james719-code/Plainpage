import { useEffect, useState } from "react"
import { REPO } from "@/lib/site"

export type Release = { version: string; sizeMb?: number; date?: string; url: string }

/**
 * Latest version and APK size from the GitHub API. Optional: the download links never depend
 * on it, and the page shows static text until (or unless) it answers.
 */
export function useRelease() {
  const [release, setRelease] = useState<Release | null>(null)

  useEffect(() => {
    if (REPO.includes("__")) return
    const ctrl = new AbortController()
    fetch(`https://api.github.com/repos/${REPO}/releases/latest`, {
      headers: { Accept: "application/vnd.github+json" },
      signal: ctrl.signal,
    })
      .then((r) => (r.ok ? r.json() : null))
      .then((rel) => {
        if (!rel?.tag_name) return
        const asset = (rel.assets ?? []).find((a: { name: string }) => a.name === "Plainpage.apk")
        setRelease({
          version: String(rel.tag_name).replace(/^v/, ""),
          sizeMb: asset ? Math.round(asset.size / 1048576) : undefined,
          date: rel.published_at
            ? new Date(rel.published_at).toLocaleDateString(undefined, {
                year: "numeric",
                month: "short",
                day: "numeric",
              })
            : undefined,
          url: rel.html_url,
        })
      })
      .catch(() => {})
    return () => ctrl.abort()
  }, [])

  return release
}

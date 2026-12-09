/** Animated phone: the outline searches (blue), locks on (green), the ring fills, it snaps,
 *  and a clean, flattened page appears. Pure SVG + CSS keyframes (see index.css). */
export function PhoneScan() {
  return (
    <svg viewBox="0 0 320 620" role="img" aria-labelledby="phone-title" className="h-auto w-full">
      <title id="phone-title">
        Plainpage outlining a page on a desk, taking the photo by itself and showing the clean scan
      </title>
      <defs>
        <linearGradient id="desk" x1="0" y1="0" x2="1" y2="1">
          <stop offset="0" stopColor="#4a5368" />
          <stop offset="1" stopColor="#232838" />
        </linearGradient>
        <linearGradient id="lamp" x1="0" y1="0" x2="1" y2="1">
          <stop offset="0" stopColor="#000" stopOpacity="0" />
          <stop offset="1" stopColor="#000" stopOpacity=".28" />
        </linearGradient>
        <linearGradient id="bezel" x1="0" y1="0" x2="1" y2="1">
          <stop offset="0" stopColor="#2a2c33" />
          <stop offset="1" stopColor="#111216" />
        </linearGradient>
        <clipPath id="screen">
          <rect x="22" y="22" width="276" height="576" rx="30" />
        </clipPath>
      </defs>

      {/* Body */}
      <rect x="10" y="10" width="300" height="600" rx="42" fill="url(#bezel)" />
      <rect x="11.5" y="11.5" width="297" height="597" rx="40.5" fill="none" stroke="#fff" strokeOpacity=".08" />
      <g clipPath="url(#screen)">
        <rect x="22" y="22" width="276" height="576" fill="#0E0F12" />

        {/* Top bar */}
        <text x="44" y="68" fill="#fff" fontSize="15" fontWeight="600" fontFamily="Geist Variable, sans-serif">
          Scan
        </text>
        <rect x="210" y="50" width="70" height="26" rx="13" fill="none" stroke="#7C9CFF" strokeWidth="1.5" />
        <text x="245" y="67" fill="#fff" fontSize="11" textAnchor="middle" fontFamily="Geist Variable, sans-serif">
          Auto on
        </text>

        {/* Camera view */}
        <rect x="22" y="92" width="276" height="368" fill="url(#desk)" />
        <polygon points="78,140 252,156 266,420 64,404" fill="#ecebe6" />
        <polygon points="78,140 252,156 266,420 64,404" fill="url(#lamp)" />
        <g fill="#3b3b3b">
          <rect x="96" y="168" width="58" height="9" rx="2" transform="rotate(5 96 168)" />
          <rect x="96" y="194" width="110" height="5" rx="2" transform="rotate(5 96 194)" />
          <rect x="95" y="208" width="92" height="5" rx="2" transform="rotate(5 95 208)" />
          <rect x="94" y="222" width="104" height="5" rx="2" transform="rotate(5 94 222)" />
          <rect x="93" y="252" width="120" height="5" rx="2" transform="rotate(5 93 252)" />
          <rect x="92" y="266" width="116" height="5" rx="2" transform="rotate(5 92 266)" />
          <rect x="91" y="280" width="122" height="5" rx="2" transform="rotate(5 91 280)" />
          <rect x="90" y="318" width="86" height="5" rx="2" transform="rotate(5 90 318)" />
          <rect x="89" y="332" width="74" height="5" rx="2" transform="rotate(5 89 332)" />
        </g>
        <polygon
          className="scan-outline scan-fill"
          points="78,140 252,156 266,420 64,404"
          strokeWidth="3"
          strokeLinejoin="round"
        />
        <g className="scan-outline" fill="#fff" strokeWidth="2.5">
          <circle cx="78" cy="140" r="6" />
          <circle cx="252" cy="156" r="6" />
          <circle cx="266" cy="420" r="6" />
          <circle cx="64" cy="404" r="6" />
        </g>

        {/* Status chips */}
        <g className="scan-chip-search">
          <rect x="96" y="104" width="128" height="24" rx="12" fill="rgba(0,0,0,.55)" />
          <circle cx="111" cy="116" r="3.5" fill="#7C9CFF" />
          <text x="166" y="120" fill="#fff" fontSize="11" textAnchor="middle" fontFamily="Geist Variable, sans-serif">
            Looking for a page
          </text>
        </g>
        <g className="scan-chip-hold" opacity="0">
          <rect x="100" y="104" width="120" height="24" rx="12" fill="rgba(0,0,0,.55)" />
          <circle cx="115" cy="116" r="3.5" fill="#4ADE80" />
          <text x="166" y="120" fill="#fff" fontSize="11" textAnchor="middle" fontFamily="Geist Variable, sans-serif">
            Hold steady…
          </text>
        </g>

        {/* Flash */}
        <rect className="scan-flash" x="22" y="92" width="276" height="368" fill="#fff" opacity="0" />

        {/* Clean, flattened result */}
        <g className="scan-doc" opacity="0">
          <rect x="22" y="92" width="276" height="368" fill="#0E0F12" />
          <rect x="66" y="108" width="188" height="282" rx="4" fill="#fff" />
          <g fill="#1c2230">
            <rect x="80" y="134" width="64" height="10" rx="2" />
            <rect x="80" y="160" width="140" height="5" rx="2" />
            <rect x="80" y="174" width="118" height="5" rx="2" />
            <rect x="80" y="188" width="132" height="5" rx="2" />
            <rect x="80" y="218" width="152" height="5" rx="2" />
            <rect x="80" y="232" width="146" height="5" rx="2" />
            <rect x="80" y="246" width="154" height="5" rx="2" />
            <rect x="80" y="286" width="108" height="5" rx="2" />
            <rect x="80" y="300" width="94" height="5" rx="2" />
          </g>
          <rect x="78" y="215" width="80" height="11" rx="2" fill="#F2C14E" opacity=".55" />
          <rect x="80" y="322" width="74" height="2.5" fill="#c62828" />
        </g>

        {/* Controls */}
        <rect x="110" y="478" width="100" height="28" rx="14" fill="rgba(255,255,255,.12)" />
        <rect x="113" y="481" width="50" height="22" rx="11" fill="#fff" />
        <text x="138" y="496" fontSize="10.5" textAnchor="middle" fill="#111" fontFamily="Geist Variable, sans-serif">
          Single
        </text>
        <text x="186" y="496" fontSize="10.5" textAnchor="middle" fill="#aaa" fontFamily="Geist Variable, sans-serif">
          Batch
        </text>
        <circle cx="160" cy="552" r="30" fill="none" stroke="rgba(255,255,255,.3)" strokeWidth="4" />
        <circle
          className="scan-ring"
          cx="160"
          cy="552"
          r="30"
          fill="none"
          stroke="#4ADE80"
          strokeWidth="4"
          strokeLinecap="round"
          transform="rotate(-90 160 552)"
        />
        <circle cx="160" cy="552" r="23" fill="#fff" />
        <rect x="58" y="540" width="26" height="22" rx="4" fill="none" stroke="#ddd" strokeWidth="1.8" />
        <path d="M61 558l6-7 5 5 4-3 6 5" fill="none" stroke="#ddd" strokeWidth="1.8" strokeLinejoin="round" />

        {/* Saved toast */}
        <g className="scan-saved" opacity="0">
          <rect x="72" y="408" width="176" height="36" rx="18" fill="#1F7A4D" />
          <path d="M92 426l5 5 9-10" fill="none" stroke="#fff" strokeWidth="2.4" strokeLinecap="round" strokeLinejoin="round" />
          <text x="170" y="431" fill="#fff" fontSize="12.5" fontWeight="600" textAnchor="middle" fontFamily="Geist Variable, sans-serif">
            Saved in about 2 s
          </text>
        </g>
      </g>
      {/* Camera dot */}
      <circle cx="160" cy="34" r="4.5" fill="#000" />
    </svg>
  )
}

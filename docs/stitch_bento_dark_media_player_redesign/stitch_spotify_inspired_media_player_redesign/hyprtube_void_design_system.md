---
name: "HyprTube Void"
description: "A light-absorbing Void Material Dark design system with stark white ink, graphite gray tonal depth, and barely-there hairline borders for HyprTube."
---

# HyprTube Void — Design System

## Overview

HyprTube Void is a nocturnal, light-absorbing media environment built for distraction-free music and video playback on mobile. Instead of glowing neon or heavy chrome, the interface sinks into an ultra-deep obsidian void so album art, video frames, and crisp white typography command full attention.

The layout prioritizes thumb-first comfort: a floating capsule navigation dock at the bottom, an elevated floating mini-player, generous breathing room, and minimal hairline boundaries that separate content through subtle tonal steps rather than heavy boxes.

## Colors

The palette is strictly achromatic at its core: an ultra-deep void obsidian ground paired with stark off-white primary ink and cool graphite grays for secondary hierarchy. Functional status hues (success, warning, error) are isolated strictly for playback telemetry, download states, and destructive actions.

- **Background & Surface:** `#050507` absorbs ambient glare while preventing pure-black text halation.
- **Tonal Surface Steps:** `#0D0D11` -> `#131318` -> `#1A1A21` -> `#22222B` create quiet, shadowless elevation.
- **Primary & Ink:** `#F5F5F7` provides crisp contrast for active capsules, primary CTAs, and headlines.
- **Hairline Outlines:** `#1B1B22` offers barely-visible separation that fades into the void.

```yaml
colors:
  primary: "#F5F5F7"
  on-primary: "#0D0D11"
  primary-container: "#22222B"
  on-primary-container: "#F5F5F7"
  secondary: "#B0B2BE"
  on-secondary: "#0D0D11"
  secondary-container: "#1A1A21"
  on-secondary-container: "#E2E2E8"
  tertiary: "#E2E2E8"
  on-tertiary: "#0D0D11"
  background: "#050507"
  on-background: "#F5F5F7"
  surface: "#050507"
  surface-container-lowest: "#08080B"
  surface-container-low: "#0D0D11"
  surface-container: "#131318"
  surface-container-high: "#1A1A21"
  surface-container-highest: "#22222B"
  on-surface: "#F5F5F7"
  on-surface-variant: "#9294A0"
  outline: "#3B3C46"
  outline-variant: "#1B1B22"
  error: "#FF5449"
  on-error: "#050507"
  warning: "#F5B749"
  on-warning: "#050507"
  success: "#4ADE80"
  on-success: "#050507"
```

## Typography

A three-role typographic pairing balances modern geometric clarity with technical precision: **Space Grotesk** drives tight-tracked display and section headings, **Geist** handles readable UI labels and track metadata, and **Space Mono** anchors timestamps, durations, and format tags with tabular alignment.

```yaml
typography:
  display-lg:
    fontFamily: "Space Grotesk"
    fontSize: 36px
    fontWeight: 700
    lineHeight: 40px
    letterSpacing: -0.75px
  display-lg-mobile:
    fontFamily: "Space Grotesk"
    fontSize: 28px
    fontWeight: 700
    lineHeight: 32px
    letterSpacing: -0.5px
  headline-lg:
    fontFamily: "Space Grotesk"
    fontSize: 26px
    fontWeight: 700
    lineHeight: 32px
    letterSpacing: -0.4px
  headline-lg-mobile:
    fontFamily: "Space Grotesk"
    fontSize: 22px
    fontWeight: 700
    lineHeight: 28px
    letterSpacing: -0.3px
  headline-sm:
    fontFamily: "Space Grotesk"
    fontSize: 18px
    fontWeight: 600
    lineHeight: 24px
    letterSpacing: -0.2px
  title-md:
    fontFamily: "Geist"
    fontSize: 16px
    fontWeight: 600
    lineHeight: 22px
    letterSpacing: -0.1px
  body-md:
    fontFamily: "Geist"
    fontSize: 14px
    fontWeight: 400
    lineHeight: 20px
    letterSpacing: 0px
  label-lg:
    fontFamily: "Geist"
    fontSize: 14px
    fontWeight: 500
    lineHeight: 18px
    letterSpacing: 0.1px
  label-md:
    fontFamily: "Space Mono"
    fontSize: 12px
    fontWeight: 500
    lineHeight: 16px
    letterSpacing: 0.3px
  label-sm:
    fontFamily: "Space Mono"
    fontSize: 12px
    fontWeight: 400
    lineHeight: 14px
    letterSpacing: 0.4px
```

## Layout & Spacing

Mobile screens use a fluid single-column layout (`390px` target width) built on an `8px` spacing scale (`4px` half-step for tight micro-controls). Generous `20px` horizontal page margins and `24px` section gaps let content breathe without crowding, while the bottom navigation floats as a detached capsule above the safe area for effortless one-handed reach.

```yaml
spacing:
  gutter-xs: 4px
  gutter-sm: 8px
  gutter-md: 16px
  gutter-lg: 24px
  gutter-xl: 32px
  section: 28px
  page-margin: 20px
```

## Elevation & Depth

Depth is expressed strictly through **tonal surface steps** (`#050507` -> `#0D0D11` -> `#131318` -> `#1A1A21`) and **barely-visible 1px hairline borders** (`#1B1B22`). Drop shadows and heavy outer strokes are omitted so panels feel carved out of matte obsidian rather than floating boxes.

## Shapes

Surfaces use soft, comfortable modern radii: `12px` for interactive rows and thumbnails, `16px` for featured media cards and sheets, and `9999px` capsules for filter pills, search bars, and the floating bottom navigation dock.

```yaml
rounded:
  sm: 8px
  DEFAULT: 12px
  md: 12px
  lg: 16px
  xl: 20px
  full: 9999px
```

## Motion & Micro-interaction

Interactions feel immediate and weightless. State changes on capsules, toggles, and buttons complete in `120ms`, while sheets and player transitions decelerate smoothly over `240ms`. Motion animates `transform`, `opacity`, and color only.

```yaml
motion:
  state-change:
    duration: 120ms
    delay: 0ms
    timingFunction: ease-out
  surface-enter:
    duration: 240ms
    delay: 0ms
    timingFunction: cubic-bezier(0.2, 0, 0, 1)
  surface-exit:
    duration: 160ms
    delay: 0ms
    timingFunction: cubic-bezier(0.3, 0, 1, 1)
```

## Voice & Content Strategy

Copy is written in clear, concise Spanish with sentence-case headings and short action labels (`Reproducir`, `Pegar URL`, `En cola`). Timestamps, bitrates, and counts use tabular monospace figures (`03:21`, `1080p`, `14 pistas`).

## Components

Component implementations live as individual HTML sticker sheet files in
`components/`. Each file contains the canonical, styled HTML components with
`<!-- COMPONENT: name -->` comment markers. Read each file before use.

- **Button** → `@components/button.html` — `button-primary`, `button-icon`, `button-with-icon`
- **Card** → `@components/card.html` — `card-elevated`, `card-action`, `card-interactive`, `card-interactive-2`
- **Chip** → `@components/chip.html` — `chip-action`, `chip-input`, `chip-with-icon`
- **List** → `@components/list.html` — `list-single`, `list-two-line`, `list-leading-icon`, `list-trailing-action`, `list-interactive`, `list-interactive-2`
- **Searchbar** → `@components/searchbar.html` — `searchbar-standard`, `searchbar-with-suggestions`

## Do's and Don'ts

- **Do:** Use original, minimal inline `<svg>` icons (`stroke-width="1.75"`, clean geometric strokes) — never Material Symbols or copyrighted brand logos.
- **Do:** Keep borders minimal (`border-outline-variant`) and rely on subtle tonal surface steps (`bg-surface-container-low` / `bg-surface-container`) for structure.
- **Do:** Preserve HyprTube `data-action`, `data-screen`, and `data-id` hooks across all interactive elements.
- **Don't:** Use gradients, neon glows, drop shadows, or bright saturated UI accents outside functional status indicators.
- **Don't:** Use arbitrary Tailwind hex values (`bg-[#...]`) or generic Tailwind color classes (`bg-zinc-900`).

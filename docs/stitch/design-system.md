---
name: "Clip Alarm"
description: "Warm, calm Material 3 design system for an Android 16 edge-to-edge YouTube alarm clock with generous typography and soft tonal surfaces."
---

## Overview

Clip Alarm is a calm, warm Android 16 alarm clock that wakes users with a chosen YouTube video whose volume rises gradually. Designed around Material 3 expressive tonal surfaces, edge-to-edge layouts, and generous, readable typography, the interface avoids technical clutter and harsh contrast in favor of comforting morning warmth.

- **Brand Personality:** Calm, warm, reassuring, unhurried.
- **Target Audience:** Everyday Android users who prefer waking up to familiar music, ambient clips, or spoken-word videos instead of jarring default ringtones.
- **Design Style:** Material 3 Expressive — warm tonal surface layering, large pill and squircle containers, soft red-tinted alert surfaces, and high-legibility type.

## Colors

The palette shifts toward calm, serene morning blues (`#3A6287` primary and cool sky-tinted neutrals in light mode; deep midnight slate `#0C0E12` in dark mode) while preserving the warm brand orange (`#E76F51`) and terracotta-red accent (`#C0392B`). Warning cards keep a dedicated soft red-tinted surface (`#FDECEA` in light mode) so permission or clip-availability notices stand out gently.

- **Primary Blue (`#3A6287` / `#ABD3FD`):** Anchors active controls, alarm toggles, and navigation highlights with a calm morning feel.
- **Brand Orange (`#E76F51`):** Used for the Clip Alarm brand mark and subtle morning warmth.
- **Accent Red (`#C0392B`):** Preserved for YouTube clip indicators and urgent action highlights.
- **Warning Card (`#FDECEA`):** Soft red-tinted surface for battery optimization, Do Not Disturb, or offline YouTube clip notices.

```yaml
colors:
  brand-orange: "#E76F51"
  accent-red: "#C0392B"
  light:
    primary: "#3A6287"
    on-primary: "#F7F9FF"
    primary-container: "#ABD3FD"
    on-primary-container: "#1E486C"
    secondary: "#306482"
    on-secondary: "#F5F9FF"
    secondary-container: "#C6E7FF"
    on-secondary-container: "#205774"
    tertiary: "#A43E24"
    on-tertiary: "#FFF7F6"
    tertiary-container: "#FF8162"
    on-tertiary-container: "#520D00"
    error: "#A83836"
    on-error: "#FFF7F6"
    error-container: "#FA746F"
    on-error-container: "#6E0A12"
    success: "#2E6B45"
    on-success: "#FFFFFF"
    success-container: "#D8F3E1"
    on-success-container: "#18472A"
    warning-card: "#FDECEA"
    on-warning-card: "#8E130C"
    background: "#F8F9FE"
    on-background: "#2D333A"
    surface: "#F8F9FE"
    surface-dim: "#D5DAE3"
    surface-bright: "#F8F9FE"
    surface-container-lowest: "#FFFFFF"
    surface-container-low: "#F1F3FA"
    surface-container: "#EBEEF5"
    surface-container-high: "#E4E8F0"
    surface-container-highest: "#DEE3EC"
    on-surface: "#2D333A"
    surface-variant: "#DEE3EC"
    on-surface-variant: "#5A6067"
    outline: "#767B83"
    outline-variant: "#ADB2BB"
    inverse-surface: "#0C0E12"
    inverse-on-surface: "#E1E6EF"
    inverse-primary: "#ABD3FD"
  dark:
    primary: "#ACC9EA"
    on-primary: "#25425D"
    primary-container: "#385571"
    on-primary-container: "#D0E5FF"
    secondary: "#9BCDEF"
    on-secondary: "#034561"
    secondary-container: "#00405B"
    on-secondary-container: "#94C5E7"
    tertiary: "#FF987E"
    on-tertiary: "#661300"
    tertiary-container: "#FF8162"
    on-tertiary-container: "#520D00"
    error: "#FA746F"
    on-error: "#490006"
    error-container: "#871F21"
    on-error-container: "#FF9993"
    success: "#86D4A1"
    on-success: "#0B381D"
    success-container: "#1C4D2E"
    on-success-container: "#C8F0D6"
    warning-card: "#3B1815"
    on-warning-card: "#FFDAD6"
    background: "#0C0E12"
    on-background: "#E1E6EF"
    surface: "#0C0E12"
    surface-dim: "#0C0E12"
    surface-bright: "#272D33"
    surface-container-lowest: "#080A0D"
    surface-container-low: "#101418"
    surface-container: "#161A1F"
    surface-container-high: "#1B2026"
    surface-container-highest: "#21262D"
    on-surface: "#E1E6EF"
    surface-variant: "#21262D"
    on-surface-variant: "#A6ABB4"
    outline: "#70767E"
    outline-variant: "#434850"
    inverse-surface: "#F8F9FE"
    inverse-on-surface: "#2D333A"
    inverse-primary: "#45617E"
```

## Typography

Large, readable typography ensures alarm times and video titles are effortless to scan even with sleepy eyes. **Noto Serif** brings warmth to top-level greetings and headers, **Noto Sans** delivers crisp legibility for alarm times, schedules, and YouTube clip titles, and **Source Code Pro** formats precise fade-in durations when needed.

```yaml
typography:
  display-lg:
    fontFamily: "Noto Sans"
    fontSize: 44px
    fontWeight: 600
    lineHeight: 52px
    letterSpacing: -0.5px
  display-lg-mobile:
    fontFamily: "Noto Sans"
    fontSize: 32px
    fontWeight: 600
    lineHeight: 38px
    letterSpacing: -0.25px
  headline-lg:
    fontFamily: "Noto Serif"
    fontSize: 36px
    fontWeight: 600
    lineHeight: 44px
    letterSpacing: -0.25px
  headline-lg-mobile:
    fontFamily: "Noto Serif"
    fontSize: 28px
    fontWeight: 600
    lineHeight: 34px
    letterSpacing: -0.25px
  headline-md:
    fontFamily: "Noto Serif"
    fontSize: 24px
    fontWeight: 600
    lineHeight: 32px
    letterSpacing: 0px
  title-lg:
    fontFamily: "Noto Sans"
    fontSize: 20px
    fontWeight: 600
    lineHeight: 28px
    letterSpacing: 0px
  title-md:
    fontFamily: "Noto Sans"
    fontSize: 16px
    fontWeight: 600
    lineHeight: 24px
    letterSpacing: 0.1px
  body-lg:
    fontFamily: "Noto Sans"
    fontSize: 16px
    fontWeight: 400
    lineHeight: 24px
    letterSpacing: 0.15px
  body-md:
    fontFamily: "Noto Sans"
    fontSize: 14px
    fontWeight: 400
    lineHeight: 20px
    letterSpacing: 0.25px
  label-lg:
    fontFamily: "Noto Sans"
    fontSize: 14px
    fontWeight: 600
    lineHeight: 20px
    letterSpacing: 0.1px
  label-md:
    fontFamily: "Noto Sans"
    fontSize: 12px
    fontWeight: 500
    lineHeight: 16px
    letterSpacing: 0.4px
  label-sm:
    fontFamily: "Noto Sans"
    fontSize: 11px
    fontWeight: 500
    lineHeight: 16px
    letterSpacing: 0.5px
  mono-sm:
    fontFamily: "Source Code Pro"
    fontSize: 12px
    fontWeight: 500
    lineHeight: 16px
    letterSpacing: 0px
```

## Layout & Spacing

The app uses an Android 16 edge-to-edge single-column fluid layout on mobile (`390px`), expanding to a centered max-width column on larger screens. Generous vertical rhythm on an 8px base grid separates alarm cards and warning banners so touch targets feel uncrowded.

```yaml
spacing:
  gutter-xs: 4px
  gutter-sm: 8px
  gutter-md: 16px
  gutter-lg: 24px
  gutter-xl: 32px
  section: 32px
  page-margin: 20px
```

## Elevation & Depth

Hierarchy relies on Material 3 **tonal surface layers** (`surface` -> `surface-container-low` -> `surface-container`) rather than heavy drop shadows. Active alarm cards sit on `surface-container-low` or `surface-container`, while paused alarms step down to `surface` with a subtle `outline-variant` border. Floating action buttons use soft ambient elevation.

## Shapes

Generous, friendly Material 3 corner radii reinforce the calm, non-technical character. Alarm cards use `24px` (`lg`) corners, warning cards use `20px` (`md`), interactive chips and buttons use full pills (`9999px`), and the floating action button uses a `16px` (`DEFAULT`) squircle.

```yaml
rounded:
  sm: 8px
  DEFAULT: 16px
  md: 20px
  lg: 24px
  xl: 28px
  full: 9999px
```

## Motion & Micro-interaction

Motion is unhurried and tactile. Toggle switches and card states respond crisply within `150ms`, while sheets and dialogs enter with a smooth Material 3 decelerating curve (`250ms`). Nothing loops or pulses for decoration.

```yaml
motion:
  state-change:
    duration: 150ms
    delay: 0ms
    timingFunction: ease-out
  surface-enter:
    duration: 250ms
    delay: 0ms
    timingFunction: cubic-bezier(0.2, 0, 0, 1)
  surface-exit:
    duration: 150ms
    delay: 0ms
    timingFunction: cubic-bezier(0.3, 0, 1, 1)
```

## Voice & Content Strategy

- **Tone:** Calm, clear, and supportive — e.g., "Wakes you gently in 6h 20m" rather than "ALARM ARMED".
- **Capitalisation:** Sentence case across all headings, card titles, buttons, and navigation labels.
- **Terminology:** Always say "clip" or "YouTube clip" for the wake-up video, and "fade-in" for the gradual volume ramp.
- **Action Labels:** Verb-led and specific ("Fix permission", "Choose clip", "Add alarm").
- **Time & Numbers:** Use `tabular-nums` for all alarm times (`6:45 AM`) and countdowns.

## Components

Component implementations live as individual HTML sticker sheet files in
`components/`. Each file contains the canonical, styled HTML components with
`<!-- COMPONENT: name -->` comment markers. Read each file before use.

- **Alert** → `@components/alert.html` — `alert-info`
- **Button** → `@components/button.html` — `button-primary`, `button-icon`, `button-with-icon`
- **Card** → `@components/card.html` — `card-elevated`, `card-action`, `card-interactive`, `card-interactive-2`
- **Toggle** → `@components/toggle.html` — `toggle-standard`, `toggle-label`, `toggle-description`
- **Typography** → `@components/typography.html` — `typography-display`, `typography-body`, `typography-label`

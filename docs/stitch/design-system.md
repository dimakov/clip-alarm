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

The palette adopts a cool, airy pearl-gray and misty lavender-blue direction built directly from the seven selected tones—**Pearl Gray** (`#E3E5E6`), **Silver** (`#D6DCE1`), **Smoky Blue** (`#C4CFDA`), **Pastel Blue** (`#B8CAE4`), **Lavender Gray** (`#A2B2CC`), **Cool Gray-Blue** (`#AEBBC8`), and **Light Cream-Gray** (`#D9DBD0`)—paired with deep slate-blue ink (`#161C20`) and a deep slate-blue primary (`#43536B`) for crisp readability, plus a deep misty slate dark mode (`#0E1418`). Warm brand orange (`#E76F51`), terracotta-red accent (`#C0392B`), and soft red-tinted warning cards (`#FDECEA` in light mode) remain preserved for brand recognition and gentle alerts.

- **Pearl Gray & Silver (`#E3E5E6` / `#D6DCE1`):** Soft, neutral surface layers for calm, uncrowded alarm cards.
- **Lavender Gray & Pastel Blue (`#A2B2CC` / `#B8CAE4`):** Tonal container fills for active toggles, chips, and highlights, anchored by deep slate-blue (`#43536B`) for primary buttons and active controls.
- **Smoky Blue & Cool Gray-Blue (`#C4CFDA` / `#AEBBC8`):** Subtle borders, elevated containers, and cool secondary accents.
- **Light Cream-Gray (`#D9DBD0`):** Soft neutral surface dim and tonal balance.
- **Brand Orange (`#E76F51`) & Accent Red (`#C0392B`):** Preserved for the Clip Alarm brand mark, YouTube clip indicators, and urgent action highlights.

```yaml
colors:
  brand-orange: "#E76F51"
  accent-red: "#C0392B"
  pearl-gray: "#E3E5E6"
  silver: "#D6DCE1"
  smoky-blue: "#C4CFDA"
  pastel-blue: "#B8CAE4"
  lavender-gray: "#A2B2CC"
  cool-gray-blue: "#AEBBC8"
  light-cream-gray: "#D9DBD0"
  light:
    primary: "#43536B"
    on-primary: "#FFFFFF"
    primary-container: "#A2B2CC"
    on-primary-container: "#182436"
    secondary: "#4E6076"
    on-secondary: "#FFFFFF"
    secondary-container: "#B8CAE4"
    on-secondary-container: "#1A283A"
    tertiary: "#53606B"
    on-tertiary: "#FFFFFF"
    tertiary-container: "#AEBBC8"
    on-tertiary-container: "#1E2933"
    error: "#BA1A1A"
    on-error: "#FFFFFF"
    error-container: "#FFDAD5"
    on-error-container: "#930009"
    success: "#2E6B45"
    on-success: "#FFFFFF"
    success-container: "#D8F3E1"
    on-success-container: "#18472A"
    warning-card: "#FDECEA"
    on-warning-card: "#8E130C"
    background: "#F4F6F8"
    on-background: "#161C20"
    surface: "#F4F6F8"
    surface-dim: "#D9DBD0"
    surface-bright: "#FFFFFF"
    surface-container-lowest: "#FFFFFF"
    surface-container-low: "#E3E5E6"
    surface-container: "#D6DCE1"
    surface-container-high: "#C4CFDA"
    surface-container-highest: "#B8CAE4"
    on-surface: "#161C20"
    surface-variant: "#D6DCE1"
    on-surface-variant: "#444B54"
    outline: "#6B7480"
    outline-variant: "#C4CFDA"
    inverse-surface: "#2B3135"
    inverse-on-surface: "#ECF1F7"
    inverse-primary: "#B8CAE4"
  dark:
    primary: "#B8CAE4"
    on-primary: "#182436"
    primary-container: "#38485E"
    on-primary-container: "#D3E3FF"
    secondary: "#A2B2CC"
    on-secondary: "#1A283A"
    secondary-container: "#394A60"
    on-secondary-container: "#D2E4FF"
    tertiary: "#AEBBC8"
    on-tertiary: "#1E2933"
    tertiary-container: "#3C4853"
    on-tertiary-container: "#D7E4F2"
    error: "#FFB4AB"
    on-error: "#690004"
    error-container: "#930009"
    on-error-container: "#FFDAD5"
    success: "#86D4A1"
    on-success: "#0B381D"
    success-container: "#1C4D2E"
    on-success-container: "#C8F0D6"
    warning-card: "#3B1815"
    on-warning-card: "#FFDAD6"
    background: "#0E1418"
    on-background: "#DDE3E8"
    surface: "#0E1418"
    surface-dim: "#0E1418"
    surface-bright: "#343A3E"
    surface-container-lowest: "#090F12"
    surface-container-low: "#161C20"
    surface-container: "#1A2024"
    surface-container-high: "#252B2F"
    surface-container-highest: "#2F363A"
    on-surface: "#DDE3E8"
    surface-variant: "#2B323A"
    on-surface-variant: "#AEBBC8"
    outline: "#8E9197"
    outline-variant: "#444B54"
    inverse-surface: "#E3E5E6"
    inverse-on-surface: "#161C20"
    inverse-primary: "#43536B"
```

## Typography

Large, readable typography ensures alarm times and video titles are effortless to scan even with sleepy eyes. **Fraunces** brings warm editorial character to headers and alarm clock numerals, **Plus Jakarta Sans** delivers crisp legibility for schedules and YouTube clip titles, and **Source Code Pro** formats precise fade-in durations when needed.

```yaml
typography:
  display-lg:
    fontFamily: "Fraunces"
    fontSize: 44px
    fontWeight: 600
    lineHeight: 52px
    letterSpacing: -0.5px
  display-lg-mobile:
    fontFamily: "Fraunces"
    fontSize: 32px
    fontWeight: 600
    lineHeight: 38px
    letterSpacing: -0.25px
  headline-lg:
    fontFamily: "Fraunces"
    fontSize: 36px
    fontWeight: 600
    lineHeight: 44px
    letterSpacing: -0.25px
  headline-lg-mobile:
    fontFamily: "Fraunces"
    fontSize: 28px
    fontWeight: 600
    lineHeight: 34px
    letterSpacing: -0.25px
  headline-md:
    fontFamily: "Fraunces"
    fontSize: 24px
    fontWeight: 600
    lineHeight: 32px
    letterSpacing: 0px
  title-lg:
    fontFamily: "Plus Jakarta Sans"
    fontSize: 20px
    fontWeight: 600
    lineHeight: 28px
    letterSpacing: 0px
  title-md:
    fontFamily: "Plus Jakarta Sans"
    fontSize: 16px
    fontWeight: 600
    lineHeight: 24px
    letterSpacing: 0.1px
  body-lg:
    fontFamily: "Plus Jakarta Sans"
    fontSize: 16px
    fontWeight: 400
    lineHeight: 24px
    letterSpacing: 0.15px
  body-md:
    fontFamily: "Plus Jakarta Sans"
    fontSize: 14px
    fontWeight: 400
    lineHeight: 20px
    letterSpacing: 0.25px
  label-lg:
    fontFamily: "Plus Jakarta Sans"
    fontSize: 14px
    fontWeight: 600
    lineHeight: 20px
    letterSpacing: 0.1px
  label-md:
    fontFamily: "Plus Jakarta Sans"
    fontSize: 12px
    fontWeight: 500
    lineHeight: 16px
    letterSpacing: 0.4px
  label-sm:
    fontFamily: "Plus Jakarta Sans"
    fontSize: 12px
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

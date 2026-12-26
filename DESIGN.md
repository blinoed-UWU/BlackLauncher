---
name: Black Launcher — Obsidian Precision
description: Pure-black OLED design system shared by the native Android launcher and web showcase.
colors:
  void: "#000000"
  obsidian: "#0B0C10"
  surface: "#12141B"
  surface-hover: "#191C26"
  titanium: "#F5F6FA"
  pewter: "#A1A7B8"
  muted: "#828A9E"
  muted-android: "#6B7285"
  signal: "#38BDF8"
  emerald: "#34D399"
  amber: "#F59E0B"
  crimson: "#F87171"
typography:
  body:
    fontFamily: "'IBM Plex Sans', 'Manrope', -apple-system, BlinkMacSystemFont, 'Segoe UI', system-ui, sans-serif"
  mono:
    fontFamily: "'JetBrains Mono', ui-monospace, SFMono-Regular, Menlo, monospace"
rounded:
  sm: "10px"
  md: "16px"
  lg: "22px"
  bento: "20dp"
  sheet: "28dp"
components:
  button-primary:
    backgroundColor: "{colors.titanium}"
    textColor: "{colors.void}"
    rounded: "{rounded.sm}"
    padding: "10px 18px"
  card-obsidian:
    backgroundColor: "{colors.obsidian}"
    textColor: "{colors.titanium}"
    rounded: "{rounded.md}"
    padding: "16px"
  capsule-slider:
    backgroundColor: "{colors.surface-hover}"
    textColor: "{colors.titanium}"
    rounded: "14dp"
    height: "44dp"
  segmented-track:
    backgroundColor: "{colors.surface}"
    textColor: "{colors.pewter}"
    rounded: "999px"
---

# Design

<!-- impeccable:design-map -->
Name: Black Launcher — Obsidian Precision
Colors: void #000000, obsidian #0B0C10, surface #12141B, surface-hover #191C26, titanium #F5F6FA, pewter #A1A7B8, muted #828A9E, muted-android #6B7285, signal #38BDF8, emerald #34D399, amber #F59E0B, crimson #F87171
Fonts: IBM Plex Sans (body); JetBrains Mono (mono)
Radius: sm 10px, md 16px, lg 22px, bento 20dp, sheet 28dp
Elevation:
- Flat tonal layering with GlassStyleHelper.SpecularTopRimDrawable: draws a pre-allocated 1dp centered linear gradient sheen along the top edge (peakAlpha = 28 OLED, 78 Smoked Glass, 132 Liquid Frosted) with zero allocations inside draw().
Don't:
- Don't: Use raw emojis or ASCII arrows in UI chrome, heavy opaque borders, decorative radial halos on OLED backgrounds, or allocations inside `onDraw()`.
Do:
- Do: Keep transitions composite-only (`translationX/Y`, `scaleX/Y`, `alpha`, `rotation`) under `110–180ms`, zero idle frame loops (`AmbientOledCanvasView` invalidates solely on page scroll; `DevFpsHudView` detaches `Choreographer` when paused/hidden), and gate blur/springs/...
Map: app/src/main/java/com/blacklauncher/app/ui/
Map: docs/
Map: app/src/main/res/drawable/
Full: .impeccable/design-full.md (read a section when you need its detail)

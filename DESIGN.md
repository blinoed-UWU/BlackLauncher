# DESIGN.md — Black Launcher «Obsidian Precision»

Durable design system shared by the native Android launcher (`app/src/main/java/com/blacklauncher/app/ui/` + `res/`) and the web showcase (`docs/`).

## 1. Visual Philosophy
**Obsidian Precision** combines pure-black OLED energy efficiency with Swiss-industrial hardware restraint. Surfaces communicate depth through tonal luminance steps and whisper-quiet translucent hairlines rather than heavy opaque borders, decorative halos, or nested card noise.

## 2. Color Tokens (Tonal Depth Ladder)

| Role | Token (Android `UiKit` / `colors.xml`) | Token (Web CSS) | Value | Purpose |
| --- | --- | --- | --- | --- |
| Void Base | `COLOR_OLED_BLACK` / `oled_black` | `--void` | `#000000` | True OLED background (pixels physically off) |
| Surface 1 | `COLOR_SURFACE` / `surface_elevated` | `--obsidian` | `#0B0C10` | Cards, sheets, panels |
| Surface 2 | `COLOR_SURFACE_ELEVATED` / `surface_card` | `--surface` | `#12141B` | Nested wells, segmented tracks, back button |
| Surface 3 | `COLOR_PILL` / `surface_pill` | `--surface-hover` | `#191C26` | Interactive pills, slider tracks, buttons |
| Hairline | `COLOR_BORDER` / `border_hairline` | `--line` | `rgba(255,255,255,0.10)` | Quiet structural edge |
| Strong Rim | `COLOR_BORDER_STRONG` / `border_strong` | `--line-strong` | `rgba(255,255,255,0.16)` | Sheets, focused inputs |
| Divider | `COLOR_DIVIDER` / `divider_hairline` | `--divider` | `rgba(255,255,255,0.07)` | Inset row separators inside cards |
| Text Primary | `COLOR_TEXT_PRIMARY` / `text_primary` | `--titanium` | `#F5F6FA` | Titles, primary actions (≥ 18:1 on `#000000`) |
| Text Secondary | `COLOR_TEXT_SECONDARY` / `text_secondary` | `--pewter` | `#A1A7B8` | Subtitles, body copy (≥ 8.2:1 on `#000000`) |
| Text Muted | `COLOR_TEXT_MUTED` / `text_muted` | `--muted` | `#6B7285` | Micro metadata, disabled hints |
| Danger | `COLOR_DANGER` / `danger_red` | `--crimson` | `#F87171` | Destructive actions |
| Success | `COLOR_OK` / `ok_green` | `--emerald` | `#34D399` | Active charging, verified offline states |

Accents are dynamically user-configurable (`Silver`, `Ice Cyan`, `Emerald`, `Amber`, `Crimson`, `Violet`, custom `#RRGGBB`, or `AdaptivePaletteExtractor` auto-boosted to WCAG AA ≥ 4.5:1 against `#000000`).

## 3. Geometry & Materiality
- **Monarch G2 Adaptive Curvature:** Single `1×1` icons use continuous proportional squircle masks (`8%–50%`, default `26%`). Multi-span Bento cards (`2×1`, `1×2`, `2×2`+) lock their corner radius to **`20dp`** (`monarchAdaptiveCardLock`) so proportions remain optically calm across spans.
- **Specular Top Rim:** `GlassStyleHelper.SpecularTopRimDrawable` draws a pre-allocated `1dp` centered linear gradient sheen along the top edge (`peakAlpha = 28` OLED, `78` Smoked Glass, `132` Liquid Frosted) with zero allocations inside `draw()`.
- **Corner Scale:**
  - `10–12dp`: compact pills, inline badges, shortcut chips
  - `14dp`: `CapsuleSliderView`, quick preset buttons, inner Bento wells
  - `16–18dp`: Focus favorites, Control Center `2×4` squircles, Settings cards
  - `20dp`: Multi-span Bento cards
  - `28dp`: Bottom sheet top radius

## 4. Typography & Iconography
- **Tabular Numerals (`fontFeatureSettings = "tnum"` / `font-variant-numeric: tabular-nums`):** Required on clocks, battery/RAM telemetry, FPS HUD, slider readouts, launch counters, and SHA-256 checksum specs.
- **Vector Icon Grammar:** Zero raw emojis or ASCII arrows in UI chrome. All Android icons are `24dp` vector drawables (`1.75–1.8` stroke, rounded caps/joins, monochrome `#FFFFFF` tinted dynamically via `UiKit.tintedIcon`).
- **Added v6.1.0 Icon Set:** `ic_arrow_back`, `ic_chevron_right`, `ic_bluetooth`, `ic_volume`, `ic_bell`, `ic_sun`, `ic_rotate`, `ic_ram_clean`, `ic_sparkles`, `ic_edit`, `ic_info`, `ic_trash`, `ic_book`, `ic_layers`, `ic_target`, `ic_shield`.

## 5. Custom Native Controls (Zero Material/Compose Bloat)
- **`CapsuleSliderView`:** Pure-Canvas `44dp` tall rounded-capsule slider with dual-contrast clipped vector icon, label, and right-aligned tabular percentage readout (`0` allocations in `onDraw()`).
- **`UiKit.styleSwitch`:** Accent-matched `SwitchCompat` tint lists replacing stock Android grey/teal toggles.
- **`UiKit.styleSeekBar`:** Rounded `5dp` track, accent fill, and crisp `18dp` bordered thumb.
- **Unified Segmented Track:** Focus Schedule switcher (`Авто · Работа · Вечер · Все · Мин`) lives inside one shared `Surface 2` capsule where only the active segment illuminates.

## 6. Motion & Performance Rules
- **Composite-only transitions** (`translationX/Y`, `scaleX/Y`, `alpha`, `rotation`) under `110–180ms`.
- **Zero idle frame loops** (`AmbientOledCanvasView` invalidates solely on page scroll; `DevFpsHudView` detaches `Choreographer` when paused/hidden).
- **Automatic gating:** `PerformanceTier.ULTRA_LIGHT` and system Reduced Motion (`ANIMATOR_DURATION_SCALE == 0f`) disable blur, springs, staggered cascades, and wave rail deflection automatically.

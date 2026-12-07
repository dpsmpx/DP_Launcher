# DP Wallpaper DSL 1

In Appearance → Wallpaper → DP live wallpapers → Custom wallpaper scene, edit the example, preview, then explicitly apply. Cancel does not replace the active scene. Use built-in effect instead removes the custom scene. The scene is used by both HOME background and system live wallpaper. Enable either separately.

```
DPW 1
background #07182e #19475b
circle 0.3 0.4 0.12 #664edce2 0.12 0.05 8
rect 0.7 0.65 0.24 0.18 #99748cf5 -0.10 0.08 12
```

- Required exact header `DPW 1`, then one opaque diagonal gradient `background #RRGGBB #RRGGBB`.
- `circle x y radius color [dx dy period]`, `rect x y width height color [dx dy period]`, `ellipse x y width height color [dx dy period]`. Centers and rectangle sizes relative to viewport, circle radius relative to shorter side. Coordinates 0–1, sizes 0.001–1. Colors #RRGGBB or #AARRGGBB; optional sinusoidal offset amplitudes -1–1 and period 1–120 seconds. Decimal notation only. Blank lines and full-line // comments allowed.
- Maximum 8192 UTF-16 characters, 24 drawing commands and 64 expanded drawables. At most 32 particles per command. No user loops, general expressions, network, file access, executable code, arbitrary resource access or event access. Parse only on settings changes, fixed bounded Canvas operations per frame. FPS, intensity (shape opacity), speed and static mode use existing controls; built-in palette/effect do not affect a custom scene. Static scenes do not schedule animation. Existing visibility/power gates apply.
- Invalid stored scene falls back to selected built-in preset. Backup import rejects invalid source. The draft is not stored before Apply. No new permissions.
- Version 1 is an engineering choice, not a complete implementation of the proposed DSL; general expressions and events are future DSL work. Device battery/performance and system wallpaper selection still require real-device acceptance.

Solid color is a separate mode under Wallpaper. Choose standard swatches or full HSV/HEX, preview and apply. Clear solid to return to the previous scene; selecting a new preset or applying a scene also exits solid mode. No per-frame animation is scheduled for a solid color.

## Particles and waveforms (dev.31)

```
DPW 1
background #06182e #19475b
particles 16 .5 .5 .014 #AA4EDCE2 .35 .28 12
ellipse .5 .5 .18 .12 #88648CF5 .05 0 8 triangle
```

- `particles count x y radius color dx dy period [wave]`: a deterministic, evenly phased group of circular particles, with optional waveform. X and Y motion differ by a quarter cycle, producing an elliptical orbit with sin/cos. No runtime particle spawning or physics. Bounds match ordinary circles; count is 1–32. Each particle counts toward the combined 64-drawable budget, including ordinary shapes. Commands preserve drawing order.
- Append optional `sin`, `cos`, `triangle` or `saw` after the existing motion period on any animated primitive. Default sin is backward compatible. All functions are periodic and bounded to [-1,1]. Triangle starts at -1, peaks at half cycle; saw starts at -1 and rises to 1 before resetting. General arithmetic or arbitrary function calls are not supported.
- Particle groups expand only during parsing. Rendering is stateless with a fixed maximum of 64 Canvas shape draws plus background per frame; no growing buffers or per-frame particle allocations. Existing FPS, visibility, power saver, speed and static-mode gates remain. Static mode uses time zero, not the most recent animated frame.
- New commands are additive to DPW 1; older app versions reject unsupported commands instead of interpreting them differently. Diagnostics identify the actual source line even with comments. Physical performance and power use still need measurement.

## Local image slots (dev.36)

Import a PNG/JPEG via DP wallpaper > DSL images into slots 1–4 (max 1 MiB and 512 px per side each). Then use e.g.:

```
DPW 1
background #000000 #142C48
image 1 .5 .5 .6 .4 .9
image 2 .5 .3 .2 .2 1 .1 .05 6 sin
```

`image slot x y width height opacity [dx dy period [wave]]`: normalized center and rectangle, stretch to rectangle, opacity 0–1 multiplied by intensity. Counts as one drawable. Missing/unavailable slot is skipped. Images are stored locally; backup carries the DSL source but not slot files. Reimport corresponding slots after reinstall or transfer. No arbitrary paths, URI loading, EXIF orientation adjustment, or image animation. Static slots decoded only on demand; loaded images released on visibility loss. System and internal Canvas wallpaper share this implementation.

Dev.37: use Backup > Export/Import wallpaper media archive to transfer the DSL and its slot files together. This separate ZIP is unencrypted and replaces only wallpaper settings and resources after confirmation. The ordinary workspace backup still carries DSL source without image bytes.

## Mathematical expressions (dev.38)

```
DPW 1
background #000000 #142C48
circle calc(1/2) .5 calc(.1*2) #ffffff .25 0 4 expr(sin(p)*.7+cos(p*2)*.3)
image 1 .5 .3 .2 .2 calc(1/2) .1 .05 6 expr(abs(sin(p)))
```

- `calc(expression)` replaces a decimal numeric argument (not count, slot, or color). Evaluated at parse time; original argument limits still apply. `expr(expression)` replaces the optional named waveform after dx dy period, for all animated primitives and particle groups. Variable `p` is fractional cycle phase [0,1), including existing particle phase offsets; it is forbidden in calc.
- Operators + - * /, unary +/-, parentheses, sin(x), cos(x) (argument in cycles), abs(x), min(x,y), max(x,y), clamp(x) to [-1,1]. No whitespace inside expression token, exponent notation, general variables or user functions. Constants 0–999 (signed via unary minus). Intermediate results saturate to +/-1000; near-zero division returns zero; waveform output clamped to [-1,1]. No exceptions or unbounded loops during rendering.
- Per expression: max 128 characters, 32 nodes, depth 8. Combined scene drawing limits unchanged. Existing sin/cos/triangle/saw names retain their behavior. Older app versions reject new commands. Physical performance and events remain open.

## Matrix Rain and live data (dev.39)

```
DPW 1
background #000000 #000000
matrix
value time .03 .02 .55 .07 #e0ffe8
value battery .72 .02 .25 .07 #e0ffe8
value date .03 .10 .65 .04 #90ffb0
value notifications .03 .17 .94 .26 #e0ffe8 5
```

`matrix` must be first drawing command after background; draws black Matrix Rain with complete integer cells, ASCII monospaced glyphs, bright falling heads and trails. Also first built-in preset. `value source x y width height color [rows]` uses normalized top-left rectangle, must fit viewport; overlays after all shapes. Sources: time (HH:mm), time_seconds, date (yyyy-MM-dd), battery (percent), charging, notification_count, notifications (app and title, no bodies). Max 8 fields, 1–8 rows for list only; ellipsis fits line to width. No source automatically enabled. Choose DP wallpapers > Wallpaper data sources; status bar remains independently configurable. Time/battery are public to system wallpaper if opted in; notification list/count only on unlocked focused internal HOME with explicit opt-in and Android notification access. Notification data is ephemeral, not backed up; consent is not portable. No arbitrary Android or network access. Existing scenes remain valid.

## Reactive conditions (dev.40)

```
DPW 1
background #000000 #000000
matrix
when low_battery rect .5 .9 .8 .04 #ccff4444
when charging value battery .03 .02 .4 .07 #e0ffe8
when has_notifications value notifications .03 .17 .94 .26 #e0ffe8 5
```

Prefix a circle, rect, ellipse, image, particles or value with `when condition`. Supported conditions: day (06:00–17:59 local), night, charging, on_battery, low_battery (0–20%), has_notifications, no_notifications. No nested conditions, matrix condition or arbitrary action. Conditions use the same explicit opt-in as corresponding data fields and fail closed when unknown; notification conditions cannot expose private state on system/preview wallpaper. Condition sources are requested even without a value field. Conditional commands use existing budgets. Static redraws follow data changes and minute boundaries (seconds/private notifications once per second; power-saver periodic refresh once per minute). No automatic hiding of status bar.


## Dev.46 — styled values and optional grid

The bundled in-app specification is the current complete reference: [wallpaper_dsl_help.txt](app/src/main/assets/wallpaper_dsl_help.txt). It includes a ready-to-copy AI prompt, every supported command and an example. New options are additive; existing DPW 1 scripts remain valid.

# DP Wallpaper DSL 1 (initial subset)

In Appearance → Wallpaper → DP live wallpapers → Custom wallpaper scene, edit the example, preview, then explicitly apply. Cancel does not replace the active scene. Use built-in effect instead removes the custom scene. The scene is used by both HOME background and system live wallpaper. Enable either separately.

```
DPW 1
background #07182e #19475b
circle 0.3 0.4 0.12 #664edce2 0.12 0.05 8
rect 0.7 0.65 0.24 0.18 #99748cf5 -0.10 0.08 12
```

- Required exact header `DPW 1`, then one opaque diagonal gradient `background #RRGGBB #RRGGBB`.
- `circle x y radius color [dx dy period]`, `rect x y width height color [dx dy period]`, `ellipse x y width height color [dx dy period]`. Centers and rectangle sizes relative to viewport, circle radius relative to shorter side. Coordinates 0–1, sizes 0.001–1. Colors #RRGGBB or #AARRGGBB; optional sinusoidal offset amplitudes -1–1 and period 1–120 seconds. Decimal notation only. Blank lines and full-line // comments allowed.
- Maximum 8192 UTF-16 characters and 24 shapes. No loops, expressions, network, file access, executable code, external resources or event access. Parse only on settings changes, fixed bounded Canvas operations per frame. FPS, intensity (shape opacity), speed and static mode use existing controls; built-in palette/effect do not affect a custom scene. Static scenes do not schedule animation. Existing visibility/power gates apply.
- Invalid stored scene falls back to selected built-in preset. Backup import rejects invalid source. The draft is not stored before Apply. No new permissions.
- Version 1 is an engineering choice, not a complete implementation of the proposed DSL; images, particles, expressions, events, GIF and video are future work. Device battery/performance and system wallpaper selection still require real-device acceptance.

Solid color is a separate mode under Wallpaper. Choose standard swatches or full HSV/HEX, preview and apply. Clear solid to return to the previous scene; selecting a new preset or applying a scene also exits solid mode. No per-frame animation is scheduled for a solid color.

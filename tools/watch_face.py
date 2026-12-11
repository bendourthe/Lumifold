"""Builds the Lumifold watch face (Watch Face Format 4) for Wear OS.

Writes watchface/src/main/res/raw/watchface.xml, its editor labels in values/watchface_strings.xml,
the icons, weather art and editor swatches in watchface/src/main/res/drawable-nodpi/, the time and
date fonts in watchface/src/main/res/font/, and the watch face picker preview. Both resource folders
are rebuilt from scratch on every run. The README shows screenshots from a real watch; --docs
replaces them with rendered previews instead.

The background is black with soft colored lights floating on slow Lissajous paths, in the spirit of
the phone app's Mesh scene. The weather icon is drawn from parts that animate per condition.

Icons are Material Symbols Rounded (Apache 2.0). Fonts are from Google Fonts (SIL Open Font
License 1.1); each is pinned to one weight and reduced to the characters it shows. Both are
downloaded once into build-output/fonts/.

Run from the repository root:  python tools/watch_face.py
"""
import math
import os
import shutil
import sys
import urllib.request
from xml.etree import ElementTree
from xml.sax.saxutils import escape

import numpy as np
from fontTools import subset
from fontTools.ttLib import TTFont
from fontTools.varLib import instancer
from PIL import Image, ImageDraw, ImageFilter, ImageFont

RES = "watchface/src/main/res/"
DRAWABLE = RES + "drawable-nodpi/"
FONT_DIR = RES + "font/"
DOCS = "docs/assets/readme/"
CACHE = "build-output/fonts/"
ICON_FONT = CACHE + "MaterialSymbolsRounded.ttf"
ICON_FONT_URL = ("https://raw.githubusercontent.com/google/material-design-icons/master/variablefont/"
                 "MaterialSymbolsRounded%5BFILL,GRAD,opsz,wght%5D.ttf")
GOOGLE_FONTS = "https://raw.githubusercontent.com/google/fonts/main/"
PREVIEW_FONT = "C:/Windows/Fonts/SegUIVar.ttf"

SIZE = 450
C = SIZE / 2

# Colors of the floating lights, per palette, over a black background.
PALETTES = [
    ("northern", "Northern", (0x14B8A6, 0x10B981, 0x22D3EE, 0x2DD4BF, 0x6366F1)),
    ("midnight", "Midnight", (0x2563EB, 0x4F46E5, 0x1E40AF, 0x3B82F6, 0x312E81)),
    ("lagoon", "Lagoon", (0x0891B2, 0x0077B6, 0x22D3EE, 0x0E7490, 0x48CAE4)),
    ("dusk", "Dusk", (0xF97316, 0x7C3AED, 0xDB2777, 0x0EA5E9, 0xC2410C)),
    ("orchid", "Orchid", (0xC026D3, 0xA855F7, 0x7E22CE, 0xFB7185, 0xDB2777)),
    ("graphite", "Graphite", (0x6B7280, 0x4B5563, 0x9CA3AF, 0x374151, 0x52525B)),
]
COLORS = [
    ("white", "White", 0xF8FAFC),
    ("ice", "Ice", 0x93C5FD),
    ("aqua", "Aqua", 0x67E8F9),
    ("mint", "Mint", 0x6EE7B7),
    ("amber", "Amber", 0xFCD34D),
    ("rose", "Rose", 0xFDA4AF),
    ("lilac", "Lilac", 0xD8B4FE),
]
DEFAULT_ACCENT = "aqua"
# Temperature units: id, editor label, units with the large one first.
TEMP_UNITS = [
    ("f_c", "°F, then °C", "FC"),
    ("c_f", "°C, then °F", "CF"),
    ("f", "°F only", "F"),
    ("c", "°C only", "C"),
]
# WEATHER.TEMPERATURE_UNIT for Fahrenheit; temperatures arrive in the watch's own unit.
FAHRENHEIT = 2
HOUR_FORMATS = [
    ("auto", "Match phone"),
    ("h12", "12-hour"),
    ("h24", "24-hour"),
]
# id, editor label, Google Fonts path (None: the watch's own font), time weight, date weight.
FONTS = [
    ("oxanium", "Oxanium", "ofl/oxanium/Oxanium%5Bwght%5D.ttf", 300, 500),
    ("tektur", "Tektur", "ofl/tektur/Tektur%5Bwdth,wght%5D.ttf", 400, 500),
    ("outfit", "Outfit", "ofl/outfit/Outfit%5Bwght%5D.ttf", 300, 500),
    ("system", "Google Sans", None, 300, 500),
    ("sora", "Sora", "ofl/sora/Sora%5Bwght%5D.ttf", 300, 500),
    ("grotesk", "Space Grotesk", "ofl/spacegrotesk/SpaceGrotesk%5Bwght%5D.ttf", 400, 500),
    ("orbitron", "Orbitron", "ofl/orbitron/Orbitron%5Bwght%5D.ttf", 500, 600),
    ("serif", "DM Serif", "ofl/dmserifdisplay/DMSerifDisplay-Regular.ttf", 400, 400),
    ("mono", "JetBrains Mono", "ofl/jetbrainsmono/JetBrainsMono%5Bwght%5D.ttf", 300, 500),
]
DATE_FONT = "outfit"
TIME_CHARS = "0123456789: APM"
DATE_CHARS = (" ,.-0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZ"
              "\u00c0\u00c1\u00c2\u00c4\u00c6\u00c7\u00c8\u00c9\u00ca\u00cb\u00cd\u00ce\u00cf\u00d1"
              "\u00d3\u00d4\u00d6\u00d9\u00da\u00db\u00dc\u0152\u0178")
# id, editor label, decoration inside the Font, given its color.
EFFECTS = [
    ("shadow", "Soft shadow", lambda c: '<Shadow color="#CC000000" offsetX="0" offsetY="4" radius="10"/>'),
    ("lift", "3D lift", lambda c: '<Shadow color="#F0000000" offsetX="3" offsetY="4" radius="1.5"/>'),
    ("glow", "Glow", lambda c: f'<OutGlow color="{c}" radius="12"/>'),
    ("flat", "Flat", lambda c: ""),
]

ACCENT = "[CONFIGURATION.accent.0]"
TIME_COLOR = "[CONFIGURATION.time_color.0]"
DATE_COLOR = "[CONFIGURATION.date_color.0]"
LOW_BATTERY = "#FFF87171"

T = "([SECONDS_IN_DAY] + [MILLISECOND] / 1000.0)"

# Floating lights: radius, path amplitudes (x, y), angular rates in rad/s (x, y), phases (x, y).
LIGHTS = [
    (130, 120, 105, 0.051, 0.043, 0.0, 1.2),
    (110, 135, 115, 0.039, 0.057, 2.1, 0.3),
    (150, 95, 130, 0.047, 0.035, 4.0, 2.6),
    (100, 140, 95, 0.061, 0.049, 1.1, 4.4),
    (120, 110, 140, 0.033, 0.053, 5.2, 3.7),
]
LIGHT_STOPS = ((0.0, 0.62), (0.3, 0.44), (0.62, 0.16), (1.0, 0.0))
BREATH, BREATH_RATE = 0.14, 0.11

PATTERNS = [
    ("aurora", "Aurora lines"),
    ("glow", "Soft glow"),
    ("comets", "Comets"),
    ("ripples", "Ripples"),
    ("still_aurora", "Still aurora"),
    ("still", "Still glow"),
    ("still_comets", "Still comets"),
    ("still_ripples", "Still ripples"),
    ("halo", "Halo"),
    ("black", "Black"),
]
# Still patterns draw their animated pattern frozen at this second of the day; Halo never moves, and
# Black draws nothing over the black background.
STILL_T = 52000.0
STILL_OF = {"still": "glow", "still_aurora": "aurora", "still_comets": "comets", "still_ripples": "ripples"}
# Halo: one arc of light per palette color around the edge: diameter, arc length in degrees, and
# strands as (thickness, peak alpha), the first a wide soft haze.
HALO_D, HALO_SWEEP = 404, 64
HALO_STRANDS = ((18, 0.22), (3, 0.9))
# Aurora ribbons, one per palette color: oval width and height, center offset (x, y), arc length and
# start in degrees, turning rate in degrees per second (negative turns the other way).
RIBBONS = [
    (380, 320, 0, 10, 150, 0, 2.4),
    (310, 372, -14, 0, 130, 120, -1.8),
    (250, 200, 10, -8, 170, 220, 3.1),
    (420, 360, 0, 0, 110, 300, -1.3),
    (190, 250, -6, 12, 140, 60, 2.0),
]
# Strands of one ribbon: spacing outward in px, thickness, peak alpha. The first is a wide soft haze.
STRANDS = ((6, 22, 0.18), (0, 2.2, 0.95), (7, 1.4, 0.7), (14, 1.0, 0.5), (22, 0.8, 0.3))
ARC_FADE = ((0.0, 0.0), (0.4, 1.0), (0.6, 1.0), (1.0, 0.0))
# Comets, one per palette color: orbit radius, turning rate in degrees per second, start angle.
COMETS = [(196, 3.2, 0), (150, -4.1, 140), (104, 5.3, 250), (174, -2.6, 60), (126, 3.8, 320)]
COMET_TAIL, COMET_D = 55, 14
# Ripples: rings per palette color, seconds for one ring to spread from the center to the edge.
RIPPLE_PERIOD, RIPPLE_MAX = 26.0, 470

# Layout, symmetric about the vertical center line.
RING_D, RING_W = 432, 4
WX, WEATHER_Y = 46, 54
DATE_Y, DATE_H, DATE_SIZE = 124, 30, 20
TIME_Y, TIME_H, TIME_SIZE = 156, 108, 92
# Always-on mode draws the date and time this much larger, with the time at the exact center.
AOD_SCALE = 1.3
# Always-on brightness: id, editor label, alpha of the black layer drawn over the always-on text.
AOD_LEVELS = [
    ("bright", "Bright", 0),
    ("dim", "Dim", 110),
    ("dimmer", "Dimmer", 170),
]
DEFAULT_AOD = "dimmer"
# Widest the time may be, "00:00" plus small seconds; wider fonts are drawn smaller. Small seconds
# sit on the time's baseline in the time's color, faded.
TIME_MAX_W, CLOCK_MAX_W = 290, 330
SEC_SIZE, SEC_GAP, SEC_H, SEC_ALPHA = 32, 6, 40, 150
SECONDS_STYLES = [
    ("digits", "Small digits"),
    ("ring", "Ring"),
    ("none", "Off"),
]
STAT_W, STAT_H = 76, 54
# Three stats under the time: calories, steps, distance.
ROW_Y, ROW_DX = 262, 76
KEY_Y, KEY_D, KEY_DX = 326, 52, 78
KEY_FILL = "#FF2A2A2E"
DATA_SOURCE_ICON_ALPHA = 101
# Battery bar with the percentage under it.
BAR_Y, BATTERY_Y, BAR_W, BAR_H = 390, 399, 100, 6

ICONS = {
    "ic_heart": 0xE87E, "ic_steps": 0xF87D, "ic_calories": 0xEF55, "ic_distance": 0xF6EA,
    "ic_air": 0xE29C, "ic_rain": 0xE798, "ic_flashlight": 0xF00B, "ic_home": 0xE9B2,
    "ic_bolt": 0xEA0B,
}
# Air quality and chance of rain beside the weather and the date, straddling the line between them
# (the widest dates reach about 72 px from the center).
WX_STAT_Y, WX_STAT_DX = 78, 112
ICON_PX = 96

# Default data sources found on a Pixel Watch 5; the system source is the fallback when they are missing.
FITBIT = "com.fitbit.FitbitMobile/"
FITBIT_MAIN = FITBIT + "com.google.android.wearable.fitbit.mainapp.complications.offloadable."
FITBIT_OFFLOADABLE = FITBIT + "com.fitbit.complications.offloadable."
STATS = [
    (3, "Calories", C - ROW_DX, ROW_Y, "ic_calories",
     FITBIT_MAIN + "calories.OffloadableCaloriesComplicationDataSourceService", "EMPTY"),
    (4, "Steps", C, ROW_Y, "ic_steps",
     FITBIT_OFFLOADABLE + "steps.OffloadableStepsComplicationDataSourceService", "STEP_COUNT"),
    (5, "Distance", C + ROW_DX, ROW_Y, "ic_distance",
     FITBIT_MAIN + "distance.OffloadableDistanceComplicationDataSourceService", "EMPTY"),
]
# Fitbit's steps source sends a goal progress; air quality asks for a ranged value for its warning colors.
PRIMARY_TYPES = {4: "GOAL_PROGRESS", 2: "RANGED_VALUE"}
# Chance of rain and the weather come from the watch, so this hidden slot only gives them a tap that
# opens Google Weather's rain forecast; it covers both and stops where the date's tap area starts.
RAIN_TAP = (10, "Chance of rain",
            "com.google.android.apps.weather/com.google.android.wearable.weather.pixel.ui.complications."
            "precipitation.PrecipitationComplicationService")
RAIN_AREA = (round(C - WX - 10), WEATHER_Y, round(WX_STAT_DX + STAT_W / 2 + WX + 10), DATE_Y + 2 - WEATHER_Y)
WEATHER_STATS = [
    (2, "Air quality", C - WX_STAT_DX, WX_STAT_Y, "ic_air",
     "com.google.android.apps.weather/com.google.android.wearable.weather.pixel.ui.complications.aqi."
     "AqiComplicationService", "EMPTY"),
]
# Warning colors per stat slot, highest limit first: US air quality index.
WARN, DANGER = "#FFFCD34D", "#FFF87171"
ALERTS = {2: ((151, DANGER), (101, WARN))}
# Heart rate zones as Google Health colors them, from Light (below the first limit) to Peak. Limits
# are fractions of the heart rate reserve: maximum (220 - age) minus resting heart rate. The face
# cannot read age or resting heart rate, so age is an editor option and resting is assumed.
HEART_LIGHT = "#FF8AB4F8"
HEART_ZONES = ((0.85, "#FFF28B82"), (0.60, "#FFFCAD70"), (0.40, "#FFFDD663"))
RESTING_HR = 65
AGES = [(f"age_{a}", f"{a - 4} to {a + 5}", a) for a in (25, 35, 45, 55, 65, 75)]
DEFAULT_AGE = "age_45"
HEART = (1, "Heart rate", FITBIT_OFFLOADABLE + "heartrate.OffloadableHeartRateComplicationDataSourceService")
# The Flashlight app has no data source, so this package provides one. Heart rate sits between the
# buttons.
SHORTCUTS = [
    (6, "Flashlight", C - KEY_DX, "ic_flashlight",
     "com.lumifold.watchface/com.lumifold.watchface.FlashlightDataSourceService"),
    (8, "Home", C + KEY_DX, "ic_home",
     "com.google.android.apps.chromecast.app/com.google.android.apps.chromecast.wear.complications."
     "GhaWearComplicationProviderService"),
]


STRINGS = {}


def res_string(label):
    """The string resource holding an editor label; the watch face editor looks labels up by name."""
    key = "wf_" + "".join(ch if ch.isalnum() else "_" for ch in label.lower())
    STRINGS[key] = label
    return key


def strings_xml():
    body = "".join(f'    <string name="{k}">{escape(v)}</string>\n' for k, v in sorted(STRINGS.items()))
    return f'<?xml version="1.0" encoding="utf-8"?>\n<!-- Generated by tools/watch_face.py -->\n<resources>\n{body}</resources>\n'


def argb(rgb, alpha=1.0):
    return f"#{round(alpha * 255):02X}{rgb:06X}"


def f(v):
    return f"{v:.5f}".rstrip("0").rstrip(".")


def font(size, color, weight="NORMAL", body="", spacing=None, family="SYNC_TO_DEVICE"):
    ls = f' letterSpacing="{spacing}"' if spacing is not None else ""
    return (f'<Font family="{family}" size="{size}" weight="{weight}" color="{color}"{ls}>'
            f"{body}</Font>")


def template(fmt, *exprs):
    params = "".join(f'<Parameter expression="{escape(e, {chr(34): "&quot;"})}"/>' for e in exprs)
    return f"<Template>{fmt}{params}</Template>"


def text(x, y, w, h, body, align="CENTER"):
    return f'<PartText x="{x}" y="{y}" width="{w}" height="{h}"><Text align="{align}">{body}</Text></PartText>'


def image(x, y, w, h, resource, tint=None, alpha=None, transforms=""):
    t = f' tintColor="{tint}"' if tint else ""
    a = f' alpha="{alpha}"' if alpha is not None else ""
    return (f'<PartImage x="{round(x)}" y="{round(y)}" width="{round(w)}" height="{round(h)}"{t}{a}>{transforms}'
            f'<Image resource="{resource}"/></PartImage>')


def transform(target, value):
    return f'<Transform target="{target}" value="{value}"/>'


def condition(cases, default):
    exprs = "".join(f'<Expression name="{n}"><![CDATA[{e}]]></Expression>' for n, e, _ in cases)
    compares = "".join(f'<Compare expression="{n}">{body}</Compare>' for n, _, body in cases)
    fallback = f"<Default>{default}</Default>" if default else ""
    return f"<Condition><Expressions>{exprs}</Expressions>{compares}{fallback}</Condition>"


def group(name, body, x=0, y=0, w=SIZE, h=SIZE, alpha=None):
    a = f' alpha="{alpha}"' if alpha is not None else ""
    return f'<Group name="{name}" x="{round(x)}" y="{round(y)}" width="{round(w)}" height="{round(h)}"{a}>{body}</Group>'


def options(config_id, items):
    """A scene-side ListConfiguration: items are (option id, body)."""
    body = "".join(f'<ListOption id="{oid}">{group(f"{config_id}_{oid}", b)}</ListOption>' for oid, b in items)
    return f'<ListConfiguration id="{config_id}">{body}</ListConfiguration>'


AMBIENT_HIDE = '<Variant mode="AMBIENT" target="alpha" value="0"/>'
AMBIENT_SHOW = '<Variant mode="AMBIENT" target="alpha" value="255"/>'


# ----------------------------------------------------------------------------------------- background

def light_motion(i):
    """Center offset, scale and tilt of light i as (base, amplitude, rate, phase, function)."""
    r, ax, ay, wx, wy, px, py = LIGHTS[i]
    return {
        "x": (C - r, ax, wx, px, math.sin),
        "y": (C - r, ay, wy, py, math.cos),
        "scaleX": (1.0, BREATH, BREATH_RATE, 1.3 * i, math.sin),
        "scaleY": (1.0, BREATH, BREATH_RATE * 0.83, 0.7 * i, math.cos),
    }


def light(i, rgb):
    r = LIGHTS[i][0]
    moves = ""
    for target, (base, amp, w, phase, fn) in light_motion(i).items():
        trig = "sin" if fn is math.sin else "cos"
        moves += transform(target, f"{f(base)} + {f(amp)} * {trig}({T} * {f(w)} + {f(phase)})")
    colors = " ".join(argb(rgb, a) for _, a in LIGHT_STOPS)
    positions = " ".join(f(p) for p, _ in LIGHT_STOPS)
    return (f'<PartDraw x="{f(C - r)}" y="{f(C - r)}" width="{2 * r}" height="{2 * r}">{moves}'
            f'<Ellipse x="0" y="0" width="{2 * r}" height="{2 * r}"><Fill color="{argb(rgb)}">'
            f'<RadialGradient centerX="{r}" centerY="{r}" radius="{r}" colors="{colors}" '
            f'positions="{positions}"/></Fill></Ellipse></PartDraw>')


def faded_stroke(rgb, alpha, thickness, cx, cy, start, sweep, stops=ARC_FADE):
    """A stroke whose alpha follows stops along an arc from start to start + sweep degrees."""
    colors = " ".join(argb(rgb, alpha * a) for _, a in stops)
    positions = " ".join(f(p) for p, _ in stops)
    return (f'<Stroke color="{argb(rgb)}" thickness="{f(thickness)}" cap="ROUND">'
            f'<SweepGradient centerX="{f(cx)}" centerY="{f(cy)}" startAngle="{f(start)}" '
            f'endAngle="{f(start + sweep)}" colors="{colors}" positions="{positions}"/></Stroke>')


def turning(start, rate, wobble=0.0, wobble_rate=0.0, phase=0.0):
    wob = f" + {f(wobble)} * sin({T} * {f(wobble_rate)} + {f(phase)})" if wobble else ""
    return transform("angle", f"{f(start)} + {T} * {f(rate)}{wob}")


def full_draw(body, transforms=""):
    return f'<PartDraw x="0" y="0" width="{SIZE}" height="{SIZE}">{transforms}{body}</PartDraw>'


def aurora(i, rgb):
    w, h, dx, dy, sweep, start, rate = RIBBONS[i]
    cx, cy = C + dx, C + dy
    strands = ""
    for j, (gap, thickness, alpha) in enumerate(STRANDS):
        sw, sh = w + 2 * gap, h + 2 * gap
        breathe = (transform("width", wave(sw, 9, 0.05 + 0.01 * j, i + 0.6 * j))
                   + transform("height", wave(sh, 9, 0.043 + 0.01 * j, i + 1.1 * j)))
        arc_el = (f'<Arc centerX="{f(cx)}" centerY="{f(cy)}" width="{f(sw)}" height="{f(sh)}" startAngle="0" '
                  f'endAngle="{f(sweep)}">{breathe}{faded_stroke(rgb, alpha, thickness, cx, cy, 0, sweep)}</Arc>')
        strands += full_draw(arc_el, turning(start, rate, 4, 0.09 * (j + 1), i + j))
    shimmer = f"clamp({wave(150, 115, 0.06, i * 1.3)}, 40, 255)"
    return f'<Group name="ribbon_{i}" x="0" y="0" width="{SIZE}" height="{SIZE}">' \
           f'{transform("alpha", shimmer)}{strands}</Group>'


def comet(i, rgb):
    r, rate, orbit_start = COMETS[i]
    d = COMET_D
    # The tail trails behind the head at 12 o'clock, on whichever side the comet is coming from.
    start, stops = (360 - COMET_TAIL, ((0, 0), (1, 1))) if rate > 0 else (0, ((0, 1), (1, 0)))
    tail = (f'<Arc centerX="{f(C)}" centerY="{f(C)}" width="{2 * r}" height="{2 * r}" startAngle="{start}" '
            f'endAngle="{start + COMET_TAIL}">{faded_stroke(rgb, 0.8, 2, C, C, start, COMET_TAIL, stops)}</Arc>')
    head = (f'<Ellipse x="{f(C - d / 2)}" y="{f(C - r - d / 2)}" width="{d}" height="{d}"><Fill color="{argb(rgb)}">'
            f'<RadialGradient centerX="{f(C)}" centerY="{f(C - r)}" radius="{d / 2:g}" '
            f'colors="#FFFFFFFF {argb(rgb, 0.85)} {argb(rgb, 0)}" positions="0 0.3 1"/></Fill></Ellipse>')
    return full_draw(tail + head, turning(orbit_start, rate))


def ripple(i, rgb):
    rings = ""
    n = len(PALETTES[0][2])
    for k in range(2):
        p = cycle(1 / RIPPLE_PERIOD, (i + k * n) / (2 * n))
        size = f"20 + {RIPPLE_MAX - 20} * {p}"
        fade = transform("alpha", f"clamp(255 * 4 * {p} * (1 - {p}), 0, 255)")
        rings += full_draw(f'<Arc centerX="{f(C)}" centerY="{f(C)}" width="20" height="20" startAngle="0" '
                           f'endAngle="360">{transform("width", size)}{transform("height", size)}'
                           f'<Stroke color="{argb(rgb, 0.75)}" thickness="1.5"/></Arc>', fade)
    return rings


def halo(i, rgb):
    start = i * 360 / len(PALETTES[0][2])
    arcs = "".join(f'<Arc centerX="{f(C)}" centerY="{f(C)}" width="{HALO_D}" height="{HALO_D}" startAngle="{f(start)}" '
                   f'endAngle="{f(start + HALO_SWEEP)}">{faded_stroke(rgb, a, w, C, C, start, HALO_SWEEP)}</Arc>'
                   for w, a in HALO_STRANDS)
    return full_draw(arcs)


def frozen(part):
    """part drawn with the time of day fixed at STILL_T, so every transform is a constant."""
    def draw(i, rgb):
        global T
        moving, T = T, f(STILL_T)
        try:
            return part(i, rgb)
        finally:
            T = moving
    return draw


PATTERN_PARTS = {"aurora": aurora, "glow": light, "comets": comet, "ripples": ripple, "halo": halo}
PATTERN_PARTS.update({still: frozen(PATTERN_PARTS[moving]) for still, moving in STILL_OF.items()})


def background():
    def palettes(part):
        return options("palette", [(pid, "".join(part(i, rgb) for i, rgb in enumerate(lights)))
                                   for pid, _, lights in PALETTES])
    items = [(pat, palettes(PATTERN_PARTS[pat]) if pat != "black" else "") for pat, _ in PATTERNS]
    return group("flow", AMBIENT_HIDE + options("pattern", items))


# ------------------------------------------------------------------------------------- seconds ring

def arc(color, thickness, end_expr=None):
    sweep = transform("endAngle", end_expr) if end_expr else ""
    return (f'<PartDraw x="0" y="0" width="{SIZE}" height="{SIZE}">'
            f'<Arc centerX="{f(C)}" centerY="{f(C)}" width="{RING_D}" height="{RING_D}" startAngle="0" '
            f'endAngle="360">{sweep}<Stroke color="{color}" thickness="{thickness}" cap="ROUND"/></Arc></PartDraw>')


def seconds_ring():
    ring = group("seconds", AMBIENT_HIDE + arc("#1FFFFFFF", RING_W)
                 + arc(ACCENT, RING_W, "([SECOND] + [MILLISECOND] / 1000.0) * 6"))
    return options("seconds_style", [(sid, ring if sid == "ring" else "") for sid, _ in SECONDS_STYLES])


# ------------------------------------------------------------------------------------------ weather

def wave(base, amp, rate, phase=0.0):
    return f"{f(base)} + {f(amp)} * sin({T} * {f(rate)} + {f(phase)})"


def cycle(rate, phase):
    return f"fract({T} * {f(rate)} + {f(phase)})"


def sun(x, y, d):
    core = d * 0.52
    spin = transform("angle", f"{cycle(1 / 24, 0)} * 360")
    glow = transform("alpha", wave(215, 40, 1.4))
    return (image(x, y, d, d, "wx_sun_rays", transforms=spin + glow)
            + image(x + (d - core) / 2, y + (d - core) / 2, core, core, "wx_sun_core"))


def moon(x, y, d):
    return image(x, y, d, d, "wx_moon", transforms=transform("y", wave(y, 1.5, 0.7)))


def star(x, y, d, phase):
    return image(x, y, d, d, "wx_star", transforms=transform("alpha", f"clamp({wave(150, 130, 1.8, phase)}, 0, 255)"))


def cloud(x, y, w, res="wx_cloud", rate=0.45, phase=0.0):
    return image(x, y, w, w * 0.62, res, transforms=transform("x", wave(x, 2.5, rate, phase)))


def falling(res, xs, y0, fall, w, h, rate, sway=0.0):
    parts = ""
    for k, x in enumerate(xs):
        p = cycle(rate, k / len(xs))
        moves = transform("y", f"{f(y0)} + {f(fall)} * {p}") + transform("alpha", f"255 * (1 - {p})")
        if sway:
            moves += transform("x", wave(x, sway, 2.2, k * 2.0))
        parts += image(x, y0, w, h, res, transforms=moves)
    return parts


def bars(rows, rate, amp):
    parts = ""
    for k, (x, y, w) in enumerate(rows):
        parts += image(x, y, w, 4, "wx_bar", alpha=200, transforms=transform("x", wave(x, amp, rate, k * 1.7)))
    return parts


def weather_art():
    drops = lambda xs: falling("wx_drop", xs, 25, 15, 4, 9, 1.1)  # noqa: E731
    flakes = lambda xs: falling("wx_flake", xs, 26, 15, 6, 6, 0.38, sway=1.5)  # noqa: E731
    lightning = image(18, 22, 11, 19, "wx_bolt",
                      transforms=transform("alpha", f"clamp(sin({T} * 2.6) * 1100 - 900, 0, 255)"))
    dark = cloud(5, 3, 36, "wx_cloud_dark", 0.35)
    return {
        "sun": sun(0, 0, WX),
        "moon": moon(7, 7, 30) + star(35, 5, 7, 0) + star(37, 27, 5, 2.1) + star(4, 35, 5, 4.2),
        "partly_day": sun(0, 0, 30) + cloud(10, 18, 34),
        "partly_night": moon(2, 2, 22) + star(32, 4, 6, 1.0) + cloud(10, 18, 34),
        "cloud": cloud(1, 9, 28, "wx_cloud_back", 0.3, 2.0) + cloud(10, 18, 34),
        "rain": dark + drops((13, 21, 29)),
        "snow": cloud(5, 3, 36, "wx_cloud", 0.35) + flakes((11, 20, 29)),
        "sleet": dark + drops((14, 30)) + flakes((21,)),
        "storm": dark + lightning + drops((12, 32)),
        "fog": bars(((6, 14, 34), (9, 22, 28), (5, 30, 32)), 0.6, 4),
        "wind": bars(((4, 15, 30), (12, 23, 30), (6, 31, 22)), 1.3, 6),
    }


# First match wins; anything else (cloudy, unknown) shows clouds.
WEATHER = [
    ("sun", "([WEATHER.CONDITION] == 1 || [WEATHER.CONDITION] == 8) && [WEATHER.IS_DAY]"),
    ("moon", "[WEATHER.CONDITION] == 1 || [WEATHER.CONDITION] == 8"),
    ("partly_day", "[WEATHER.CONDITION] == 14 && [WEATHER.IS_DAY]"),
    ("partly_night", "[WEATHER.CONDITION] == 14"),
    ("fog", "[WEATHER.CONDITION] == 3 || [WEATHER.CONDITION] == 13"),
    ("rain", "[WEATHER.CONDITION] == 4 || [WEATHER.CONDITION] == 6 || [WEATHER.CONDITION] == 12"),
    ("snow", "[WEATHER.CONDITION] == 5 || [WEATHER.CONDITION] == 7 || [WEATHER.CONDITION] == 11"),
    ("sleet", "[WEATHER.CONDITION] == 10"),
    ("storm", "[WEATHER.CONDITION] == 9"),
    ("wind", "[WEATHER.CONDITION] == 15"),
]


def temperature():
    """The temperature in the units chosen in the editor: the first large, the second small beneath it."""
    raw = "[WEATHER.TEMPERATURE]"
    exprs = {"F": {True: raw, False: f"round({raw} * 9 / 5 + 32)"},
             "C": {True: f"round(({raw} - 32) * 5 / 9)", False: raw}}

    def reading(units, is_f):
        big = text(f(C), 0, 100, 30, font(28, "#FFFFFFFF", "MEDIUM", template(f"%s°{units[0]}", exprs[units[0]][is_f])),
                   "START")
        if len(units) == 1:
            return big
        small = text(f(C + 2), 30, 100, 16, font(14, "#99FFFFFF", "MEDIUM",
                                                  template(f"%s°{units[1]}", exprs[units[1]][is_f])), "START")
        return big + small

    items = [(tid, condition([(f"temp_f_{tid}", f"[WEATHER.TEMPERATURE_UNIT] == {FAHRENHEIT}",
                               reading(units, True))], reading(units, False)))
             for tid, _, units in TEMP_UNITS]
    return group("temperature", options("temp_units", items), 0, 0, SIZE, WX)


def weather():
    art = weather_art()
    icon_x = C - WX - 6
    cases = [(f"wx_{n}", e, group(f"wx_{n}", art[n], icon_x, 0, WX, WX)) for n, e in WEATHER]
    icon = condition(cases, group("wx_cloud", art["cloud"], icon_x, 0, WX, WX))
    missing = text(f(C - 50), 0, 100, WX, font(24, "#80FFFFFF", "MEDIUM", "--°"))
    body = condition([("weather_ready", "[WEATHER.IS_AVAILABLE]", icon + temperature())], missing)
    return group("weather", AMBIENT_HIDE + body, 0, WEATHER_Y, SIZE, WX)


# ---------------------------------------------------------------------------------- time and date

def face_font(fid, role):
    """Font family and weight for font fid as the time or the date."""
    path = next(p for i, _, p, _, _ in FONTS if i == fid)
    if path is None:
        return "SYNC_TO_DEVICE", "LIGHT" if role == "time" else "MEDIUM"
    return f"wf_{fid}_{role}", "NORMAL"


def time_layout(fid):
    """Time size, small seconds size, and the x where the time ends, so the time and the seconds
    together stay centered and within TIME_MAX_W and CLOCK_MAX_W."""
    path = FONT_DIR + f"wf_{fid}_time.ttf"
    fnt = ImageFont.truetype(path, 100) if os.path.exists(path) else preview_font({}, fid, "time", 100)
    time_w, sec_w = fnt.getlength("00:00") / 100, fnt.getlength("00") / 100
    k = min(1.0, TIME_MAX_W / (time_w * TIME_SIZE),
            (CLOCK_MAX_W - SEC_GAP) / (time_w * TIME_SIZE + sec_w * SEC_SIZE))
    size, sec_size = round(TIME_SIZE * k, 1), round(SEC_SIZE * k, 1)
    return size, sec_size, C - (time_w * size + SEC_GAP + sec_w * sec_size) / 2 + time_w * size


def clock(fid, hid, color, effect, seconds=False, ambient=False):
    """The time as text, since TimeText's Font takes no shadow or glow; seconds adds small, faded
    seconds on the time's baseline, and ambient draws it larger at the exact center."""
    family, weight = face_font(fid, "time")
    size, sec_size, time_end = time_layout(fid)
    k, yc = (AOD_SCALE, C) if ambient else (1.0, TIME_Y + TIME_H / 2)
    top, h = round(yc - TIME_H * k / 2), round(TIME_H * k)

    def digits(hour):
        body = effect(color) + template("%s:%s", hour, "[MINUTE_Z]")
        if not seconds:
            return text(20, top, 410, h, font(round(size * k, 1), color, weight, body, family=family))
        sec_y = yc + 0.35 * (size - sec_size) - SEC_H / 2
        sec = effect(color) + template("%s", "[SECOND_Z]")
        return (text(10, top, round(time_end - 10), h, font(size, color, weight, body, family=family), "END")
                + group("small_seconds", text(0, 0, 100, SEC_H, font(sec_size, color, weight, sec, family=family),
                                              "START"), round(time_end + SEC_GAP), round(sec_y), 100, SEC_H,
                        alpha=SEC_ALPHA))

    h12, h24 = digits("[HOUR_1_12_Z]"), digits("[HOUR_0_23_Z]")
    if hid == "auto":
        return condition([("phone_24h", "[IS_24_HOUR_MODE]", h24)], h12)
    return h24 if hid == "h24" else h12


def date_text(fid, color, effect, ambient=False):
    family, weight = face_font(fid, "date")
    body = (effect(color) + "<Upper>"
            + template("%s, %s %s", "[DAY_OF_WEEK_S]", "[MONTH_S]", "[DAY]") + "</Upper>")
    if not ambient:
        return text(30, DATE_Y, 390, DATE_H, font(DATE_SIZE, color, weight, body, 0.08, family))
    yc = C - (TIME_Y + TIME_H / 2 - DATE_Y - DATE_H / 2) * AOD_SCALE
    h = round(DATE_H * AOD_SCALE)
    return text(30, round(yc - h / 2), 390, h, font(round(DATE_SIZE * AOD_SCALE, 1), color, weight, body, 0.08, family))


def time_and_date(effects):
    def clocks(effect, color, seconds, ambient=False):
        return options("time_font", [
            (fid, options("hours", [(hid, clock(fid, hid, color, effect, seconds, ambient))
                                    for hid, *_ in HOUR_FORMATS]))
            for fid, *_ in FONTS])

    def styled_clocks(effect, color):
        return options("seconds_style", [(sid, clocks(effect, color, sid == "digits")) for sid, _ in SECONDS_STYLES])

    def dates(effect, ambient=False):
        return options("date_font", [(fid, date_text(fid, DATE_COLOR, effect, ambient)) for fid, *_ in FONTS])

    shown = options("effect", [(eid, styled_clocks(fx, TIME_COLOR) + dates(fx)) for eid, _, fx in effects])
    flat = EFFECTS[-1][2]
    ambient = clocks(flat, TIME_COLOR, False, True) + dates(flat, True)
    taps = (group("time_tap", '<Launch target="ALARM"/>', C - 150, TIME_Y + 8, 300, TIME_H - 16)
            + group("date_tap", '<Launch target="CALENDAR"/>', C - 80, DATE_Y + 2, 160, DATE_H))
    shade = full_draw('<Rectangle x="0" y="0" width="450" height="450"><Fill color="#FF000000"/></Rectangle>')
    dim = options("aod_brightness", [
        (lid, group("aod_shade", f'<Variant mode="AMBIENT" target="alpha" value="{a}"/>' + shade, alpha=0) if a else "")
        for lid, _, a in AOD_LEVELS])
    return (group("text", AMBIENT_HIDE + shown)
            + group("text_ambient", AMBIENT_SHOW + ambient, alpha=0)
            + dim + taps)


# ------------------------------------------------------------------------------------- data slots

def policy(primary, primary_type, fallback, fallback_type):
    p = f'primaryProvider="{primary}" primaryProviderType="{primary_type}" ' if primary else ""
    return (f'<DefaultProviderPolicy {p}defaultSystemProvider="{fallback}" '
            f'defaultSystemProviderType="{fallback_type}"/>')


def stat_parts(icon, value_expr, dx=0, alerts=(), name="stat", dy=0, base=None):
    """Icon over value; alerts are (expression, limit, color), highest limit first; base colors the
    icon and value below every limit."""

    def reading(tint, color, body=None):
        body = body if body is not None else template(value_expr[0], *value_expr[1:])
        dim = 110 if body == "--" else None
        icon_px = 22
        return (image(dx + (STAT_W - icon_px) / 2, dy + 12 - icon_px / 2, icon_px, icon_px, icon, tint, dim)
                + text(dx, dy + 25, STAT_W, STAT_H - 25, font(18, color, "MEDIUM", body)))

    cases = [(f"{name}_alert_{k}", f"{expr} >= {limit}", reading(color, color))
             for k, (expr, limit, color) in enumerate(alerts)]
    normal = reading(base, base) if base else reading(ACCENT, "#FFFFFFFF")
    shown = condition(cases, normal) if cases else normal
    return shown, reading(ACCENT, "#66FFFFFF", "--")


def stat_slot(slot_id, label, xc, y, icon, primary, fallback, area=None, customizable=True):
    """A data slot drawn at (xc, y); area (x, y, width, height) widens its tap area."""
    x = round(xc - STAT_W / 2)
    box_x, box_y, box_w, h_box = area if area else (x, y, STAT_W, STAT_H)
    # Text does not compare as a number, so warning colors need a ranged value.
    alerts = [("[COMPLICATION.RANGED_VALUE_VALUE]", limit, color) for limit, color in ALERTS.get(slot_id, ())]
    shown, missing = stat_parts(icon, ("%s", "[COMPLICATION.TEXT]"), x - box_x, (), f"slot_{slot_id}", y - box_y)
    ranged = stat_parts(icon, ("%s", "[COMPLICATION.TEXT]"), x - box_x, alerts, f"slot_{slot_id}_ranged",
                        y - box_y)[0]
    y, h = box_y, h_box
    types = ("SHORT_TEXT", "RANGED_VALUE", "GOAL_PROGRESS")
    body = "".join(f'<Complication type="{t}">{ranged if t == "RANGED_VALUE" else shown}</Complication>'
                   for t in types)
    body += f'<Complication type="EMPTY">{missing}</Complication>'
    return (f'<ComplicationSlot slotId="{slot_id}" displayName="{res_string(label)}" x="{box_x}" y="{y}" '
            f'width="{box_w}" height="{h}" supportedTypes="{" ".join(types)}" '
            f'isCustomizable="{"TRUE" if customizable else "FALSE"}">'
            + policy(primary, PRIMARY_TYPES.get(slot_id, "SHORT_TEXT"), fallback, "SHORT_TEXT")
            + f'<BoundingBox x="0" y="0" width="{box_w}" height="{h}"/>{AMBIENT_HIDE}{body}</ComplicationSlot>')


def key_disc(fill=KEY_FILL):
    return (f'<PartDraw x="0" y="0" width="{KEY_D}" height="{KEY_D}"><Ellipse x="2" y="2" width="{KEY_D - 4}" '
            f'height="{KEY_D - 4}"><Fill color="{fill}"/><Stroke color="#38FFFFFF" thickness="1"/>'
            f"</Ellipse></PartDraw>")


def heart_button():
    """Heart rate between the buttons, drawn like a stat in its zone color. Data source text does not
    compare as a number, so the zone follows the watch's own heart rate reading."""
    slot_id, label, primary = HEART
    x, y = round(C - STAT_W / 2), KEY_Y - 1

    def zones(age):
        reserve = 220 - age - RESTING_HR
        alerts = [("[HEART_RATE]", round(RESTING_HR + share * reserve), color) for share, color in HEART_ZONES]
        return stat_parts("ic_heart", ("%s", "[COMPLICATION.TEXT]"), alerts=alerts, name=f"heart_{age}",
                          base=HEART_LIGHT)[0]

    shown = group("heart_zones", options("heart_age", [(aid, zones(age)) for aid, _, age in AGES]),
                  0, 0, STAT_W, STAT_H)
    missing = stat_parts("ic_heart", ("%s", "--"))[1]
    types = ("SHORT_TEXT", "RANGED_VALUE")
    body = "".join(f'<Complication type="{t}">{shown}</Complication>' for t in types)
    body += f'<Complication type="EMPTY">{missing}</Complication>'
    return (f'<ComplicationSlot slotId="{slot_id}" displayName="{res_string(label)}" x="{x}" y="{y}" '
            f'width="{STAT_W}" height="{STAT_H}" supportedTypes="{" ".join(types)}" isCustomizable="TRUE">'
            + policy(primary, "SHORT_TEXT", "HEART_RATE", "SHORT_TEXT")
            + f'<BoundingBox x="0" y="0" width="{STAT_W}" height="{STAT_H}"/>{AMBIENT_HIDE}{body}</ComplicationSlot>')


def rain_chance():
    shown, _ = stat_parts("ic_rain", ("%s%%", "[WEATHER.CHANCE_OF_PRECIPITATION]"), name="rain")
    body = condition([("rain_ready", "[WEATHER.IS_AVAILABLE]", shown)], "")
    return group("rain", AMBIENT_HIDE + body, round(C + WX_STAT_DX - STAT_W / 2), WX_STAT_Y, STAT_W, STAT_H)


def rain_tap():
    """A slot that draws nothing and only opens its data source's app when tapped."""
    slot_id, label, primary = RAIN_TAP
    x, y, w, h = RAIN_AREA
    types = ("SHORT_TEXT", "RANGED_VALUE")
    body = "".join(f'<Complication type="{t}"/>' for t in types + ("EMPTY",))
    return (f'<ComplicationSlot slotId="{slot_id}" displayName="{res_string(label)}" x="{x}" y="{y}" '
            f'width="{w}" height="{h}" supportedTypes="{" ".join(types)}" isCustomizable="FALSE">'
            + policy(primary, "SHORT_TEXT", "EMPTY", "SHORT_TEXT")
            + f'<BoundingBox x="0" y="0" width="{w}" height="{h}"/>{body}</ComplicationSlot>')


def shortcut_slot(slot_id, label, xc, icon, primary):
    x = round(xc - KEY_D / 2)
    icon_px = 26
    pad = (KEY_D - icon_px) / 2

    # The watch draws nothing for an unset slot, so the default button is a fixed layer under the tap
    # area; an app picked in the editor draws an opaque disc and its own icon over it.
    cover = key_disc()
    button = group(f"key_{slot_id}", AMBIENT_HIDE + cover + image(pad, pad, icon_px, icon_px, icon),
                   x, KEY_Y, KEY_D, KEY_D)
    app_px = 30
    app_pad = (KEY_D - app_px) / 2
    body = (f'<Complication type="SMALL_IMAGE">{cover}'
            f'{image(app_pad, app_pad, app_px, app_px, "[COMPLICATION.SMALL_IMAGE]")}</Complication>'
            f'<Complication type="MONOCHROMATIC_IMAGE">{cover}'
            f'{image(pad, pad, icon_px, icon_px, "[COMPLICATION.MONOCHROMATIC_IMAGE]", "#FFFFFFFF")}</Complication>'
            '<Complication type="EMPTY"/>')
    types = ("SMALL_IMAGE", "MONOCHROMATIC_IMAGE")
    return button + (f'<ComplicationSlot slotId="{slot_id}" displayName="{res_string(label)}" x="{x}" y="{KEY_Y}" '
            f'width="{KEY_D}" height="{KEY_D}" supportedTypes="{" ".join(types)}" isCustomizable="TRUE">'
            + policy(primary, "MONOCHROMATIC_IMAGE", "EMPTY", "SMALL_IMAGE")
            + f'<BoundingOval x="0" y="0" width="{KEY_D}" height="{KEY_D}"/>{AMBIENT_HIDE}{body}</ComplicationSlot>')


# ------------------------------------------------------------------------------------------ battery

def battery():
    x0 = C - BAR_W / 2

    def bar(color):
        grow = transform("width", "clamp([BATTERY_PERCENT], 3, 100)")
        return (f'<PartDraw x="{f(x0)}" y="{BAR_Y}" width="{BAR_W}" height="{BAR_H}">'
                f'<RoundRectangle x="0" y="0" width="{BAR_W}" height="{BAR_H}" cornerRadiusX="{BAR_H / 2:g}" '
                f'cornerRadiusY="{BAR_H / 2:g}">{grow}<Fill color="{color}"/></RoundRectangle></PartDraw>')

    track = (f'<PartDraw x="{f(x0)}" y="{BAR_Y}" width="{BAR_W}" height="{BAR_H}">'
             f'<RoundRectangle x="0" y="0" width="{BAR_W}" height="{BAR_H}" cornerRadiusX="{BAR_H / 2:g}" '
             f'cornerRadiusY="{BAR_H / 2:g}"><Fill color="#2EFFFFFF"/></RoundRectangle></PartDraw>')
    low = "[BATTERY_PERCENT] <= 15 && ![BATTERY_CHARGING_STATUS]"
    fill = condition([("battery_low", low, bar(LOW_BATTERY))], bar(ACCENT))
    label = text(f(C - 40), BATTERY_Y, 80, 22, font(15, "#CCFFFFFF", "MEDIUM", template("%s%%", "[BATTERY_PERCENT]")))
    bolt = condition([("charging", "[BATTERY_CHARGING_STATUS]",
                       image(C - 42, BATTERY_Y + 3, 16, 16, "ic_bolt", ACCENT))], "")
    tap_area = group("battery_tap", '<Launch target="BATTERY_STATUS"/>', C - 60, BAR_Y - 8, 120,
                     BATTERY_Y + 26 - BAR_Y)
    return group("battery", AMBIENT_HIDE + track + fill + label + bolt + tap_area)


# ----------------------------------------------------------------------------------------- document

def user_configurations():
    def list_config(cid, label, items, icon_prefix, default=None):
        opts = "".join(f'<ListOption id="{oid}" displayName="{res_string(name)}" icon="{icon_prefix}{oid}"/>'
                       for oid, name in items)
        return (f'<ListConfiguration id="{cid}" displayName="{res_string(label)}" '
                f'defaultValue="{default or items[0][0]}">'
                f"{opts}</ListConfiguration>")

    def color_config(cid, label, default):
        opts = "".join(f'<ColorOption id="{oid}" displayName="{res_string(name)}" colors="{argb(rgb)}"/>'
                       for oid, name, rgb in COLORS)
        return (f'<ColorConfiguration id="{cid}" displayName="{res_string(label)}" defaultValue="{default}">'
                f"{opts}</ColorConfiguration>")

    fonts = [(fid, name) for fid, name, *_ in FONTS]
    return ("<UserConfigurations>"
            + list_config("pattern", "Pattern", PATTERNS, "pattern_")
            + list_config("palette", "Colors", [(p, n) for p, n, _ in PALETTES], "swatch_")
            + color_config("accent", "Accent", DEFAULT_ACCENT)
            + list_config("time_font", "Time font", fonts, "font_time_")
            + color_config("time_color", "Time color", "white")
            + list_config("date_font", "Date font", fonts, "font_date_", DATE_FONT)
            + color_config("date_color", "Date color", DEFAULT_ACCENT)
            + list_config("effect", "Text effect", [(e, n) for e, n, _ in EFFECTS], "effect_")
            + list_config("hours", "Time format", HOUR_FORMATS, "hours_")
            + list_config("temp_units", "Temperature", [(t, n) for t, n, _ in TEMP_UNITS], "temp_")
            + list_config("seconds_style", "Seconds", SECONDS_STYLES, "seconds_")
            + list_config("aod_brightness", "Always-on brightness", [(i, n) for i, n, _ in AOD_LEVELS], "aod_", DEFAULT_AOD)
            + list_config("heart_age", "Age for heart zones", [(a, n) for a, n, _ in AGES], "", DEFAULT_AGE)
            + "</UserConfigurations>")


def watchface_xml():
    scene = (background() + seconds_ring() + weather() + time_and_date(EFFECTS)
             + rain_chance()
             + "".join(stat_slot(*s) for s in STATS)
             + "".join(stat_slot(*s, customizable=False) for s in WEATHER_STATS)
             + rain_tap()
             + "".join(shortcut_slot(*s) for s in SHORTCUTS) + heart_button()
             + battery())
    return ('<?xml version="1.0" encoding="utf-8"?>\n'
            f'<WatchFace width="{SIZE}" height="{SIZE}" clipShape="CIRCLE">'
            '<Metadata key="CLOCK_TYPE" value="DIGITAL"/>'
            '<Metadata key="PREVIEW_TIME" value="10:08:32"/>'
            f'{user_configurations()}<Scene backgroundColor="#FF000000">{scene}</Scene></WatchFace>\n')


def pretty(doc):
    """Indents the generated XML so diffs stay readable.

    Elements with their own text (Template, Expression) are left untouched: the runtime renders every
    character of a Template, so an added newline turns the value into an ellipsis.
    ElementTree does not write CDATA, so expressions come out entity-escaped, which parses the same.
    """
    root = ElementTree.fromstring(doc.encode("utf-8"))

    def indent(elem, depth):
        if len(elem) == 0 or (elem.text and elem.text.strip()):
            return
        pad = "\n" + "  " * (depth + 1)
        elem.text = pad
        for child in elem:
            indent(child, depth + 1)
            child.tail = pad
        elem[-1].tail = "\n" + "  " * depth

    indent(root, 0)
    return '<?xml version="1.0" encoding="utf-8"?>\n' + ElementTree.tostring(root, encoding="unicode") + "\n"


# -------------------------------------------------------------------------------------------- fonts

def download(url, path):
    if not os.path.exists(path):
        os.makedirs(os.path.dirname(path), exist_ok=True)
        urllib.request.urlretrieve(url, path)
    return path


def write_fonts():
    """Pins each Google Font to one weight per role and keeps only the characters that role draws."""
    paths = {}
    os.makedirs(FONT_DIR, exist_ok=True)
    for fid, _, src, time_w, date_w in FONTS:
        if src is None:
            continue
        cached = download(GOOGLE_FONTS + src, CACHE + src.rsplit("/", 1)[1].replace("%5B", "[").replace("%5D", "]"))
        for role, weight, chars in (("time", time_w, TIME_CHARS), ("date", date_w, DATE_CHARS)):
            fnt = TTFont(cached)
            if "fvar" in fnt:
                axes = {a.axisTag: (weight if a.axisTag == "wght" else None) for a in fnt["fvar"].axes}
                fnt = instancer.instantiateVariableFont(fnt, axes)
            opts = subset.Options()
            opts.layout_features = ["*"]
            opts.name_IDs = ["*"]
            sub = subset.Subsetter(opts)
            sub.populate(text=chars)
            sub.subset(fnt)
            out = FONT_DIR + f"wf_{fid}_{role}.ttf"
            fnt.save(out)
            paths[(fid, role)] = out
    return paths


# ---------------------------------------------------------------------------------------------- art

def icon_font():
    download(ICON_FONT_URL, ICON_FONT)
    fnt = ImageFont.truetype(ICON_FONT, ICON_PX)
    fnt.set_variation_by_axes([1, 0, 48, 500])
    return fnt


def glyph(fnt, codepoint):
    img = Image.new("L", (ICON_PX, ICON_PX), 0)
    ImageDraw.Draw(img).text((0, ICON_PX), chr(codepoint), font=fnt, fill=255, anchor="ls")
    return img


def sparkle(px=ICON_PX, k=3.4, r=0.46):
    """A four-point sparkle: an astroid-like star, drawn large and reduced for smooth edges."""
    big = px * 4
    img = Image.new("L", (big, big), 0)
    pts = []
    for n in range(720):
        t = 2 * math.pi * n / 720
        cx, sy = math.cos(t), math.sin(t)
        pts.append((big / 2 + big * r * math.copysign(abs(cx) ** k, cx),
                    big / 2 + big * r * math.copysign(abs(sy) ** k, sy)))
    ImageDraw.Draw(img).polygon(pts, fill=255)
    return img.resize((px, px), Image.LANCZOS)


def colored(mask, rgb):
    out = Image.new("RGBA", mask.size, rgb + (0,))
    out.putalpha(mask)
    return out


def weather_images():
    """Parts of the animated weather icon, drawn at 4x and reduced; sizes are their on-face size x 3."""
    def canvas(w, h):
        return Image.new("L", (w * 12, h * 12), 0)

    def done(mask, w, h, rgb):
        return colored(mask.resize((w * 3, h * 3), Image.LANCZOS), rgb)

    art = {}
    m = canvas(46, 46)
    d = ImageDraw.Draw(m)
    cx = cy = 46 * 6
    for k in range(8):
        a = k * math.pi / 4
        r0, r1, w = 46 * 12 * 0.33, 46 * 12 * 0.46, 46 * 12 * 0.075
        x0, y0 = cx + r0 * math.cos(a), cy + r0 * math.sin(a)
        x1, y1 = cx + r1 * math.cos(a), cy + r1 * math.sin(a)
        d.line((x0, y0, x1, y1), fill=255, width=round(w))
        for x, y in ((x0, y0), (x1, y1)):
            d.ellipse((x - w / 2, y - w / 2, x + w / 2, y + w / 2), fill=255)
    art["wx_sun_rays"] = done(m, 46, 46, (251, 191, 36))

    m = canvas(24, 24)
    ImageDraw.Draw(m).ellipse((6, 6, 24 * 12 - 6, 24 * 12 - 6), fill=255)
    core = done(m, 24, 24, (253, 224, 71))
    shade = Image.new("RGBA", core.size, (251, 146, 60, 0))
    ramp = np.linspace(0, 110, core.size[1], dtype=np.float32)[:, None].repeat(core.size[0], 1)
    shade.putalpha(Image.fromarray((ramp * (np.asarray(core)[..., 3] / 255)).astype(np.uint8)))
    art["wx_sun_core"] = Image.alpha_composite(core, shade)

    m = canvas(30, 30)
    s = 30 * 12
    ImageDraw.Draw(m).ellipse((s * 0.06, s * 0.06, s * 0.94, s * 0.94), fill=255)
    ImageDraw.Draw(m).ellipse((s * 0.34, s * -0.08, s * 1.16, s * 0.74), fill=0)
    art["wx_moon"] = done(m, 30, 30, (226, 232, 240))

    star = sparkle(7 * 3, 3.0, 0.48)
    art["wx_star"] = colored(star, (255, 255, 255))

    def cloud_mask(w, h):
        m = canvas(w, h)
        d = ImageDraw.Draw(m)
        W, H = w * 12, h * 12
        d.rounded_rectangle((W * 0.04, H * 0.5, W * 0.96, H * 0.98), radius=H * 0.24, fill=255)
        d.ellipse((W * 0.12, H * 0.3, W * 0.48, H * 0.98), fill=255)
        d.ellipse((W * 0.3, H * 0.02, W * 0.76, H * 0.8), fill=255)
        d.ellipse((W * 0.58, H * 0.32, W * 0.9, H * 0.86), fill=255)
        return m

    def cloud_art(w, h, top, bottom):
        mask = cloud_mask(w, h).resize((w * 3, h * 3), Image.LANCZOS)
        ramp = np.linspace(0, 1, h * 3, dtype=np.float32)[:, None, None]
        rgb = np.asarray(top, np.float32) * (1 - ramp) + np.asarray(bottom, np.float32) * ramp
        rgba = np.dstack([np.repeat(rgb, w * 3, 1), np.asarray(mask, np.float32)[..., None]])
        return Image.fromarray(rgba.astype(np.uint8), "RGBA")

    art["wx_cloud"] = cloud_art(34, 21, (248, 250, 252), (203, 213, 225))
    art["wx_cloud_back"] = cloud_art(28, 17, (148, 163, 184), (100, 116, 139))
    art["wx_cloud_dark"] = cloud_art(36, 22, (148, 163, 184), (71, 85, 105))

    m = canvas(4, 9)
    ImageDraw.Draw(m).rounded_rectangle((4, 4, 4 * 12 - 4, 9 * 12 - 4), radius=20, fill=255)
    art["wx_drop"] = done(m, 4, 9, (125, 211, 252))

    m = canvas(6, 6)
    d = ImageDraw.Draw(m)
    for k in range(3):
        a = k * math.pi / 3
        dx, dy = 30 * math.cos(a), 30 * math.sin(a)
        d.line((36 - dx, 36 - dy, 36 + dx, 36 + dy), fill=255, width=9)
    d.ellipse((28, 28, 44, 44), fill=255)
    art["wx_flake"] = done(m, 6, 6, (241, 245, 249))

    m = canvas(11, 19)
    W, H = 11 * 12, 19 * 12
    ImageDraw.Draw(m).polygon([(W * 0.62, 0), (W * 0.05, H * 0.58), (W * 0.45, H * 0.58), (W * 0.3, H),
                               (W * 0.95, H * 0.36), (W * 0.55, H * 0.36), (W * 0.82, 0)], fill=255)
    art["wx_bolt"] = done(m, 11, 19, (250, 204, 21))

    m = canvas(34, 4)
    ImageDraw.Draw(m).rounded_rectangle((0, 0, 34 * 12 - 1, 4 * 12 - 1), radius=24, fill=255)
    art["wx_bar"] = done(m, 34, 4, (226, 232, 240))
    return art


def option_icon(draw_fn):
    """A round editor icon: dark disc with a drawing on top."""
    px = 96
    img = Image.new("RGBA", (px * 4, px * 4), (0, 0, 0, 0))
    ImageDraw.Draw(img).ellipse((4, 4, px * 4 - 4, px * 4 - 4), fill=(24, 27, 34, 255))
    draw_fn(img, px * 4)
    return img.resize((px, px), Image.LANCZOS)


def preview_font(font_paths, fid, role, size):
    if (fid, role) in font_paths:
        return ImageFont.truetype(font_paths[(fid, role)], size)
    fnt = ImageFont.truetype(PREVIEW_FONT, size)
    fnt.set_variation_by_axes([300 if role == "time" else 500, 0])
    return fnt


def draw_text(img, xy, msg, fnt, rgb, effect="flat", spacing=0.0):
    """Draws centered text with the face's text effect: shadows and glows as blurred copies."""
    layer = Image.new("L", img.size, 0)
    d = ImageDraw.Draw(layer)
    if spacing:
        widths = [d.textlength(ch, font=fnt) for ch in msg]
        total = sum(widths) + spacing * fnt.size * (len(msg) - 1)
        x = xy[0] - total / 2
        for ch, w in zip(msg, widths):
            d.text((x, xy[1]), ch, font=fnt, fill=255, anchor="lm")
            x += w + spacing * fnt.size
    else:
        d.text(xy, msg, font=fnt, fill=255, anchor="mm")
    k = img.size[0] / SIZE
    if effect in ("shadow", "lift"):
        dx, dy, r, a = (0, 4, 10, 0.8) if effect == "shadow" else (3, 4, 1.5, 0.94)
        sh = layer.filter(ImageFilter.GaussianBlur(r * k / 2)) if r else layer
        sh = Image.fromarray((np.asarray(sh, np.float32) * a).astype(np.uint8))
        img.alpha_composite(colored(sh, (0, 0, 0)), (round(dx * k), round(dy * k)))
    elif effect == "glow":
        gl = layer.filter(ImageFilter.GaussianBlur(12 * k / 2))
        img.alpha_composite(colored(gl, rgb))
    img.alpha_composite(colored(layer, rgb))


def write_art(font_paths):
    shutil.rmtree(DRAWABLE, ignore_errors=True)
    os.makedirs(DRAWABLE)
    fnt = icon_font()
    icons = {name: glyph(fnt, cp) for name, cp in ICONS.items()}
    for name, mask in icons.items():
        colored(mask, (255, 255, 255)).save(DRAWABLE + name + ".png", optimize=True)
    # The Flashlight data source's icon, as faint as Google Home's: the face tints button icons white
    # and keeps their opacity.
    dim = icons["ic_flashlight"].point(lambda v: v * DATA_SOURCE_ICON_ALPHA // 255)
    colored(dim, (255, 255, 255)).save(DRAWABLE + "ic_flashlight_source.png", optimize=True)
    art = weather_images()
    for name, img in art.items():
        img.save(DRAWABLE + name + ".png", optimize=True)

    for pid, _, _ in PALETTES:
        swatch = render_background(pid, 96, 4000.0)
        mask = Image.new("L", (96 * 4, 96 * 4), 0)
        ImageDraw.Draw(mask).ellipse((4, 4, 96 * 4 - 4, 96 * 4 - 4), fill=255)
        swatch.putalpha(mask.resize((96, 96), Image.LANCZOS))
        swatch.save(DRAWABLE + f"swatch_{pid}.png", optimize=True)
    for pat, _ in PATTERNS:
        icon = render_pattern(pat, PALETTES[0][0], 96 * 4, 37000.0)
        if pat == "black":
            ImageDraw.Draw(icon).ellipse((14, 14, 96 * 4 - 14, 96 * 4 - 14), outline=(90, 90, 96), width=8)
        icon = icon.resize((96, 96), Image.LANCZOS)
        mask = Image.new("L", (96 * 4, 96 * 4), 0)
        ImageDraw.Draw(mask).ellipse((4, 4, 96 * 4 - 4, 96 * 4 - 4), fill=255)
        icon.putalpha(mask.resize((96, 96), Image.LANCZOS))
        icon.save(DRAWABLE + f"pattern_{pat}.png", optimize=True)
    for fid, *_ in FONTS:
        for role, sample in (("time", "12"), ("date", "Aa")):
            def draw(img, s, fid=fid, role=role, sample=sample):
                draw_text(img, (s / 2, s / 2), sample, preview_font(font_paths, fid, role, round(s * 0.42)),
                          (255, 255, 255))
            option_icon(draw).save(DRAWABLE + f"font_{role}_{fid}.png", optimize=True)
    for eid, *_ in EFFECTS:
        def draw(img, s, eid=eid):
            draw_text(img, (s / 2, s * 0.48), "12", preview_font(font_paths, "outfit", "time", round(s * 0.44)),
                      (147, 197, 253), eid)
        option_icon(draw).save(DRAWABLE + f"effect_{eid}.png", optimize=True)
    for hid, _ in HOUR_FORMATS:
        sample = {"auto": "A", "h12": "12", "h24": "24"}[hid]

        def draw(img, s, sample=sample):
            draw_text(img, (s / 2, s / 2), sample, preview_font(font_paths, "outfit", "time", round(s * 0.4)),
                      (255, 255, 255))
        option_icon(draw).save(DRAWABLE + f"hours_{hid}.png", optimize=True)
    for tid, _, units in TEMP_UNITS:
        def draw(img, s, units=units):
            fnt = preview_font(font_paths, "outfit", "date", round(s * 0.34))
            if len(units) == 1:
                draw_text(img, (s / 2, s / 2), f"°{units}", fnt, (255, 255, 255))
                return
            draw_text(img, (s / 2, s * 0.4), f"°{units[0]}", fnt, (255, 255, 255))
            draw_text(img, (s / 2, s * 0.7), f"°{units[1]}", preview_font(font_paths, "outfit", "date", round(s * 0.2)),
                      (160, 160, 160))
        option_icon(draw).save(DRAWABLE + f"temp_{tid}.png", optimize=True)
    aqua = next(tuple((rgb >> s) & 255 for s in (16, 8, 0)) for cid, _, rgb in COLORS if cid == DEFAULT_ACCENT)
    for sid, _ in SECONDS_STYLES:
        def draw(img, s, sid=sid):
            big = preview_font(font_paths, FONTS[0][0], "time", round(s * 0.36))
            if sid == "ring":
                d = ImageDraw.Draw(img)
                m, w = s * 0.2, round(s * 0.045)
                d.arc((m, m, s - m, s - m), 0, 360, fill=(255, 255, 255, 50), width=w)
                d.arc((m, m, s - m, s - m), -90, 150, fill=aqua + (255,), width=w)
                draw_text(img, (s / 2, s / 2), "12", preview_font(font_paths, FONTS[0][0], "time", round(s * 0.26)),
                          (255, 255, 255))
            elif sid == "digits":
                draw_text(img, (s * 0.43, s / 2), "12", big, (255, 255, 255))
                draw_text(img, (s * 0.74, s * 0.57), "34", preview_font(font_paths, FONTS[0][0], "time", round(s * 0.15)),
                          aqua)
            else:
                draw_text(img, (s / 2, s / 2), "12", big, (255, 255, 255))
        option_icon(draw).save(DRAWABLE + f"seconds_{sid}.png", optimize=True)
    for lid, _, a in AOD_LEVELS:
        def draw(img, s, v=round(255 * (1 - a / 255))):
            draw_text(img, (s / 2, s / 2), "12", preview_font(font_paths, "outfit", "time", round(s * 0.44)), (v, v, v))
        option_icon(draw).save(DRAWABLE + f"aod_{lid}.png", optimize=True)
    for aid, _, age in AGES:
        def draw(img, s, age=age):
            draw_text(img, (s / 2, s / 2), str(age), preview_font(font_paths, "outfit", "date", round(s * 0.34)),
                      (255, 255, 255))
        option_icon(draw).save(DRAWABLE + f"{aid}.png", optimize=True)
    return icons, art


# -------------------------------------------------------------------------------------------- preview

def over(dst, rgb, alpha):
    a = alpha[..., None]
    dst *= 1 - a
    dst += np.asarray(rgb, dtype=np.float32) * a


def hex_rgb8(argb_hex):
    """'#AARRGGBB' as an (r, g, b, a) tuple."""
    v = int(argb_hex[1:], 16)
    return (v >> 16) & 0xFF, (v >> 8) & 0xFF, v & 0xFF, v >> 24


def hex_rgb(v):
    return ((v >> 16) & 0xFF) / 255, ((v >> 8) & 0xFF) / 255, (v & 0xFF) / 255


def turned(x, y, deg):
    """Point (x, y) turned clockwise by deg degrees about the face center."""
    a = math.radians(deg)
    dx, dy = x - C, y - C
    return C + dx * math.cos(a) - dy * math.sin(a), C + dx * math.sin(a) + dy * math.cos(a)


def fade_at(stops, u):
    return float(np.interp(u, [p for p, _ in stops], [a for _, a in stops]))


def render_pattern(pattern, pid, px, real_t):
    """What the watch draws for pattern and palette pid at real_t seconds into the day, at px pixels square."""
    if pattern in STILL_OF:
        pattern, real_t = STILL_OF[pattern], STILL_T
    if pattern == "glow":
        return render_background(pid, px, real_t)
    if pattern == "black":
        return Image.new("RGB", (px, px), 0)
    _, _, lights = next(p for p in PALETTES if p[0] == pid)
    s = px / SIZE
    canvas = Image.new("RGBA", (px, px), (0, 0, 0, 255))

    def stroke(points, alphas, rgb, width, blur=0.0):
        layer = Image.new("RGBA", canvas.size, (0, 0, 0, 0))
        draw = ImageDraw.Draw(layer)
        for (x0, y0), (x1, y1), a in zip(points, points[1:], alphas):
            draw.line((x0 * s, y0 * s, x1 * s, y1 * s), fill=rgb + (round(255 * a),), width=max(1, round(width * s)))
        if blur:
            layer = layer.filter(ImageFilter.GaussianBlur(blur * s))
        canvas.alpha_composite(layer)

    def rgb8(v):
        return tuple(round(c * 255) for c in hex_rgb(v))

    t = real_t
    for i, color in enumerate(lights):
        rgb = rgb8(color)
        if pattern == "aurora":
            w, h, dx, dy, sweep, start, rate = RIBBONS[i]
            shimmer = min(max(150 + 115 * math.sin(t * 0.06 + i * 1.3), 40), 255) / 255
            for j, (gap, thickness, alpha) in enumerate(STRANDS):
                sw = w + 2 * gap + 9 * math.sin(t * (0.05 + 0.01 * j) + i + 0.6 * j)
                sh = h + 2 * gap + 9 * math.sin(t * (0.043 + 0.01 * j) + i + 1.1 * j)
                angle = start + t * rate + 4 * math.sin(t * 0.09 * (j + 1) + i + j)
                us = np.linspace(0, 1, 72)
                pts = [turned(C + dx + sw / 2 * math.sin(math.radians(u * sweep)),
                              C + dy - sh / 2 * math.cos(math.radians(u * sweep)), angle) for u in us]
                alphas = [alpha * shimmer * fade_at(ARC_FADE, u) for u in us[1:]]
                stroke(pts, alphas, rgb, thickness, 4 if j == 0 else 0)
        elif pattern == "comets":
            r, rate, orbit_start = COMETS[i]
            angle = orbit_start + t * rate
            side = -1 if rate > 0 else 1
            us = np.linspace(0, 1, 40)
            pts = [turned(C + r * math.sin(math.radians(side * COMET_TAIL * (1 - u))),
                          C - r * math.cos(math.radians(side * COMET_TAIL * (1 - u))), angle) for u in us]
            stroke(pts, [0.8 * u for u in us[1:]], rgb, 2)
            hx, hy = turned(C, C - r, angle)
            head = Image.new("RGBA", canvas.size, (0, 0, 0, 0))
            hd = ImageDraw.Draw(head)
            hd.ellipse(((hx - 5) * s, (hy - 5) * s, (hx + 5) * s, (hy + 5) * s), fill=rgb + (220,))
            head = head.filter(ImageFilter.GaussianBlur(2 * s))
            ImageDraw.Draw(head).ellipse(((hx - 2) * s, (hy - 2) * s, (hx + 2) * s, (hy + 2) * s),
                                         fill=(255, 255, 255, 255))
            canvas.alpha_composite(head)
        elif pattern == "halo":
            start = i * 360 / len(lights)
            us = np.linspace(0, 1, 60)
            pts = [(C + HALO_D / 2 * math.sin(math.radians(start + u * HALO_SWEEP)),
                    C - HALO_D / 2 * math.cos(math.radians(start + u * HALO_SWEEP))) for u in us]
            for w, a in HALO_STRANDS:
                stroke(pts, [a * fade_at(ARC_FADE, u) for u in us[1:]], rgb, w, 4 if w > 10 else 0)
        else:
            n = len(lights)
            for k in range(2):
                p = (t / RIPPLE_PERIOD + (i + k * n) / (2 * n)) % 1.0
                d = (20 + (RIPPLE_MAX - 20) * p) / 2
                a = min(max(4 * p * (1 - p), 0), 1) * 0.75
                ring = Image.new("RGBA", canvas.size, (0, 0, 0, 0))
                ImageDraw.Draw(ring).ellipse(((C - d) * s, (C - d) * s, (C + d) * s, (C + d) * s),
                                             outline=rgb + (round(255 * a),), width=max(1, round(1.5 * s)))
                canvas.alpha_composite(ring)
    return canvas.convert("RGB")


def render_background(pid, px, real_t):
    """The soft glow pattern for palette pid at real_t seconds into the day, at px pixels square."""
    _, _, lights = next(p for p in PALETTES if p[0] == pid)
    s = px / SIZE
    yy, xx = np.mgrid[0:px, 0:px].astype(np.float32) + 0.5
    img = np.zeros((px, px, 3), np.float32)
    stops_p = [p for p, _ in LIGHT_STOPS]
    stops_a = [a for _, a in LIGHT_STOPS]
    for i, rgb in enumerate(lights):
        r = LIGHTS[i][0]
        m = {k: b + amp * fn(real_t * w + ph) for k, (b, amp, w, ph, fn) in light_motion(i).items()}
        cx, cy = (m["x"] + r) * s, (m["y"] + r) * s
        u = (xx - cx) / m["scaleX"]
        v = (yy - cy) / m["scaleY"]
        d = np.sqrt(u * u + v * v) / (r * s)
        over(img, hex_rgb(rgb), np.interp(d, stops_p, stops_a).astype(np.float32))
    return Image.fromarray((np.clip(img, 0, 1) * 255 + 0.5).astype(np.uint8), "RGB")


def preview(icons, art, font_paths, ambient, scale=2):
    px = SIZE * scale
    accent = tuple(round(c * 255) for c in hex_rgb(next(rgb for cid, _, rgb in COLORS if cid == DEFAULT_ACCENT)))
    white = tuple(round(c * 255) for c in hex_rgb(COLORS[0][2]))
    base = Image.new("RGB", (px, px), 0) if ambient else render_pattern(PATTERNS[0][0], PALETTES[0][0], px, 37000.0)
    canvas = base.convert("RGBA")
    S = lambda v: round(v * scale)  # noqa: E731
    fid = FONTS[0][0]
    effect = "flat" if ambient else EFFECTS[0][0]

    def paste(img, x, y, w, h, alpha=255, angle=0.0):
        tile = img.resize((S(w), S(h)), Image.LANCZOS)
        if angle:
            tile = tile.rotate(-angle, Image.BICUBIC)
        if alpha != 255:
            tile.putalpha(tile.getchannel("A").point(lambda v: v * alpha // 255))
        canvas.alpha_composite(tile, (S(x), S(y)))

    def icon(name, x, y, size, rgb, alpha=255):
        paste(colored(icons[name], rgb), x, y, size, size, alpha)

    def label(xc, y, h, size, msg, rgb, weight=500, anchor="mm"):
        fnt = ImageFont.truetype(PREVIEW_FONT, S(size))
        fnt.set_variation_by_axes([weight, 0])
        layer = Image.new("RGBA", canvas.size, (0, 0, 0, 0))
        ImageDraw.Draw(layer).text((S(xc), S(y + h / 2)), msg, font=fnt, fill=rgb + (255,), anchor=anchor)
        canvas.alpha_composite(layer)

    size, sec_size, time_end = time_layout(fid)
    if ambient:
        gap = (TIME_Y + TIME_H / 2 - DATE_Y - DATE_H / 2) * AOD_SCALE
        draw_text(canvas, (S(C), S(C - gap)), "WED, DEC 9",
                  preview_font(font_paths, DATE_FONT, "date", S(DATE_SIZE * AOD_SCALE)), accent, effect, 0.08)
        draw_text(canvas, (S(C), S(C)), "10:08", preview_font(font_paths, fid, "time", S(size * AOD_SCALE)),
                  white, effect)
    else:
        draw_text(canvas, (S(C), S(DATE_Y + DATE_H / 2)), "WED, DEC 9",
                  preview_font(font_paths, DATE_FONT, "date", S(DATE_SIZE)), accent, effect, 0.08)
        time_font = preview_font(font_paths, fid, "time", S(size))
        time_w = time_font.getlength("10:08") / scale
        draw_text(canvas, (S(time_end - time_w / 2), S(TIME_Y + TIME_H / 2)), "10:08", time_font, white, effect)
        sec_font = preview_font(font_paths, fid, "time", S(sec_size))
        sec_w = sec_font.getlength("32") / scale
        draw_text(canvas, (S(time_end + SEC_GAP + sec_w / 2), S(TIME_Y + TIME_H / 2 + 0.35 * (size - sec_size))),
                  "32", sec_font, tuple(round(c * SEC_ALPHA / 255) for c in white), effect)

        ix = C - WX - 6
        paste(art["wx_sun_rays"], ix, WEATHER_Y, 30, 30, 235, 10)
        paste(art["wx_sun_core"], ix + 7.2, WEATHER_Y + 7.2, 15.6, 15.6)
        paste(art["wx_cloud"], ix + 10, WEATHER_Y + 18, 34, 34 * 0.62)
        label(C, WEATHER_Y, 30, 28, "57°F", (255, 255, 255), 500, "lm")
        label(C + 2, WEATHER_Y + 30, 16, 14, "14°C", (153, 153, 153), 500, "lm")

        values = {2: "42", 3: "1,284", 4: "8,432", 5: "5.2 km"}
        for slot, _, xc, y, name, _, _ in STATS:
            icon(name, xc - 11, y + 1, 22, accent)
            label(xc, y + 25, STAT_H - 25, 18, values[slot], (255, 255, 255))
        sides = [(name, xc, values[slot]) for slot, _, xc, _, name, _, _ in WEATHER_STATS]
        for name, xc, msg in sides + [("ic_rain", C + WX_STAT_DX, "20%")]:
            icon(name, xc - 11, WX_STAT_Y + 1, 22, accent)
            label(xc, WX_STAT_Y + 25, STAT_H - 25, 18, msg, (255, 255, 255))
        for _, _, xc, name, _ in SHORTCUTS:
            x0 = xc - KEY_D / 2
            disc = Image.new("RGBA", canvas.size, (0, 0, 0, 0))
            ImageDraw.Draw(disc).ellipse((S(x0 + 2), S(KEY_Y + 2), S(x0 + KEY_D - 2), S(KEY_Y + KEY_D - 2)),
                                         fill=hex_rgb8(KEY_FILL), outline=(255, 255, 255, 56), width=S(1))
            canvas.alpha_composite(disc)
            icon(name, xc - 13, KEY_Y + 13, 26, (255, 255, 255))
        light = hex_rgb8(HEART_LIGHT)[:3]
        icon("ic_heart", C - 11, KEY_Y, 22, light)
        label(C, KEY_Y + 24, STAT_H - 25, 18, "68", light)
        level = 72
        label(C, BATTERY_Y, 22, 15, f"{level}%", (204, 204, 204))
        x0 = C - BAR_W / 2
        bar = Image.new("RGBA", canvas.size, (0, 0, 0, 0))
        bd = ImageDraw.Draw(bar)
        bd.rounded_rectangle((S(x0), S(BAR_Y), S(x0 + BAR_W), S(BAR_Y + BAR_H)), radius=S(BAR_H / 2),
                             fill=(255, 255, 255, 46))
        bd.rounded_rectangle((S(x0), S(BAR_Y), S(x0 + level), S(BAR_Y + BAR_H)), radius=S(BAR_H / 2),
                             fill=accent + (255,))
        canvas.alpha_composite(bar)
    mask = Image.new("L", (px, px), 0)
    ImageDraw.Draw(mask).ellipse((0, 0, px - 1, px - 1), fill=255)
    canvas.putalpha(mask)
    return canvas.resize((SIZE, SIZE), Image.LANCZOS)


if __name__ == "__main__":
    shutil.rmtree(FONT_DIR, ignore_errors=True)
    font_paths = write_fonts()
    os.makedirs(RES + "raw", exist_ok=True)
    with open(RES + "raw/watchface.xml", "w", encoding="utf-8", newline="\n") as fh:
        fh.write(pretty(watchface_xml()))
    with open(RES + "values/watchface_strings.xml", "w", encoding="utf-8", newline="\n") as fh:
        fh.write(strings_xml())
    icons, art = write_art(font_paths)
    preview(icons, art, font_paths, ambient=False).save(DRAWABLE + "preview.png", optimize=True)
    if "--docs" in sys.argv:
        os.makedirs(DOCS, exist_ok=True)
        preview(icons, art, font_paths, ambient=False).save(DOCS + "watch-face.png", optimize=True)
        preview(icons, art, font_paths, ambient=True).save(DOCS + "watch-face-ambient.png", optimize=True)
    print("watch face written:", RES + "raw/watchface.xml")

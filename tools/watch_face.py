"""Builds the Lumifold watch face (Watch Face Format) for Wear OS.

Writes watchface/src/main/res/raw/watchface.xml, its editor labels in values/watchface_strings.xml,
the icons and palette swatches in
watchface/src/main/res/drawable-nodpi/, the watch face picker preview, and the two preview images in
docs/assets/readme/. The background is the phone app's Mesh scene rebuilt from drawable parts:
four soft color lights on the same Lissajous paths and at the same speed as FoldShaders.SCENE_MESH
(shader time is real time times WallpaperShader.MOTION_TIME_SCALE), over the palette's base color.

Icons are Material Symbols Rounded (Apache 2.0), downloaded once into build-output/fonts/.

Run from the repository root:  python tools/watch_face.py
"""
import math
import os
import urllib.request
from xml.dom import minidom
from xml.sax.saxutils import escape

import numpy as np
from PIL import Image, ImageDraw, ImageFont

RES = "watchface/src/main/res/"
DRAWABLE = RES + "drawable-nodpi/"
DOCS = "docs/assets/readme/"
ICON_FONT = "build-output/fonts/MaterialSymbolsRounded.ttf"
ICON_FONT_URL = ("https://raw.githubusercontent.com/google/material-design-icons/master/variablefont/"
                 "MaterialSymbolsRounded%5BFILL,GRAD,opsz,wght%5D.ttf")
PREVIEW_FONT = "C:/Windows/Fonts/SegUIVar.ttf"

SIZE = 450
C = SIZE / 2

# Palettes of the phone app's Gradients and Minimal mesh wallpapers: base color, then four lights.
PALETTES = [
    ("midnight", "Midnight", 0x020617, (0x1E3A8A, 0x312E81, 0x0F172A, 0x3B82F6)),
    ("lagoon", "Lagoon", 0x03243B, (0x00B4D8, 0x0077B6, 0x90E0EF, 0x48CAE4)),
    ("dusk", "Dusk", 0x1B1035, (0xF97316, 0x7C3AED, 0xDB2777, 0x0EA5E9)),
    ("northern", "Northern", 0x061A2B, (0x10B981, 0x0EA5E9, 0x6366F1, 0x064E3B)),
    ("orchid", "Orchid", 0x2A0A3D, (0xC026D3, 0xF0ABFC, 0x7E22CE, 0xFB7185)),
    ("graphite", "Graphite", 0x0E0F12, (0x2A2D34, 0x1A1C21, 0x3B3F48, 0x15171B)),
]
ACCENTS = [
    ("ice", "Ice", 0x93C5FD),
    ("aqua", "Aqua", 0x67E8F9),
    ("amber", "Amber", 0xFDBA74),
    ("mint", "Mint", 0x6EE7B7),
    ("lilac", "Lilac", 0xE9A8FC),
    ("white", "White", 0xF1F5F9),
]
HOUR_FORMATS = [
    ("auto", "Match phone", "SYNC_TO_DEVICE", "h:mm"),
    ("h12", "12-hour", "12", "h:mm"),
    ("h24", "24-hour", "24", "hh:mm"),
]

ACCENT = "[CONFIGURATION.accent.0]"
LOW_BATTERY = "#FFF87171"

# Real seconds today. SCENE_MESH runs on shader time, a quarter of real time.
T = "([SECONDS_IN_DAY] + [MILLISECOND] / 1000.0)"
SHADER_TIME = 0.25
BLOB_R = 300
BLOB_STOPS = ((0.0, 1.0), (0.25, 0.85), (0.5, 0.5), (0.75, 0.18), (1.0, 0.0))
BLOB_ASPECT = 1.15
BREATH = 0.08
TILT_DEG = 20

# Layout, symmetric about the vertical center line.
RING_D, RING_W = 428, 6
WEATHER_Y, WEATHER_H = 50, 34
DATE_Y, DATE_H = 92, 28
TIME_Y, TIME_H, TIME_SIZE = 120, 112, 96
STAT_W, STAT_H = 80, 54
SIDE_Y, SIDE_X = 146, 54
ROW_Y, ROW_DX = 244, 92
KEY_Y, KEY_D, KEY_DX = 314, 54, 80
BATTERY_Y, BATTERY_H = 378, 22

ICONS = {
    "ic_wx_sunny": 0xE81A, "ic_wx_clear_night": 0xF159, "ic_wx_partly_day": 0xF172,
    "ic_wx_partly_night": 0xF174, "ic_wx_cloud": 0xF15C, "ic_wx_fog": 0xE818, "ic_wx_rain": 0xF176,
    "ic_wx_snow": 0xE2CD, "ic_wx_sleet": 0xF60B, "ic_wx_storm": 0xEBDB, "ic_wx_wind": 0xEFD8,
    "ic_heart": 0xE87E, "ic_steps": 0xF87D, "ic_calories": 0xEF55, "ic_distance": 0xF6EA,
    "ic_air": 0xE124, "ic_flashlight": 0xF00B, "ic_home": 0xE9B2, "ic_bolt": 0xEA0B,
}
ICON_PX = 96

# First match wins; anything else (cloudy, unknown) shows a cloud.
WEATHER = [
    ("clear_day", "([WEATHER.CONDITION] == 1 || [WEATHER.CONDITION] == 8) && [WEATHER.IS_DAY]", "ic_wx_sunny"),
    ("clear_night", "[WEATHER.CONDITION] == 1 || [WEATHER.CONDITION] == 8", "ic_wx_clear_night"),
    ("partly_day", "[WEATHER.CONDITION] == 14 && [WEATHER.IS_DAY]", "ic_wx_partly_day"),
    ("partly_night", "[WEATHER.CONDITION] == 14", "ic_wx_partly_night"),
    ("fog", "[WEATHER.CONDITION] == 3 || [WEATHER.CONDITION] == 13", "ic_wx_fog"),
    ("rain", "[WEATHER.CONDITION] == 4 || [WEATHER.CONDITION] == 6 || [WEATHER.CONDITION] == 12", "ic_wx_rain"),
    ("snow", "[WEATHER.CONDITION] == 5 || [WEATHER.CONDITION] == 7 || [WEATHER.CONDITION] == 11", "ic_wx_snow"),
    ("sleet", "[WEATHER.CONDITION] == 10", "ic_wx_sleet"),
    ("storm", "[WEATHER.CONDITION] == 9", "ic_wx_storm"),
    ("wind", "[WEATHER.CONDITION] == 15", "ic_wx_wind"),
]

# slotId, editor label, center x, top y, icon, default system data source.
STATS = [
    (1, "Heart rate", C - (C - SIDE_X), SIDE_Y, "ic_heart", "HEART_RATE"),
    (2, "Air quality", C + (C - SIDE_X), SIDE_Y, "ic_air", None),
    (3, "Calories", C - ROW_DX, ROW_Y, "ic_calories", None),
    (4, "Steps", C, ROW_Y, "ic_steps", "STEP_COUNT"),
    (5, "Distance", C + ROW_DX, ROW_Y, "ic_distance", None),
]
SHORTCUTS = [
    (6, "Flashlight", C - KEY_DX, "ic_flashlight"),
    (7, "Gemini", C, "ic_gemini"),
    (8, "Home", C + KEY_DX, "ic_home"),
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


def font(size, color, weight="NORMAL", body="", spacing=None):
    ls = f' letterSpacing="{spacing}"' if spacing is not None else ""
    return (f'<Font family="SYNC_TO_DEVICE" size="{size}" weight="{weight}" color="{color}"{ls}>'
            f"{body}</Font>")


def template(fmt, *exprs):
    params = "".join(f'<Parameter expression="{escape(e, {chr(34): "&quot;"})}"/>' for e in exprs)
    return f"<Template>{fmt}{params}</Template>"


def text(x, y, w, h, body, align="CENTER", extra=""):
    return (f'<PartText x="{x}" y="{y}" width="{w}" height="{h}">{extra}'
            f'<Text align="{align}" ellipsis="TRUE">{body}</Text></PartText>')


def image(x, y, w, h, resource, tint=None, alpha=None):
    t = f' tintColor="{tint}"' if tint else ""
    a = f' alpha="{alpha}"' if alpha is not None else ""
    return f'<PartImage x="{x}" y="{y}" width="{w}" height="{h}"{t}{a}><Image resource="{resource}"/></PartImage>'


def condition(cases, default):
    exprs = "".join(f'<Expression name="{n}"><![CDATA[{e}]]></Expression>' for n, e, _ in cases)
    compares = "".join(f'<Compare expression="{n}">{body}</Compare>' for n, _, body in cases)
    fallback = f"<Default>{default}</Default>" if default else ""
    return f"<Condition><Expressions>{exprs}</Expressions>{compares}{fallback}</Condition>"


AMBIENT_HIDE = '<Variant mode="AMBIENT" target="alpha" value="0"/>'
AMBIENT_SHOW = '<Variant mode="AMBIENT" target="alpha" value="255"/>'


def blob_motion(i):
    """Center, scale and tilt of light i, matching SCENE_MESH's light path."""
    wx = (0.06 + i * 0.017) * SHADER_TIME
    wy = (0.05 + i * 0.015) * SHADER_TIME
    return {
        "x": (C - BLOB_R, 0.38 * SIZE, wx, 1.9 * i, math.sin),
        "y": (C - BLOB_R, 0.4 * SIZE, wy, 2.7 * i, math.cos),
        "scaleX": (BLOB_ASPECT, BLOB_ASPECT * BREATH, 0.21 * SHADER_TIME, 1.3 * i, math.sin),
        "scaleY": (1.0, BREATH, 0.18 * SHADER_TIME, 0.7 * i, math.cos),
        "angle": (0.0, TILT_DEG, 0.03, 1.0 * i, math.sin),
    }


def blob(i, rgb):
    transforms = ""
    for target, (base, amp, w, phase, fn) in blob_motion(i).items():
        trig = "sin" if fn is math.sin else "cos"
        transforms += (f'<Transform target="{target}" '
                       f'value="{f(base)} + {f(amp)} * {trig}({T} * {f(w)} + {f(phase)})"/>')
    colors = " ".join(argb(rgb, a) for _, a in BLOB_STOPS)
    positions = " ".join(f(p) for p, _ in BLOB_STOPS)
    d = 2 * BLOB_R
    return (f'<PartDraw x="{C - BLOB_R:g}" y="{C - BLOB_R:g}" width="{d}" height="{d}">{transforms}'
            f'<Ellipse x="0" y="0" width="{d}" height="{d}"><Fill color="{argb(rgb)}">'
            f'<RadialGradient centerX="{BLOB_R}" centerY="{BLOB_R}" radius="{BLOB_R}" colors="{colors}" '
            f'positions="{positions}"/></Fill></Ellipse></PartDraw>')


SCRIM = ((0.0, 0.34), (0.7, 0.3), (0.9, 0.36), (1.0, 0.5))


def background():
    options = ""
    for pid, _, base, lights in PALETTES:
        body = (f'<PartDraw x="0" y="0" width="{SIZE}" height="{SIZE}"><Rectangle x="0" y="0" width="{SIZE}" '
                f'height="{SIZE}"><Fill color="{argb(base)}"/></Rectangle></PartDraw>')
        body += "".join(blob(i, rgb) for i, rgb in enumerate(lights))
        options += (f'<ListOption id="{pid}"><Group name="flow_{pid}" x="0" y="0" width="{SIZE}" '
                    f'height="{SIZE}">{body}</Group></ListOption>')
    colors = " ".join(argb(0, a) for _, a in SCRIM)
    positions = " ".join(f(p) for p, _ in SCRIM)
    scrim = (f'<PartDraw x="0" y="0" width="{SIZE}" height="{SIZE}"><Rectangle x="0" y="0" width="{SIZE}" '
             f'height="{SIZE}"><Fill color="#00000000"><RadialGradient centerX="{C:g}" centerY="{C:g}" '
             f'radius="{C:g}" colors="{colors}" positions="{positions}"/></Fill></Rectangle></PartDraw>')
    return (f'<Group name="flow" x="0" y="0" width="{SIZE}" height="{SIZE}">{AMBIENT_HIDE}'
            f'<ListConfiguration id="palette">{options}</ListConfiguration>{scrim}</Group>')


def arc(color, thickness, progress, alpha=None):
    a = f' alpha="{alpha}"' if alpha is not None else ""
    grow = ('<Transform target="startAngle" value="180 - [BATTERY_PERCENT] * 1.8"/>'
            '<Transform target="endAngle" value="180 + [BATTERY_PERCENT] * 1.8"/>') if progress else ""
    end = 180 if progress else 360
    start = 180 if progress else 0
    return (f'<PartDraw x="0" y="0" width="{SIZE}" height="{SIZE}"{a}>'
            f'<Arc centerX="{C:g}" centerY="{C:g}" width="{RING_D}" height="{RING_D}" startAngle="{start}" '
            f'endAngle="{end}">{grow}<Stroke color="{color}" thickness="{thickness}" cap="ROUND"/></Arc></PartDraw>')


def battery():
    low = "[BATTERY_PERCENT] <= 15 && ![BATTERY_CHARGING_STATUS]"
    ring = condition([("battery_low", low, arc(LOW_BATTERY, RING_W, True))], arc(ACCENT, RING_W, True))
    interactive = (f'<Group name="battery" x="0" y="0" width="{SIZE}" height="{SIZE}">{AMBIENT_HIDE}'
                   f'{arc("#2EFFFFFF", RING_W, False)}{ring}'
                   + text(150, BATTERY_Y, 150, BATTERY_H,
                          font(16, "#CCFFFFFF", "MEDIUM", template("%s%%", "[BATTERY_PERCENT]")))
                   + condition([("charging", "[BATTERY_CHARGING_STATUS]",
                                 image(181, BATTERY_Y + 3, 16, 16, "ic_bolt", ACCENT))], "")
                   + "</Group>")
    ambient = (f'<Group name="battery_ambient" x="0" y="0" width="{SIZE}" height="{SIZE}" alpha="0">'
               f'{AMBIENT_SHOW}{arc("#80FFFFFF", 2, True)}</Group>')
    return interactive + ambient


def weather():
    icon_x, icon = C - 4 - WEATHER_H, WEATHER_H
    cases = [(n, e, image(f"{icon_x:g}", 0, icon, icon, res)) for n, e, res in WEATHER]
    shown = (condition(cases, image(f"{icon_x:g}", 0, icon, icon, "ic_wx_cloud"))
             + text(f"{C + 6:g}", 0, 110, WEATHER_H,
                    font(26, "#FFFFFFFF", "MEDIUM", template("%s°", "[WEATHER.TEMPERATURE]")), "START"))
    missing = text(f"{C - 60:g}", 0, 120, WEATHER_H, font(22, "#80FFFFFF", "MEDIUM", "--°"))
    body = condition([("weather_ready", "[WEATHER.IS_AVAILABLE]", shown)], missing)
    return (f'<Group name="weather" x="0" y="{WEATHER_Y}" width="{SIZE}" height="{WEATHER_H}">'
            f"{AMBIENT_HIDE}{body}</Group>")


def date():
    return text(60, DATE_Y, 330, DATE_H, font(
        20, ACCENT, "MEDIUM",
        f'<Upper>{template("%s, %s %s", "[DAY_OF_WEEK_S]", "[MONTH_S]", "[DAY]")}</Upper>', 1.5))


def clock():
    def digital(fmt, hours, weight, color, ambient):
        alpha, variant = ('alpha="0" ', AMBIENT_SHOW) if ambient else ("", AMBIENT_HIDE)
        return (f'<DigitalClock x="40" y="{TIME_Y}" width="370" height="{TIME_H}" {alpha}>{variant}'
                f'<TimeText format="{fmt}" hourFormat="{hours}" align="CENTER" x="0" y="0" width="370" '
                f'height="{TIME_H}"><Font family="SYNC_TO_DEVICE" size="{TIME_SIZE}" weight="{weight}" '
                f'color="{color}"/></TimeText></DigitalClock>')

    options = ""
    for hid, _, hours, fmt in HOUR_FORMATS:
        options += (f'<ListOption id="{hid}"><Group name="time_{hid}" x="0" y="0" width="{SIZE}" height="{SIZE}">'
                    + digital(fmt, hours, "NORMAL", "#FFFFFFFF", False)
                    + digital(fmt, hours, "LIGHT", "#FFE8E8E8", True)
                    + "</Group></ListOption>")
    return f'<ListConfiguration id="hours">{options}</ListConfiguration>'


def stat_slot(slot_id, label, xc, y, icon, default):
    x = round(xc - STAT_W / 2)
    icon_px = 22
    value = text(0, 27, STAT_W, 25, font(19, "#FFFFFFFF", "MEDIUM", template("%s", "[COMPLICATION.TEXT]")))
    glyph = image((STAT_W - icon_px) // 2, 2, icon_px, icon_px, icon, ACCENT)
    types = ("SHORT_TEXT", "RANGED_VALUE", "GOAL_PROGRESS")
    body = "".join(f'<Complication type="{t}">{glyph}{value}</Complication>' for t in types)
    body += (f'<Complication type="EMPTY">{image((STAT_W - icon_px) // 2, 2, icon_px, icon_px, icon, ACCENT, 110)}'
             + text(0, 27, STAT_W, 25, font(19, "#66FFFFFF", "MEDIUM", "--")) + "</Complication>")
    policy = (f'<DefaultProviderPolicy defaultSystemProvider="{default or "EMPTY"}" '
              'defaultSystemProviderType="SHORT_TEXT"/>')
    return (f'<ComplicationSlot slotId="{slot_id}" displayName="{res_string(label)}" x="{x}" y="{y}" width="{STAT_W}" '
            f'height="{STAT_H}" supportedTypes="{" ".join(types)}" isCustomizable="TRUE">{policy}'
            f'<BoundingBox x="0" y="0" width="{STAT_W}" height="{STAT_H}"/>{AMBIENT_HIDE}{body}</ComplicationSlot>')


def shortcut_slot(slot_id, label, xc, icon):
    x = round(xc - KEY_D / 2)
    icon_px = 26
    pad = (KEY_D - icon_px) // 2
    disc = (f'<PartDraw x="0" y="0" width="{KEY_D}" height="{KEY_D}"><Ellipse x="2" y="2" width="{KEY_D - 4}" '
            f'height="{KEY_D - 4}"><Fill color="#24FFFFFF"/><Stroke color="#33FFFFFF" thickness="1"/>'
            f"</Ellipse></PartDraw>")
    types = ("SMALL_IMAGE", "MONOCHROMATIC_IMAGE")
    body = "".join(f'<Complication type="{t}">{disc}{image(pad, pad, icon_px, icon_px, icon)}</Complication>'
                   for t in types)
    body += f'<Complication type="EMPTY">{disc}{image(pad, pad, icon_px, icon_px, icon, None, 110)}</Complication>'
    return (f'<ComplicationSlot slotId="{slot_id}" displayName="{res_string(label)}" x="{x}" y="{KEY_Y}" width="{KEY_D}" '
            f'height="{KEY_D}" supportedTypes="{" ".join(types)}" isCustomizable="TRUE">'
            '<DefaultProviderPolicy defaultSystemProvider="EMPTY" defaultSystemProviderType="SMALL_IMAGE"/>'
            f'<BoundingOval x="0" y="0" width="{KEY_D}" height="{KEY_D}"/>{AMBIENT_HIDE}{body}</ComplicationSlot>')


def user_configurations():
    palettes = "".join(f'<ListOption id="{pid}" displayName="{res_string(name)}" icon="swatch_{pid}"/>'
                       for pid, name, _, _ in PALETTES)
    accents = "".join(f'<ColorOption id="{aid}" displayName="{res_string(name)}" colors="{argb(rgb)}"/>'
                      for aid, name, rgb in ACCENTS)
    hours = "".join(f'<ListOption id="{hid}" displayName="{res_string(name)}"/>'
                    for hid, name, _, _ in HOUR_FORMATS)
    return ("<UserConfigurations>"
            f'<ListConfiguration id="palette" displayName="{res_string("Background")}" '
            f'defaultValue="{PALETTES[0][0]}">{palettes}</ListConfiguration>'
            f'<ColorConfiguration id="accent" displayName="{res_string("Accent")}" '
            f'defaultValue="{ACCENTS[0][0]}">{accents}</ColorConfiguration>'
            f'<ListConfiguration id="hours" displayName="{res_string("Time format")}" '
            f'defaultValue="{HOUR_FORMATS[0][0]}">{hours}</ListConfiguration>'
            "</UserConfigurations>")


def watchface_xml():
    scene = (background() + battery() + weather() + date() + clock()
             + "".join(stat_slot(*s) for s in STATS) + "".join(shortcut_slot(*s) for s in SHORTCUTS))
    return ('<?xml version="1.0" encoding="utf-8"?>\n'
            f'<WatchFace width="{SIZE}" height="{SIZE}" clipShape="CIRCLE">'
            '<Metadata key="CLOCK_TYPE" value="DIGITAL"/>'
            '<Metadata key="PREVIEW_TIME" value="10:08:32"/>'
            f'{user_configurations()}<Scene backgroundColor="#FF000000">{scene}</Scene></WatchFace>\n')


def pretty(doc):
    """Indents the generated XML so diffs stay readable."""
    dom = minidom.parseString(doc.encode("utf-8"))
    out = dom.toprettyxml(indent="  ", encoding="utf-8").decode("utf-8")
    return "\n".join(line for line in out.splitlines() if line.strip()) + "\n"


# ---------------------------------------------------------------------------------------------- icons

def icon_font():
    if not os.path.exists(ICON_FONT):
        os.makedirs(os.path.dirname(ICON_FONT), exist_ok=True)
        urllib.request.urlretrieve(ICON_FONT_URL, ICON_FONT)
    fnt = ImageFont.truetype(ICON_FONT, ICON_PX)
    fnt.set_variation_by_axes([1, 0, 48, 500])
    return fnt


def glyph(fnt, codepoint):
    img = Image.new("L", (ICON_PX, ICON_PX), 0)
    ImageDraw.Draw(img).text((0, ICON_PX), chr(codepoint), font=fnt, fill=255, anchor="ls")
    return img


def sparkle():
    """A four-point sparkle: an astroid-like star, drawn large and reduced for smooth edges."""
    big = ICON_PX * 4
    img = Image.new("L", (big, big), 0)
    r, k = big * 0.46, 3.4
    pts = []
    for n in range(720):
        t = 2 * math.pi * n / 720
        cx, sy = math.cos(t), math.sin(t)
        pts.append((big / 2 + r * math.copysign(abs(cx) ** k, cx), big / 2 + r * math.copysign(abs(sy) ** k, sy)))
    ImageDraw.Draw(img).polygon(pts, fill=255)
    return img.resize((ICON_PX, ICON_PX), Image.LANCZOS)


def white(mask):
    out = Image.new("RGBA", mask.size, (255, 255, 255, 0))
    out.putalpha(mask)
    return out


def write_icons():
    fnt = icon_font()
    icons = {name: glyph(fnt, cp) for name, cp in ICONS.items()}
    icons["ic_gemini"] = sparkle()
    os.makedirs(DRAWABLE, exist_ok=True)
    for name, mask in icons.items():
        white(mask).save(DRAWABLE + name + ".png", optimize=True)
    for pid, _, base, lights in PALETTES:
        swatch = render_background(pid, 96, 4000.0)
        mask = Image.new("L", (96 * 4, 96 * 4), 0)
        ImageDraw.Draw(mask).ellipse((4, 4, 96 * 4 - 4, 96 * 4 - 4), fill=255)
        swatch.putalpha(mask.resize((96, 96), Image.LANCZOS))
        swatch.save(DRAWABLE + f"swatch_{pid}.png", optimize=True)
    return icons


# -------------------------------------------------------------------------------------------- preview

def over(dst, rgb, alpha):
    a = alpha[..., None]
    dst *= 1 - a
    dst += np.asarray(rgb, dtype=np.float32) * a


def hex_rgb(v):
    return ((v >> 16) & 0xFF) / 255, ((v >> 8) & 0xFF) / 255, (v & 0xFF) / 255


def render_background(pid, px, real_t):
    """What the watch draws for palette pid at real_t seconds into the day, at px pixels square."""
    _, _, base, lights = next(p for p in PALETTES if p[0] == pid)
    s = px / SIZE
    yy, xx = np.mgrid[0:px, 0:px].astype(np.float32) + 0.5
    img = np.empty((px, px, 3), np.float32)
    img[:] = hex_rgb(base)
    stops_p = [p for p, _ in BLOB_STOPS]
    stops_a = [a for _, a in BLOB_STOPS]
    for i, rgb in enumerate(lights):
        m = {k: b + amp * fn(real_t * w + ph) for k, (b, amp, w, ph, fn) in blob_motion(i).items()}
        cx, cy = (m["x"] + BLOB_R) * s, (m["y"] + BLOB_R) * s
        ang = math.radians(m["angle"])
        dx, dy = xx - cx, yy - cy
        u = (dx * math.cos(ang) + dy * math.sin(ang)) / m["scaleX"]
        v = (-dx * math.sin(ang) + dy * math.cos(ang)) / m["scaleY"]
        d = np.sqrt(u * u + v * v) / (BLOB_R * s)
        over(img, hex_rgb(rgb), np.interp(d, stops_p, stops_a).astype(np.float32))
    d = np.sqrt((xx - px / 2) ** 2 + (yy - px / 2) ** 2) / (px / 2)
    over(img, (0, 0, 0), np.interp(d, [p for p, _ in SCRIM], [a for _, a in SCRIM]).astype(np.float32))
    return Image.fromarray((np.clip(img, 0, 1) * 255 + 0.5).astype(np.uint8), "RGB")


def ui_font(size, weight):
    fnt = ImageFont.truetype(PREVIEW_FONT, size)
    fnt.set_variation_by_axes([weight, 0])
    return fnt


def preview(icons, ambient, scale=2):
    px = SIZE * scale
    accent = hex_rgb(ACCENTS[0][2])
    accent255 = tuple(round(c * 255) for c in accent)
    base = Image.new("RGB", (px, px), 0) if ambient else render_background(PALETTES[0][0], px, 37000.0)
    canvas = base.convert("RGBA")
    layer = Image.new("RGBA", (px, px), (0, 0, 0, 0))
    g = ImageDraw.Draw(layer)
    S = lambda v: round(v * scale)  # noqa: E731
    battery = 72

    def ring(color, width, start, end):
        r = RING_D / 2
        box = (S(C - r), S(C - r), S(C + r), S(C + r))
        g.arc(box, start - 90, end - 90, fill=color, width=S(width))
        for a in (start, end):  # round caps
            t = math.radians(a - 90)
            ex, ey = C + r * math.cos(t), C + r * math.sin(t)
            g.ellipse((S(ex - width / 2), S(ey - width / 2), S(ex + width / 2), S(ey + width / 2)), fill=color)

    def label(x_center, y, h, s, msg, fill, weight=500, anchor="mm", spacing=0):
        fnt = ui_font(S(s), weight)
        if spacing:
            total = sum(g.textlength(ch, font=fnt) for ch in msg) + S(spacing) * (len(msg) - 1)
            x = S(x_center) - total / 2
            for ch in msg:
                g.text((x, S(y + h / 2)), ch, font=fnt, fill=fill, anchor="lm")
                x += g.textlength(ch, font=fnt) + S(spacing)
        else:
            g.text((S(x_center), S(y + h / 2)), msg, font=fnt, fill=fill, anchor=anchor)

    def icon(name, x, y, size, color, alpha=255):
        tile = icons[name].resize((S(size), S(size)), Image.LANCZOS)
        tinted = Image.new("RGBA", tile.size, color + (0,))
        tinted.putalpha(tile.point(lambda v: v * alpha // 255))
        layer.alpha_composite(tinted, (S(x), S(y)))

    if ambient:
        ring((255, 255, 255, 128), 2, 180 - battery * 1.8, 180 + battery * 1.8)
        label(C, DATE_Y, DATE_H, 20, "WED, DEC 9", accent255 + (255,), 500, spacing=1.5)
        label(C, TIME_Y, TIME_H, TIME_SIZE, "10:08", (232, 232, 232, 255), 300)
    else:
        ring((255, 255, 255, 46), RING_W, 0, 360)
        ring(accent255 + (255,), RING_W, 180 - battery * 1.8, 180 + battery * 1.8)
        icon("ic_wx_partly_day", C - 4 - WEATHER_H, WEATHER_Y, WEATHER_H, (255, 255, 255))
        label(C + 6, WEATHER_Y, WEATHER_H, 26, "14°", (255, 255, 255, 255), 500, anchor="lm")
        label(C, DATE_Y, DATE_H, 20, "WED, DEC 9", accent255 + (255,), 500, spacing=1.5)
        label(C, TIME_Y, TIME_H, TIME_SIZE, "10:08", (255, 255, 255, 255), 400)
        values = {1: "68", 2: "42", 3: "1,284", 4: "8,432", 5: "5.2 km"}
        for slot, _, xc, y, name, _ in STATS:
            icon(name, xc - 11, y + 2, 22, accent255)
            label(xc, y + 27, 25, 19, values[slot], (255, 255, 255, 255), 500)
        for _, _, xc, name in SHORTCUTS:
            x0, y0 = xc - KEY_D / 2, KEY_Y
            g.ellipse((S(x0 + 2), S(y0 + 2), S(x0 + KEY_D - 2), S(y0 + KEY_D - 2)),
                      fill=(255, 255, 255, 36), outline=(255, 255, 255, 51), width=S(1))
            icon(name, xc - 13, y0 + 14, 26, (255, 255, 255))
        label(C, BATTERY_Y, BATTERY_H, 16, f"{battery}%", (255, 255, 255, 204), 500)
    canvas.alpha_composite(layer)
    mask = Image.new("L", (px, px), 0)
    ImageDraw.Draw(mask).ellipse((0, 0, px - 1, px - 1), fill=255)
    canvas.putalpha(mask)
    return canvas.resize((SIZE, SIZE), Image.LANCZOS)


if __name__ == "__main__":
    os.makedirs(RES + "raw", exist_ok=True)
    with open(RES + "raw/watchface.xml", "w", encoding="utf-8", newline="\n") as fh:
        fh.write(pretty(watchface_xml()))
    with open(RES + "values/watchface_strings.xml", "w", encoding="utf-8", newline="\n") as fh:
        fh.write(strings_xml())
    icons = write_icons()
    preview(icons, ambient=False).save(DRAWABLE + "preview.png", optimize=True)
    os.makedirs(DOCS, exist_ok=True)
    preview(icons, ambient=False).save(DOCS + "watch-face.png", optimize=True)
    preview(icons, ambient=True).save(DOCS + "watch-face-ambient.png", optimize=True)
    print("watch face written:", RES + "raw/watchface.xml")

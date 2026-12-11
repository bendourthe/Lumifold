"""Put watch screenshots and screen recordings in a round Pixel Watch-style case for the README.

    python tools/watch_frame.py screen.png out.png [--size=720]
    python tools/watch_frame.py screen.mp4 out.webp [start_seconds] [length_seconds] [--bg=0d1117]

Stills become transparent PNGs. Recordings become animated WebPs (12 fps) on the solid --bg color:
lossy animated WebP lets transparency drift from frame to frame, so the README pairs a dark-theme and a
light-theme render in a <picture> tag instead. Recordings need the imageio-ffmpeg package.
"""
import math
import subprocess
import sys

from PIL import Image, ImageChops, ImageDraw, ImageFilter

SIZE = 360          # output width; the case is centered with room for the crown and shadow
FACE = 252          # visible display diameter at SIZE 360
SS = 3              # supersampling for smooth edges
FPS = 12


def _circle(size, radius, cx, cy, fill=255):
    mask = Image.new("L", size, 0)
    ImageDraw.Draw(mask).ellipse((cx - radius, cy - radius, cx + radius, cy + radius), fill=fill)
    return mask


def _gradient(size, angle_deg, stops):
    """Linear gradient across the image along angle_deg (0 = left to right, 90 = top to bottom)."""
    w, h = size
    a = math.radians(angle_deg)
    dx, dy = math.cos(a), math.sin(a)
    span = abs(dx) * w + abs(dy) * h
    small = 256
    ramp = Image.new("RGB", (small, 1))
    for i in range(small):
        t = i / (small - 1)
        for (t0, c0), (t1, c1) in zip(stops, stops[1:]):
            if t0 <= t <= t1:
                k = (t - t0) / (t1 - t0) if t1 > t0 else 0
                ramp.putpixel((i, 0), tuple(round(c0[j] + (c1[j] - c0[j]) * k) for j in range(3)))
                break
    ramp = ramp.resize((int(span) + 2, 1), Image.BILINEAR).resize((int(span) + 2, int(span) + 2))
    ramp = ramp.rotate(-angle_deg, resample=Image.BICUBIC, expand=False)
    left, top = (ramp.width - w) // 2, (ramp.height - h) // 2
    return ramp.crop((left, top, left + w, top + h))


def _layers():
    """Case and shadow under the display, and the glass reflection over it, at final size."""
    s = SIZE * SS
    u = SS * SIZE / 360
    cx, cy = s * 0.47, s * 0.46
    r_face = FACE * SS / 2
    r_bezel = r_face * 1.045
    r_case = r_face * 1.135
    under = Image.new("RGBA", (s, s), (0, 0, 0, 0))

    shadow = _circle((s, s), r_case * 1.02, cx + 6 * u, cy + 16 * u, 120).filter(ImageFilter.GaussianBlur(14 * u))
    under.paste((0, 0, 0, 255), (0, 0), shadow)

    crown_w, crown_h = 15 * u, 46 * u
    crown = Image.new("RGBA", (s, s), (0, 0, 0, 0))
    x0 = cx + r_case - 10 * u
    box = (x0, cy - r_case * 0.30 - crown_h / 2, x0 + crown_w, cy - r_case * 0.30 + crown_h / 2)
    metal = _gradient((s, s), 90, [(0, (70, 73, 78)), (0.45, (150, 153, 160)), (1, (38, 40, 44))])
    cmask = Image.new("L", (s, s), 0)
    ImageDraw.Draw(cmask).rounded_rectangle(box, radius=6 * u, fill=255)
    crown.paste(metal, (0, 0), cmask)
    ridges = ImageDraw.Draw(crown)
    for i in range(1, 9):
        y = box[1] + crown_h * i / 9
        ridges.line((box[0] + 4 * u, y, box[2] - 2 * u, y), fill=(25, 26, 29, 150), width=max(1, round(u)))
    under.alpha_composite(crown)

    case = _gradient((s, s), 50, [(0, (122, 126, 133)), (0.35, (58, 61, 66)), (0.7, (28, 29, 32)), (1, (64, 67, 72))])
    under.paste(case, (0, 0), _circle((s, s), r_case, cx, cy))
    rim = _gradient((s, s), 50, [(0, (232, 234, 238)), (0.5, (70, 72, 77)), (1, (150, 153, 159))])
    ring = ImageChops.subtract(_circle((s, s), r_case, cx, cy), _circle((s, s), r_case - 2.2 * u, cx, cy))
    under.paste(rim, (0, 0), ring)
    bevel = _gradient((s, s), 50, [(0, (20, 21, 23)), (0.5, (45, 47, 51)), (1, (110, 113, 119))])
    under.paste(bevel, (0, 0), _circle((s, s), r_bezel + 3.5 * u, cx, cy))
    under.paste((4, 4, 5, 255), (0, 0), _circle((s, s), r_bezel, cx, cy))

    glass = Image.new("RGBA", (s, s), (0, 0, 0, 0))
    dome = _circle((s, s), r_bezel, cx, cy)
    vignette = ImageChops.subtract(dome, _circle((s, s), r_bezel * 0.86, cx, cy)).filter(ImageFilter.GaussianBlur(10 * u))
    glass.paste((0, 0, 0, 255), (0, 0), ImageChops.multiply(vignette, Image.new("L", (s, s), 110)))
    shine = Image.new("L", (s, s), 0)
    ImageDraw.Draw(shine).ellipse((cx - r_bezel * 0.95, cy - r_bezel * 1.02, cx + r_bezel * 0.55, cy + r_bezel * 0.10), fill=95)
    shine = ImageChops.subtract(shine, _circle((s, s), r_bezel * 0.98, cx + r_bezel * 0.16, cy + r_bezel * 0.22))
    shine = ImageChops.multiply(shine.filter(ImageFilter.GaussianBlur(9 * u)), dome)
    glass.paste((255, 255, 255, 255), (0, 0), shine)
    edge = ImageChops.subtract(dome, _circle((s, s), r_bezel - 1.6 * u, cx, cy))
    glass.paste((255, 255, 255, 255), (0, 0), ImageChops.multiply(edge, _gradient((s, s), 50, [(0, (90,) * 3), (0.5, (8,) * 3), (1, (30,) * 3)]).convert("L")))

    down = lambda im: im.resize((SIZE, SIZE), Image.LANCZOS)
    face_box = (round(cx / SS - FACE / 2), round(cy / SS - FACE / 2))
    face_mask = down(_circle((s, s), r_face, cx, cy)).crop((face_box[0], face_box[1], face_box[0] + FACE, face_box[1] + FACE))
    return down(under), down(glass), face_box, face_mask


def frame(screen, layers):
    under, glass, face_box, face_mask = layers
    out = under.copy()
    out.paste(screen.convert("RGB").resize((FACE, FACE), Image.LANCZOS), face_box, face_mask)
    out.alpha_composite(glass)
    return out


def video_frames(path, start, length):
    import imageio_ffmpeg
    raw = subprocess.run([imageio_ffmpeg.get_ffmpeg_exe(), "-loglevel", "error", "-ss", str(start), "-t", str(length),
                          "-i", path, "-vf", f"fps={FPS},scale={FACE}:{FACE}:flags=lanczos", "-f", "rawvideo",
                          "-pix_fmt", "rgb24", "-"], capture_output=True, check=True).stdout
    step = FACE * FACE * 3
    return [Image.frombytes("RGB", (FACE, FACE), raw[i:i + step]) for i in range(0, len(raw) - step + 1, step)]


if __name__ == "__main__":
    flags = dict(a[2:].split("=", 1) for a in sys.argv if a.startswith("--"))
    sys.argv = [a for a in sys.argv if not a.startswith("--")]
    if "size" in flags:
        SIZE = int(flags["size"])
        FACE = round(SIZE * 0.7)
    bg = "#" + flags.get("bg", "0d1117")
    src, dst = sys.argv[1], sys.argv[2]
    layers = _layers()
    if src.lower().endswith(".mp4"):
        start = float(sys.argv[3]) if len(sys.argv) > 3 else 0.5
        length = float(sys.argv[4]) if len(sys.argv) > 4 else 5.5
        frames = [Image.alpha_composite(Image.new("RGBA", (SIZE, SIZE), bg), frame(f, layers)).convert("RGB")
                  for f in video_frames(src, start, length)]
        frames[0].save(dst, save_all=True, append_images=frames[1:], duration=round(1000 / FPS), loop=0,
                       quality=82, method=6)
    else:
        frame(Image.open(src), layers).save(dst, optimize=True)

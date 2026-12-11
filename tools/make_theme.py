"""Add or update a theme in the content patch — no app build needed.

  python3 tools/make_theme.py --id snowdog --name "หมาสโนว์" --desc "ลูกหมาในหิมะ" \
      --font itim --wall ~/Downloads/snowdog.png

Only --wall is required for a new theme. Every other picture (thumb, banner, clock plate,
calendar, wide and large widget pictures) is cut from the wallpaper unless you give your own:
  --plate --almanac --vignette --scene --motif --banner
Colours are picked from the picture automatically; override with --ink --calendar-ink
--panel --accent --icon-ink (e.g. "#FFF1D3").

To change pictures of a built-in theme, use its id (vintage, future, duck, flowers,
mountain, sea) and give only the pictures you want to replace.

Then: git add content && git commit && git push → phones get it next time they open the app.

Fonts: charm_bold, chakra_petch, itim, mali, kanit_light, mitr
"""
import argparse, json, time
from pathlib import Path
from PIL import Image, ImageDraw, ImageStat, ImageFilter

ROOT = Path(__file__).resolve().parent.parent / "content"
FONTS = {"charm_bold", "chakra_petch", "itim", "mali", "kanit_light", "mitr"}
BUILT_IN = {"vintage", "future", "duck", "flowers", "mountain", "sea"}


def crop_ratio(im, ratio, cy=0.5):
    """crop to width/height = ratio around vertical centre cy (0..1)"""
    w, h = im.size
    if w / h > ratio:
        nw = int(h * ratio); x = (w - nw) // 2
        return im.crop((x, 0, x + nw, h))
    nh = int(w / ratio); y = int(min(max(h * cy - nh / 2, 0), h - nh))
    return im.crop((0, y, w, y + nh))


def hexc(rgb):
    return "#%02X%02X%02X" % tuple(int(v) for v in rgb[:3])


def lum(rgb):
    r, g, b = [v / 255 for v in rgb[:3]]
    return 0.2126 * r + 0.7152 * g + 0.0722 * b


def plate_from(im):
    """rounded square 'tile' from the picture, used for the clock widget and icon frames"""
    s = 384
    tile = crop_ratio(im, 1, 0.45).resize((s, s), Image.LANCZOS)
    tile = Image.blend(tile, Image.new("RGB", (s, s), (0, 0, 0)), 0.18)
    mask = Image.new("L", (s, s), 0)
    ImageDraw.Draw(mask).rounded_rectangle((6, 6, s - 6, s - 6), radius=86, fill=255)
    out = Image.new("RGBA", (s, s), (0, 0, 0, 0))
    out.paste(tile, (0, 0), mask)
    ImageDraw.Draw(out).rounded_rectangle((6, 6, s - 6, s - 6), radius=86, outline=(255, 255, 255, 150), width=6)
    return out


def save(img, path, q=86):
    path.parent.mkdir(parents=True, exist_ok=True)
    img.save(path, "WEBP", quality=q)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--id", required=True)
    ap.add_argument("--name"); ap.add_argument("--desc"); ap.add_argument("--font")
    for k in ("wall", "plate", "almanac", "vignette", "scene", "motif", "banner"):
        ap.add_argument("--" + k)
    for k in ("ink", "calendar-ink", "panel", "accent", "icon-ink"):
        ap.add_argument("--" + k)
    ap.add_argument("--banner-y", type=float, default=0.55, help="where to cut the banner, 0=top 1=bottom")
    ap.add_argument("--hide", action="store_true", help="hide this theme from phones")
    ap.add_argument("--icon", action="append", default=[], metavar="PACKAGE=FILE",
                    help="hand-drawn icon for one app, e.g. --icon jp.naver.line.android=line_duck.png (repeat for more)")
    ap.add_argument("--remove-icon", action="append", default=[], metavar="PACKAGE")
    a = ap.parse_args()
    if a.font and a.font not in FONTS:
        raise SystemExit(f"font must be one of {sorted(FONTS)}")

    manifest_path = ROOT / "themes.json"
    manifest = json.loads(manifest_path.read_text(encoding="utf-8")) if manifest_path.exists() else {"themes": []}
    entry = next((t for t in manifest["themes"] if t["id"] == a.id), None)
    if entry is None:
        if not a.wall and a.id not in BUILT_IN:
            raise SystemExit("a new theme needs --wall")
        entry = {"id": a.id}
        manifest["themes"].append(entry)
    images = entry.setdefault("images", {})
    rev = time.strftime("%Y%m%d%H%M%S")  # new file names → phones download the new pictures
    d = ROOT / a.id

    def put(key, img, q=86):
        name = f"{a.id}/{key}_{rev}.webp"
        save(img, ROOT / name, q)
        old = images.get(key)
        if old and (ROOT / old).exists():
            (ROOT / old).unlink()
        images[key] = name

    wall = Image.open(a.wall).convert("RGB") if a.wall else None
    if wall:
        w, h = wall.size
        full = wall.resize((1080, round(h * 1080 / w)), Image.LANCZOS) if w != 1080 else wall
        put("wall", full, 88)
        put("thumb", full.resize((360, round(full.height * 360 / 1080)), Image.LANCZOS))
        if not a.banner:
            put("banner", crop_ratio(full, 2, a.banner_y).resize((800, 400), Image.LANCZOS))
        if not a.almanac:
            put("almanac", crop_ratio(full, 1, 0.35).resize((480, 480), Image.LANCZOS))
        if not a.vignette:
            put("vignette", crop_ratio(full, 0.95, 0.6).resize((456, 480), Image.LANCZOS))
        if not a.scene:
            put("scene", crop_ratio(full, 1, 0.6).resize((720, 720), Image.LANCZOS))
        if not a.plate:
            plate = plate_from(full)
            name = f"{a.id}/plate_{rev}.webp"
            save(plate, ROOT / name, 90)
            if images.get("plate") and (ROOT / images["plate"]).exists():
                (ROOT / images["plate"]).unlink()
            images["plate"] = name

    for key, size in (("plate", (384, 384)), ("almanac", (480, 480)), ("vignette", (456, 480)),
                      ("scene", (720, 720)), ("motif", (160, 160)), ("banner", (800, 400))):
        src = getattr(a, key)
        if src:
            im = Image.open(src)
            im = im.convert("RGBA") if key in ("plate", "motif") else im.convert("RGB")
            put(key, crop_ratio(im, size[0] / size[1]).resize(size, Image.LANCZOS), 90)

    # hand-drawn icons (replace the whole icon of that app in this theme)
    icons = entry.setdefault("icons", {})
    for spec in a.icon:
        pkg, _, src = spec.partition("=")
        if not pkg or not src:
            raise SystemExit("--icon needs PACKAGE=FILE")
        im = Image.open(src).convert("RGBA")
        im = crop_ratio(im, 1).resize((256, 256), Image.LANCZOS)
        safe = pkg.replace(".", "_")
        name = f"{a.id}/icons/{safe}_{rev}.webp"
        save(im, ROOT / name, 92)
        old = icons.get(pkg)
        if old and (ROOT / old).exists():
            (ROOT / old).unlink()
        icons[pkg] = name
    for pkg in a.remove_icon:
        old = icons.pop(pkg, None)
        if old and (ROOT / old).exists():
            (ROOT / old).unlink()
    if not icons:
        entry.pop("icons", None)

    # automatic colours from the wallpaper
    if wall and a.id not in BUILT_IN:
        small = wall.resize((64, 64)).filter(ImageFilter.GaussianBlur(2))
        mean = ImageStat.Stat(small).mean
        dark = tuple(int(v * 0.35) for v in mean)
        colours = small.getcolors(64 * 64)
        vivid = max(colours, key=lambda c: (max(c[1]) - min(c[1])) * (0.4 + lum(c[1])))[1]
        light = lum(mean) > 0.55
        entry.setdefault("ink", "#2B1A10" if light else "#FFFFFF")
        entry.setdefault("calendarInk", "#2B1A10" if light else "#FFFFFF")
        entry.setdefault("panel", hexc(dark))
        entry.setdefault("accent", hexc(vivid))
        entry.setdefault("iconInk", "#FFFFFF")

    for k, v in (("name", a.name), ("desc", a.desc), ("font", a.font), ("ink", a.ink),
                 ("calendarInk", a.calendar_ink), ("panel", a.panel), ("accent", a.accent), ("iconInk", a.icon_ink)):
        if v:
            entry[k] = v
    if a.hide:
        entry["hidden"] = True
    else:
        entry.pop("hidden", None)
    if a.id not in BUILT_IN:
        entry.setdefault("name", a.id)
        entry.setdefault("font", "itim")

    manifest["updated"] = rev
    manifest_path.write_text(json.dumps(manifest, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(f"ok: {a.id} → content/themes.json ({len(images)} pictures, {len(entry.get('icons', {}))} icons). Now commit + push the content folder.")


if __name__ == "__main__":
    main()

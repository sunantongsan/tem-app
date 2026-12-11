"""Turn pictures dropped into incoming/<theme-id>/ into a content patch (run by GitHub Actions).

incoming/<id>/wall.png     wallpaper (needed for a new theme)
incoming/<id>/frame.png    icon frame, empty centre (optional)
incoming/<id>/01.png..20.png  hand-drawn icons (optional, see SLOTS)
incoming/<id>/name.txt     Thai name of the theme (optional)

After importing, the incoming/<id> folder is removed.
"""
import shutil, subprocess, sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
INCOMING = ROOT / "incoming"

# icon number → the apps it replaces (all common phone brands)
SLOTS = {
    "01": ["com.google.android.dialer", "com.android.dialer", "com.samsung.android.dialer", "com.android.contacts"],
    "02": ["com.google.android.apps.messaging", "com.android.mms", "com.samsung.android.messaging"],
    "03": ["jp.naver.line.android"],
    "04": ["com.facebook.katana", "com.facebook.lite"],
    "05": ["com.facebook.orca", "com.facebook.mlite"],
    "06": ["com.google.android.youtube"],
    "07": ["com.ss.android.ugc.trill", "com.zhiliaoapp.musically"],
    "08": ["com.shopee.th"],
    "09": ["com.lazada.android"],
    "10": ["com.android.camera", "com.sec.android.app.camera", "com.oppo.camera", "com.google.android.GoogleCamera", "com.android.camera2"],
    "11": ["com.miui.gallery", "com.sec.android.gallery3d", "com.google.android.apps.photos", "com.coloros.gallery3d"],
    "12": ["com.android.deskclock", "com.google.android.deskclock", "com.sec.android.app.clockpackage", "com.coloros.alarmclock"],
    "13": ["com.google.android.calendar", "com.android.calendar", "com.samsung.android.calendar", "com.xiaomi.calendar"],
    "14": ["com.miui.calculator", "com.google.android.calculator", "com.sec.android.app.popupcalculator", "com.android.calculator2", "com.coloros.calculator"],
    "15": ["com.android.settings"],
    "16": ["com.android.chrome", "com.mi.globalbrowser", "com.sec.android.app.sbrowser"],
    "17": ["com.google.android.apps.maps"],
    "18": ["com.android.vending"],
    "19": ["com.google.android.gm"],
    "20": ["com.kasikorn.retail.mbanking.wap", "com.scb.phone", "ktbcs.netbank", "com.bbl.mobilebanking", "com.krungsri.kma", "com.ktb.customer.qr"],
}

# the first 10 planned themes: Thai name, font, symbol colour, colour inside a ring-shaped frame
KNOWN = {
    "lotus": ("ดอกบัวทอง", "charm_bold", "#FFE3A1", "#0F4A44"),
    "malai": ("พวงมาลัย", "mali", "#C25A12", "#FFF6E6"),
    "wat": ("วัดยามเช้า", "charm_bold", "#F6D27A", "#1E2A5A"),
    "thong": ("ทองมงคล", "kanit_light", "#FFE08A", "#8E1616"),
    "thungna": ("ทุ่งนาไทย", "itim", "#4A2A12", "#F3E3B5"),
    "talay": ("ทะเลอันดามัน", "mitr", "#FFFFFF", "#1BA7B4"),
    "doi": ("ดอยหมอก", "mali", "#FFFFFF", "#6C8FC4"),
    "orchid": ("กล้วยไม้ม่วง", "kanit_light", "#FFFFFF", "#7B4BB0"),
    "benjarong": ("เบญจรงค์", "charm_bold", "#1F4FA8", "#FFFFFF"),
    "koi": ("ปลาคาร์ฟมงคล", "itim", "#F7A23A", "#2F3A40"),
}


def fill_ring(src: Path, colour: str, out: Path) -> Path:
    """A frame drawn as a ring (see-through middle) gets a solid inside, so the app's
    symbol on it stays readable over any wallpaper. Frames with a solid middle are kept."""
    from PIL import Image, ImageDraw, ImageFilter
    im = Image.open(src).convert("RGBA")
    w, h = im.size
    a = im.getchannel("A")
    if a.getpixel((w // 2, h // 2)) > 128:
        return src  # already has a surface in the middle
    hole = a.point(lambda v: 255 if v < 128 else 0)
    ImageDraw.floodfill(hole, (w // 2, h // 2), 128)
    inside = hole.point(lambda v: 255 if v == 128 else 0)
    if inside.getbbox() is None or inside.getpixel((0, 0)) == 255:
        return src  # the middle reaches the edge: not a ring
    inside = inside.filter(ImageFilter.MaxFilter(9))  # tuck under the ring's inner edge
    r, g, b = (int(colour[i:i + 2], 16) for i in (1, 3, 5))
    base = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    # soft top-light gradient for a richer surface
    grad = Image.new("RGBA", (w, h))
    gd = ImageDraw.Draw(grad)
    for y in range(h):
        k = 1.18 - 0.36 * y / h
        gd.line([(0, y), (w, y)], fill=(min(255, int(r * k)), min(255, int(g * k)), min(255, int(b * k)), 255))
    base.paste(grad, (0, 0), inside)
    base.alpha_composite(im)
    base.save(out)
    return out

PICS = (".png", ".jpg", ".jpeg", ".webp")


def find(d: Path, stem: str):
    for ext in PICS:
        for cand in (d / (stem + ext), d / (stem.upper() + ext)):
            if cand.exists():
                return cand
    return None


def main():
    if not INCOMING.exists():
        return
    done = 0
    for d in sorted(p for p in INCOMING.iterdir() if p.is_dir()):
        tid = d.name.strip().lower()
        args = [sys.executable, str(ROOT / "tools" / "make_theme.py"), "--id", tid]
        name, font, ink, inside = KNOWN.get(tid, (None, None, None, None))
        nt = d / "name.txt"
        if nt.exists() and nt.read_text(encoding="utf-8").strip():
            name = nt.read_text(encoding="utf-8").strip().splitlines()[0]
        if name: args += ["--name", name]
        if font: args += ["--font", font]
        if ink: args += ["--icon-ink", ink]
        wall = find(d, "wall")
        frame = find(d, "frame")
        if wall: args += ["--wall", str(wall)]
        if frame:
            frame = fill_ring(frame, inside or "#2B2B3A", d / "_frame_filled.png")
            args += ["--plate", str(frame)]
        icons = 0
        for num, pkgs in SLOTS.items():
            f = find(d, num) or find(d, str(int(num)))
            if f:
                icons += 1
                for p in pkgs:
                    args += ["--icon", f"{p}={f}"]
        if not (wall or frame or icons):
            print(f"skip {tid}: no pictures")
            continue
        print(f"import {tid}: wall={bool(wall)} frame={bool(frame)} icons={icons}")
        subprocess.run(args, check=True)
        shutil.rmtree(d)
        done += 1
    print(f"imported {done} theme(s)")


if __name__ == "__main__":
    main()

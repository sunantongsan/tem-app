"""Generate the home-screen widget layouts and theme backgrounds.

Run from the repo root with python3 tools/gen_res.py.

Layouts are made per FONT (not per theme): RemoteViews can't change a font at runtime,
but pictures and colours can be set from code. That way themes that arrive later through
a content patch (content/themes.json) reuse the same layouts without a new app build.
"""
from pathlib import Path
from xml.etree import ElementTree as ET

RES = Path("app/src/main/res")
NS = "http://schemas.android.com/apk/res/android"
ET.register_namespace("android", NS)

# fonts bundled in the app (res/font) — a patch theme picks one of these by name
FONTS = ["charm_bold", "chakra_petch", "itim", "mali", "kanit_light", "mitr"]

# built-in themes: panel colour + corner radius of their widget background
THEMES = {
    "vintage": ("#42291E", 14),
    "future": ("#151731", 10),
    "duck": ("#FFC928", 23),
    "flowers": ("#643447", 22),
    "mountain": ("#1C403E", 16),
    "sea": ("#0F4A54", 26),
}
MATCH = "match_parent"
WRAP = "wrap_content"


def node(tag, parent=None, **attrs):
    values = {f"{{{NS}}}{k}": str(v) for k, v in attrs.items()}
    return ET.Element(tag, values) if parent is None else ET.SubElement(parent, tag, values)


def write(path, root):
    ET.indent(root, space="    ")
    (RES / path).write_text('<?xml version="1.0" encoding="utf-8"?>\n'
                            + ET.tostring(root, encoding="unicode") + '\n', encoding="utf-8")


def image(parent, id_, scale="centerCrop", **layout):
    attrs = dict(id="@+id/" + id_, layout_width=MATCH, layout_height=MATCH, scaleType=scale,
                 importantForAccessibility="no")
    return node("ImageView", parent, **(attrs | layout))


def column(parent, **layout):
    return node("LinearLayout", parent, orientation="vertical", **layout)


def clock(parent, id_, font, fmt, size, maximum=None, gravity="start", color="#FFFFFF", **layout):
    attrs = dict(id="@+id/" + id_, layout_width=MATCH, layout_height=WRAP, fontFamily="@font/" + font,
                 textColor=color, format24Hour=fmt, format12Hour="h:mm" if fmt == "HH:mm" else fmt,
                 gravity=gravity, maxLines="1", textSize=f"{size}sp")
    if maximum:
        attrs.update(autoSizeTextType="uniform", autoSizeMinTextSize=f"{size}sp",
                     autoSizeMaxTextSize=f"{maximum}sp", autoSizeStepGranularity="1sp")
    node("TextClock", parent, **(attrs | layout))


# widget backgrounds of the built-in themes, plus one generic for patch themes
for theme, (panel, radius) in THEMES.items():
    background = node("shape", shape="rectangle")
    node("solid", background, color=panel)
    node("corners", background, radius=f"{radius}dp")
    write(f"drawable/wbg_{theme}.xml", background)
background = node("shape", shape="rectangle")
node("solid", background, color="#FF000000")
node("corners", background, radius="20dp")
write("drawable/wbg_round.xml", background)
solid = node("shape", shape="rectangle")
node("solid", solid, color="#FFFFFFFF")
write("drawable/solid_white.xml", solid)

# old per-theme layouts are replaced by per-font ones
for old in (RES / "layout").glob("w_*_*.xml"):
    old.unlink()

for font in FONTS:
    # battery: themed tile + big percent + bar picture drawn in code
    root = node("FrameLayout", id="@+id/root", layout_width=MATCH, layout_height=MATCH)
    image(root, "art", "fitXY")
    box = column(root, layout_width=MATCH, layout_height=MATCH, gravity="center",
                 paddingLeft="20dp", paddingRight="20dp", paddingTop="16dp", paddingBottom="22dp")
    node("TextView", box, id="@+id/t1", layout_width=MATCH, layout_height="0dp", layout_weight="1",
         fontFamily="@font/" + font, gravity="center", maxLines="1", textSize="16sp", textColor="#FFFFFF",
         autoSizeTextType="uniform", autoSizeMinTextSize="12sp", autoSizeMaxTextSize="44sp",
         autoSizeStepGranularity="1sp", includeFontPadding="false", text="100%")
    image(box, "bar", "fitCenter", layout_height="0dp", layout_weight="0.45")
    node("TextView", box, id="@+id/t2", layout_width=MATCH, layout_height=WRAP, fontFamily="@font/" + font,
         gravity="center", maxLines="1", textSize="11sp", textColor="#FFFFFF")
    write(f"layout/w_battery_{font}.xml", root)

    for kind in ("clock", "calendar", "view", "large"):
        root = node("FrameLayout", id="@+id/root", layout_width=MATCH, layout_height=MATCH)
        if kind == "clock":
            image(root, "art", "fitXY")
            dial = column(root, layout_width=MATCH, layout_height=WRAP, layout_gravity="center",
                          paddingLeft="16dp", paddingRight="16dp", gravity="center")
            clock(dial, "t1", font, "HH:mm", 16, 44, "center", layout_height="40dp", includeFontPadding="false")
            clock(dial, "t2", font, "d MMM", 10, 13, "center", layout_height="20dp")
        else:
            root.set(f"{{{NS}}}background", "@drawable/wbg_round")
            root.set(f"{{{NS}}}clipToOutline", "true")
            # solid panel colour for patch themes (tinted from code); hidden for built-in ones
            image(root, "panel", "fitXY", src="@drawable/solid_white", visibility="gone")
            if kind == "calendar":
                image(root, "art")
                page = column(root, layout_width=MATCH, layout_height=MATCH, gravity="center_vertical",
                              paddingStart="9dp", paddingEnd="5dp", paddingTop="5dp", paddingBottom="5dp")
                clock(page, "t1", font, "EEE", 12)
                clock(page, "t2", font, "d", 20, 62, "start|center_vertical",
                      layout_height="0dp", layout_weight="1", includeFontPadding="false")
                clock(page, "t3", font, "MMM yyyy", 11)
            elif kind == "view":
                strip = node("LinearLayout", root, orientation="horizontal", layout_width=MATCH, layout_height=MATCH)
                face = column(strip, layout_width="0dp", layout_weight="1", layout_height=MATCH,
                              gravity="center_vertical", paddingStart="12dp", paddingEnd="5dp")
                clock(face, "t1", font, "HH:mm", 16, 46, "start|center_vertical",
                      layout_height="54dp", includeFontPadding="false")
                clock(face, "t2", font, "EEE d MMM", 10, 15, layout_height="24dp")
                image(strip, "art", layout_width="0dp", layout_weight="1.05")
            else:
                image(root, "art")
                caption = column(root, layout_width=MATCH, layout_height=WRAP, layout_gravity="bottom",
                                 paddingStart="18dp", paddingEnd="12dp", paddingTop="24dp", paddingBottom="10dp",
                                 background="@drawable/widget_caption")
                clock(caption, "t1", font, "HH:mm", 24, 62, layout_height="64dp", includeFontPadding="false")
                clock(caption, "t2", font, "EEEE d MMMM", 12, 17, layout_height="26dp")
        write(f"layout/w_{kind}_{font}.xml", root)

# home-screen sizes (same idea as the big widget apps: small 2x2, medium 4x2, large 4x3)
# min* = size when first placed, minResize* = how small the user may shrink it
SIZES = {
    #          cells  minW minH  minResizeW minResizeH  preview
    "clock":    (2, 2, 110, 90,   40, 40, "plate_duck"),
    "calendar": (2, 2, 110, 90,   40, 40, "almanac_duck"),
    "battery":  (2, 2, 110, 90,   40, 40, "plate_duck"),
    "view":     (4, 2, 250, 90,   40, 40, "vignette_duck"),
    "large":    (4, 3, 250, 180,  40, 40, "scene_duck"),
}
for kind, (width, height, min_w, min_h, rs_w, rs_h, preview) in SIZES.items():
    provider = node("appwidget-provider", configure="com.cockronetwork.baantheme.WidgetConfigActivity",
                    initialLayout=f"@layout/w_{kind}_itim", previewImage=f"@drawable/{preview}",
                    minWidth=f"{min_w}dp", minHeight=f"{min_h}dp",
                    minResizeWidth=f"{rs_w}dp", minResizeHeight=f"{rs_h}dp",
                    targetCellWidth=width, targetCellHeight=height,
                    resizeMode="horizontal|vertical", updatePeriodMillis="0", widgetCategory="home_screen|keyguard",
                    widgetFeatures="reconfigurable")
    write(f"xml/widget_{kind}_info.xml", provider)
print("ok")

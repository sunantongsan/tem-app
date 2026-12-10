"""Generate Android RemoteViews layouts from the six home-screen art sets.

Run from the repo root with python3 tools/gen_res.py.
"""
from pathlib import Path
from xml.etree import ElementTree as ET

RES = Path("app/src/main/res")
NS = "http://schemas.android.com/apk/res/android"
ET.register_namespace("android", NS)

# Typeface, clock ink, calendar ink, panoramic clock panel, panel accent, radius.
THEMES = {
    "vintage": ("charm_bold", "#FFF1D3", "#4B2B1B", "#42291E", "#F5D399", 14),
    "future": ("chakra_petch", "#CFFFFF", "#EBFFFF", "#151731", "#70F3F2", 10),
    "duck": ("itim", "#372610", "#442A1E", "#204F4C", "#FFD977", 23),
    "flowers": ("mali", "#642744", "#5B2941", "#643447", "#FFDFE3", 22),
    "mountain": ("kanit_light", "#FFF4CF", "#183C38", "#1C403E", "#D6E8B8", 16),
    "sea": ("mitr", "#093C44", "#103E44", "#0F4A54", "#CBEDE4", 26),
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


def image(parent, drawable, scale="centerCrop", **layout):
    return node("ImageView", parent, layout_width=MATCH, layout_height=MATCH,
                src="@drawable/" + drawable, scaleType=scale, importantForAccessibility="no", **layout)


def column(parent, **layout):
    return node("LinearLayout", parent, orientation="vertical", **layout)


def clock(parent, font, color, fmt, size, maximum=None, gravity="start", **layout):
    attrs = dict(layout_width=MATCH, layout_height=WRAP, fontFamily="@font/" + font,
                 textColor=color, format24Hour=fmt, format12Hour="h:mm" if fmt == "HH:mm" else fmt,
                 gravity=gravity, maxLines="1", textSize=f"{size}sp")
    if maximum:
        attrs.update(autoSizeTextType="uniform", autoSizeMinTextSize=f"{size}sp",
                     autoSizeMaxTextSize=f"{maximum}sp", autoSizeStepGranularity="1sp")
    node("TextClock", parent, **(attrs | layout))


for theme, (font, ink, calendar_ink, panel, accent, radius) in THEMES.items():
    background = node("shape", shape="rectangle")
    node("solid", background, color=panel)
    node("corners", background, radius=f"{radius}dp")
    write(f"drawable/wbg_{theme}.xml", background)

    for kind in ("clock", "calendar", "view", "large"):
        root = node("FrameLayout", id="@+id/root", layout_width=MATCH, layout_height=MATCH)
        if kind == "clock":
            image(root, f"plate_{theme}", "fitXY")
            dial = column(root, layout_width=MATCH, layout_height=WRAP, layout_gravity="center",
                          paddingLeft="16dp", paddingRight="16dp", gravity="center")
            clock(dial, font, ink, "HH:mm", 16, 44, "center", layout_height="40dp", includeFontPadding="false")
            clock(dial, font, ink, "d MMM", 10, 13, "center", layout_height="20dp")
        else:
            root.set(f"{{{NS}}}background", f"@drawable/wbg_{theme}")
            root.set(f"{{{NS}}}clipToOutline", "true")
            if kind == "calendar":
                image(root, f"almanac_{theme}")
                page = column(root, layout_width=MATCH, layout_height=MATCH, gravity="center_vertical",
                              paddingStart="9dp", paddingEnd="5dp", paddingTop="5dp", paddingBottom="5dp")
                clock(page, font, calendar_ink, "EEE", 12)
                clock(page, font, calendar_ink, "d", 20, 62, "start|center_vertical",
                      layout_height="0dp", layout_weight="1", includeFontPadding="false")
                clock(page, font, calendar_ink, "MMM yyyy", 11)
            elif kind == "view":
                strip = node("LinearLayout", root, orientation="horizontal", layout_width=MATCH, layout_height=MATCH)
                face = column(strip, layout_width="0dp", layout_weight="1", layout_height=MATCH,
                              gravity="center_vertical", paddingStart="12dp", paddingEnd="5dp")
                clock(face, font, "#FFFFFF", "HH:mm", 16, 46, "start|center_vertical",
                      layout_height="54dp", includeFontPadding="false")
                clock(face, font, accent, "EEE d MMM", 10, 15, layout_height="24dp")
                node("ImageView", strip, layout_width="0dp", layout_weight="1.05", layout_height=MATCH,
                     src=f"@drawable/vignette_{theme}", scaleType="centerCrop", importantForAccessibility="no")
            else:
                image(root, f"scene_{theme}")
                caption = column(root, layout_width=MATCH, layout_height=WRAP, layout_gravity="bottom",
                                 paddingStart="18dp", paddingEnd="12dp", paddingTop="24dp", paddingBottom="10dp",
                                 background="@drawable/widget_caption")
                clock(caption, font, "#FFFFFF", "HH:mm", 24, 62, layout_height="64dp", includeFontPadding="false")
                clock(caption, font, "#FFFFFF", "EEEE d MMMM", 12, 17, layout_height="26dp")
        write(f"layout/w_{kind}_{theme}.xml", root)

for kind, width, height, preview in (
    ("clock", 2, 2, "plate_duck"), ("calendar", 2, 2, "almanac_duck"),
    ("view", 4, 2, "vignette_duck"), ("large", 4, 4, "scene_duck"),
):
    provider = node("appwidget-provider", configure="com.cockronetwork.baantheme.WidgetConfigActivity",
                    initialLayout=f"@layout/w_{kind}_duck", previewLayout=f"@layout/w_{kind}_duck",
                    previewImage=f"@drawable/{preview}", minWidth="110dp" if width == 2 else "250dp",
                    minHeight="110dp" if height == 2 else "250dp", targetCellWidth=width, targetCellHeight=height,
                    resizeMode="horizontal|vertical", updatePeriodMillis="0", widgetCategory="home_screen|keyguard",
                    widgetFeatures="reconfigurable")
    write(f"xml/widget_{kind}_info.xml", provider)

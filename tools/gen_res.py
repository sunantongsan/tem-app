"""Generates per-theme widget backgrounds and layouts.
Run from repo root:  python3 tools/gen_res.py
(RemoteViews can't change a TextView's font at runtime, so every theme gets its own layouts.)"""
import os

RES = 'app/src/main/res'
THEMES = {
    # font, ink and accent for the working clock and calendar
    'vintage': ('charm_bold', '#472D2D', '#95382E'),
    'future': ('chakra_petch', '#ADFFE0', '#64DED5'),
    'duck': ('itim', '#163F49', '#75402B'),
    'flowers': ('mali', '#552F44', '#763C58'),
    'mountain': ('kanit_medium', '#EDF0CE', '#E0E9AA'),
    'sea': ('mitr', '#182E45', '#A43C29'),
}

NS = 'xmlns:android="http://schemas.android.com/apk/res/android"'


def w(path, s):
    with open(os.path.join(RES, path), 'w', encoding='utf-8') as f:
        f.write('<?xml version="1.0" encoding="utf-8"?>\n' + s.strip() + '\n')


# Scalable faces are also used by the actual launcher widgets.
# Each path is drawn in a 100 × 100 viewport.
FACES = {
    'vintage': [
        ('#7E302A', 'M1,7 H99 V40 Q87,50 99,60 V93 H1 V60 Q13,50 1,40 Z'),
        ('#FBE4B0', 'M4,11 H96 V38 Q82,50 96,62 V89 H4 V62 Q18,50 4,38 Z'),
        ('#B76C45', 'M17,18 H83 V20 H17 Z M17,80 H83 V82 H17 Z')],
    'future': [
        ('#61DDC3', 'M1,12 L13,0 H88 L99,10 V89 L89,100 H1 Z'),
        ('#0B2025', 'M3,14 L14,2 H87 L97,12 V88 L88,98 H3 Z'),
        ('#3C8C85', 'M10,13 H34 V15 H10 Z M66,86 H90 V88 H66 Z')],
    'duck': [
        ('#183F47', 'M50,0 A50,50 0,1 1,49.99,0 Z'),
        ('#FFDFAD', 'M50,3 A47,47 0,1 1,49.99,3 Z'),
        ('#DD663A', 'M17,16 L29,29 L22,38 L7,30 Z M83,16 L93,30 L78,38 L71,29 Z M7,70 L22,62 L29,71 L17,84 Z M93,70 L83,84 L71,71 L78,62 Z')],
    'flowers': [
        ('#753C53', 'M2,3 H80 L98,19 V97 H2 Z'),
        ('#F4E7D9', 'M4,5 H79 L96,20 V95 H4 Z'),
        ('#CEAAAD', 'M79,5 V21 H95 Z M10,81 H86 V82 H10 Z')],
    'mountain': [
        ('#EEE6C4', 'M50,0 L98,16 V55 Q96,83 50,100 Q4,83 2,55 V16 Z'),
        ('#305748', 'M50,4 L94,19 V55 Q92,81 50,96 Q8,81 6,55 V19 Z'),
        ('#B3C79D', 'M32,78 L43,64 L49,69 L59,58 L73,78 L59,65 L49,76 L43,70 Z')],
    'sea': [
        ('#162C40', 'M6,2 H94 Q99,2 99,9 V76 Q99,83 92,83 H43 L16,98 L20,83 H6 Q1,83 1,76 V10 Q1,2 6,2 Z'),
        ('#FFF3CC', 'M8,6 H92 Q96,6 96,10 V75 Q96,79 92,79 H42 L23,89 L26,79 H8 Q5,79 5,75 V11 Q5,6 8,6 Z')]
}


def clock_line(font, color, short, long, max_size):
    return f'''<TextClock
        android:layout_width="match_parent"
        android:layout_height="0dp"
        android:layout_weight="{max_size}"
        android:autoSizeMaxTextSize="{max_size}sp"
        android:autoSizeMinTextSize="8sp"
        android:autoSizeTextType="uniform"
        android:fontFamily="@font/{font}"
        android:format12Hour="{short}"
        android:format24Hour="{long}"
        android:gravity="center"
        android:includeFontPadding="false"
        android:maxLines="1"
        android:textColor="{color}" />'''


for tid, (font, text, accent) in THEMES.items():
    paths = '\n'.join(f'    <path android:fillColor="{color}" android:pathData="{path}" />'
                      for color, path in FACES[tid])
    w(f'drawable/wbg_{tid}.xml', f'''
<vector {NS} android:width="100dp" android:height="100dp"
    android:viewportWidth="100" android:viewportHeight="100">
{paths}
</vector>''')
    if tid == 'future':
        lines = [clock_line(font, text, 'h', 'HH', 44), clock_line(font, accent, 'mm', 'mm', 40)]
    else:
        time = clock_line(font, text, 'h:mm', 'HH:mm', 46)
        day = clock_line(font, accent, 'EEE d MMM', 'EEE d MMM', 14)
        lines = [day, time] if tid in ('flowers', 'vintage') else [time, day]
    horizontal, top, bottom = {
        'vintage': (15, 14, 14), 'future': (8, 9, 9), 'duck': (15, 14, 14),
        'flowers': (9, 14, 12), 'mountain': (14, 12, 28), 'sea': (9, 9, 22)
    }[tid]
    w(f'layout/w_clock_{tid}.xml', f'''
<LinearLayout {NS}
    android:id="@+id/root"
    android:layout_width="match_parent"
    android:layout_height="match_parent"
    android:background="@drawable/wbg_{tid}"
    android:orientation="vertical"
    android:paddingStart="{horizontal}dp"
    android:paddingEnd="{horizontal}dp"
    android:paddingTop="{top}dp"
    android:paddingBottom="{bottom}dp">
    {''.join(lines)}
</LinearLayout>''')

    # ---- calendar 2x2
    w(f'layout/w_calendar_{tid}.xml', f'''
<FrameLayout {NS}
    android:id="@+id/root"
    android:layout_width="match_parent"
    android:layout_height="match_parent"
    android:background="@drawable/wbg_{tid}"
    android:clipToOutline="true"
    android:paddingStart="12dp" android:paddingEnd="12dp"
    android:paddingTop="12dp" android:paddingBottom="{bottom}dp">

    <ImageView
        android:id="@+id/motif"
        android:layout_width="match_parent"
        android:layout_height="match_parent"
        android:layout_margin="16dp"
        android:alpha="0.22"
        android:importantForAccessibility="no"
        android:scaleType="fitCenter"
        android:src="@drawable/motif_{tid}" />

    <LinearLayout
        android:layout_width="match_parent"
        android:layout_height="match_parent"
        android:gravity="center"
        android:orientation="vertical">

        <TextClock
            android:layout_width="wrap_content"
            android:layout_height="wrap_content"
            android:fontFamily="@font/{font}"
            android:format12Hour="EEEE"
            android:format24Hour="EEEE"
            android:maxLines="1"
            android:textColor="{accent}"
            android:textSize="14sp" />

        <TextClock
            android:layout_width="match_parent"
            android:layout_height="0dp"
            android:layout_weight="1"
            android:autoSizeMaxTextSize="60sp"
            android:autoSizeMinTextSize="20sp"
            android:autoSizeTextType="uniform"
            android:fontFamily="@font/{font}"
            android:format12Hour="d"
            android:format24Hour="d"
            android:gravity="center"
            android:includeFontPadding="false"
            android:maxLines="1"
            android:textColor="{text}" />

        <TextClock
            android:layout_width="wrap_content"
            android:layout_height="wrap_content"
            android:fontFamily="@font/{font}"
            android:format12Hour="MMMM yyyy"
            android:format24Hour="MMMM yyyy"
            android:maxLines="1"
            android:textColor="{text}"
            android:textSize="12sp" />
    </LinearLayout>
</FrameLayout>''')

    # ---- view 4x2 (theme scenery + clock)
    w(f'layout/w_view_{tid}.xml', f'''
<FrameLayout {NS}
    android:id="@+id/root"
    android:layout_width="match_parent"
    android:layout_height="match_parent"
    android:background="@drawable/wbg_{tid}"
    android:clipToOutline="true">

    <ImageView
        android:layout_width="match_parent"
        android:layout_height="match_parent"
        android:importantForAccessibility="no"
        android:scaleType="centerCrop"
        android:src="@drawable/banner_{tid}" />

    <ImageView
        android:layout_width="match_parent"
        android:layout_height="match_parent"
        android:importantForAccessibility="no"
        android:src="@drawable/scrim_left" />

    <LinearLayout
        android:layout_width="wrap_content"
        android:layout_height="match_parent"
        android:gravity="center_vertical"
        android:orientation="vertical"
        android:paddingStart="18dp">

        <TextClock
            android:layout_width="wrap_content"
            android:layout_height="wrap_content"
            android:fontFamily="@font/{font}"
            android:format12Hour="h:mm"
            android:format24Hour="HH:mm"
            android:includeFontPadding="false"
            android:shadowColor="#99000000"
            android:shadowRadius="6"
            android:textColor="#FFFFFF"
            android:textSize="48sp" />

        <TextClock
            android:layout_width="wrap_content"
            android:layout_height="wrap_content"
            android:fontFamily="@font/{font}"
            android:format12Hour="EEEE d MMMM"
            android:format24Hour="EEEE d MMMM"
            android:shadowColor="#99000000"
            android:shadowRadius="6"
            android:textColor="#FFFFFF"
            android:textSize="15sp" />
    </LinearLayout>
</FrameLayout>''')

w('drawable/scrim_left.xml', f'''
<shape {NS} android:shape="rectangle">
    <gradient android:angle="0" android:startColor="#88000000" android:centerColor="#33000000" android:endColor="#00000000" />
</shape>''')

# widget provider info
for name, (wdp, hdp, cells_w, cells_h, preview) in {'clock': (110, 110, 2, 2, 'motif_duck'), 'calendar': (110, 110, 2, 2, 'motif_flowers'), 'view': (250, 110, 4, 2, 'banner_mountain')}.items():
    w(f'xml/widget_{name}_info.xml', f'''
<appwidget-provider {NS}
    android:configure="com.cockronetwork.baantheme.WidgetConfigActivity"
    android:initialLayout="@layout/w_{name}_duck"
    android:previewLayout="@layout/w_{name}_duck"
    android:previewImage="@drawable/{preview}"
    android:minWidth="{wdp}dp"
    android:minHeight="{hdp}dp"
    android:targetCellWidth="{cells_w}"
    android:targetCellHeight="{cells_h}"
    android:resizeMode="horizontal|vertical"
    android:updatePeriodMillis="0"
    android:widgetCategory="home_screen|keyguard"
    android:widgetFeatures="reconfigurable" />''')
print('ok')

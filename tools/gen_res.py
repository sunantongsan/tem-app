"""Generates per-theme widget backgrounds and layouts.
Run from repo root:  python3 tools/gen_res.py
(RemoteViews can't change a TextView's font at runtime, so every theme gets its own layouts.)"""
import os

RES = 'app/src/main/res'
THEMES = {
    #  id        font           text       accent     bg start   bg end     stroke     strokeW radius
    'vintage':  ('charm_bold',   '#4A2C10', '#8A2B1A', '#F6E9CB', '#DCC08A', '#6B4320', 3, 18),
    'future':   ('chakra_petch', '#E8FDFF', '#21F3FF', '#2A0B4A', '#07021A', '#21F3FF', 2, 6),
    'duck':     ('itim',         '#3B2A12', '#E06A00', '#FFF08A', '#FFC928', '#3B2A12', 3, 30),
    'flowers':  ('mali',         '#8E2457', '#E0457B', '#FFF4F8', '#FFCFE0', '#F48FB1', 2, 30),
    'mountain': ('kanit_light',  '#FFFFFF', '#FFE2B0', '#4A4C8C', '#E2928A', None,      0, 26),
    'sea':      ('mitr',         '#FFFFFF', '#FFE0A0', '#6A3D8A', '#F2766B', None,      0, 26),
}

NS = 'xmlns:android="http://schemas.android.com/apk/res/android"'


def w(path, s):
    with open(os.path.join(RES, path), 'w', encoding='utf-8') as f:
        f.write('<?xml version="1.0" encoding="utf-8"?>\n' + s.strip() + '\n')


for tid, (font, text, accent, b0, b1, stroke, sw, rad) in THEMES.items():
    st = f'<stroke android:width="{sw}dp" android:color="{stroke}" />' if stroke else ''
    w(f'drawable/wbg_{tid}.xml', f'''
<shape {NS} android:shape="rectangle">
    <gradient android:angle="270" android:startColor="{b0}" android:endColor="{b1}" />
    {st}
    <corners android:radius="{rad}dp" />
</shape>''')

    # ---- clock 2x2
    w(f'layout/w_clock_{tid}.xml', f'''
<FrameLayout {NS}
    android:id="@+id/root"
    android:layout_width="match_parent"
    android:layout_height="match_parent"
    android:background="@drawable/wbg_{tid}"
    android:clipToOutline="true"
    android:padding="8dp">

    <ImageView
        android:id="@+id/motif"
        android:layout_width="26dp"
        android:layout_height="26dp"
        android:layout_gravity="top|center_horizontal"
        android:alpha="0.95"
        android:importantForAccessibility="no"
        android:src="@drawable/motif_{tid}" />

    <LinearLayout
        android:layout_width="match_parent"
        android:layout_height="match_parent"
        android:layout_marginTop="24dp"
        android:gravity="center"
        android:orientation="vertical">

        <TextClock
            android:layout_width="match_parent"
            android:layout_height="0dp"
            android:layout_weight="1"
            android:autoSizeMaxTextSize="46sp"
            android:autoSizeMinTextSize="18sp"
            android:autoSizeTextType="uniform"
            android:fontFamily="@font/{font}"
            android:format12Hour="h:mm"
            android:format24Hour="HH:mm"
            android:gravity="center"
            android:includeFontPadding="false"
            android:maxLines="1"
            android:textColor="{text}" />

        <TextClock
            android:layout_width="wrap_content"
            android:layout_height="wrap_content"
            android:layout_marginBottom="2dp"
            android:fontFamily="@font/{font}"
            android:format12Hour="EEE d MMM"
            android:format24Hour="EEE d MMM"
            android:maxLines="1"
            android:textColor="{accent}"
            android:textSize="13sp" />
    </LinearLayout>
</FrameLayout>''')

    # ---- calendar 2x2
    w(f'layout/w_calendar_{tid}.xml', f'''
<FrameLayout {NS}
    android:id="@+id/root"
    android:layout_width="match_parent"
    android:layout_height="match_parent"
    android:background="@drawable/wbg_{tid}"
    android:clipToOutline="true"
    android:padding="8dp">

    <ImageView
        android:id="@+id/motif"
        android:layout_width="match_parent"
        android:layout_height="match_parent"
        android:layout_margin="10dp"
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

    # ---- large 4x4 (big scenery + clock)
    w(f'layout/w_large_{tid}.xml', f'''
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
        android:src="@drawable/thumb_{tid}" />

    <ImageView
        android:layout_width="match_parent"
        android:layout_height="match_parent"
        android:importantForAccessibility="no"
        android:src="@drawable/scrim_top" />

    <LinearLayout
        android:layout_width="match_parent"
        android:layout_height="wrap_content"
        android:gravity="center_horizontal"
        android:orientation="vertical"
        android:paddingTop="16dp">

        <TextClock
            android:layout_width="wrap_content"
            android:layout_height="wrap_content"
            android:fontFamily="@font/{font}"
            android:format12Hour="EEEE d MMMM"
            android:format24Hour="EEEE d MMMM"
            android:shadowColor="#99000000"
            android:shadowRadius="6"
            android:textColor="#FFFFFF"
            android:textSize="16sp" />

        <TextClock
            android:layout_width="wrap_content"
            android:layout_height="wrap_content"
            android:fontFamily="@font/{font}"
            android:format12Hour="h:mm"
            android:format24Hour="HH:mm"
            android:includeFontPadding="false"
            android:shadowColor="#99000000"
            android:shadowRadius="8"
            android:textColor="#FFFFFF"
            android:textSize="64sp" />
    </LinearLayout>

    <ImageView
        android:layout_width="40dp"
        android:layout_height="40dp"
        android:layout_gravity="bottom|end"
        android:layout_margin="12dp"
        android:importantForAccessibility="no"
        android:src="@drawable/motif_{tid}" />
</FrameLayout>''')


w('drawable/scrim_top.xml', f'''
<shape {NS} android:shape="rectangle">
    <gradient android:angle="270" android:startColor="#99000000" android:centerColor="#11000000" android:endColor="#00000000" />
</shape>''')

w('drawable/scrim_left.xml', f'''
<shape {NS} android:shape="rectangle">
    <gradient android:angle="0" android:startColor="#88000000" android:centerColor="#33000000" android:endColor="#00000000" />
</shape>''')

# widget provider info
for name, (wdp, hdp, cells_w, cells_h, preview) in {'clock': (110, 110, 2, 2, 'motif_duck'), 'calendar': (110, 110, 2, 2, 'motif_flowers'), 'view': (250, 110, 4, 2, 'banner_mountain'), 'large': (250, 250, 4, 4, 'thumb_sea')}.items():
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

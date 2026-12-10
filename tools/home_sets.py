"""Render the 24 shortcut icons and six native widget layouts. Run from repo root."""
from pathlib import Path
import subprocess
from tempfile import TemporaryDirectory
from xml.etree import ElementTree as ET

RES = Path('app/src/main/res')
A = 'http://schemas.android.com/apk/res/android'
ET.register_namespace('android', A)
ACTIONS = ('dial', 'messages', 'camera', 'browser')
# Left, top, width and height as percentages of the widget. The calendar and
# clock each have a separate tap target. Shortcuts use square artwork in a cell.
SETS = {
    'vintage': [(5,52,53,18),(60,54,35,14),(4,77,23,16),(27,77,23,16),(50,77,23,16),(73,77,23,16)],
    'future': [(4,6,31,28),(44,7,48,11),(4,51,21,17),(25,65,21,17),(51,58,21,17),(73,73,21,17)],
    'duck': [(58,4,38,22),(5,7,43,13),(3,68,21,18),(25,74,21,18),(50,74,21,18),(73,68,21,18)],
    'flowers': [(4,4,44,19),(4,24,44,11),(4,37,23,15),(4,52,23,15),(4,67,23,15),(4,82,23,15)],
    'mountain': [(57,68,40,27),(4,4,48,14),(7,19,21,17),(30,32,21,17),(8,48,21,17),(33,61,21,17)],
    'sea': [(4,3,46,22),(56,6,40,15),(4,71,23,17),(27,71,23,17),(51,81,23,17),(74,81,23,17)],
}
# Screen-printed cinema tickets, flight instruments, enamel lifesavers,
# pressed paper specimen tags, park trail signs and inked comic balloons.
BADGES = {
    'vintage': ('#512C29','#F8D6A2','<path d="M5 16h86v19c-12 3-12 19 0 22v22H5V57c12-3 12-19 0-22z"/><path d="M19 22h58M19 73h58" fill="none" stroke-dasharray="4 3"/>'),
    'future': ('#94F8D7','#0D272E','<path d="m6 25 17-17h54l13 13v49L75 86H20L6 71z"/><path d="M14 29 26 17h18m9 60h17l11-11" fill="none"/>'),
    'duck': ('#114650','#FFDFC0','<circle cx="48" cy="48" r="43"/><circle cx="48" cy="48" r="36" fill="none" stroke="#D65A37" stroke-width="9" stroke-dasharray="24 32.55"/><circle cx="48" cy="48" r="28" fill="#F9F0D3"/>'),
    'flowers': ('#783E56','#FAE9DC','<path d="M11 7h57l17 18v62H11z"/><path d="M68 7v18h17M19 76h58" fill="none"/><path d="M21 67q6-12 12-14m-9 10q-8 0-7-8 7 0 7 8" fill="#98A184"/>'),
    'mountain': ('#203F36','#CFDAB4','<path d="M6 12h55l29 34-29 37H6z"/><path d="M11 18h46l24 28-24 31H11z" fill="none" stroke-width="1.3"/><circle cx="15" cy="45" r="2"/>'),
    'sea': ('#182E45','#FFF3B7','<path d="M5 13q0-6 7-6h69q8 0 8 8v47q0 8-9 8H46L21 90l3-20H12q-7 0-7-8z"/><path d="M15 17h18m39 43h8" fill="none"/>'),
}
GLYPHS = {
    'dial':'<path d="M30 29q3-4 6-2l8 10q2 3-2 5l-4 3q6 10 15 13l4-5q3-3 5 0l7 7q3 3 0 6-6 8-20-1-11-7-19-21-5-10 0-15z" fill="currentColor" stroke="none"/>',
    'messages':'<path d="M28 29h39v27H48l-13 9 2-9h-9z"/><path d="M35 38h25m-25 8h18"/>',
    'camera':'<path d="M26 35h10l4-7h15l5 7h9v29H26z"/><circle cx="48" cy="48" r="9"/><path d="M59 40h4"/>',
    'browser':'<circle cx="48" cy="47" r="18"/><ellipse cx="48" cy="47" rx="8" ry="18"/><path d="M31 40h34m-34 14h34"/>',
}
FONTS = {'vintage':'charm_bold','future':'chakra_petch','duck':'itim','flowers':'mali','mountain':'kanit_medium','sea':'mitr'}


def node(tag, **attrs):
    return ET.Element(tag, {f'{{{A}}}{k}':str(v) for k,v in attrs.items()})


def linear(direction, width, height, **attrs):
    return node('LinearLayout', orientation=direction, layout_width=width, layout_height=height, **attrs)


def spacer(parent, direction, weight):
    if weight:
        parent.append(node('FrameLayout',layout_width='0dp' if direction=='horizontal' else '1dp',
                           layout_height='0dp' if direction=='vertical' else '1dp',layout_weight=weight))


def cell(root, box):
    x,y,w,h = box
    column = linear('vertical','match_parent','match_parent',weightSum=100)
    root.append(column)
    spacer(column,'vertical',y)
    row = linear('horizontal','match_parent','0dp',layout_weight=h,weightSum=100)
    column.append(row)
    spacer(row,'horizontal',x)
    box = node('FrameLayout',layout_width='0dp',layout_height='match_parent',layout_weight=w)
    row.append(box)
    return box


def write_layout(theme):
    root = node('FrameLayout',layout_width='match_parent',layout_height='match_parent')
    boxes = [cell(root,rect) for rect in SETS[theme]]
    boxes[0].set(f'{{{A}}}id','@+id/set_clock')
    clock = linear('vertical','match_parent','match_parent',background=f'@drawable/wbg_{theme}',
                   paddingStart='9dp',paddingEnd='9dp',paddingTop='8dp',
                   paddingBottom='18dp' if theme in ('mountain','sea') else '8dp')
    boxes[0].append(clock)
    ink = '#EDF0CE' if theme=='mountain' else BADGES[theme][0]
    parts = [('h','HH'),('mm','mm')] if theme=='future' else [('h:mm','HH:mm')]
    for short,long in parts:
        clock.append(node('TextClock',layout_width='match_parent',layout_height='0dp',layout_weight=1,
                          fontFamily=f'@font/{FONTS[theme]}',gravity='center',format12Hour=short,
                          format24Hour=long,includeFontPadding='false',maxLines=1,autoSizeTextType='uniform',
                          autoSizeMinTextSize='10sp',autoSizeMaxTextSize='46sp',textColor=ink))
    day = node('TextClock',id='@+id/set_date',layout_width='match_parent',layout_height='match_parent',
               background=f'@drawable/wbg_{theme}',gravity='center',fontFamily=f'@font/{FONTS[theme]}',
               format12Hour='EEE\nd MMM',format24Hour='EEE\nd MMM',autoSizeTextType='uniform',
               autoSizeMinTextSize='8sp',autoSizeMaxTextSize='19sp',maxLines='2',padding='6dp',
               includeFontPadding='false',textColor=ink)
    boxes[1].append(day)
    for dest,action in zip(boxes[2:],ACTIONS):
        dest.append(node('ImageView',id=f'@+id/set_{action}',layout_width='match_parent',
                         layout_height='match_parent',scaleType='fitCenter',
                         contentDescription=f'@string/set_{action}',src=f'@drawable/set_{theme}_{action}'))
    ET.indent(root,space='    ')
    ET.ElementTree(root).write(RES/'layout'/f'home_set_{theme}.xml',encoding='utf-8',xml_declaration=True)


def render_icons(theme,tmp):
    ink,paper,plate = BADGES[theme]
    for action in ACTIONS:
        glyph = GLYPHS[action].replace('currentColor',ink)
        transform = 'translate(0,-5)' if theme == 'sea' else 'translate(-3,0)' if theme=='mountain' else ''
        svg = f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 96 96"><g fill="{paper}" stroke="{ink}" stroke-linejoin="round" stroke-width="3">{plate}</g><g transform="{transform}" fill="none" stroke="{ink}" stroke-linecap="round" stroke-linejoin="round" stroke-width="4">{glyph}</g></svg>'
        src=Path(tmp)/'icon.svg'
        src.write_text(svg)
        dest=RES/'drawable-nodpi'/f'set_{theme}_{action}.png'
        subprocess.run(['inkscape',str(src),'--export-width=160','--export-height=160',f'--export-filename={dest}'],check=True,capture_output=True)


if __name__ == '__main__':
    with TemporaryDirectory() as tmp:
        for theme in SETS:
            write_layout(theme)
            render_icons(theme,tmp)

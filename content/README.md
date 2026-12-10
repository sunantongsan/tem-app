# แพตช์ธีม (เพิ่มธีม/รูปโดยไม่ต้อง build แอป)

แอปโหลด `content/themes.json` และรูปในโฟลเดอร์นี้เอง ผู้ใช้ไม่ต้องกดอะไร: ทุกครั้งที่เปิด/กลับมาที่แอป (ห่างกันอย่างน้อย 10 นาที) และเช็กเบื้องหลังวันละครั้งแม้ไม่เปิดแอป (ตั้งแต่ v1.8.1) — ปุ่ม "ตรวจหาธีมใหม่" ในหน้าตั้งค่าใช้เช็กทันที
รูปจะโหลดลงมือถือครั้งเดียวแล้วเก็บไว้ ใช้ได้ทั้งวอลเปเปอร์ วิดเจ็ต และไอคอน

## เพิ่มธีมใหม่ (ใช้รูปวอลเปเปอร์รูปเดียวก็พอ)
```
python3 tools/make_theme.py --id snowdog --name "หมาสโนว์" --desc "ลูกหมาในหิมะ" --font itim --wall snowdog.png
git add content && git commit -m "ธีมหมาสโนว์" && git push
```
สคริปต์ตัดรูปย่อย (การ์ด แบนเนอร์ วิดเจ็ตทุกขนาด กรอบไอคอน) และเลือกสีให้เอง
ถ้ามีรูปเฉพาะของวิดเจ็ตก็ใส่เพิ่มได้: `--plate` (นาฬิกา/กรอบไอคอน) `--almanac` (ปฏิทิน) `--vignette` (วิดเจ็ตกว้าง) `--scene` (วิดเจ็ตใหญ่) `--motif` (ไอคอนเล็กบนการ์ด)

## เปลี่ยนรูปของธีมที่มีอยู่แล้ว
ใช้ id เดิม (vintage, future, duck, flowers, mountain, sea) แล้วใส่เฉพาะรูปที่จะเปลี่ยน เช่น
```
python3 tools/make_theme.py --id duck --scene new_duck_scene.png
```

## ซ่อนธีม
`python3 tools/make_theme.py --id snowdog --hide`

## รูปแบบ themes.json
```json
{
  "themes": [
    {
      "id": "snowdog", "name": "หมาสโนว์", "desc": "ลูกหมาในหิมะ", "font": "itim",
      "ink": "#FFFFFF", "calendarInk": "#FFFFFF", "panel": "#1E2A3A", "accent": "#9FD8FF", "iconInk": "#FFFFFF",
      "minApp": 6,
      "images": { "wall": "snowdog/wall_x.webp", "thumb": "...", "banner": "...", "plate": "...",
                  "almanac": "...", "vignette": "...", "scene": "...", "motif": "..." }
    }
  ]
}
```
- ฟอนต์ที่ใช้ได้: `charm_bold` `chakra_petch` `itim` `mali` `kanit_light` `mitr`
- เปลี่ยนรูปให้ใช้ **ชื่อไฟล์ใหม่** เสมอ (สคริปต์ทำให้เอง) มือถือจะได้โหลดรูปใหม่
- `minApp` = versionCode ต่ำสุดของแอปที่ใช้ธีมนี้ได้
- แพตช์เพิ่มได้เฉพาะ **ภาพ ข้อความ สี และฟอนต์ที่มีในแอป** ถ้าเป็นฟีเจอร์ใหม่ (เช่น วิดเจ็ตแบบใหม่ ผู้ช่วย) ยังต้อง build แอป

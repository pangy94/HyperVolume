"""Single-page preview: one long MIUIX page, exported as two scroll positions."""

from PIL import Image, ImageDraw
import render as R

S = R.S
W = R.W
CSS_H = 1500

img = Image.new("RGB", (W, CSS_H * S), R.BG)
d = ImageDraw.Draw(img)

# header
R.status_bar(d)
R.txt(d, 22, 44, "多音量自适应", 30, R.TEXT, True)
R.txt(d, 22, 86, "HyperOS · 多应用发声压低", 14, R.DIM)

# status hero
hy = 126
R.rr(d, (22, hy, 390, hy + 200), 26, R.HERO)
R.txt(d, 40, hy + 18, "模块状态", 13, R.DIM)
R.txt(d, 40, hy + 36, "已生效", 26, "#34C97B", True)
R.rr(d, (40, hy + 78, 132, hy + 98), 10, "#D8F2E1")
R.txt(d, 86, hy + 80, "libxposed 102", 11, "#2FAE6A", True, "ma")
R.check_badge(d, 330, hy + 64)
R.txt(d, 40, hy + 112, "播放中 1 · 已压低 0", 16, R.TEXT)
R.txt(d, 40, hy + 148, "启用模块", 15, R.TEXT, True)
R.switch(d, 330, hy + 146)

# duck card
cy = 346
R.rr(d, (22, cy, 390, cy + 214), 20, R.SURFACE)
R.txt(d, 40, cy + 16, "后台播放压低", 16, R.TEXT, True)
R.txt(d, 40, cy + 40, "其他应用发声时压低正在播放的后台应用", 12, R.DIM)
R.switch(d, 330, cy + 16)
R.txt(d, 40, cy + 78, "后台音量压低至", 15, R.TEXT)
R.rr(d, (326, cy + 70, 370, cy + 96), 10, "#E8F1FF")
R.txt(d, 348, cy + 76, "50%", 14, R.ACCENT, True, "ma")
d.rounded_rectangle([R.px(40), R.px(cy + 112), R.px(370), R.px(cy + 116)],
                      radius=R.px(2), fill=R.STROKE)
d.rounded_rectangle([R.px(40), R.px(cy + 112), R.px(40 + 180), R.px(cy + 116)],
                      radius=R.px(2), fill=R.ACCENT)
d.ellipse([R.px(40 + 180 - 8), R.px(cy + 106), R.px(40 + 180 + 8), R.px(cy + 122)],
            fill=R.ACCENT)
R.txt(d, 40, cy + 136, "只有 1 个应用在播放，不压低", 12, R.DIM)
for i, label in enumerate(["20%", "50%", "80%"]):
    left = 40 + i * 112
    picked = i == 1
    R.rr(d, (left, cy + 160, left + 102, cy + 190), 12,
         R.ACCENT if picked else R.SURFACE2)
    R.txt(d, left + 51, cy + 166, label, 13, R.SURFACE if picked else R.TEXT, True, "ma")

# quick actions
by = cy + 230
R.rr(d, (22, by, 202, by + 46), 14, R.ACCENT)
R.txt(d, 112, by + 13, "立即套用一次", 14, R.SURFACE, True, "ma")
R.rr(d, (210, by, 390, by + 46), 14, R.SURFACE2)
R.txt(d, 300, by + 13, "运行诊断", 14, R.TEXT, True, "ma")

# links
ly = by + 62
R.rr(d, (22, ly, 390, ly + 190), 20, R.SURFACE)
for i, (title, sub) in enumerate([("使用说明", "规则与安装步骤"),
                                 ("检查 LSPosed 作用域", "确认模块只在系统框架生效")]):
    y = ly + 8 + i * 84
    R.txt(d, 40, y + 10, title, 15, R.TEXT, True)
    R.txt(d, 40, y + 32, sub, 12, R.DIM)
    d.line([(R.px(358), R.px(y + 30)), (R.px(364), R.px(y + 36)),
              (R.px(358), R.px(y + 42))], fill=R.FAINT, width=R.px(2), joint="curve")

# about
ay = ly + 204
R.rr(d, (22, ay, 390, ay + 250), 20, R.SURFACE)
for i, (label, value) in enumerate([("应用版本", "2.4.0"), ("模块 API", "libxposed 102"),
                                   ("设备机型", "小米 17 Pro"), ("Android 版本", "17"),
                                   ("模块状态", "已生效")]):
    y = ay + 8 + i * 47
    R.txt(d, 40, y + 6, label, 16, R.TEXT, True)
    R.txt(d, 40, y + 28, value, 14, R.DIM)

# top and lower scroll captures
top = img.crop((0, 0, W, 915 * S))
bottom = img.crop((0, 560 * S, W, (560 + 915) * S))
top.save("docs/preview/page_top.png")
bottom.save("docs/preview/page_bottom.png")
print("saved", W, 915 * S)

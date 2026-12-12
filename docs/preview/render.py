"""Render 2.3.0 UI previews with Pillow, mirroring the Android layout constants."""

from PIL import Image, ImageDraw, ImageFont

S = 3  # device scale factor
W, H = 412 * S, 915 * S

BG = "#F1F2F4"
SURFACE = "#FFFFFF"
SURFACE2 = "#F3F4F6"
TEXT = "#17181C"
DIM = "#6E7488"
FAINT = "#9AA0AE"
ACCENT = "#3482FF"
GOOD = "#3DDC84"
STROKE = "#E3E5EA"
HERO = "#E9F6EC"

FONT_REG = "C:/Windows/Fonts/msyh.ttc"
FONT_BOLD = "C:/Windows/Fonts/msyhbd.ttc"


def f(size, bold=False):
    return ImageFont.truetype(FONT_BOLD if bold else FONT_REG, int(size * S))


def px(v):
    return int(v * S)


def rr(d, box, radius, fill, outline=None, width=1):
    d.rounded_rectangle([px(box[0]), px(box[1]), px(box[2]), px(box[3])],
                        radius=px(radius), fill=fill,
                        outline=outline, width=px(width) if outline else 0)


def txt(d, x, y, s, size, color, bold=False, anchor="la"):
    d.text((px(x), px(y)), s, font=f(size, bold), fill=color, anchor=anchor)


def status_bar(d):
    txt(d, 22, 6, "16:30", 12, TEXT, True)
    txt(d, 390, 6, "100%", 11, "#333333", True, "ra")
    txt(d, 322, 6, "5G", 11, "#333333", True, "ra")
    d.ellipse([px(332), px(10), px(339), px(17)], fill=GOOD)


def nav(d, active):
    x, y, w, h = 16, 915 - 10 - 60, 380, 60
    rr(d, (x, y, x + w, y + h), 30, SURFACE, STROKE, 1)
    for i, (label, icon) in enumerate((("主页", "home"), ("设置", "gear"))):
        cx = x + w * (i + 0.5) / 2
        color = ACCENT if (i == active) else DIM
        if i == active:
            rr(d, (cx - 52, y + 6, cx + 52, y + h - 6), 24, "#E8F1FF")
        iy = y + 15
        if icon == "home":
            d.polygon([(px(cx - 9), px(iy + 9)), (px(cx), px(iy)),
                       (px(cx + 9), px(iy + 9)), (px(cx + 9), px(iy + 18)),
                       (px(cx + 4), px(iy + 18)), (px(cx + 4), px(iy + 12)),
                       (px(cx - 4), px(iy + 12)), (px(cx - 4), px(iy + 18)),
                       (px(cx - 9), px(iy + 18))], fill=color)
        else:
            d.ellipse([px(cx - 4), px(iy + 5), px(cx + 4), px(iy + 13)],
                      outline=color, width=px(2))
            for k in range(8):
                import math
                a = math.pi * k / 4
                d.line([(px(cx + 7 * math.cos(a)), px(iy + 9 + 7 * math.sin(a))),
                        (px(cx + 10 * math.cos(a)), px(iy + 9 + 10 * math.sin(a)))],
                       fill=color, width=px(2))
        txt(d, cx, y + 35, label, 10, color, True, "ma")


def check_badge(d, cx, cy):
    r = 36
    d.ellipse([px(cx - r), px(cy - r), px(cx + r), px(cy + r)],
              outline=GOOD, width=px(5))
    d.line([(px(cx - 15), px(cy + 1)), (px(cx - 4), px(cy + 12)),
            (px(cx + 18), px(cy - 14))], fill=GOOD, width=px(7), joint="curve")


def switch(d, x, y, on=True):
    rr(d, (x, y, x + 46, y + 26), 13, ACCENT if on else "#D5D8DF")
    knob = x + 46 - 24 if on else x + 2
    d.ellipse([px(knob), px(y + 2), px(knob + 22), px(y + 24)], fill=SURFACE)


def home():
    img = Image.new("RGB", (W, H), BG)
    d = ImageDraw.Draw(img)
    status_bar(d)
    txt(d, 22, 44, "主页", 30, TEXT, True)
    txt(d, 22, 86, "多音量自适应", 14, DIM)

    # hero
    hx, hy, hw, hh = 22, 126, 368, 200
    rr(d, (hx, hy, hx + hw, hy + hh), 26, HERO)
    txt(d, 40, 144, "模块状态", 13, DIM)
    txt(d, 40, 162, "已生效", 26, "#34C97B", True)
    rr(d, (40, 204, 40 + 92, 204 + 20), 10, "#D8F2E1")
    txt(d, 86, 206, "libxposed 102", 11, "#2FAE6A", True, "ma")
    check_badge(d, 330, 190)
    txt(d, 40, 238, "播放中 1 · 已压低 0", 16, TEXT)
    txt(d, 40, 274, "启用模块", 15, TEXT, True)
    switch(d, 330, 272)

    # info card
    cy = 338
    rr(d, (22, cy, 390, cy + 236), 20, SURFACE)
    rows = [("前台应用", "com.tencent.qqmusic"),
            ("后台音量压低至", "30%"),
            ("判定规则", "最后开始发声的应用保持音量")]
    y = cy + 16
    for label, value in rows:
        txt(d, 40, y + 8, label, 16, TEXT, True)
        txt(d, 40, y + 30, value, 14, DIM)
        y += 72

    # quick buttons
    by = cy + 248
    rr(d, (22, by, 202, by + 46), 14, ACCENT)
    txt(d, 112, by + 13, "立即套用一次", 14, SURFACE, True, "ma")
    rr(d, (210, by, 390, by + 46), 14, SURFACE2)
    txt(d, 300, by + 13, "运行诊断", 14, TEXT, True, "ma")

    txt(d, 22, by + 62, "v2.3.2 · 只调整播放器增益，不改系统音量档位", 11, FAINT)
    nav(d, 0)
    return img


def settings():
    img = Image.new("RGB", (W, H), BG)
    d = ImageDraw.Draw(img)
    status_bar(d)
    txt(d, 22, 44, "设置", 30, TEXT, True)
    txt(d, 22, 86, "压低与诊断", 14, DIM)

    # duck card
    cy = 126
    rr(d, (22, cy, 390, cy + 214), 20, SURFACE)
    txt(d, 40, cy + 16, "后台播放压低", 16, TEXT, True)
    txt(d, 40, cy + 40, "其他应用发声时压低正在播放的后台应用", 12, DIM)
    switch(d, 330, cy + 16)
    txt(d, 40, cy + 78, "后台音量压低至", 15, TEXT)
    rr(d, (326, cy + 70, 370, cy + 96), 10, "#E8F1FF")
    txt(d, 348, cy + 76, "50%", 14, ACCENT, True, "ma")
    d.rounded_rectangle([px(40), px(cy + 112), px(370), px(cy + 116)], radius=px(2), fill=STROKE)
    d.rounded_rectangle([px(40), px(cy + 112), px(40 + 180), px(cy + 116)], radius=px(2), fill=ACCENT)
    d.ellipse([px(40 + 180 - 8), px(cy + 106), px(40 + 180 + 8), px(cy + 122)], fill=ACCENT)
    txt(d, 40, cy + 136, "只有 1 个应用在播放，不压低", 12, DIM)
    labels = ["20%", "50%", "80%"]
    for i, label in enumerate(labels):
        left = 40 + i * 112
        picked = i == 1
        rr(d, (left, cy + 160, left + 102, cy + 190), 12,
           ACCENT if picked else SURFACE2)
        txt(d, left + 51, cy + 166, label, 13, SURFACE if picked else TEXT, True, "ma")

    # links
    ly = cy + 230
    rr(d, (22, ly, 390, ly + 190), 20, SURFACE)
    links = [("运行诊断", "播放列表、压低状态与错误"),
             ("使用说明", "规则与安装步骤"),
             ("检查 LSPosed 作用域", "确认模块只在系统框架生效")]
    y = ly + 8
    for title, sub in links:
        txt(d, 40, y + 10, title, 15, TEXT, True)
        txt(d, 40, y + 32, sub, 12, DIM)
        d.line([(px(358), px(y + 30)), (px(364), px(y + 36)), (px(358), px(y + 42))],
               fill=FAINT, width=px(2), joint="curve")
        y += 60

    # about
    ay = ly + 204
    rr(d, (22, ay, 390, ay + 250), 20, SURFACE)
    info = [("应用版本", "2.3.2"), ("模块 API", "libxposed 102"),
            ("设备机型", "小米 17 Pro"), ("Android 版本", "17"),
            ("模块状态", "已生效")]
    y = ay + 8
    for label, value in info:
        txt(d, 40, y + 6, label, 16, TEXT, True)
        txt(d, 40, y + 28, value, 14, DIM)
        y += 47

    nav(d, 1)
    return img


home().save("docs/preview/home.png")
settings().save("docs/preview/settings.png")
print("saved", W, H)

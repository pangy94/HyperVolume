"""Two-page preview: 主页 (controls) and 关于 (app/device info) with compact capsule nav."""

from PIL import Image, ImageDraw
import render as R

W, H = R.W, 915 * R.S


def nav2(d, active):
    x, y, w, h = 114, 915 - 10 - 56, 184, 56
    R.rr(d, (x, y, x + w, y + h), 28, "#FFFFFF", R.STROKE, 1)
    for i, (label, kind) in enumerate((("主页", "home"), ("关于", "info"))):
        cx = x + w * (i + 0.5) / 2
        color = R.ACCENT if i == active else R.DIM
        if i == active:
            R.rr(d, (cx - 40, y + 6, cx + 40, y + h - 6), 22, "#E8F1FF")
        iy = y + 13
        if kind == "home":
            d.polygon([(R.px(cx - 8), R.px(iy + 8)), (R.px(cx), R.px(iy)),
                       (R.px(cx + 8), R.px(iy + 8)), (R.px(cx + 8), R.px(iy + 17)),
                       (R.px(cx + 4), R.px(iy + 17)), (R.px(cx + 4), R.px(iy + 12)),
                       (R.px(cx - 4), R.px(iy + 12)), (R.px(cx - 4), R.px(iy + 17)),
                       (R.px(cx - 8), R.px(iy + 17))], fill=color)
        else:
            d.ellipse([R.px(cx - 8), R.px(iy + 1), R.px(cx + 8), R.px(iy + 17)],
                      outline=color, width=R.px(2))
            d.ellipse([R.px(cx - 1), R.px(iy + 5), R.px(cx + 1), R.px(iy + 7)], fill=color)
            d.line([(R.px(cx), R.px(iy + 8)), (R.px(cx), R.px(iy + 13))],
                   fill=color, width=R.px(2))
        R.txt(d, cx, y + 32, label, 10, color, True, "ma")


def home():
    img = Image.new("RGB", (W, H), R.BG)
    d = ImageDraw.Draw(img)
    R.status_bar(d)
    R.txt(d, 22, 44, "主页", 30, R.TEXT, True)
    R.txt(d, 22, 86, "多音量自适应", 14, R.DIM)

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

    by = cy + 230
    R.rr(d, (22, by, 202, by + 46), 14, R.ACCENT)
    R.txt(d, 112, by + 13, "立即套用一次", 14, R.SURFACE, True, "ma")
    R.rr(d, (210, by, 390, by + 46), 14, R.SURFACE2)
    R.txt(d, 300, by + 13, "运行诊断", 14, R.TEXT, True, "ma")
    nav2(d, 0)
    return img


def about():
    img = Image.new("RGB", (W, H), R.BG)
    d = ImageDraw.Draw(img)
    R.status_bar(d)
    R.txt(d, 22, 44, "关于", 30, R.TEXT, True)
    R.txt(d, 22, 86, "版本与设备信息", 14, R.DIM)

    ly = 126
    R.rr(d, (22, ly, 390, ly + 140), 20, R.SURFACE)
    for i, (title, sub) in enumerate([("使用说明", "规则与安装步骤"),
                                     ("检查 LSPosed 作用域", "确认模块只在系统框架生效")]):
        y = ly + 8 + i * 64
        R.txt(d, 40, y + 10, title, 15, R.TEXT, True)
        R.txt(d, 40, y + 32, sub, 12, R.DIM)
        d.line([(R.px(358), R.px(y + 30)), (R.px(364), R.px(y + 36)),
                (R.px(358), R.px(y + 42))], fill=R.FAINT, width=R.px(2), joint="curve")

    ay = ly + 154
    R.rr(d, (22, ay, 390, ay + 270), 20, R.SURFACE)
    for i, (label, value) in enumerate([("应用版本", "2.4.1"), ("模块 API", "libxposed 102"),
                                       ("设备机型", "小米 17 Pro"), ("Android 版本", "17"),
                                       ("模块状态", "已生效")]):
        y = ay + 8 + i * 50
        R.txt(d, 40, y + 6, label, 16, R.TEXT, True)
        R.txt(d, 40, y + 28, value, 14, R.DIM)
    R.txt(d, 22, ay + 285, "v2.4.1 · 只调整播放器增益，不改系统音量档位", 11, R.FAINT)
    nav2(d, 1)
    return img


home().save("docs/preview/page_top.png")
about().save("docs/preview/page_about.png")
print("saved")

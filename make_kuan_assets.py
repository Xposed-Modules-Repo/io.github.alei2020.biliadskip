# -*- coding: utf-8 -*-
from PIL import Image, ImageDraw, ImageFont
import os

ROOT = r"F:\DeepSeek\gongzuoqu\bili_unlock_repo"
OUT = os.path.join(ROOT, "酷安素材-v2.4")
os.makedirs(OUT, exist_ok=True)

W, H = 1080, 540
# 渐变背景（深蓝紫 -> 粉紫）
img = Image.new("RGB", (W, H))
top = (28, 26, 66)
bottom = (120, 38, 110)
for y in range(H):
    t = y / (H - 1)
    r = int(top[0] + (bottom[0] - top[0]) * t)
    g = int(top[1] + (bottom[1] - top[1]) * t)
    b = int(top[2] + (bottom[2] - top[2]) * t)
    ImageDraw.Draw(img).line([(0, y), (W, y)], fill=(r, g, b))

d = ImageDraw.Draw(img)

# 装饰圆
for (cx, cy, rad, col) in [(930, 80, 190, (255, 255, 255, 18)), (1010, 480, 150, (255, 255, 255, 14))]:
    layer = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    ld = ImageDraw.Draw(layer)
    ld.ellipse([cx - rad, cy - rad, cx + rad, cy + rad], fill=col)
    img.paste(Image.alpha_composite(img.convert("RGBA"), layer).convert("RGB"))

# 图标
icon_path = os.path.join(ROOT, "icon-512.png")
if os.path.exists(icon_path):
    ic = Image.open(icon_path).convert("RGBA").resize((200, 200), Image.LANCZOS)
    img.paste(ic, (70, 170), ic)

# 字体
font_big = ImageFont.truetype(r"C:\Windows\Fonts\msyhbd.ttc", 96)
font_sub = ImageFont.truetype(r"C:\Windows\Fonts\msyh.ttc", 38)
font_small = ImageFont.truetype(r"C:\Windows\Fonts\msyh.ttc", 30)

d = ImageDraw.Draw(img)
# 标题
d.text((320, 135), "跳广告拿奖励", font=font_big, fill=(255, 255, 255))
# 副标题
d.text((326, 280), "B站 + 微信小程序", font=font_sub, fill=(255, 215, 235))
d.text((326, 338), "跳过广告，照样拿奖励", font=font_sub, fill=(255, 255, 255))
# 底部小字
d.text((326, 420), "LSPosed 模块 · v2.4 · 开屏 / 激励视频 / 试玩", font=font_small, fill=(220, 210, 240))

img.save(os.path.join(OUT, "banner-1080x540.png"))
img.save(os.path.join(ROOT, "banner-1080x540.png"))
print("banner saved")

# 信息卡 1080x1350
W2, H2 = 1080, 1350
card = Image.new("RGB", (W2, H2), (245, 245, 250))
d2 = ImageDraw.Draw(card)
f_title = ImageFont.truetype(r"C:\Windows\Fonts\msyhbd.ttc", 82)
f_h = ImageFont.truetype(r"C:\Windows\Fonts\msyhbd.ttc", 50)
f_b = ImageFont.truetype(r"C:\Windows\Fonts\msyh.ttc", 36)
f_s = ImageFont.truetype(r"C:\Windows\Fonts\msyh.ttc", 34)

d2.text((70, 70), "跳广告拿奖励", font=f_title, fill=(30, 30, 60))
d2.text((72, 190), "B站 + 微信小程序 · 跳过广告照样拿奖励", font=f_b, fill=(90, 90, 120))

lines = [
    ("B站", "开屏跳过 · 激励视频点开即退也拿奖励 · 小游戏 / 短剧 / 小说"),
    ("微信小程序", "开屏自动跳过 · 激励视频手动关闭即发奖 · 试玩自动发奖"),
    ("设置页", "双目标状态检测 · 拦截统计 · 运行日志 · 推荐作用域"),
    ("版本", "v2.4（versionCode 47）· 更名自「B站跳广告奖励」"),
]
y = 320
for head, body in lines:
    d2.rounded_rectangle([60, y, 1020, y + 200], radius=32, fill=(255, 255, 255))
    d2.text((100, y + 28), head, font=f_h, fill=(60, 50, 110))
    # 按像素宽度换行
    yy = y + 100
    line = ""
    for ch in body:
        if d2.textlength(line + ch, font=f_b) > 880:
            d2.text((100, yy), line, font=f_b, fill=(70, 70, 90))
            yy += 52
            line = ch
        else:
            line += ch
    if line:
        d2.text((100, yy), line, font=f_b, fill=(70, 70, 90))
    y += 225

d2.text((72, 1250), "LSPosed 模块 · 需 root", font=f_s, fill=(120, 120, 140))
card.save(os.path.join(OUT, "info-1080x1350.png"))
print("info card saved")

# 复制用到的截图
for name in ("settings.jpg",):
    src = os.path.join(ROOT, "screenshots", name)
    if os.path.exists(src):
        Image.open(src).save(os.path.join(OUT, name), quality=88)
print("done")

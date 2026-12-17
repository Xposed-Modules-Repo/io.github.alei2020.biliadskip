# -*- coding: utf-8 -*-
from PIL import Image, ImageDraw, ImageFont

W, H = 1080, 2480
BG = (245, 245, 250)
CARD = (255, 255, 255)
TEXT = (30, 30, 60)
SUB = (100, 100, 125)
ACCENT = (240, 90, 140)
GREEN = (40, 160, 90)
ORANGE = (230, 120, 20)

img = Image.new("RGB", (W, H), BG)
d = ImageDraw.Draw(img)

F_TITLE = ImageFont.truetype(r"C:\Windows\Fonts\msyhbd.ttc", 72)
F_SUB = ImageFont.truetype(r"C:\Windows\Fonts\msyh.ttc", 32)
F_H = ImageFont.truetype(r"C:\Windows\Fonts\msyhbd.ttc", 40)
F_B = ImageFont.truetype(r"C:\Windows\Fonts\msyh.ttc", 32)
F_BS = ImageFont.truetype(r"C:\Windows\Fonts\msyhbd.ttc", 32)
F_S = ImageFont.truetype(r"C:\Windows\Fonts\msyh.ttc", 26)

M = 50  # margin
CW = W - 2 * M

import re

def wrap_text(text, font, maxw):
    # 中文按字拆，英文/数字/路径按词拆，避免把英文单词从中间截断
    tokens = re.findall(r"[A-Za-z0-9_./:+\-]+|\s+|.", text)
    lines = []
    line = ""
    for tok in tokens:
        if d.textlength(line + tok, font=font) > maxw and line:
            lines.append(line.rstrip())
            line = tok.lstrip()
        else:
            line += tok
    if line:
        lines.append(line.rstrip())
    return lines

# 顶部标题
d.text((M, 50), "跳广告拿奖励", font=F_TITLE, fill=TEXT)
d.text((M + 4, 150), "使用说明 · v2.4", font=F_SUB, fill=SUB)
d.text((M + 4, 195), "B站 + 微信小程序 · 跳过广告照样拿奖励", font=F_B, fill=ACCENT)

y = 265

def section(title, color, items):
    global y
    # 先算高度
    pad = 30
    inner_w = CW - pad * 2
    heights = []
    for kind, txt in items:
        if kind == "bullet":
            lines = wrap_text(txt, F_B, inner_w - 34)
            h = len(lines) * 46 + 8
        elif kind == "head":
            lines = wrap_text(txt, F_BS, inner_w)
            h = len(lines) * 46 + 6
        else:  # small
            lines = wrap_text(txt, F_S, inner_w)
            h = len(lines) * 38 + 4
        heights.append((kind, txt, lines, h))
    total_h = pad + 60 + sum(h for _, _, _, h in heights) + pad - 10
    d.rounded_rectangle([M, y, W - M, y + total_h], radius=34, fill=CARD)
    # 标题
    d.text((M + pad, y + 22), title, font=F_H, fill=color)
    yy = y + 22 + 60
    for kind, txt, lines, h in heights:
        if kind == "bullet":
            d.ellipse([M + pad, yy + 14, M + pad + 12, yy + 26], fill=color)
            ly = yy
            for ln in lines:
                d.text((M + pad + 32, ly), ln, font=F_B, fill=TEXT)
                ly += 46
            yy += h
        elif kind == "head":
            for ln in lines:
                d.text((M + pad, yy), ln, font=F_BS, fill=color)
                yy += 46
            yy += h - len(lines) * 46
        else:
            for ln in lines:
                d.text((M + pad, yy), ln, font=F_S, fill=SUB)
                yy += 38
            yy += h - len(lines) * 38
    y = y + total_h + 22

section("一、安装与启用", ACCENT, [
    ("bullet", "准备：手机已 root（Magisk / KernelSU / APatch），并安装、激活 LSPosed"),
    ("bullet", "安装 APK（包名不变，老用户直接覆盖升级）"),
    ("bullet", "打开 LSPosed → 模块 → 启用「跳广告拿奖励」"),
    ("bullet", "作用域勾选：哔哩哔哩（tv.danmaku.bili）+ 微信（com.tencent.mm）"),
    ("small", "两个应用会带「推荐应用」标记，勾上即可"),
    ("bullet", "软重启 zygote 或重启手机，模块生效"),
])

section("二、支持的功能", GREEN, [
    ("head", "B站（原有功能不变）"),
    ("bullet", "开屏广告跳过；激励视频 / 短剧 / 小说点开即退照样发奖"),
    ("bullet", "小游戏激进模式：点一下直接到账"),
    ("head", "微信小程序（v2.4 新增）"),
    ("bullet", "开屏自动跳过"),
    ("bullet", "激励视频：点开 → 手动关闭 → 奖励到账（不用看完）"),
    ("bullet", "试玩：自动发奖；微信小程序广告通用（8.0.81 实测）"),
])

section("三、设置页怎么用", ORANGE, [
    ("bullet", "状态卡：显示「已生效 · B站」或「已生效 · 微信小程序」，打开对应应用后会更新"),
    ("bullet", "激进模式（只作用于 B站）：全自动发奖，可能触发风控；微信为保守模式"),
    ("bullet", "发奖延迟（B站）：建议 1500~2500ms，太长/太短都可能被限流"),
    ("bullet", "拦截统计 / 运行日志：B站 + 微信两段合并显示"),
    ("bullet", "首次保存需授予「所有文件访问权限」，用于写配置文件到 media 目录"),
])

section("四、常见问题", SUB, [
    ("bullet", "显示「模块未运行」→ 先打开一次 B站 或 微信小程序；仍不行就软重启"),
    ("bullet", "升级模块后没反应 → 必须软重启 / 重启手机一次"),
    ("bullet", "微信视频广告不会自动关 → 设计如此：手动关闭后发奖（保守模式）"),
    ("small", "B站日志：/data/data/tv.danmaku.bili/files/bili_unlockad.log"),
    ("small", "微信日志：/sdcard/Android/media/com.tencent.mm/bili_unlockad_wx.log"),
])

# 底部
d.text((M, H - 70), "跳广告拿奖励 · 作者 玩了个机儿 · 仅供学习交流，使用风险自行承担", font=F_S, fill=SUB)

OUT = r"F:\DeepSeek\gongzuoqu\酷安发布-v2.4\使用说明-1080x2480.png"
img.save(OUT)
print("saved", OUT, "bottom y =", y)

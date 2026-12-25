from PIL import Image, ImageDraw, ImageFont, ImageFilter
import math, random

W, H = 1600, 560
img = Image.new("RGB", (W, H), (10, 11, 18))
d = ImageDraw.Draw(img)

# ---- background gradient (deep indigo -> near black) ----
for y in range(H):
    t = y / H
    r = int(14 + 26 * (1 - t))
    g = int(15 + 20 * (1 - t))
    b = int(30 + 62 * (1 - t))
    d.line([(0, y), (W, y)], fill=(r, g, b))

# ---- glowing orbs ----
def orb(cx, cy, rad, color, alpha=90):
    layer = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    ld = ImageDraw.Draw(layer)
    for i in range(10):
        rr = rad * (1 - i / 12)
        a = int(alpha * (i / 10) ** 2)
        ld.ellipse([cx - rr, cy - rr, cx + rr, cy + rr], fill=color + (a,))
    layer = layer.filter(ImageFilter.GaussianBlur(60))
    img.paste(Image.alpha_composite(img.convert("RGBA"), layer).convert("RGB"), (0, 0))

orb(1230, 140, 330, (120, 90, 255), 110)
orb(240, 470, 300, (0, 170, 200), 80)
orb(820, 300, 260, (255, 90, 160), 45)

# ---- film strip / video frame motif on the right ----
fx, fy, fw, fh = 1010, 150, 470, 264
d.rounded_rectangle([fx, fy, fx + fw, fy + fh], radius=22, fill=(20, 22, 38), outline=(90, 96, 150), width=2)
# inner "screen"
d.rounded_rectangle([fx + 14, fy + 14, fx + fw - 14, fy + fh - 14], radius=14, fill=(30, 34, 60))
# play triangle
cx, cy = fx + fw // 2, fy + fh // 2
tri = [(cx - 26, cy - 34), (cx - 26, cy + 34), (cx + 38, cy)]
d.polygon(tri, fill=(255, 255, 255))
# progress bar
d.rounded_rectangle([fx + 40, fy + fh - 52, fx + fw - 40, fy + fh - 46], radius=3, fill=(70, 76, 110))
d.rounded_rectangle([fx + 40, fy + fh - 52, fx + 220, fy + fh - 46], radius=3, fill=(120, 130, 255))
# waveform under the screen
random.seed(7)
for i in range(46):
    bx = fx + 26 + i * 9.4
    bh = 6 + abs(math.sin(i * 0.55)) * 26 + random.random() * 6
    d.rounded_rectangle([bx, fy + fh + 20, bx + 4, fy + fh + 20 + bh], radius=2, fill=(80, 90, 160))

# ---- left: title ----
def font(path, size):
    return ImageFont.truetype(path, size)

f_big = font("C:/Windows/Fonts/segoeuib.ttf", 132)
f_sub = font("C:/Windows/Fonts/msyhbd.ttc", 34)
f_tag = font("C:/Windows/Fonts/msyh.ttc", 25)

# "SALT PV" with a soft accent bar
d.rounded_rectangle([96, 150, 106, 300], radius=5, fill=(130, 110, 255))
d.text((132, 138), "SALT PV", font=f_big, fill=(245, 246, 255))
d.text((136, 300), "让每首歌，都有自己的画面", font=f_sub, fill=(178, 184, 230))

# small pill tags
tags = ["哔哩哔哩", "网易云音乐", "YouTube", "本地视频"]
tx = 136
for tag in tags:
    tw = d.textlength(tag, font=f_tag)
    d.rounded_rectangle([tx, 372, tx + tw + 34, 420], radius=24, fill=(38, 42, 72), outline=(92, 98, 160), width=1)
    d.text((tx + 17, 382), tag, font=f_tag, fill=(200, 206, 245))
    tx += tw + 48

# bottom hint
f_small = font("C:/Windows/Fonts/consola.ttf", 22)
d.text((136, 474), "Salt Player for Windows  ·  Workshop Mod  ·  GPL-3.0", font=f_small, fill=(120, 126, 170))

img.save("docs/images/banner.png", optimize=True)
print("banner saved", img.size)

# ---------------- social preview / card ----------------
W2, H2 = 1280, 640
c = Image.new("RGB", (W2, H2), (11, 12, 20))
cd = ImageDraw.Draw(c)
for y in range(H2):
    t = y / H2
    cd.line([(0, y), (W2, y)], fill=(int(16 + 22 * (1 - t)), int(17 + 18 * (1 - t)), int(32 + 50 * (1 - t))))
# glow
gl = Image.new("RGBA", (W2, H2), (0, 0, 0, 0))
gd = ImageDraw.Draw(gl)
for i in range(10):
    rr = 380 * (1 - i / 12)
    gd.ellipse([960 - rr, 180 - rr, 960 + rr, 180 + rr], fill=(120, 90, 255, int(100 * (i / 10) ** 2)))
gl = gl.filter(ImageFilter.GaussianBlur(70))
c = Image.alpha_composite(c.convert("RGBA"), gl).convert("RGB")
cd = ImageDraw.Draw(c)

f_big2 = font("C:/Windows/Fonts/segoeuib.ttf", 110)
f_sub2 = font("C:/Windows/Fonts/msyhbd.ttc", 32)
cd.rounded_rectangle([80, 150, 89, 272], radius=4, fill=(130, 110, 255))
cd.text((112, 140), "SALT PV", font=f_big2, fill=(245, 246, 255))
cd.text((116, 278), "在 Salt Player 的歌曲详情页播放 PV", font=f_sub2, fill=(180, 186, 232))

# video frame on the right
fx, fy, fw, fh = 760, 150, 440, 250
cd.rounded_rectangle([fx, fy, fx + fw, fy + fh], radius=20, fill=(22, 24, 40), outline=(95, 100, 160), width=2)
cd.rounded_rectangle([fx + 13, fy + 13, fx + fw - 13, fy + fh - 13], radius=12, fill=(32, 36, 62))
cx, cy = fx + fw // 2, fy + fh // 2
cd.polygon([(cx - 24, cy - 32), (cx - 24, cy + 32), (cx + 36, cy)], fill=(255, 255, 255))
cd.rounded_rectangle([fx + 40, fy + fh - 48, fx + fw - 40, fy + fh - 42], radius=3, fill=(70, 76, 110))
cd.rounded_rectangle([fx + 40, fy + fh - 48, fx + 210, fy + fh - 42], radius=3, fill=(125, 135, 255))

f_tag2 = font("C:/Windows/Fonts/msyh.ttc", 24)
tx = 116
for tag in ["哔哩哔哩", "网易云音乐", "YouTube", "本地视频"]:
    tw = cd.textlength(tag, font=f_tag2)
    cd.rounded_rectangle([tx, 360, tx + tw + 30, 406], radius=22, fill=(40, 44, 74), outline=(95, 100, 165), width=1)
    cd.text((tx + 15, 369), tag, font=f_tag2, fill=(205, 210, 248))
    tx += tw + 44

f_small2 = font("C:/Windows/Fonts/consola.ttf", 21)
cd.text((116, 560), "Salt Player for Windows  ·  Workshop Mod  ·  GPL-3.0", font=f_small2, fill=(125, 130, 175))
c.save("docs/images/social-preview.png", optimize=True)
print("social saved", c.size)

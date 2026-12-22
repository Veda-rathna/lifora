"""Widget picker pictures and the README's widget picture, from HomeWidgetShots (see docs/BUILD.md). Run in the project folder; needs Pillow."""
from PIL import Image, ImageDraw

SHOTS = 'app/build/outputs/roborazzi/home-widgets/preview/'
CORNER = 73  # 28dp at 420dpi, the corner Android 12+ gives widgets


def shot(name):
    """One widget with its corners cut clear (the test window behind it is not)."""
    im = Image.open(f'{SHOTS}{name}.png').convert('RGBA')
    mask = Image.new('L', (im.width * 4, im.height * 4))
    ImageDraw.Draw(mask).rounded_rectangle((0, 0, mask.width - 1, mask.height - 1), min(CORNER * 4, mask.height // 2), fill=255)
    im.putalpha(mask.resize(im.size, Image.LANCZOS))
    return im


for n in 'overview today board quick shortcuts day agenda days planner month habits heat goals focusbar focus money spending budgets bills owed networth renewals'.split():
    im = shot(n)
    im.resize((im.width * 3 // 4, im.height * 3 // 4), Image.LANCZOS).save(f'app/src/main/res/drawable-nodpi/w_preview_{n}.webp', quality=88, method=6)

COLUMNS = [['overview', 'board', 'shortcuts', 'heat', 'money', 'today'], ['planner', 'focusbar', 'spending', 'goals', 'quick', ('day', 'focus'), 'owed'], ['days', 'networth', 'budgets', 'renewals', 'habits'], ['month', 'bills', 'agenda']]
WIDE, GAP, BETWEEN, EDGE = 1008, 42, 80, 110
placed = []
for c in COLUMNS:
    y, col = 0, []
    for row in c:
        ims = [shot(n) for n in (row if isinstance(row, tuple) else (row,))]
        for k, im in enumerate(ims):
            col.append((im, (WIDE - im.width) if k else 0, y))
        y += ims[0].height + GAP
    placed.append((col, y - GAP))
tall = max(h for _, h in placed)
size = (len(COLUMNS) * WIDE + (len(COLUMNS) - 1) * BETWEEN + 2 * EDGE, tall + 2 * EDGE)
wall = Image.new('RGB', (4, 3))
wall.putdata([(58, 72, 98), (84, 92, 120), (120, 104, 130), (70, 60, 84), (46, 54, 74), (66, 74, 98), (104, 92, 116), (60, 52, 72), (30, 34, 46), (44, 46, 62), (66, 58, 78), (38, 34, 48)])
page = wall.resize(size, Image.BICUBIC).convert('RGBA')
for k, (col, h) in enumerate(placed):
    for im, x, y in col:
        page.alpha_composite(im, (EDGE + k * (WIDE + BETWEEN) + x, EDGE + (tall - h) // 2 + y))
page.convert('RGB').resize((2400, 2400 * size[1] // size[0]), Image.LANCZOS).save('docs/screenshots/widgets.webp', quality=90, method=6)

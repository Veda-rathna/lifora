---
name: lifora-design
description: Use before adding or changing anything a person sees in Lifora (a page, tab, form, row, card, button, chart, colour, animation) on Android, iPhone or the computer, so the new part looks and behaves like the rest and nothing that exists breaks.
---

# Designing in Lifora

Lifora's own rules come first: `docs/ARCHITECTURE.md` ("Look: liquid glass", "Large words and narrow screens", "Every page is checked", "Looks and colours").
Where one of the outside guides below says something else, Lifora's rule wins. The guides are summed up here in our own words; open the link when you need the detail.

## Adding a feature without breaking the others
1. Look for the shared part first (`shared/.../ui/components`, `ui/money/MoneyParts.kt`, `ui/settings/SettingsBits.kt`). Use it as it is. If it is almost right, give it one more parameter with a default, so every present use stays the same. Never copy it into the page.
2. Put the page in the app's own lists: `Tab`, `Place`, `MONEY_TABS` and `MONEY_VIEWS`, `PROGRESS`, `SPage`, `AddKind`. Menus, search, shortcuts and the checks read these lists, so the page appears and is tested without more work.
3. Name things for the screen reader while you write them, not afterwards.
4. Run the checks: `tools/quick-check/run.py` while working, or `tools/quick-check/run.py money` for one page (skill `lifora-quick-check`). Before the commit all tests, see CLAUDE.md. Fix the part, not the check. A new exception in a check needs a sentence that says why.
5. Changed a shared part? Then look at pictures of the other pages that use it, dark and light, usual and large words (see the `lifora-design-audit` skill).

## Which part to use
| For | Use |
| --- | --- |
| a line in a list | `ListRow`: name, one small line, one amount or control, "..." |
| two to four numbers | `StatPanel` |
| a card and its title | `LCard` with `CardTitle` or `SubTitle`; `SectionHeader` above a part of the page, `GroupTitle` above a group inside it |
| what is finished or set aside | under a `FoldHeader` ("Settled 3"), not behind a "Show" button |
| a name with a bar and a value | `NameBar` (Money), `ProgressCard` |
| how a sum splits into parts | `Donut`; in Money `DonutCard`, listed in `MoneyDonuts.kt` |
| moving through weeks, months, years | `PeriodBar` |
| buttons | `PrimaryButton` (one on a screen), `SecondaryButton`, `GhostButton`, `GlassIconButton` |
| a field, a choice, a switch | `LTextField`, `SelectField`, `Segmented`, `ToggleRow`; in Settings `SRow`, `SwitchRow`, `ActionRow` |
| nothing there yet | `EmptyState`: what goes here and the button that starts it |
| words in a grid or chart of a fixed size | `FixedWords { }` |
| a change in percent | `signedPercent`; money that goes out has `MINUS`, never a hyphen |

## Checklist
**Words** (Apple's accessibility guide, better-ui)
- Colours only from `Lc`. `ink` for what matters, `muted` for small words on a card, `quiet` for words on glass (placeholders, tabs, counts). `faint` is for lines and marks, not for words on glass.
- At least 4.5:1 against what is behind; 3:1 from 18sp, or 14sp bold. Only a button that cannot be pressed now may be fainter. Never fade a whole row: use `ListRow(quiet = true)`.
- Nothing under 11sp. Styles from the theme, not a size of your own.
- Colour never says something alone: overdue also says "Overdue", a loss also has a minus.

**Large words and small screens** (Apple, better-accessibility, Compose accessibility)
- Works with the words at 200 % and on a screen 320dp wide. Heights are `heightIn(min = ...)`, never `height(...)`, round anything with words in it.
- Two things side by side ask `tight()` and go under each other.
- A name may take a second line. A word is never broken, an amount never cut.

**Touch and the mouse** (Apple, better-accessibility)
- 48dp to touch on a phone (`Space.tap`), also when it looks smaller. Enough room between two that they are not mixed up.
- Everything a drag or a swipe does can also be done with a button or a menu.

**Screen readers** (Compose accessibility)
- Everything that can be pressed has a role (`clickable(role = Role.Button)`) and a name; an icon beside words has `contentDescription = null`.
- A page has a title with `heading()`, and so has each card (`CardTitle`).
- A row is read as one thing: its small dots and bars do not speak for themselves.

**Shape and order** (improve-ui, better-ui)
- Corners only from `Shapes.kt`. Inside a card, less round than the card.
- Left edges line up. Space between groups is larger than inside them, and all of it comes from `Space`.
- One thing on the screen is the most important. If two shout, make one quieter. If something can go without being missed, leave it out.
- The same thing has the same name, place and look on every page.

**Movement** (improve-animations)
- A movement shows where something came from or that a tap was heard. What is seen a hundred times a day moves little or not at all.
- Use the ones in `Motion.kt`. Every page fades; the page that is already open never moves. Something can be pressed while it still moves.
- What slides, grows or bounces goes through `move(...)`, so it follows the iPhone's "Reduce Motion".
- It ends quickly, and changes place, size or see-through, not the layout of the page around it.

**Compose** (Jetpack Compose audit)
- Work that takes time is in `remember(keys)`, lists have keys, what must survive turning the phone is `rememberSaveable`.
- A part shows what it is given and tells its caller what happened; it keeps no second copy of the data.
- `modifier` is the first optional parameter and goes on the outermost thing.

## The guides
- Apple, Human Interface Guidelines: https://developer.apple.com/design/ (accessibility: https://developer.apple.com/design/human-interface-guidelines/accessibility)
- improve-ui by ibelick, better-ui and better-accessibility by jakubkrehel, improve-animations by emilkowalski: https://www.ui-skills.com/
- Android Compose accessibility: https://composables.com/skills/krutikjain-android-compose-accessibility
- Jetpack Compose audit: https://composables.com/skills/hamen-jetpack-compose-audit

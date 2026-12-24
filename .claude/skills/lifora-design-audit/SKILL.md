---
name: lifora-design-audit
description: Use when asked to audit, review or check Lifora's design, find what looks wrong or is hard to use, or before a release, on Android, iPhone or the computer.
---

# Auditing Lifora's design

Measure first, then look, then fix. The rules are in the `lifora-design` skill and in `docs/ARCHITECTURE.md`.

## 1. Measure
| Command | Checks |
| --- | --- |
| `LIFORA_CLEAN_SHOTS=1 ./gradlew :app:recordRoborazziDebug --tests '*EveryPageTest*'` | every phone page, three sizes, with pictures and contrast (3 minutes) |
| the same with `LIFORA_LOOK=glass-light` in front | another look: `<look>-<dark or light>` |
| `LIFORA_PAGE_PICTURES=1 ./gradlew :desktop:test --tests '*EveryPageTest*'` | every page of the computer app, usual window, small window, light page |

Findings: `app/build/audit/*.tsv` and `desktop/build/pages-*.txt`. Pictures: `app/build/outputs/roborazzi/audit/` and `desktop/build/shots/page-*`.
The iPhone has the phone's pages (`shared/`, `phone/`); its own parts are in `ios/`, and the workflow "iPhone app" takes its pictures.
Run the phone and the computer one after the other, with `./gradlew --stop` between them.

## 2. Look
A check cannot see these. Put the pictures of related pages beside each other and ask of each:
- What is the most important thing here, and is it the first I see?
- Does the same thing look, sit and read the same as on the page beside it (dates, minus signs, arrows, lines between rows, green and red)?
- Is there anything nobody would miss? Any empty space that looks like a mistake? Anything alone on a line?
- Do charts tell the truth: no line for days to come, a legend for every colour, a scale that starts at zero?
- Empty page, one entry, two hundred entries, a very long name, a very large amount?

## 3. Fix
- In the shared part, so that every page gets it. In a page only when the page alone is wrong.
- Keep a picture from before. Look at the pages you did not mean to change.
- Wrong or unreadable things: fix them. A change to how the app works or a new look: ask first.
- Something a check could have seen: teach it to the check, and see it fail once without your fix.

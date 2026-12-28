# Skills

| Folder | For | From |
| --- | --- | --- |
| `lifora-design`, `lifora-design-audit`, `lifora-release`, `lifora-quick-check` | Lifora's own rules | written for this project |
| `jetpack-compose-performance`, `android-permissions-security`, `play-policy-insights` | smooth movement, permissions, Play Store rules | [android/skills](https://github.com/android/skills), commit c3391a1, unchanged, Apache 2.0 |
| `kotlin-tooling-native-build-performance` | slow iPhone builds | [Kotlin/kotlin-agent-skills](https://github.com/Kotlin/kotlin-agent-skills), commit 698af2d, unchanged, Apache 2.0 |
| `information-architecture`, `navigation-patterns`, `critique-information-density`, `hicks-law`, `form-design`, `search-ux`, `onboarding-design`, `teslers-law`, `click-test-plan`, `accessibility-audit`, `critique-visual-hierarchy`, `critique-affordance`, `ux-writing`, `error-handling-ux` | where things are, how many choices, short forms, first start, testing with people, weak eyesight and screen readers, what the eye sees first, whether a button looks like one, clear words, what to say when something goes wrong | [Owl-Listener/designer-skills](https://github.com/Owl-Listener/designer-skills), commit 42241ae, unchanged, MIT |
| `ux-heuristics` | is a page easy to use, which problem matters most | [wondelai/skills](https://github.com/wondelai/skills), commit 5702729, unchanged, MIT |
| `distill` | what to remove, combine or hide | one guide of [pbakaus/impeccable](https://github.com/pbakaus/impeccable), commit 4216d6b, only a heading added, Apache 2.0 |
| `debugging-and-error-recovery`, `doubt-driven-development`, `security-and-hardening`, `code-simplification` | finding the real cause of a fault, a strict second check of risky changes, keeping data and sign-in safe, simpler code | [addyosmani/agent-skills](https://github.com/addyosmani/agent-skills), commit 702dac3, MIT; a note "In Lifora" added at the top of each, and its guide to teams of agents left out |

Where one of the general skills and Lifora's own differ, Lifora's own wins. `play-policy-insights` can work with helpers or alone: here it works alone. `doubt-driven-development` starts one reviewer, and only for risky changes (saving, syncing, erasing, sign-in, lock, update); its question about other companies' models is never asked.

The last four are written for websites. Lifora's rules come first: CLAUDE.md, `lifora-quick-check` for running tests, `lifora-release` for publishing.

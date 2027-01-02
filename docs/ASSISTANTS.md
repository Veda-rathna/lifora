# AI assistants (computer app)

Settings > AI assistants lets Claude, ChatGPT, Gemini (through Google Antigravity) and Grok (Grok Bot) use Lifora on the same computer. Code: `desktop/.../assist/` and
`ui/settings/AssistantSettings.kt`. Phones do not have it: `SPage.ASSISTANTS` is for computers only.

## How it works
1. **Connect** makes a random key and writes it, with the path of the installed program, where the assistant looks (`AssistApps`). Nothing else in those files changes; the text of before is kept beside them. Lifora keeps only the key's fingerprint.
   - Claude: the entry `lifora` in `claude_desktop_config.json`. Claude from the Windows Store reads the one in `%LOCALAPPDATA%\Packages\Claude_...\LocalCache\Roaming\Claude`, not the one its own "Edit Config" button opens. Claude reads the file only at its start and may write it at its end, so Lifora asks, closes Claude, writes, and opens it again (`ClaudeApp`). Not a `.mcpb` file: the Store version of Claude does not tell Windows that it opens those.
   - ChatGPT: the part `[mcp_servers.lifora]` of `~/.codex/config.toml`. Antigravity: `lifora` in `~/.gemini/config/mcp_config.json`. The person closes and opens these themselves.
   - Grok Bot has no file for this. The person adds a custom connector there and copies the command and its one argument from Lifora.
   As soon as the assistant starts its side, the bridge says hello and the page shows "Connected" (`Link.met`).
2. The assistant starts `Lifora --assistant=<key>` (`Bridge`). That opens no window and reads no data. It speaks the Model Context Protocol over its input and output, in the older way (with `initialize`) and in the one of 2026-07-28 (`server/discover`).
3. For every action it connects to the running Lifora on 127.0.0.1 (`Door`). The file `assistant.door` in the data folder has the port and a word, and is there only while assistants are on and one is connected. The bridge sends the key only to a program that says the word.
4. `Assistants` checks the call and does it on the main thread through `AppController.update`, like every edit.

There is no server of ours in it. What an assistant reads goes to the company that makes it.

## Rules
- Off at first. Tasks and habits are allowed once it is on; deleting, writing rough costs and reading renewals with costs are three more switches, all off at first (`Allowed`, `Need`).
- An assistant can do what is in `AssistTools.ALL` and nothing else. Only `delete_items` deletes, see below. Files, policy and document numbers, settings, the lock, backups and the Google account are never in an answer.
- Tools look things up in `Call.seen` (without hidden things), so a hidden task has the same answer as one that never was. They look at `LifeOnly.without`, so money that was in Lifora before does not exist for them either.
- The rough cost on the bucket list, the only amount in Lifora, is never said without "Read renewals and costs" nor written without "Write rough costs". All else on the bucket list and in top lists belongs to "Tasks and habits".
- `save_top_list` takes nothing out of a list: what was not named stays behind the rest. There is no tool that deletes from the bucket list or a top list.
- While Lifora is locked every call gets "Lifora is locked" and nothing more.
- A call is done whole or not at all: every value is checked first (`AssistError`).
- More than 10 changes in a minute, of all assistants together, wait for the person. Yes counts for ten minutes, no for one.
- Every look and change is in `assistants.json` in the data folder, for 30 days. A change keeps what was before and after; Undo puts back each field that is still as the assistant left it, and keeps the rest. What a tool took out of a list comes back too (`Part.after` is null): `set_day_types` takes a day's own untouched tasks away.
- Signing out removes the connections and the list; "Erase all data" clears the list.

## Deleting
`delete_items` takes tasks, habits, goals and plans (a plan with its tasks), nothing else: no renewals or things owned. It cannot delete by accident:
- Each item is named by its kind, its id **and** its exact name. One that does not fit, and nothing is deleted.
- Three in an hour (`FEW`), of all assistants together, go without a question. More wait for the person, who sees the names. The yes is for exactly those things and for one time; it lasts ten minutes when the assistant was too early. "Allow" for many changes is no yes to a delete, and after a no nothing may be deleted for a minute, and none of those things without a question for an hour. No tool can answer the question.
- What is deleted goes into the **bin** (`State.bin`, `domain/Bin.kt`) whole: a habit with its ticks, a task with its history and files, where it stood, and what was linked to it. It stays until the person puts it back or presses "Delete for good". There is no tool for either.
- The bin is part of the data, so it is on every device: a computer shows it on the page AI assistants, a phone under Backup and export (`BinCards`).
- A hidden task of a deleted plan stays, without its plan. The assistant is not told.

**Undo and Rewind.** Undo in "What they did" puts back one delete. A delete of more than three has **Rewind** instead: back to just before it, with everything assistants did after it, newest first. What the person changed since stays.

**Two devices.** A delete here and a change of the same thing on another device:
- The other device comes second (ticked offline, synced later): the delete stands, and the change goes into the copy in the bin (`StateMerge.binned`), so a habit comes back with those ticks.
- The other device was first: its change wins and the thing is there again with its links, as with every delete in Lifora, and leaves the bin (`Bin.settle`).
- "Delete for good" on one device wins over what the other one left in the bin.
- An older Lifora keeps the bin in the data but does not show it. What was changed there offline and comes after the delete is lost, as it is with a normal delete.

**Day types.** While a repeating task is in the bin, a date can get or lose a type that leaves it out. `BinLink` keeps which dates had left it out, and `DayTypes.back` puts that right when it returns. A day's own task that is in the bin is not made anew.

What changes every task for a reason of its own (another main currency) has to change those in the bin too: `Bin.along`.

## Adding a tool
Put it in `AssistTools.ALL` with its `Need`. Read from `seen`, change `all`, end with an `Outcome` that says what was done in the person's words. `AssistTest` goes through the list: hidden things and money must not show.

## Tests
`AssistTest` (rules, undo, both ways of the protocol, the settings files) and `.github/desktop/assistant.mjs`, which connects to the installed program on Windows, Linux and both Macs. By hand on Linux:
`./gradlew :desktop:createDistributable && xvfb-run -a node .github/desktop/assistant.mjs $PWD/desktop/build/compose/binaries/main/app/Lifora/bin/Lifora`

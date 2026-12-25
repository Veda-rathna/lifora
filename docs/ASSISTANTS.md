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
- Off at first. Tasks and habits are allowed once it is on; adding money and reading money are two more switches, both off at first (`Allowed`, `Need`).
- An assistant can do what is in `AssistTools.ALL` and nothing else. Nothing there deletes. Files, policy and document numbers, settings, the lock, backups and the Google account are never in an answer.
- Tools look things up in `Call.seen` (without hidden things), so a hidden task has the same answer as one that never was. Lists of money leave its cost out; balances stay right.
- While Lifora is locked every call gets "Lifora is locked" and nothing more.
- A call is done whole or not at all: every value is checked first (`AssistError`).
- More than 10 changes in a minute, of all assistants together, wait for the person. Yes counts for ten minutes, no for one.
- Every look and change is in `assistants.json` in the data folder, for 30 days. A change keeps what was before and after; Undo puts back each field that is still as the assistant left it, and keeps the rest.
- Signing out removes the connections and the list; "Erase all data" clears the list.

## Adding a tool
Put it in `AssistTools.ALL` with its `Need`. Read from `seen`, change `all`, end with an `Outcome` that says what was done in the person's words. `AssistTest` goes through the list: hidden things and money must not show.

## Tests
`AssistTest` (rules, undo, both ways of the protocol, the settings files) and `.github/desktop/assistant.mjs`, which connects to the installed program on Windows, Linux and both Macs. By hand on Linux:
`./gradlew :desktop:createDistributable && xvfb-run -a node .github/desktop/assistant.mjs $PWD/desktop/build/compose/binaries/main/app/Lifora/bin/Lifora`

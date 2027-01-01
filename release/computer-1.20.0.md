**Lifora and Social Link work together: your people, their birthdays, tasks and money owed in both apps, with no server between them.**

An older version. **[Newest version and all versions by device](https://github.com/Veda-rathna/lifora/releases/latest)**

<details>
<summary><b>What changed</b></summary>
<br>

![Home with birthdays from Social Link, and the page where the two apps are connected](https://raw.githubusercontent.com/Veda-rathna/lifora/main/docs/screenshots/new-in-3.22.webp)

### Every new thing in full

- **Connecting** asks for a yes in both apps. Google then asks once more, for the two shared files only. Until you connect, the only new things are a row in Settings and one question at the first start
- **The folder** is called "Social Link and Lifora", and you can see it in your Google Drive. Each app writes only its own file in it
- **Only Social Link reminds you** of birthdays, reminders and events that come from it. Lifora shows them, so nothing rings twice
- **Money owed** is changed only in Lifora. Social Link shows it
- **Ticks go both ways**: tick a shared task in Social Link or one of its reminders in Lifora, and the other app follows
- **The same person** is never joined by itself. Lifora offers equal names, and you say yes
- **Disconnect** at any time in Settings > Social Link. Lifora then empties its file

### Good to know

- Tested with automatic tests, not yet on a real phone, Windows PC or Mac
- What an assistant reads goes to the company that makes it, through your own account there. Lifora has no server in between
- AI assistants work while Lifora is running on this computer. Connecting has not been tried with the real Claude, ChatGPT, Antigravity or Grok Bot yet
- **Windows**: run the new setup over the old version. Your data stays. Windows warns about the setup because it is not signed. Press More info, then Run anyway
- **Mac**: the app is not signed with an Apple account. Press Done at the warning, then System Settings > Privacy & Security > Open Anyway
- On Linux the timer's window can also appear in the task bar
- Budgets, savings, money owed, trading, renewals and voice use only your main currency
- You need [Social Link](https://github.com/Veda-rathna/social-link/releases/latest) 0.14.0 or newer, and the same Google account in both apps
- The two real apps have not been tried together yet. The way through Google Drive was tested with two small test apps and real files, the rest with a stand-in for Social Link. Please tell us if something looks wrong
- Update all your devices before you connect. An older version does not show this, and erasing everything there ends the connection
- Coming from 1.19.0: press Update in Lifora. If that does not work, download the file from this page

</details>

<details>
<summary><b>Files and technical details</b></summary>
<br>

| File | Use it to |
| :-- | :-- |
| `Lifora-1.20.0-Windows.exe` | Install on Windows 10 or 11 |
| `Lifora-1.20.0-Windows.msi` | For people who install programs on many computers. Use this or the .exe, not both |
| `Lifora-1.20.0-Mac-Apple-chip.dmg` | Install on a Mac with an M1 chip or newer |
| `Lifora-1.20.0-Mac-Intel.dmg` | Install on a Mac with an Intel processor |
| `Lifora-1.20.0-Linux.deb` | Install on Ubuntu 22.04, Mint 21 or newer |
| `Lifora-1.20.0-Linux.rpm` | Install on Fedora |
| `Lifora-3.22.0.apk` | Install on an Android phone or tablet |
| `Lifora-3.22.0.aab` | Upload to the Google Play Console |

| | |
| :-- | :-- |
| Computer app | 1.20.0, 64-bit, nothing else to install |
| Java inside | Amazon Corretto 21 |
| Mac | macOS 12 or newer |
| Android package | `com.lifora.app`, 3.22.0 (code 44) |

</details>

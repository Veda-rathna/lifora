# Texts for the release with deleting by AI assistants

The published Lifora cannot delete for an assistant yet, so none of this is online. Put it in with the first release that has it (`docs/ASSISTANTS.md`, "Deleting"), then delete this file and its line in `HANDOVER.md`.

## Before the release: `privacy.html` on the branch `gh-pages`
Start from the newest `gh-pages`, and change the date of the page. In "AI assistants":

Replace the item **What it can change** with:
```html
<li><strong>What it can change:</strong> it can add, edit and tick off tasks, habits, goals and your bucket list, and add or edit your top lists. It can add money entries and rough costs on your bucket list only if you switch that on.</li>
<li><strong>What it can delete:</strong> nothing, unless you switch on Delete. Then it can delete tasks, habits, goals and plans, never money, renewals, things you own or files by themselves. Lifora asks you before more than three are deleted within an hour. What an assistant deleted stays in your Lifora data, also in your Google Drive if you connected it, until you put it back or choose Delete for good.</li>
```
Replace the item **Your control** with:
```html
<li><strong>Your control:</strong> Lifora keeps a list on your computer, for 30 days, of what assistants read and changed. You can undo each change, go back to just before a large delete, remove one assistant, or stop all of them with one switch.</li>
```
In "How long data is kept, and how to delete it", add to the list:
```html
<li><strong>Delete for good what an assistant deleted:</strong> in Lifora on a computer, open Settings, AI assistants; on a phone, Settings, Backup and export. Choose Delete for good under Deleted by assistants.</li>
```

## With the release: `README.md`, "Work with your AI assistant"
Replace the lines "You decide what it may use", "It can never delete" and "A list of what it did" with:
```markdown
- **You decide what it may use.** Tasks, habits, goals, your bucket list and top lists come first; adding money entries, reading money and deleting are three more switches
- **It cannot delete by accident.** Deleting is off at first. When it is on, Lifora asks you before more than three things go, and you can put back everything an assistant deleted
- **It never sees** hidden items, files and document numbers. While Lifora is locked it sees nothing
- **A list of what it did** in the last 30 days, with Undo, and Rewind to just before a large delete
```
The picture above it (`docs/screenshots/ai-assistants-readme.webp`, made with `tools/readme-images`) still says "They can never delete anything": take it again.

`index.html` says nothing about deleting and can stay as it is.

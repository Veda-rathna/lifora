# CodeGraph

Looks code up by name, so that Claude reads one function instead of a whole file. For work on the code only; the app does not use it.

```
tools/codegraph/run.sh query repeat                     names that contain "repeat", with file and line
tools/codegraph/run.sh node RepeatForm                  the code of one function, who calls it and what it calls
tools/codegraph/run.sh node -f path/File.kt --symbols-only   what is in a file, and which files use it
tools/codegraph/run.sh callers AmountField --limit 200  the places that call it (20 without --limit)
tools/codegraph/run.sh impact AmountField               what a change to it can reach
```

Measured on this code (version 1.6.7, 60 functions picked at random):

- `node` gives about 2,500 characters where the whole file has about 13,000. `callers` gives about 600.
- `callers` found 182 of the 201 files that a text search found. It misses some calls, and it does not list places that only name a type. **Before renaming, removing or changing the signature of something, check with grep.**
- `explore "a question in a sentence"` gives about 25,000 characters and often picks the wrong files. Do not use it with a sentence.

What it does on the machine: the program goes to `~/.cache/lifora-codegraph`, the index to `.codegraph/` (git ignores it). `run.sh` turns its usage statistics and update check off. It is not connected as an MCP server.

New version: change it in `package.json`, run `npm install --package-lock-only --ignore-scripts` here, and measure again.

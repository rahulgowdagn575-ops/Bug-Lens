# BugLens

AI-powered Android code error detector, mentor, and fixer built with Kotlin, Jetpack Compose, Material 3, and Gemini via Firebase AI Logic.

## Features

1. **Faulty Code Detected** — Pinpoints buggy lines first with severity badges (`Critical`, `High`, `Warning`, `Style`), faulty snippets, root-cause explanations, and targeted fix hints.
2. **Error Summary** — Shows an overall health score gauge (`0–100`), verdict badge, issue counts, and concise summary.
3. **Programmer Improvements** — Coaches you with best-practice improvements categorized by Logic, Safety, Security, Performance, and Readability, including *why it matters*.
4. **Corrected Code** — Outputs clean runnable code with syntax highlighting, an LCS **Fixed / Diff** toggle, **Copy**, **Share**, and **Open in Editor**.
5. **Read Aloud (Regional Languages)** — Translates the full explanation into your chosen regional language using Gemini AI and reads any section or the full report aloud using on-device Text-to-Speech (with speed controls and readable translated text preview).

### Supported Read-Aloud Languages

- **India:** हिन्दी (Hindi), ಕನ್ನಡ (Kannada), தமிழ் (Tamil), తెలుగు (Telugu), മലയാളം (Malayalam), मराठी (Marathi), বাংলা (Bengali), ગુજરાતી (Gujarati), ਪੰਜਾਬੀ (Punjabi), ଓଡ଼ିଆ (Odia), اردو (Urdu)
- **Global:** English, Español (Spanish), Français (French), Deutsch (German), 日本語 (Japanese), العربية (Arabic)

### Additional Capabilities

- **Code Screenshot Analysis:** Pick a screenshot of code using the zero-permission Android Photo Picker for multimodal diagnosis.
- **Buggy Code Library:** Practice on curated buggy samples in Python, Kotlin, JavaScript, Java, C++, and SQL.
- **Adaptive Dark & Light Theme:** Toggle between Obsidian Code Studio dark mode and Paper IDE light mode anytime.

## License & Copyright

© 2026 Rahul G N. All rights reserved. See the [LICENSE](LICENSE) file for details.

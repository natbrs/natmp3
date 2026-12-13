<h1><img src="src/main/resources/img/icons/natmp3.png" alt="NatMP3 icon" width="60" height="60" align="absmiddle">&nbsp;&nbsp;NatMP3</h1>

A multimedia conversion application built with Java and JavaFX that uses `yt-dlp` and `FFmpeg` to download and convert audio and video without needing command-line tools.

> **Beta Notice (`v1.0.0-beta.1`):** This project is currently in beta testing. Features and packaging may change, and you may encounter bugs or occasional interruptions.

<p align="center">
  <img src="docs/img/natmp3_window_light.png" alt="NatMP3 Light Theme" width="49%">
  <img src="docs/img/natmp3_window_dark.png" alt="NatMP3 Dark Theme" width="49%">
</p>

## Features

- **Simple Conversion:** Paste a link and convert audio or video directly.
- **Metadata & Cover Art:** Edit tags (Title, Artist, Album, etc.) and customize cover artwork.
- **Playlist Support:** Convert a single item or an entire playlist.
- **Supported Platforms:** YouTube, TikTok, Vimeo, SoundCloud, Instagram, Facebook, and Twitter.
- **Multi-language:** English, Portuguese, Spanish, French, Russian, Chinese, Japanese, and German.

## Download

Prebuilt packages for Windows, macOS, and Linux are available on the [Releases](../../releases) page:

> **Note:** The current release (`v1.0.0-beta.1`) is a pre-release intended for testing.
- **Windows:** `.msi`
- **macOS:** `.dmg`
- **Linux:** `.deb`, `.rpm`, and portable `.tar.gz` *(run `./install-shortcut.sh` inside the extracted folder to create a desktop menu shortcut)*

## Building & Running

Detailed setup instructions and build steps are available in [BUILDING.md](BUILDING.md).

Quick run from source (requires Java 17, Maven, and Git LFS):

```bash
mvn clean compile exec:java
```

## Notes & Limitations

- Some downloads/conversions may require platform authentication or cookies depending on media restrictions.
- System tray integration on Linux depends on your desktop environment supporting a tray host or extension.

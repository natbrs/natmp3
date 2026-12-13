<h1><img src="src/main/resources/img/icons/natmp3.png" alt="NatMP3 icon" width="44" height="44" style="vertical-align: middle;"> <span style="position: relative; top: 4px;">NatMP3</span></h1>

A multimedia conversion application built with Java and JavaFX that uses `yt-dlp` and `FFmpeg` to download and convert audio and video without needing command-line tools.

> **Beta Notice (`v1.0.0-beta.1`):** This project is currently in beta testing. Features and packaging may change, and you may encounter bugs or occasional interruptions.

<table>
  <tr>
    <td align="center" width="50%">
      <img src="docs/img/natmp3_window_light.png" alt="NatMP3 Light Theme" width="100%">
    </td>
    <td align="center" width="50%">
      <img src="docs/img/natmp3_window_dark.png" alt="NatMP3 Dark Theme" width="100%">
    </td>
  </tr>
</table>

## Features

- **Simple Conversion:** Paste a link and convert audio or video directly.
- **Metadata & Cover Art:** Edit tags (Title, Artist, Album, etc.) and customize cover artwork.
- **Playlist Support:** Convert a single item or an entire playlist.
- **Supported Platforms:** YouTube, TikTok, Vimeo, SoundCloud, Instagram, Facebook, and Twitter.
- **Multi-language:** English, Portuguese, Spanish, French, Russian, Chinese, Japanese, and German.

## Download

Prebuilt packages for Windows, macOS, and Linux are available on the [Releases](../../releases) page:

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
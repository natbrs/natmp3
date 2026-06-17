# NatMP3: Multimedia Converter

**NatMP3** is a simple JavaFX desktop application to download and convert audio and video from streaming platforms into various multimedia formats.

Powered by yt-dlp and FFmpeg for the heavy lifting, it packs a simple interface for easy use. Built it so users don't have to mess with lines of code and can easily clean up their music library.

## Features 
- **Simple Conversion:** Just paste a link and get your file.
- **Tag & Cover Editor:** You can edit audio metadata (Title, Artist, Album, etc.) and even customize the cover art directly in the app.
- **Playlist Compatible:** If you provide a playlist link, you will have the option to convert a single track or the entire playlist.
- **Platform Support:** It supports YouTube, TikTok, Vimeo, SoundCloud, Instagram, Facebook, and Twitter.
- **Multi-language:** It supports English, Portuguese, Spanish, French, Russian, Chinese, Japanese, and German.

## Specifications
| Tool / Dependency | Purpose |
| :--- | :--- |
| **Java 17** | Core Runtime |
| **JavaFX 17** (Controls & FXML) | User Interface |
| **yt-dlp** | Core Downloader |
| **FFmpeg** | Audio/Video Converter |
| **Kordamp Ikonli** | FontAwesome 5 Icons Pack |
| **org.json** | Data Parsing |
| **SLF4J** | Logging Facade |
| **Maven** | Build & Dependency Manager |


## Installation
Before running the app, you'll need a few tools set up on your machine. 

Here is the quick checklist:

### 1. Java JDK 17
The app runs on Java 17. 
- **How to get it:** Download it from [Oracle](https://www.oracle.com/java/technologies/downloads/).
- **Check if you have it:** Open your terminal and run `java -version` (It should say `17.x.x`).

### 2. Maven
This is what manages the project dependencies and builds the app.
- **How to get it:** Download it from [Apache Maven](https://maven.apache.org/download.cgi) or install it via package manager (like `brew install maven` on Mac or `choco install maven` on Windows).
- **Check if you have it:** Run `mvn -version` in your terminal.

### 3. yt-dlp & FFmpeg
The app needs these two executables to actually download and convert the files.
- **How to get yt-dlp:** Grab the executable for your OS from the [yt-dlp releases page](https://github.com/yt-dlp/yt-dlp/releases).
- **How to get FFmpeg:** Download the builds from the [official FFmpeg site](https://ffmpeg.org/download.html).
- **Note:** Just leave them downloaded in any folder you like (e.g., `Downloads` or `Documents`). You will link their paths directly inside the app's settings screen when you open it for the first time!

## Project Status
**Note:** Remember that this project is currently under active development. There are no pre-compiled binaries or standalone installers available yet. For now, I will only have the development environment for testing and execution.

**Warning:** The application is still in the testing phase; there is no guarantee that everything will work perfectly. You may encounter occasional bugs or interruptions.

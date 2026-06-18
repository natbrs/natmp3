# NatMP3: Multimedia Converter

A simple JavaFX desktop application that uses yt-dlp and FFmpeg to easily download and convert streaming audio and video to various formats, eliminating the need for command-line tools.

## Features 
- **Simple Conversion:** Just paste a link and get your file.
- **Tag & Cover Editor:** You can edit audio metadata (Title, Artist, Album, etc.) and even customize the cover art directly in the app.
- **Playlist Compatible:** If you provide a link to a playlist, you will have the option to convert a single track or the entire playlist.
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


## Building

To compile or develop, you will need to configure these tools in your environment:

### Dependencies:

### 1. Java JDK 17
The app runs on Java 17. 
- **Get it:** Download it from [Oracle](https://www.oracle.com/java/technologies/downloads/).
- **Verify:** Open your terminal and run `java -version` (It should say `17.x`).

### 2. Maven
Manages project dependencies and compiles the application.

- **Get it:** Download it from [Apache Maven](https://maven.apache.org/download.cgi) or install via package manager (`brew install maven` on Mac or `choco install maven` on Windows).
- **Verify:** Run `mvn -version` in your terminal.

### 3. yt-dlp & FFmpeg
The application needs these two dependencies for conversions:
- **Get yt-dlp:** Download it from [yt-dlp releases](https://github.com/yt-dlp/yt-dlp/releases).
- **Get FFmpeg:** Download the builds from [FFmpeg site](https://ffmpeg.org/download.html).

### Build and Run:

Clone the repository and run the following command:

```bash
cd natmp3
mvn clean compile exec:java
```
## Project Status
**Note:** Remember that this project is currently under active development. There are no pre-compiled binaries or standalone installers available yet. For now, I will only have the development environment for testing and execution.

**Warning:** The application is still in the testing phase; there is no guarantee that everything will work perfectly. You may encounter occasional bugs or interruptions.

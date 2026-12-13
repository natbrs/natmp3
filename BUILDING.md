# Building & Running

Guide to set up a local development and test environment for **NatMP3** across Windows, macOS, and Linux.

---

## Stack & Dependencies Overview

| Component | Role | Notes |
| :--- | :--- | :--- |
| **Java 17** (JDK) | Core runtime & compilation | Verify `java -version` reports `17.x` |
| **JavaFX 17** (Controls & FXML) | Desktop UI | Configured via Maven / JavaFX runtime |
| **Apache Maven** | Build, dependencies & execution | Verify `mvn -version` |
| **Git LFS** | Large binary asset tracking | Required to pull bundled `yt-dlp` and `FFmpeg` binaries |
| **yt-dlp** | Media downloader | Bundled per platform/arch or configured via custom binary path |
| **FFmpeg** | Audio/video converter & muxer | Bundled per platform/arch or configured via custom binary path |
| **Kordamp Ikonli / org.json / SLF4J** | Icons, JSON parsing, logging | Resolved automatically by Maven |

---

## 1. Windows Setup

### Install JDK 17, Maven, and Git LFS

Using `winget`:

```powershell
winget install Oracle.JDK.17
winget install Apache.Maven
winget install GitHub.GitLFS
```

Or using Chocolatey:

```powershell
choco install temurin17 maven git-lfs -y
```

### Verify Installation

Open a new terminal (`PowerShell` or `Command Prompt`) and check:

```powershell
java -version
mvn -version
git lfs install
```

### Run & Test

```powershell
git clone [https://github.com/natbrs/natmp3.git](https://github.com/natbrs/natmp3.git)
cd natmp3
git lfs pull
mvn clean compile exec:java
mvn test
```

> **Note:** Open a new terminal window after installing tools so updated `PATH` variables take effect.

---

## 2. macOS Setup

### Install JDK 17, Maven, and Git LFS

Using Homebrew:

```bash
brew install openjdk@17 maven git-lfs
```

> **Note:** Homebrew installs `openjdk@17` as keg-only. If `java -version` does not report Java 17, add it to your `PATH` or set `JAVA_HOME` (for example: `export PATH="$(brew --prefix openjdk@17)/bin:$PATH"`).

### Verify Installation

```bash
java -version
mvn -version
git lfs install
```

### Run & Test

```bash
git clone [https://github.com/natbrs/natmp3.git](https://github.com/natbrs/natmp3.git)
cd natmp3
git lfs pull
mvn clean compile exec:java
mvn test
```

---

## 3. Linux Setup

Install JDK 17, Maven, and Git LFS using your distribution's package manager (for example, `dnf` on Fedora or `apt` on Debian/Ubuntu):

```bash
# Fedora
sudo dnf install -y java-17-openjdk-devel maven git-lfs

# Debian / Ubuntu
sudo apt update
sudo apt install -y openjdk-17-jdk maven git-lfs
```

### Verify, Run & Test

```bash
java -version
mvn -version
git lfs install

git clone [https://github.com/natbrs/natmp3.git](https://github.com/natbrs/natmp3.git)
cd natmp3
git lfs pull
mvn clean compile exec:java
mvn test
```

---

## Troubleshooting Common Issues

- **Bundled binaries missing or invalid after cloning:**
  Make sure `git lfs install` and `git lfs pull` were run so the actual `yt-dlp` and `FFmpeg` executables are downloaded instead of Git LFS pointer files.
- **Application exits instead of minimizing to the system tray:**
  Make sure `Platform.setImplicitExit(false)` is set when hiding the window to the tray and that the window is only hidden after tray creation succeeds.
- **System tray icon does not show up on desktop environments that require a tray extension/host:**
  Ensure a compatible system tray host or extension is enabled in your desktop environment.
- **Permission denied when running bundled binaries:**
  Make sure executable permissions (`chmod +x`) are set on the binary files if running them directly.
- **Update check warning or `HTTP 404` in logs:**
  Occurs when no stable/published release or update endpoint is available yet (or while the repository is private) and does not affect local usage or testing.

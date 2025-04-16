# YouTube MP3 Converter

This project is a simple application that allows users to convert YouTube videos to MP3 audio files. It utilizes `yt-dlp` for downloading videos and `FFmpeg` for audio conversion. The application is designed following the MVC (Model-View-Controller) architecture and adheres to SOLID principles.

## Technologies Used

- **Core**: Java 17
- **Download and Conversion**: yt-dlp, FFmpeg
- **Metadata Handling**: Jaudiotagger
- **Build Tool**: Maven
- **User Interface**: CLI (Scanner) or GUI (JavaFX/Swing)

## Project Structure

```
youtube-mp3-converter
├── src
│   ├── main
│   │   ├── java
│   │   │   ├── com
│   │   │   │   └── example
│   │   │   │       ├── controller
│   │   │   │       │   └── ConverterController.java
│   │   │   │       ├── model
│   │   │   │       │   ├── AudioMetadata.java
│   │   │   │       │   └── ConversionTask.java
│   │   │   │       └── view
│   │   │   │           └── MainView.java
│   │   └── resources
│   │       └── application.properties
├── pom.xml
└── README.md
```

## Setup Instructions

1. **Clone the Repository**:
   ```bash
   git clone https://github.com/yourusername/youtube-mp3-converter.git
   cd youtube-mp3-converter
   ```

2. **Install Dependencies**:
   Make sure you have Maven installed. Run the following command to install the required dependencies:
   ```bash
   mvn install
   ```

3. **Configure Paths**:
   Update the `src/main/resources/application.properties` file with the correct paths for `yt-dlp` and `FFmpeg` executables.

4. **Run the Application**:
   You can run the application using your preferred method (CLI or GUI). For example, to run the main class:
   ```bash
   mvn exec:java -Dexec.mainClass="com.example.view.MainView"
   ```

## Usage Guidelines

- Copy the YouTube video URL you wish to convert.
- Use the application interface to paste the URL and initiate the conversion.
- The application will download the video and convert it to MP3 format, saving it to the specified output directory.

## License

This project is licensed under the MIT License - see the [LICENSE](LICENSE) file for details.
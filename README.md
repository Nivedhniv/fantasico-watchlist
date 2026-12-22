<p align="center">
  <img src="Icon/newicon.png" alt="DoWatch icon" width="180">
</p>

<h1 align="center">DoWatch</h1>

<p align="center"><strong>Your personal corner of the entertainment world.</strong></p>

DoWatch is an Android application for organising movies and TV shows. Users can discover titles, manage a watchlist, track viewing progress and record ratings and reviews through a cinematic interface.

## Features

| Feature | Description |
|---|---|
| Search and discovery | Find movies and TV shows using TMDB |
| Watchlist management | Keep all saved titles in one place |
| Viewing status | Organise titles as planned, watching or completed |
| Ratings and reviews | Rate titles and record your opinions |
| Personal notes | Attach notes to any saved title |
| Upcoming titles | Track planned releases and their dates |
| Cinematic interface | Artwork, fading backdrops and custom colours |
| Local storage | Watchlist data is saved on the device with Room |

The app also features **DoChick**, the DoWatch mascot.

<!-- ## Screenshots

![Home](screenshots/home.png)
![Search](screenshots/search.png)
![Details](screenshots/details.png)
![Account](screenshots/account.png)
-->

## Tech Stack

- **Language:** Kotlin
- **UI:** XML layouts
- **Platform:** Android SDK
- **Database:** Room
- **Data source:** TMDB API
- **IDE:** Android Studio

## Getting Started

### Install the APK

1. Download the latest APK from [GitHub Releases](https://github.com/Nivedhniv/fantasico-watchlist/releases).
2. Open the file on your Android device.
3. If prompted, allow installation from that source.
4. Install and launch DoWatch.

### Build from Source

**Prerequisites:** Android Studio and a TMDB API key.

1. Clone the repository:

   ```bash
   git clone https://github.com/Nivedhniv/fantasico-watchlist.git
   ```

2. Open the project in Android Studio.
3. Add your TMDB API credentials to the project configuration.
4. Sync Gradle, then build and run the app.

> **Note:** Never commit API keys or other secrets to the repository.

## Roadmap

- Home-screen widgets
- Notifications for upcoming titles
- Improved caching and performance
- Interface and usability refinements

## Contributing

Bug reports, suggestions and feedback are welcome. Please open an issue in the repository.

## Disclaimer

DoWatch is a tracking tool only. It does not stream, host or provide access to any movies or TV episodes.

This product uses the TMDB API but is not endorsed or certified by TMDB.

## License

Released under the [MIT License](LICENSE).

---

<p align="center">Built with Kotlin, curiosity and care. 🐥</p>

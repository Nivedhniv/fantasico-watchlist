<p align="center">
  <img src="Icon/newicon.png" alt="DoWatch icon" width="180">
</p>

<h1 align="center">DoWatch</h1>

<p align="center"><strong>Your personal corner of the entertainment world.</strong></p>

DoWatch is an Android application for organising movies and TV shows. Users can discover titles, manage a watchlist, track viewing progress and record ratings and reviews through a cinematic interface.

## Features

### Discover what to watch

Home greets you by name and puts **new releases from your watchlist** ahead of up to ten movies and TV shows trending today on TMDB.

- Save an upcoming title to track its release date. Once released, it stays in the carousel until you move it to **Plan to Watch** or remove it.
- Swipe through cards or drag across the indicator dots. The carousel advances every five seconds, pauses while you swipe and loops back to the start.
- Pull down on Home to refresh trending titles. Watchlist changes appear automatically.
- Search for movies and TV shows or revisit recent searches. Tap a search result or trending card to see its details. If you’ve already saved it, DoWatch opens your watchlist entry.

### Browse your watchlist

Each row on Home previews up to ten posters. Tap the arrow beside a section title to open the full collection in a three-column bottom sheet. Long-press a poster in either view for quick actions. Removing a title updates both views.

| Section | Order |
|---|---|
| Currently Watching | Oldest additions first |
| Upcoming | Earliest release first, unknown dates last |
| Plan to Watch | Oldest additions first |
| Completed | Newest additions first |
| Dropped | Newest additions first |

### Explore a title

- Tap a poster to see it expand into the details screen with a gradual blur. Going back returns the poster to its original position.
- Expand descriptions longer than five lines with **Read more**. Tap **Read less** to collapse them again.
- Browse cast and crew, including character names and production roles.
- Track viewing progress, rate titles and save reviews and personal notes.

### Profile and navigation

- Edit your nickname, choose a profile picture and check your watchlist dashboard in Account.
- Enjoy custom colours, poster-matched lighting, fading backdrops and **DoChick**, the DoWatch mascot.
- Switch sections with the animated bottom navigation bar. On supported Android versions, swipe back from Search, About or Help Centre/Terms to preview the previous screen.

### Local storage and caching

DoWatch saves your watchlist on your device using Room. It temporarily caches searches, trending results and title details during a session. Saved titles keep cached artwork and details across sessions. Removing a title also clears its persistent cache.

<!-- ## Screenshots

![Home](screenshots/home.png)
![Search](screenshots/search.png)
![Details](screenshots/details.png)
![Account](screenshots/account.png)
-->

## Tech Stack

- **Language:** Kotlin
- **UI:** XML layouts, Android fragments and bottom sheets
- **Platform:** Android SDK
- **Database:** Room
- **Data source:** TMDB API via Retrofit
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

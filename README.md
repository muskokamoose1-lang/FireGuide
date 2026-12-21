# FireGuide - IPTV guide for Fire TV

Live TV (USA, Canada, Movie Channels), On Demand (Movies, TV & Series) and Settings.
Built for the Fire TV Stick 4K Max remote.

## Build the APK from your phone (GitHub, free)
1. Make a free account at github.com and create a new **private** repository.
2. Put this project's files in it. The folder structure must be kept
   (app/, .github/workflows/build.yml, build.gradle.kts, settings.gradle.kts, gradle.properties).
3. Open the repository's **Actions** tab, choose **Build APK**, tap **Run workflow**.
4. After ~5-10 minutes, open **Releases > FireGuide (latest build)** and copy the
   link to `FireGuide.apk` (or download it from the run's Artifacts).
5. On the Firestick install **Downloader** (Amazon Appstore), turn on
   Settings > My Fire TV > Developer Options > Install unknown apps > Downloader,
   then open Downloader, type the APK link, and install.

## Using it
- First launch opens Settings: enter server, username, password, then "Sign in & load everything".
- Live TV: left = categories, right = time grid. OK plays. Hold OK (or press the Menu/≡ button)
  on a channel to favorite it, move it to another category, or hide it.
- Settings > TV Guide > Channel manager: rescue channels listed under "Not sorted".
- Settings > Automatic updates: playlist/guide intervals, background updates, update-now buttons.
- Settings > Playback: Built-in player or VLC.
- Settings > On Demand > OMDb key: needed for Rotten Tomatoes scores (free key at omdbapi.com).

## Notes
- Release-year shelves count back from the current year automatically.
- Oscar winners: built-in Best Picture list + Wikidata list refreshed weekly.
- Rotten Tomatoes scores come through OMDb, which often has none for TV series; IMDb score is shown instead when RT is missing.

# TV Remote

A phone remote and photo slideshow for Android TV (Android 9 or later).

The small TV app serves a page on the home network. Open it on a phone for arrows, volume, power,
app shortcuts, and to add or delete slideshow photos. Photos stay on the TV.

1. Turn on USB debugging on the TV. Install `tv-remote.apk` from Releases and open it once.
2. On the phone, open the address shown on the TV. The first two phones are remembered; others are refused.
3. Press any arrow. The TV asks once to allow debugging: tick Always allow and choose OK.

The app also has a home screen with a clock, date, app tiles and a wallpaper chosen on the phone. To use it, make
TV Remote the TV's home app.

The page uses plain http, so use it only on a home network you trust.

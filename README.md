# ቀን (Qen)

Ethiopian calendar for Android.

- Month view in the Ethiopian calendar with the Gregorian date in every cell; swipe or tap ‹ › to change month
- Public holidays, Orthodox feasts and fasting days marked on the calendar (movable feasts by the Bahire Hasab, with a step-by-step page for any year)
- Converter: Ethiopian → Gregorian and Gregorian → Ethiopian, with weekday and holidays on that date
- Holidays and fasts list for any year, with the next public holiday
- Reminders on Ethiopian dates: once, every month (e.g. the 12th), or every year; also the day before if wanted
- Events around you: public event calendars (.ics links, starting with Culture Club Addis), shown while the phone is in their area
- Shows your Google Calendar events (read-only, from the calendars synced on the phone); tap one to open it in Google Calendar
- Times shown in both clocks (08:00 · ከጠዋቱ 2:00)
- Amharic or English, Ge'ez numerals on or off, week starting Monday or Sunday
- Works offline; no account

Muslim holidays are calculated (Umm al-Qura) and can move by a day with the moon sighting.

Every push to `main` builds the APK on GitHub Actions and publishes it as the latest release:
`https://github.com/Bell-wiz/qen_app/releases/latest/download/Qen.apk`

## Google Play

The same workflow also builds `Qen-play-1.0.N.aab` for Google Play, signed with a private upload key kept in the repository's Actions secrets (`QEN_UPLOAD_KEYSTORE_BASE64`, `QEN_UPLOAD_STORE_PASSWORD`, `QEN_UPLOAD_KEY_PASSWORD`, `QEN_UPLOAD_KEY_ALIAS`). Download it from the run's artifacts and upload it in Play Console. The GitHub APK above stays signed with the old key, so sideloaded installs keep updating.

Privacy policy: `docs/privacy.html`.

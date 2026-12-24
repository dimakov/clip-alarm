# Changelog

Every published APK is kept locally in `releases/` under its index, the
`versionCode` from [`version.properties`](version.properties):
`releases/clip-alarm-002-v0.2.apk` is index 2, version 0.2. The APKs are not
in Git; each release below lists its file and SHA-256. The app shows the
installed version in Settings, as "Clip Alarm · Version 0.2 (2)".

Changes not yet in a published APK are listed under *Unreleased*.

## Unreleased

## 15 — v0.15 (2026-12-24)

`releases/clip-alarm-015-v0.15.apk`, SHA-256
`2ec65b609dede8d87cf2493a2ca1c3d72d44dcab77d7c2c676f9b5e014ef89ad`.
Minified with R8, signed with the local debug key. Checked on the Android 16
emulator: installed over release 14 with an alarm snoozed, and not opened
since, it kept both alarms booked; the snoozed one lit up the sleeping phone,
which had a PIN, and played its video, and Stop put the media volume back
from 14 to 5 and left no notification. The alarm screen left for the home
screen and opened again, three times: the video played on each time. With the
video player's process crashed in mid-ring, the backup tone rang on until
Stop. Not checked: headphones, which the emulator cannot connect, and
Android 17.

- Fix: music or white noise that another app was playing when an alarm rang was
  heard at the alarm's volume until the video began (14 seconds on the emulator),
  and again for a moment after Stop. Other apps now pause as the alarm starts,
  before the media volume is raised, and go on once it is back. With the phone in
  use, where only the heads-up shows, the media volume is left alone. Checked on
  the Android 16 emulator, locked and in use.
- Fix: an alarm that plays in the YouTube app went silent for up to 40 seconds
  when its alarm screen was left on the lock screen and the phone unlocked after
  that. The app then stopped the backup tone and opened YouTube, which Android
  allows only from a screen that shows, and refuses without a word. The tone now
  rings on, and the video moves to YouTube once the alarm screen is opened again.
  Checked on the Android 16 emulator with a PIN, both ways.
- Fix: an alarm that plays in the YouTube app, snoozed or stopped in the seconds
  in which YouTube was still loading the video, could go on: in 1 of 8 tries with
  release 14, YouTube began to play after Snooze, and played on. The app now
  pauses it again until it stays quiet. Checked on the Android 16 emulator:
  snoozed 1 to 3 seconds after YouTube opened, 19 tries, all quiet.
- Fix: an alarm that plays in the YouTube app was silent when it rang again after
  a snooze, for 40 seconds, and then the backup tone rang to the end. So was the
  next day's, if YouTube had stayed open since. YouTube still had the video open
  and paused, and opening it again does not make it play. The app now sends
  YouTube a play button when nothing plays. Checked on the Android 16 emulator
  after a snooze and after a stop, with YouTube in front, from the home screen and
  from a sleeping phone without a lock screen: the video plays 3 seconds after
  YouTube opens.
- Code review round 6 (the app works as before where nothing else is said). One
  alarm by itself is read and written as text; it used to travel to the ringing
  service and through a rotation of the editor as a list of one. Whether it plays
  in the YouTube app is a yes or no in the code. The stored alarms keep their
  form.
- What an error of YouTube's player means (for the report, for the alarm screen,
  and whether to load it again) is said in one place, `PlayerError`, not three.
  One look at where media plays gives the reason a video would not be heard, and
  a failed title lookup the message to show, where codes were translated before.
- A ring is an object of its own, `Ring`, from its start to its end. It took the
  sound out of the ringing service (593 lines, now 219) and the question "is this
  still my ring?" out of the alarm screen, which asked it in 13 places: a ring
  that is over ignores what it is told. When the backup tone sounds is one rule
  with tests of its own, `ToneRule`, in place of four timers. A test, a due alarm
  and one that rings again start the same way. For the user: the tone now gives
  way as soon as the YouTube app plays, and comes 20 seconds after it stops, not
  at the next of its looks 20 seconds apart; *Last alarm* also says when a video
  plays in the YouTube app and when the alarm screen is left while the tone
  rings. Checked on the Android 16 emulator: rings in the app, without a video,
  over a PIN lock with a sum (a wrong answer first), in the YouTube app from an
  unlocked, a locked and a sleeping phone; Snooze, the ring limit, the power
  button, Back, and leaving the alarm screen and coming back; a connection lost
  in mid-video; Do Not Disturb in mid-ring; the video player crashed, the app
  crashed; and a second alarm right after the first, and during it.
- The editor's screen lost half its code (603 lines, now 318). The time
  (`TimeEditor`), the repeat days (`DayPicker`) and a grid of chips (`Choices`)
  each show a value and give it back; how a number is typed, dragged and stepped
  is all in `TimeField`. Checked on the Android 16 emulator: typing, dragging,
  arrows tapped and held (by a finger and a key), Done, AM/PM, days, chips, a
  rotation in mid-typing and Save do the same as before, on a 12- and a 24-hour
  clock.
- Each option of an alarm's long-press menu says what it does where it is added,
  not by a number that a second list looked up. *Skip next ring* now skips the day
  that the menu names, also if that ring came while the menu was open. The
  question before a delete or a sign-out, and what switching an alarm on or off
  resets, are written once, not three times. Checked on the Android 16 emulator:
  every option, both ways of deleting, and the switch.
- Titles and thumbnails are fetched by one small class, `Fetch`: each had its own
  threads, connection set-up and reading loop, and the player's page a third such
  loop. The address of a video's page is written in one place too. Checked on the
  Android 16 emulator: the title and thumbnail of a shared video, a video that
  does not exist, no connection, a link typed into *Browse YouTube*, and a ring
  in the app.
- The YouTube account (its cookies: whether one is signed in, signing out, letting
  the player use it, storing it) is one class, `YouTubeAccount`, where Settings,
  *Browse YouTube* and the player each had a part. It is stored as *Browse YouTube*
  leaves the screen, which every way out of it does; four more places did the
  same just before. Checked on the Android 16 emulator with a made-up sign-in
  cookie: seen in Settings, still there after the app was stopped, gone after
  *Sign out*. A real account cannot be tried there.
- Small leftovers: the store gives the alarms sorted (the list and the chooser for
  a shared video each did it, not quite alike), saving one no longer rebuilds the
  list item by item, and the backup tone stops without guarding against errors
  that cannot happen. Checked on the Android 16 emulator: the tone, also with
  sound files that the phone cannot play, the slider by finger and by keyboard,
  and the chooser.
- The player on the alarm screen no longer keeps a note that it is ready: being
  ready calls off the check that would load it again. The quick searches of
  *Browse YouTube* are plain addresses. Checked on the Android 16 emulator: a ring
  in the app, without a connection, on one that never answers and on one so slow
  that the player was not ready after 30 seconds (each time the video played once
  the connection was good again), and all four chips.
- Fix: the video could stay frozen after the alarm screen was left and opened
  again. The backup tone then rang on to the end, or, after a quick look away,
  nothing sounded for up to 20 seconds. The app asked YouTube to play a moment
  (0.1 s) before the page counted as visible, and YouTube ignores that; the page
  now asks again as soon as it shows. Release 14 does it too: frozen in all 7
  tries on the Android 14 emulator and in 1 of 3 on Android 16. Now the video
  played on in all 11, after 0.3 to 6 seconds on the home screen and after the
  power button.
- A button's icon is one of the app's own and always there, so the code no longer
  asks whether it is. Checked on the Android 16 emulator: the icons of the alarm
  list, the editor, *Browse YouTube* (its check mark dims until a video is open)
  and the alarm screen, and the sign-in page, which has no such button.

## 14 — v0.14 (2026-12-23)

`releases/clip-alarm-014-v0.14.apk`, SHA-256
`e60427f707a1aaba4cbccc58e88f503d174079d0f16af47e9aa130dc78c3e925`.
Minified with R8, signed with the local debug key. Checked on the Android 16
emulator: installed over release 13 with an alarm snoozed, and not opened
since, it kept both alarms booked; the snoozed one lit up the sleeping phone,
which had a PIN, and played its video, and Stop put the media volume back
from 14 to 5 and left no notification. With the video player's process
crashed in mid-ring, the backup tone rang on until Stop. Not checked:
headphones, which the emulator cannot connect, and Android 17.

- With the three navigation buttons, Android laid a pale veil behind them, so the
  bar along the bottom (*Add alarm*; *Cancel*, *Test*, *Save*; *Use this clip*)
  ended in a strip of another color, and on Android 11 to 14 the page's pattern
  showed there. The bar's color now runs to the edge of the screen, as designed,
  and the alarm screen's does too. Checked on the Android 14 and 16 emulators,
  light and dark and with the keyboard open, and on 14 with the phone on its side.
- An alarm without a video, or with media silenced, that rings again after the
  app died gives that as the reason for its backup tone, not a video player that
  stopped working. Checked on the Android 14 emulator.
- Fix: on Android 13 to 15, Back closed the alarm screen, which stopped the
  video and brought the backup tone, and left *Browse YouTube* altogether
  instead of going back a page. Android ignored the app's own handling of Back
  there without a word in the manifest. Checked on the Android 14 emulator.
- Fix: on Android 11 to 14, a Do Not Disturb schedule with settings of its own
  that silence media made a video alarm silent. The app looked at the general
  Do Not Disturb settings, saw media let through, and played the video unheard.
  It now asks what all active schedules together let through, as it did on
  Android 15 and later, and rings with the backup tone. Checked on the
  Android 14 emulator with a "Sleeping" schedule: silent before, the tone now.
- Fix: an alarm begun from Share in the YouTube app and left half done was not
  among the recent apps, so there was no way back to it. It is now, until it
  is saved or canceled; saving still returns to YouTube.
- Fix: with the *Ringing alarm* category turned off, to Silent, or without
  *Pop on screen* in Android's notification settings, an alarm on a locked
  phone left the screen dark and rang with the backup tone only, and the app
  said nothing about it. The alarm list and Settings now warn, as they do when
  all of the app's notifications are off, *Fix* opens the category's page, and
  *Last alarm* names it. Checked on the Android 16 emulator in each of the
  three states.
- Fix: a backup tone that failed after it had begun, as with a damaged sound
  file, left the alarm silent. The phone's own alarm sound now takes over, and
  beeps made in the app if that fails too. Checked on the Android 16 emulator
  with a sound file damaged halfway.
- Fix: with the phone on its side, the alarm screen had no room for the video,
  cut the slider off and hid *Snooze*, and *Browse YouTube* showed no page at
  all. Both screens now stay upright, as most lock screens do. (Android 16 and
  later turns them all the same on tablets, which have the room.)
- Fix: a very long label pushed the video off the alarm screen's middle and
  made it smaller. The label now takes at most two lines there.
- Fix: a one-time alarm saved in the editor while it was snoozed showed its
  next ring in the list, and was then switched off by the snoozed ring. It now
  stays on for that next time.
- Fix: an arrow over or under the hour and the minute, held with a keyboard's
  Enter key or by a screen reader's long press, went on stepping after it was
  let go, until the editor was closed. It now steps only while it is held.
- Fix: a second finger on the alarm screen could stop the alarm. With a thumb
  on the slider's handle and another finger further along the track, lifting
  the thumb made the handle jump to the other finger. The handle now follows
  only the finger that took it, and it can be slid with a hand resting on the
  track, which used to block it. The editor's hour and minute boxes follow one
  finger too.
- A video paused while it still loads (its alarm just moved to the YouTube app,
  or its screen was left) stays paused once it has loaded.
- Fix: dark mode coming on by its schedule, or a change of text size or
  language, rebuilt the alarm screen in mid-ring: its video loaded again from
  the start, and a sum half typed in was lost. The screen now stays as it is.
  A change that still rebuilds it brings the backup tone until the video plays
  again; before, nothing rang if it did not. Checked on the Android 16
  emulator.
- Fix: *Test*, pressed in the editor while a real alarm rang, put the test in
  its place, and stopping the test ended the alarm too. It now opens the
  ringing alarm's screen, and the alarm rings on.
- Fix: a second alarm that came due while the first still rang, its alarm
  screen left with Home, did not light up a sleeping phone or open its alarm
  screen: only its backup tone rang, never its video. Both used the same
  notification, and Android opens the alarm screen only for a new one. Each
  ring now posts its own. Checked on the Android 16 emulator: the sleeping
  phone lights up with the second alarm's screen and plays its video, and a
  phone in use shows its pop-up.
- Fix: when the connection dropped in mid-ring for longer than the video had
  loaded ahead, the backup tone took over and then rang to the end, even with
  the connection back. The tone had taken the audio focus, so the video
  paused itself and waited to get it back. It now leaves the focus with a
  video that has only stalled. On the Android 16 emulator the video went on
  11 s after the connection came back, and the tone stopped.
- An alarm whose app dies in mid-ring rings again within 30 seconds: after a
  crash, say, or when Android updates the app or WebView, which ends the app.
  It rings with the backup tone then, since the video player may have been the
  cause, and the alarm screen opens on a sleeping phone as for any ring. The
  media volume such a ring had set also goes back, after its Stop or, if the
  phone restarted meanwhile, after the restart. Checked on the Android 16
  emulator: the app was crashed during a ring and the phone put to sleep; 27 s
  later it rang, Stop put the volume back from 14 to 5, and nothing rang in
  the 40 s after an ordinary Stop or Snooze.
- Fix: when the process WebView plays the video in died during a ring, by a
  crash or for memory, Android ended the whole app: the alarm went silent, its
  notification went, and the phone's media volume stayed at the alarm's level.
  This was so since the first version. Now the backup tone takes over for the
  rest of the ring and the alarm screen says why, and *Browse YouTube* opens
  its page again. Checked on the Android 16 emulator by crashing that process
  during a ring and in the browser.
- Fix: leaving *Browse YouTube* after a long search could crash the app. It
  kept WebView's whole history for its return, about 11 KB for each video
  opened, and Android ends an app that keeps more than about half a megabyte.
  It now keeps the address of the page on screen; Back, after Android has
  closed the app in between, leaves the browser. On the Android 16 emulator 16
  videos made 185 KB before, and 2 KB now.
- Fix: an alarm that began before the phone's first unlock after a restart
  could go silent once it was unlocked. The backup tone rings then, because
  the video cannot play yet, and the media volume is left alone; opening the
  alarm screen after the unlock started the video after all, at whatever
  volume the phone's media was at, and stopped the tone. Why the video does
  not carry a ring is now decided once, as it starts, and the tone then rings
  to the end (`NoVideo`).
- Fix: an alarm set to play in the YouTube app, stopped or snoozed within
  seconds of ringing, went quiet and then YouTube began to play the video
  after all, at the phone's own volume: YouTube takes no pause while it opens
  and loads a video. Now the app waits for that start, at most 30 seconds from
  opening YouTube, and pauses the video then. Checked on the Android 16
  emulator: stopped 3 s after YouTube was opened, the video began 9 s later
  and was paused within a second; the same with a snooze, with Do Not Disturb
  coming on in those seconds (the backup tone rang on), and with a second
  alarm, whose own video played undisturbed.
- Fewer notifications. "Snoozed until…", "Missed alarm" and "Alarm stopped by
  itself" are gone. A snooze shows in the alarm list as before, and *Cancel
  snooze* is on the alarm's long press there. Settings' *Last alarm* says when
  an alarm was missed or could not ring, and, as before, when it reached the
  ring limit. Two are left. The ringing notification has to stay: Android lets
  an app ring in the background only with one, and it is what opens the alarm
  screen on a locked phone; its *Snooze* now says for how long. "Could not
  ring" stays for an alarm Android refuses to start: its sound is all the app
  can do then. Checked on the Android 16 emulator: updating from 0.13 takes a
  "Snoozed until…" notification away and keeps the snooze; *Cancel snooze*
  cancels it; a snooze from the pop-up, a missed alarm and the ring limit post
  nothing; an alarm Android refused posts "could not ring".
- Fix: when Do Not Disturb came on during a ring, or headphones connected,
  the phone's media volume stayed at the alarm's level after it: Android
  ignores a new media volume while Do Not Disturb silences media, and the
  speaker's cannot be set while media plays on headphones. The app said it
  had put the volume back. Now it looks every 30 seconds while the phone is
  awake, and puts the volume back when Do Not Disturb lets media through or
  media is on the speaker again, even if Android has frozen or ended the app
  meanwhile. A volume you change yourself in the meantime stays. On the
  Android 16 emulator, with the app frozen in the background, 14 went back
  to 5 by itself 14 s after Do Not Disturb went off, and a volume set to 9
  by hand stayed 9. Headphones are not checked: the emulator cannot connect
  them.
- Fix: the ringing service now stays until the media volume is back (usually
  under half a second after Stop). Android 17 ignores a volume set by an app
  that has nothing on screen and no such service, and 0.13 set it a moment
  after the service had gone. Checked on the Android 16 emulator, which logs
  what Android 17 would ignore: Stop over the lock screen, in the app and in
  the YouTube app, and a second alarm right behind the first, which rang at
  its own volume. The phone's own came back each time. Not checked on
  Android 17 itself.
- Code review round 5, of the code around the ring (the app works as before,
  but for one thing: with Snooze off, no empty row stays under the slider
  when the backup tone takes over from the video). The alarm screen had grown
  to 700 lines: the video player, with its reloading, and the sum keypad are
  classes of their own now (`VideoPlayer`, `SumPad`). The ringing service
  leaves its notification, the YouTube app and the backup tone's audio focus
  to the classes they belong to. Saving an alarm and booking its ring is one
  step (`Scheduler.save`); finding the soonest alarm, and the phone settings
  alarms depend on with the pages that change them (`PhoneSetting`), are each
  in one place. The rule that keeps the player's calls in the minified APK no
  longer names a class, so moving that code cannot break the video there.
  Checked on the Android 16 emulator: rings in the app, over a PIN lock, in
  the YouTube app (also from the lock), without a video, and without a
  connection that then came back; Do Not Disturb mid-ring; a sum, with a
  wrong answer first; snooze with a volume key; the power button; leaving
  the alarm screen and coming back; Test; the warnings and checks with
  notifications and full-screen alarms off; and a ring with the minified
  APK.
- Code review round 4, of the headphones and Stop fixes in 0.13 (the app
  works as before). The phone's media volume has one owner, `MediaVolume`:
  the first change saves the phone's own, and a ring that changes it while
  the last one's wait for quiet is on keeps that saved volume, so a ring no
  longer has to finish another object's wait before it starts. Why the video
  does not carry a ring (no video, locked since reboot, Do Not Disturb, media
  elsewhere) is decided in one place, for the tone, the log and the alarm
  screen alike. The service tells the alarm screen when the video is dropped,
  where the screen used to ask four times a second, and where media plays is
  read in one look. In Settings' report of the last alarm, the backup tone's
  reason at ring start says "media not on the phone's speaker"; the line
  before it still names the device. Checked on the Android 16 emulator: Stop
  in the app and in the YouTube app, and Do Not Disturb at ring start and
  mid-ring.

## 13 — v0.13 (2026-12-18)

`releases/clip-alarm-013-v0.13.apk`, SHA-256
`bbc4083a018be5999e4eb969078dad583cdd257303467ed2728da3db7e7d0784`.
Minified with R8, signed with the local debug key. Checked on the Android 16
emulator, installed over the debug build: a Test in the app played the video,
and on Stop the player was gone before the media volume went back, 231 ms
after the screen closed it; in a Test in the YouTube app, YouTube did not
play on the emulator this time and the backup tone rang (with the debug build
of the same code, the YouTube app paused 0.1 s after Stop). Headphones are not
checked: the emulator cannot connect them. Do Not Disturb, which takes the
same path, was.

- Fix: *Skip next ring* stopped working after a time-zone change, while the
  list still said "skips Mon": the skip was kept as the ring's instant, and
  Monday 7:00 in the new zone is another instant. It is kept as the ring's
  date now; a skip saved by an older version is read as its date.
- Fix: a video moved to the YouTube app early in the ring could get up to
  13 dB quieter at once. In the app the player plays no quieter than YouTube's
  volume 1 (40 dB under the media step), so a low start with a high top
  played above the line, while the YouTube app followed the line itself. The
  line now starts no lower than that floor in both: 5 % to 100 % starts at
  -40 dB, step 3 in the YouTube app (it was step 1, -53 dB). Starts above the
  floor, such as 5 % to 60 %, do not change.
- Fix: a YouTube link shared as styled text (some notes and chat apps share
  it so) said "no video".
- Fix: in a long ring, Settings' report of the last alarm dropped its
  "0:00 ringing" line (screen, lock, connection, where media played), the
  main clue to why the tone played. It keeps that line now, with the header.
- Fix: an alarm whose player was muted after it became audible (its own mute
  button, half asleep, or YouTube by itself) stayed silent, with the backup
  tone off, since the app took "playing" for sound. The player page now
  unmutes it again; on the emulator a mute was undone within 0.3 s, at the
  ramp's volume.
- Fix: with headphones or a Bluetooth device connected, the alarm's video
  played only there, where a sleeper may not hear it (and, worn, at the
  alarm's top level), and Android may refuse to raise a headphone volume past
  its hearing-safety limit. When headphones connected during a ring, the
  speaker's volume was later put back onto the headphones. Now, whenever the
  phone's media sound goes anywhere but its own speaker, or Do Not Disturb
  silences media, the alarm rings with the backup tone, which Android plays
  from the speaker too. The video stops or does not start, and the media
  volume is left alone; at the end it goes back only on the output it was set
  on. Settings' report of the last alarm says where media played. Checked on
  the emulator with Do Not Disturb on at ring start and turned on mid-ring
  (the emulator cannot connect headphones).
- Fix: after Stop or Snooze the video played on for a moment, at the phone's
  own media volume, which the app had already put back: a different volume,
  louder when the phone's is higher than the alarm's. In the app, Android
  destroys a closed alarm screen only once the next screen has settled, and
  the player played until then. The YouTube app was paused by taking the
  audio focus, and Android fades a player out before it tells it to pause.
  On the Android 16 emulator the video played for 1.5 to 2.5 s after the stop
  in the app, and 2.4 s in the YouTube app. Now the alarm screen's player
  stops with the ring, the YouTube app gets a pause key (it paused within
  0.1 s), and the volume goes back only once Android lists no media playing,
  at most 3 s later: 0.5 to 0.6 s after Stop in the app, 0.1 s in the YouTube
  app, each time after the video was quiet.
- Cards and groups of settings have a clearer edge: a 1dp line in the
  outline color at 40% (45% in dark mode) all round. Before, a card that was
  on stood apart from the page's pattern by its tone alone, and only an
  alarm that was off had a faint outline.
- Code review round 3, of the volume fix in 0.12 (the app works as before).
  The player page had three ways of putting YouTube's volume right: a wait
  before unmuting, a second set after it, and a check every 0.25 s. Now one
  loop holds it from ready on, every 0.1 s, and also carries the ramp's
  changes. The phone's volume curve is read in one place, and the levels stay
  whole percentages, so the step for the top level is worked out exactly,
  with no rounding allowance. Checked on the Android 16 emulator: a Test in
  the app unmuted at volume 1 (no rise to 5), and each new ramp volume
  reached YouTube within 0.15 s.

## 12 — v0.12 (2026-12-14)

`releases/clip-alarm-012-v0.12.apk`, SHA-256
`0984c94874df20b36ea53dfeebda8be5b1e17f4c9c5ba0458824f48076fef00d`.
Minified with R8, signed with the local debug key. Checked on the Android 16
emulator, installed over the debug build: a Test in the app read the phone's
curve, set media step 12 of 15 (5 % to 75 %) and unmuted the player at
volume 1; a Test in the YouTube app went to step 1, then step 2 at 11 s.

- Fix: the volume did not rise steadily. Played in the YouTube app (and so
  after unlocking a phone that rang locked), the app stepped the phone's media
  volume by percentages of its range, but the phone's steps are already close
  to even in decibels, so the rise crawled for the first half and rushed
  through the rest: on the Android 16 emulator, 5 % to 60 % over two minutes
  held step 1 for 34 s and step 2 until 59 s, then climbed seven steps in the
  last minute. In the app's own player the same levels meant something else
  (start/top of the top step), so moving the video to the YouTube app mid-ring
  dropped it by as much as 18 dB. Now both read the levels on the phone's own
  volume curve (Android reports each step's decibels) and follow one straight
  line in decibels: the YouTube app's steps came at 11, 34, 50, 63, 76, 88, 101
  and 114 s, and the in-app player's volume followed the line within half a
  decibel from 10 up (measured on its video element through WebView's DevTools
  protocol). A start level now sounds like the phone's slider at that level,
  so 5 % starts quieter than before; in the app the quietest is YouTube's
  volume 1, 40 dB under the top step. Also, YouTube raises a volume under 5 to
  5 when unmuting; the player page now sets the ramp's volume again at once
  and keeps it.

## 11 — v0.11 (2026-12-14)

`releases/clip-alarm-011-v0.11.apk`, SHA-256
`709b7f6381843d1400cea6377856accaa6ff719cce2ae727ffe40cd469c82dc4`.
Minified with R8, signed with the local debug key. Checked on the Android 16
emulator: installed over the debug build with three alarms; the list (light
and dark), the editor and Settings show the new look, the cards' blurred
pattern included; Settings shows "Version 0.11 (11)".

- The list, the editor, Settings and Browse take the Stitch project's
  "Dark Celestial" look: a pattern of moons, planets, suns and stars in fine
  lines behind every screen but the alarm's (a light and a dark tile), headers
  over it, and cards and groups of settings that let it show through blurred,
  as the mockups' 2px backdrop blur does. Android has no blur for what lies
  behind a view in the same window, so each card draws a copy of the tile
  blurred once in advance (`tools/celestial/frost.py`) at its own place on the
  page, and again as it scrolls. The screens now run edge to edge: the pattern
  goes under the status bar, and the bar of buttons along the bottom keeps
  its color under the navigation bar or rides on the keyboard. The four
  mockups in `docs/stitch` are the new ones. Checked on the Android 16
  emulator in light and dark: the list, editor (scrolled, flung, and with the
  keyboard open), Settings and Browse; a frame-by-frame log of a fling showed
  every card's blur drawn for where the card was in that frame; the R8 release
  build opens the list and editor.

## 10 — v0.10 (2026-12-14)

`releases/clip-alarm-010-v0.10.apk`, SHA-256
`9a17ab4d97944f1778e5f19abc205bf048a03ef24b0094f91cbe2dae98a73a95`.
Minified with R8, signed with the local debug key. Checked on the Android 16
emulator: installed over the debug build with an alarm booked, which rang
with the screen off; the player was unmuted at volume 9 one second after it
was ready, then played; Settings shows "Version 0.10 (10)".

- Fix: a video playing in the app started at full volume for a moment before
  the ramp took over (heard on the Galaxy S23). YouTube's player first plays at
  the volume it stored last time, 100 after a ring that reached the top, and
  takes the ramp's volume only up to 2 seconds later, while the S23 starts
  playback 0.4 s after the player is ready. The video now starts muted and is
  unmuted once YouTube reports the ramp's volume (after 3 seconds regardless);
  "playing", which stops the backup tone, is reported only from then on.
  Checked on the Android 16 emulator through WebView's DevTools protocol,
  reading the volume of YouTube's own video element: before, it was 1.0 when
  the player became ready; now it stays muted until it is at the ramp's 0.039,
  is unmuted 0.75 s after ready, and rises with the ramp.
- Docs: corrected the release 9 note below. The S23's log shows full-screen
  alarms off, but not that the switch was refused as a restricted setting:
  the "rejected" check it showed was the Settings app deciding whether to
  offer *Allow restricted settings*, and App info on the S23 has no such
  menu. The switch is most likely just off.

## 9 — v0.9 (2026-12-13)

`releases/clip-alarm-009-v0.9.apk`, SHA-256
`7ebbf7147d31ae8895286afb5dac301baf318df750d5015092046e5b5cc69a5a`.
Minified with R8, signed with the local debug key. Checked on the Android 16
emulator: installed over 0.8; with full-screen alarms denied the list shows
the warning with *App info* and Settings the note, both gone once allowed;
Settings shows "Version 0.9 (9)".

- Fix: what made the Galaxy S23 play the default tone on a locked phone.
  Its log showed Android denying the alarm's full-screen intent (Android 17
  keeps "full-screen alarms" off as a *restricted setting* for an app
  installed from a file, so the switch would not turn on), and refusing the
  app's own attempt to open the alarm screen: the screen stayed dark and the
  backup tone rang until the phone was unlocked. The "Full-screen alarms are
  off" warning on the alarm list now says what that costs and how to get
  past the restriction (App info → ⋮ → Allow restricted settings), with an
  *App info* button; Settings' checks have the same note. The Last alarm
  report adds "full-screen alarms off" to how the phone was, and "alarm
  screen not shown: full-screen alarms are off" when that is why the tone
  played. Checked on the Android 16 emulator with the permission denied: a
  locked ring left the screen dark and played the tone, as on the S23, and
  the report said why.

## 8 — v0.8 (2026-12-13)

`releases/clip-alarm-008-v0.8.apk`, SHA-256
`ce45bb218cbd3140f8c0eb46d7f79018f6706664edcba4d3010623f252cfb81a`.
Minified with R8, signed with the local debug key. Checked on the Android 16
emulator: installed over 0.7 with an alarm booked, which then rang with the
screen off and played its video; Settings shows "Version 0.8 (8)" and the
Last alarm report of that ring; the long press opens the options.

- Fix: an alarm that rang before the phone had a working connection played
  the backup tone to the end, even once the connection came back: the page
  loaded YouTube's player only once. A phone waking from a long sleep often
  has no connection for its first seconds (Wi-Fi reconnects), which is how a
  locked phone played the default tone. Now the player loads again as soon
  as a connection works, and every 15 seconds meanwhile (also after
  YouTube's own player error 5, and when a loaded page has no player 30
  seconds on); the backup tone plays until the video starts. New permission:
  `ACCESS_NETWORK_STATE`, to hear when a connection works. Checked on the
  Android 16 emulator, locked with a PIN and the screen off, with Wi-Fi and
  mobile data off as the alarm rang: the backup tone started, and the video
  took over 7 seconds after the connection came back.
- Settings → *Last alarm*: what the last alarm did, to tell why one played
  the backup tone after the fact. When it rang, how the phone was then
  (screen on or off, locked, unlocked since a restart, connection working)
  and each change, with the time into the ring: "0:02 backup tone: player
  error -2 (no connection)", "0:22 video playing", "0:53 stopped". Test
  rings are left out; the text can be selected and copied. Checked on the
  Android 16 emulator after a locked, offline ring.
- A long press on an alarm in the list opens its options: *Skip next ring
  (Mon)* for a repeating alarm that is on (the row then says "skips Mon",
  and *Don't skip Mon* takes it back; saving a new time or days, or the
  switch, clears it), *Test*, *Duplicate* (a new alarm with everything
  copied, in the editor, saved only with Save) and *Delete* (red, asks
  first). Screen readers name the long press "Alarm options". Popup menus
  now use the app's font and rounded corners. Checked on the Android 16
  emulator: skip moved the next alarm and the booking to the ring after,
  and back; Duplicate saved a copy, Delete removed it and its booking; Test
  rang; light and dark.

## 7 — v0.7 (2026-12-13)

`releases/clip-alarm-007-v0.7.apk`, SHA-256
`91295e8830deff46f9825190675c8860893c84334b2cece66ec3f79e0c5c508a`.
Minified with R8, signed with the local debug key. Checked on the Android 16
emulator: the release build shows "Version 0.7 (7)", the widget kept showing
the next alarm after the update, a Test ring with *Solve a sum to stop*
stopped once the sum was typed, and volume down snoozed a Test ring.

- The volume keys snooze a ringing alarm while its screen is shown, as
  *Snooze* does; with snooze off they only nudge the slider, and they never
  change the volume there. Checked on the Android 16 emulator: volume down
  snoozed a Test ring; with snooze off, volume down and up left it ringing
  at the same volume.
- *Solve a sum to stop*, per alarm, for heavy sleepers: once the slider is
  slid, a sum of two numbers from 12 to 89 and a keypad take its place, and
  the alarm stops only when the answer is typed. A wrong answer shakes and
  clears; Snooze and the volume keys still snooze. The ringing notification
  then has no Stop. Checked on the Android 16 emulator: the notification
  offered only Snooze; a wrong answer was refused, the keypad, a keyboard's
  digits and Delete typed, the right answer stopped the ring, and a volume
  key snoozed it; at a smaller screen setting (density 480) the player stayed
  200dp tall, and right to left the keypad stayed 1-2-3 from the left.
- A home-screen widget, *Next alarm* (3×1, resizable): the next ring's time,
  its day of the week and label ("7:30 AM · Mon · Weekend"; "Snoozed" for a
  snoozed ring), or "No alarm is on."; a tap opens the alarm list. It
  updates whenever an alarm is booked or cancelled, and on a language
  change. Checked on the Android 16 emulator's Pixel launcher: added from
  the widget picker (with its preview), it followed turning alarms off, a
  snooze and a delete, opened the list when tapped, and took the dark
  colors in dark mode.

## 6 — v0.6 (2026-12-13)

`releases/clip-alarm-006-v0.6.apk`, SHA-256
`1660d5e5ba1f7cceba173963393b59221fe42b1927ae25fddad9a85e995bbf16`.
Minified with R8, signed with the local debug key. The app now follows the
Stitch project *Clip Alarm Android App* as it stands. Checked on the
Android 16 emulator: the release build shows "Version 0.6 (6)", Settings'
pill and check marks, and the alarm screen, and a slide stops a Test ring.

- [docs/stitch/](docs/stitch/) follows the Stitch project as it is now: the
  light palette one step deeper (pearl-gray page, silver and smoky-blue
  cards), a slide-to-stop alarm screen, a Browse YouTube screen, a *Delete
  alarm* button, a ring-limit pill and check marks in Settings, and two new
  takes on the alarm list (Coral Dusk, Celestial Sketch) in place of the
  three earlier ones, which stay in Git's history. Its sample photos are
  left out of the copies: Stitch now exports them inside each page, 6.5 MB
  in all.
- The light palette is one step deeper, as in the Stitch project: a
  pearl-gray page (#E3E5E6), silver cards (#D6DCE1), smoky-blue tonal layers
  and softer ink (#1E242B). Body text keeps at least 7:1 contrast on every
  layer. Dark mode is unchanged; the design keeps its colors.
- *Delete alarm* sits centered under the editor's last card, with a trash-can
  icon, as in the design.
- Settings, as in the design: the ring limit shows as a tonal pill with an
  up-and-down mark, and a check that is fine shows a check mark in place of
  its *Open* button. A missing one still has *Fix*.
- The alarm screen stops with a slide, as in the design: a red handle on a
  dark track, *Slide to stop*, and three chevrons. Slid at least 70% of the
  way and let go, it stops the alarm (with a tick when that point is reached);
  let go sooner, it slides back. A tap only nudges the handle, so a hand that
  lands on the screen in the dark cannot end the alarm. Screen readers see a
  *Stop alarm* button that stops at once. Right to left, it slides leftward.
  Under it, *Snooze · 10 min* and *YouTube* (Continue in YouTube) are two
  pills, each shown only when it was before; the design's "10m" reads "10 min"
  as elsewhere in the app. Checked on the Android 16 emulator: tap, short
  slide, full slide, Snooze, and right to left.
- Browse YouTube, as in the design: the screen is titled *Browse YouTube*,
  and above the page are a search box (*Search YouTube clips or paste
  link*: words open YouTube's results, a link opens its video at its start
  time) and four chips. *All* is YouTube's home page; *Piano*, *Nature* and
  *Lo-Fi* search for "gentle piano wake up music", "morning birds nature
  sounds" and "lofi morning music". *Use this video* is now *Use this clip*,
  with a check mark. The design's list of suggested clips is not built: it
  needs the YouTube Data API and a key.
- [docs/DESIGN.md](docs/DESIGN.md) describes the screens as they are now
  (slide to stop, the Settings pill and check marks, *Delete alarm*, Browse
  YouTube's search and chips) and where they differ from the mockups.

## 5 — v0.5 (2026-12-12)

`releases/clip-alarm-005-v0.5.apk`, SHA-256
`0b44d4976c895e81873225ab7858e3854cd1cd6ad34c81d70e2e58df42a22acd`.
Minified with R8, signed with the local debug key. Checked on the Android 16
emulator: typing 6 then 45 sets 6:45, and a drag up on the minute steps it.

- The alarm time is typed or dragged in place, no longer in Android's time
  picker. A tap on the hour or the minute brings up the number keys with the
  number selected, so the next key replaces it; keys that would not make a
  time are not taken (no 75 minutes), and an hour that no further digit can
  follow moves on to the minute by itself. A drag up on a box adds one, a
  drag down takes one off, a step every 12dp with a tick, and the page stays
  still meanwhile. The box being typed in takes the highlight. The arrows
  stay. Checked on the emulator in 12- and 24-hour time, light and dark.

## 4 — v0.4 (2026-12-12)

`releases/clip-alarm-004-v0.4.apk`, SHA-256
`575958231e7cbe8c7d4743d22d6530f600cc17e1751eec41fdf4feca7b5fdfc3`.
Minified with R8, signed with the local debug key; 249 KB, of which the
fonts are about 190 KB. Checked on the Android 16 emulator: the fonts show
on every screen, *Test* plays the video from a cold start with no heads-up
over the clock, and Settings reads "Version 0.4 (4)".

- The second Stitch design is kept in [docs/stitch/](docs/stitch/) in place
  of the first: a pearl-gray and slate-blue palette, Fraunces and Plus
  Jakarta Sans type, and a *Repeat* summary in the editor. Three more color
  takes on the alarm list (Warm Sage, Midnight, Sunlit Apricot) are kept
  beside it, not used.
- The new palette, light and dark: pearl-gray cards and a slate-blue primary
  in place of the sky blues, a misty slate dark mode, and the alarm screen in
  the new dark tones. As before, a switch that is on keeps the primary color
  on its track in light mode, where the mockup's white on lavender is hard
  to see. Checked on the emulator in light and dark.
- Type as in the design: Fraunces for screen titles and alarm times, Plus
  Jakarta Sans for everything else. Both are bundled (about 190 KB, Latin
  letters only; other scripts use the phone's fonts) with their OFL licenses
  in the APK, and [tools/fonts/build_fonts.py](tools/fonts/build_fonts.py)
  rebuilds them from Google Fonts. Fraunces has no fixed-width digits, so
  the alarm screen's clock no longer asks for them. Checked on the emulator
  on every screen, light and dark.
- The editor names the chosen days above the day buttons, as in the design:
  *Repeat — Once*, *Mon–Fri*, *Sat, Sun*, *Every day*. Three or more days in
  a row now read as a range there, in the alarm list and in shared alarms,
  and a weekend stays together wherever the phone's week starts.
- [docs/DESIGN.md](docs/DESIGN.md) describes the second design: its palette,
  the bundled fonts, the Repeat line, and where the app differs.
- Fix: the ringing notification no longer covers the alarm screen's clock.
  When the phone is in use (as for *Test*) it pops up as a heads-up, and it
  could stay on top of the alarm screen until swiped away. Once the alarm
  screen is up, the notification now turns quiet and the heads-up goes; it
  stays in the shade with *Snooze* and *Stop*. Checked on the Android 16
  emulator: before, the heads-up stayed over a minute; now it goes as the
  alarm screen opens.

## 3 — v0.3 (2026-12-12)

`releases/clip-alarm-003-v0.3.apk`, SHA-256
`bb34fd41f974d5316ae9ba4fbf937c6ea93e26220bb432c436fdf96a32c01545`.
Minified with R8, signed with the local debug key. Checked on the Android 16
emulator: the power button during *Test* turns the screen back on and the
video plays on.

- Fix: the power button no longer swaps the video for the backup tone. It
  turned the screen off, and with it the alarm screen; the video stopped
  (YouTube does not allow playing out of sight) and the tone took over.
  Now, like Back, it does not end the alarm: the screen turns straight back
  on, over the lock screen, and the video carries on after a moment. Only
  *Stop* or *Snooze* end it. If the screen stays off all the same, the tone
  plays after 3 seconds, as before. Checked on the emulator with and
  without a PIN.

## 2 — v0.2 (2026-12-12)

`releases/clip-alarm-002-v0.2.apk`, SHA-256
`c73a8168d653c6313fb88cb9d8ff5c220f31fcca1a693a010466a8cadd8e1317`.
Minified with R8, signed with the local debug key. Checked on the Android 16
emulator: installs over the debug build, Settings shows "Clip Alarm ·
Version 0.2 (2)", thumbnails load, and *Test* plays the video in the
rounded frame with the player's events reaching the app; *Test* with
*YouTube app* hands off to YouTube and *Stop* in the notification ends it.

- New look from a Google Stitch design: the design system and the four
  mockups (alarms, edit alarm, ringing, settings) are kept in
  [docs/stitch/](docs/stitch/) as Stitch exported them.
- The design system in Android resources: its light and dark colors
  (`values/colors.xml`, `values-night/colors.xml`), type styles (Android's
  Noto Serif for headlines, the phone's sans font for the rest, no font
  bundled), pill buttons, rounded text fields, a Material 3 switch, rounded
  dialogs. The theme is now plain Material (not the phone maker's), so the
  look is the same on a Pixel and a Samsung. No action bar: each screen has
  its own header. The alarm list shows the app's mark and name, with a
  Settings button in place of the menu; the editor, settings and browser
  have a back button and their name.
- Alarm list as in the mockup: each alarm is a rounded card with its time
  in large tabular figures, days and label, switch, and the video's
  thumbnail and title. An alarm that is off loses the card fill and gets an
  outline, with muted text. Warnings are soft red cards with a title, a
  line on why it matters, and a *Fix* button. *Add alarm* is a full-width
  pill with a plus. Thumbnails (`Thumbnails`) are YouTube's public 320×180
  image, downloaded once into the cache folder and kept in memory while the
  app runs. Checked on the Android 16 emulator in light and dark.
- Editor as in the mockup: rounded cards for time and days, the video, *Play
  in*, volume, and snooze. The time is two boxes (hours, minutes) with
  arrows; a tap steps by one, holding keeps stepping, and a tap on a box
  opens Android's time picker for typing or dialling it; 12-hour phones
  get an AM/PM button. Days are round chips. The video shows its thumbnail,
  title and channel, with pill buttons to browse or paste. *Play in* is a
  two-way switch with a line explaining the side chosen. Fade-in and snooze
  lengths are chips instead of drop-down lists. Cancel, Test and Save share
  the bottom bar. Buttons with icons (`Ui.icon`) keep their text at the
  height of those without. Checked on the emulator: the arrows (tap and
  hold), the AM/PM button, the time picker, and the half-edited form
  surviving a switch to dark mode.
- Alarm screen as in the mockup: always dark, whatever the phone's theme,
  with a large clock, the label and the video's title. The video plays in a
  rounded 16:9 frame, never under 200dp (YouTube's minimum for playing on
  its own). *Stop* is a big rounded red button and *Snooze* a grey one
  beside it; *Continue in YouTube* is a pill with the red YouTube mark.
  The clock is twice the mockup's size, to read it at a distance. Checked
  with *Test* on the emulator, the video playing in its frame.
- Settings as in the mockup, in three cards. *YouTube account*: a round
  badge, whether the app is signed in and what that does, and *Sign in*,
  or *Switch account* and *Sign out*. The app shows no account name: it
  only sees that YouTube's sign-in cookies are there. Ring limit and backup
  tone: the limit in blue, a tap opening a list to choose from (in place of
  a drop-down); the tone's name on a pill that opens Android's sound picker.
  *Checks*: one green or red row per phone setting, with its state
  (*Allowed*, *Blocked*, *Restricted*…) and *Open*, or *Fix* when it is
  wrong. The version line reads "Clip Alarm · Version …". Checked on the
  emulator in light and dark: the ring limit saved, *Fix* and the tone pill
  opening Android's screens.
- The YouTube browser's *Use this video* and *Done* are full-width pills
  like *Add alarm* (grey until a video is open), its hint uses the design's
  type, and the loading bar is in the app's blue.

## 1 — v0.1 (2026-12-12)

`releases/clip-alarm-001-v0.1.apk`, SHA-256
`a7cbfc415a172b939f25e9d0329ba5d7a0ea05939eaccdda01f44d462290f89a`.
Minified with R8, signed with the local debug key. Checked on the Android 16
emulator: installs over the debug build, Settings shows "Version 0.1 (1)",
and *Test* plays the video, with the player's events reaching the app
(R8 kept the bridge) and *Stop* working.

- Design: [docs/DESIGN.md](docs/DESIGN.md). Project skeleton with the version
  in `version.properties` and a `publishRelease` task that numbers APKs.
- Core logic, with JVM unit tests (25): reading YouTube links and start times
  (`VideoLink`), the alarm and its JSON form (`Alarm`), the next ring with
  repeat days, snooze and daylight saving (`Schedule`), and the volume ramp,
  even in loudness (`VolumeRamp`).
- Alarm list and editor. The list shows each alarm with its switch, the time
  to the next ring, and a warning with a *Fix* button for any missing
  permission (notifications, full-screen alarms, exact alarms). The editor
  sets time, repeat days (week starts as the phone's locale does), label,
  video by pasted link and start time, *Play in*, ramp time, start and top
  volume, snooze and vibration. Alarms are stored in device-protected
  storage and booked with `setAlarmClock`; bookings are renewed after a
  reboot (before the first unlock too), an app update, and clock, time-zone
  or permission changes.
- Code review, round 1 (10 findings, all fixed). Each alarm remembers its
  booked ring time: a ring that passed during a reboot or a clock jump rings
  when found if it is at most 30 minutes late, otherwise leaves a "missed"
  notification (and a one-time alarm switches off instead of ringing a day
  late). Opening the app right at ring time no longer replaces the ring about
  to be delivered, and a stale or duplicate delivery is ignored. The
  full-screen permission is declared, so its warning can be fixed. The editor
  keeps the video, days and snooze state through a rotation, "Remove video"
  stays removed, a typed link to the same video takes its new `t=`, start
  times like `120:00` are accepted, and the list follows alarms that change
  while it is open. Times inside a daylight-saving gap read as set.
- Ringing. A foreground service rings the alarm: it keeps the phone awake,
  vibrates, sets the media volume to the alarm's top level (and puts it back
  afterwards), and posts the ringing notification with Snooze and Stop, whose
  full-screen intent opens the alarm screen over the lock screen. The alarm
  screen plays the video in YouTube's IFrame player and ramps the player's
  volume; when the video ends it starts again from the start time. The
  backup tone (the phone's alarm sound, or beeps made in the app when that
  cannot be read) plays on the alarm stream whenever the video is not
  playing: no video, before the first unlock after a reboot, no alarm screen
  within 4 s (phone in use), the video not started within 40 s, stalled for
  20 s, a player error, or the alarm screen left without stopping. Snooze
  books the ring again and shows "Snoozed until …" with *Cancel snooze*; the
  ring limit (10 minutes) stops an alarm nobody stops and leaves a notice.
  *Test* in the editor rings the alarm as it is on screen.
- Choosing the video. *Share* a video from the YouTube app to Clip Alarm and
  pick *New alarm* or an existing alarm; or *Browse YouTube* in the editor
  (YouTube's mobile site inside the app) and tap *Use this video*. The
  title and channel are looked up through YouTube's public oEmbed endpoint,
  which also tells when the owner does not allow playing the video in other
  apps (the editor then suggests the YouTube app player) or when the video
  is private or removed.
- The alarm screen opens straight away when the app is on screen (as for
  *Test*), instead of only as a heads-up. Checked on the emulator (Android
  14, WebView 113): a booked alarm rang 31 ms after its time and woke the
  screen; the video played within 5 s with the media volume at the top
  level and the player volume rising; the backup tone stopped when the
  video started, started when the alarm screen was left, and played within
  a second with the network off; snooze rang again a minute later; Stop
  (screen or notification) put the media volume back.
- Settings (menu on the alarm list). *YouTube account*: shows whether the app
  holds YouTube sign-in cookies (names only are read), *Sign in* opens
  Google's sign-in for YouTube in the in-app browser, with a note on what to
  do if Google refuses sign-in inside apps, and *Sign out* deletes the
  app's cookies. *Stop ringing after* (1–60 min), the *Backup tone* (the
  phone's sound picker), checks with links for notifications, full-screen
  alarms, exact alarms and battery restrictions, and the version.
- *Play in: YouTube app*. The video plays in the official YouTube app, with
  the account signed in there (Premium: no ads). With the phone unlocked it
  opens straight away; locked, the video plays on the alarm screen and moves
  to the YouTube app at the same moment of the video once the phone is
  unlocked, or with *Continue in YouTube*. The ramp then runs on the phone's
  media volume, step by step. If nothing plays 40 s after the handoff (or
  for 20 s later), the backup tone starts. Stop and Snooze take the audio
  focus, which pauses YouTube, and put the media volume back. Without the
  YouTube app the video plays in Clip Alarm, and the alarm screen says so.
  Settings: the ring limit stopped a test ring after exactly 1 minute, and
  the video starts again from its start time when it ends.
- The alarm screen keeps its margins on Android 15+, which draws apps edge to
  edge (Stop and Snooze touched the screen edges). Checked on an Android 16
  emulator (WebView 153, YouTube 21.39): the in-app player plays; *Play in:
  YouTube app* opened the video in the YouTube app at the link's `t=30`, the
  media volume rose step by step, and *Stop* in the notification paused
  YouTube (its media session showed PAUSED) and put the volume back. A
  19-second video ended in YouTube and the backup tone started at the
  check; the design now notes that the YouTube app does not loop.
- Checked with a PIN lock on the Android 16 emulator: the alarm woke the
  screen and showed over the lock screen 0.14 s after its time, with the
  video playing in Clip Alarm and the note to unlock. *Continue in YouTube*
  asked for the PIN and then handed the video to the YouTube app at the
  second it had reached (52 s). The YouTube app on the emulator then failed
  to play it ("There was a problem while playing"); 40 s later Clip Alarm
  found nothing playing and started the backup tone, as designed. *Stop*
  ended the tone and put the media volume back.
- Code review round 2 (14 findings, all fixed). The checks below ran on the
  Android 16 emulator.
  - An alarm due during a reboot crashed instead of ringing on Android 15+,
    which refuses a media foreground service started from the boot
    broadcast. A passed ring is now booked again for its own time, so
    AlarmManager delivers it at once and the ring starts from the alarm
    broadcast. Checked: three reschedules (two boot broadcasts, then the
    app opening) booked the same passed ring, and it rang once.
  - The same rebooking replaces the old two-minute grace period. That grace
    period left an alarm with no booking if a force stop had removed it just
    before the app opened.
  - If Android refuses to start the ringing service, a "could not ring"
    notification is posted instead of the app crashing.
  - A short wake lock covers the gap between the alarm broadcast and the
    ringing service.
  - Opening the app while an alarm rings goes back to the alarm screen.
    Without notifications there was no Stop anywhere. Checked: HOME started
    the tone; opening the app brought back the screen and the video.
  - When a second alarm replaces the first, the old alarm screen no longer
    reports to the new ring. Checked with two alarms due together.
  - A player that becomes ready late now starts at the ramp's current
    volume, not the starting one.
  - After a handoff, the backup tone no longer takes audio focus, which had
    kept the YouTube app paused.
  - A failed handoff leaves the in-app player, its volume and its checks as
    they were.
  - Saving the editor keeps a snooze taken while it was open.
  - A start time typed while the video's title loads is no longer erased.
  - A link followed by punctuation (`youtu.be/ID.` or `(…watch?v=ID)`) is
    recognised.
  - Failed backup-tone sources release their players.
  - Settings refuses a backup tone the app cannot read.
- Once the alarm screen is up, the ringing notification is posted again
  without its full-screen intent. While the phone was in use (as for *Test*),
  the heads-up had stayed over the screen's clock and label. Checked: it now
  goes away on its own.


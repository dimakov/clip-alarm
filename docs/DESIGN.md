# Clip Alarm: design

An Android alarm clock that wakes you with a YouTube video of your choice. The
sound starts quietly and rises gradually. If you have YouTube Premium, the
video plays without ads.

Written 2026-12-12. Section 9 records what is built.

## 1. What it does

- **Alarms.** Several alarms, each with a time, repeat days (or once), a
  label, and its own video and volume settings. Snooze, stop, and a limit on
  how long an alarm rings.
- **A YouTube video as the alarm sound.** You can choose it three ways: share
  it from the YouTube app (Share → Clip Alarm), paste a link, or browse
  YouTube inside the app and tap *Use this clip*. A start time (skipping an
  intro, say) comes from the link's `t=` or can be typed in.
- **Gradual volume.** Each alarm has a start level, a top level and a ramp
  time (from 15 seconds to 10 minutes). The levels are where the phone's media
  volume slider would sit, and the rise between them is a straight line in
  loudness (decibels) on the phone's own volume curve, which the ear hears as
  a steady climb.
- **No ads with Premium.** Two ways to play the video, chosen per alarm
  (section 4).
- **Solve a sum to stop**, per alarm, for heavy sleepers: after the slide,
  the alarm stops only once a sum is typed in. Snooze still works.
- **A home-screen widget** with the next alarm.
- **It always makes a sound.** If the video cannot play (no network, video
  removed, embedding disabled, the phone just rebooted and is still locked),
  a backup alarm tone plays with the same ramp.

## 2. Platform and constraints

- Android 10 (API 29) and later; tested on Android 14 and 16 emulators, and
  used on a Galaxy S23 with Android 17. Java with framework APIs only, no libraries,
  like the Haifa Temp app. Sideloaded, signed with the local debug key.
- The version is set only in `version.properties`; every handed-out APK gets
  the next index (`releases/clip-alarm-NNN-vX.Y.apk`) and a CHANGELOG entry.

## 3. How an alarm rings

```
AlarmManager.setAlarmClock ──► AlarmReceiver ──► RingService (foreground)
   (exact, shown in status bar)    reschedules       │  wake lock, audio focus,
                                   repeats           │  Ring: volume, backup tone,
                                                     │  vibration, ring limit
                                                     ▼
                                 full-screen notification ──► RingActivity
                                                               (over the lock
                                                               screen; plays
                                                               the video)
```

- `setAlarmClock` is the one AlarmManager call that is exact and fires in
  Doze. The app holds `USE_EXACT_ALARM` (Android 13+), which alarm clocks get
  without asking, and `SCHEDULE_EXACT_ALARM` on Android 12.
- `RingService` is a foreground service of type `mediaPlayback`. Its
  notification carries a full-screen intent: with the screen off it opens
  `RingActivity` over the lock screen and turns the screen on; while you are
  using the phone it shows as a heads-up with *Snooze · 10 min* and *Stop*.
- **A second alarm** that comes due while one rings takes its place, with a
  notification of its own (each ring has its own id): Android opens the alarm
  screen, or shows the heads-up, only for a new notification, not for one that
  changes. *Test* does not take a real alarm's place: it opens that alarm's
  screen.
- **One ring, one object.** `Ring` is one ring of an alarm, from its start to
  Stop, Snooze, the ring limit or the alarm that replaces it: it knows what
  carries the ring (the alarm screen's player, the YouTube app or the tone) and
  how loud. `RingService` holds it, with what outlasts a ring (the phone's media
  volume to put back, YouTube to pause, the notification). `RingActivity` shows
  it and tells it what the screen and its video do; a ring that is over takes no
  more of that.
- **The backup tone is the safety net.** One rule says when it sounds
  (`ToneRule`, plain Java with tests): whenever no video is heard, 4 seconds
  into a ring whose alarm screen does not show (the heads-up case), 40 seconds
  after the screen shows or the video goes to the YouTube app, 20 seconds after
  a video stopped playing, and at once when the video fails or the screen is
  left. It sounds until a video plays. The tone uses the alarm audio stream, so
  it rings even with media muted. It is the one chosen in Settings; if that
  cannot be played, or fails while it plays, the phone's alarm sound, and then
  beeps the app makes itself.
- **Other apps pause for the ring.** The service takes the audio focus as the
  ring starts, before it touches the media volume, and gives it back once the
  phone's own volume is back: music or white noise is never heard at the
  alarm's volume. The video takes the focus over when it plays. The service
  does not ask for it a second time, not even when the tone stands in for a
  stalled video (here or in the YouTube app): that one would pause itself, and
  wait for the focus until the tone stops, which waits for the video.
- **The video only where it is heard.** The video plays on the phone's media
  sound, which goes to headphones or a Bluetooth device whenever one is
  connected, and which Do Not Disturb silences in total silence and in
  priority mode without media. A sleeper may not wear the headphones, and
  Android may refuse to raise a headphone volume past its hearing-safety
  limit. So at ring start, and every quarter second while the video carries
  the ring, the service asks where media plays (`getAudioDevicesForAttributes`
  on Android 13 and later; before, whether headphones or a Bluetooth or USB
  audio device are connected) and what Do Not Disturb lets through (on Android
  11 and later, all its active schedules together). Media
  anywhere but the phone's speaker, or silenced, and the backup tone rings
  instead, for the rest of the ring: Android plays the alarm stream from the
  speaker as well as the headphones. The video stops (or does not start), the
  YouTube app is paused, and the media volume is left alone. Each output has
  its own media volume, and only the one media plays on can be set; and
  while Do Not Disturb silences media, Android ignores a new media volume
  without a word. So a volume set at ring start goes back once media plays on
  the speaker again and Do Not Disturb lets it through: `MediaVolume` keeps
  it in the store and looks again every 30 seconds the phone is awake, from
  an AlarmManager booking, since Android freezes an app within seconds of its
  leaving the screen and no callback reaches it then. A volume changed in the
  meantime stays as it is.
- **The player can die.** WebView plays the video in a process of its own, and
  an app that does not handle the end of that process is ended with it. The
  alarm screen handles it (`onRenderProcessGone`): the video is dropped for
  the rest of the ring, as for headphones, and the backup tone rings. *Browse
  YouTube* handles it too, since an alarm can ring while it is open.
- **The app can die.** Whatever ends the app in mid-ring (a crash, an update of
  the app or of WebView), the ring has a guard: an exact alarm 30 seconds
  ahead, which the ringing service moves on every 10 seconds and Stop, Snooze
  and the ring limit cancel (`Ringer.guard`). It comes due only when nothing
  moved it on, and then the alarm rings again, with the backup tone, since the
  player is the likeliest cause. That second ring has no guard: Android starts
  nothing for an app that crashes twice within a minute. A force stop cancels
  the app's alarms, the guard with them. When the app starts again it also
  looks for a media volume that a cut-off ring left behind, unless the ringing
  service is there to put it back itself (`MediaVolume.bookAgain`).
- **After a reboot.** Alarms are stored in device-protected storage and the
  receivers are direct-boot aware, so an alarm still rings after an overnight
  update reboot, before the first unlock. The video player (WebView) cannot run
  before the first unlock, so that ring uses the backup tone, to its end.
- **A ring that passed unheard** (the phone was off, the clock jumped, or a
  force stop removed the booking) and is at most 30 minutes late is booked
  again for its own time, which AlarmManager fires at once. The ring then
  starts from an alarm broadcast: Android 15 and later refuse a media
  foreground service started from the boot broadcast, and a delivery that was
  still on its way is replaced, not doubled. Older than 30 minutes, it does
  not ring, and Settings' *Last alarm* says it was missed.
- Between the alarm broadcast and the ringing service holding its own wake
  lock, a short wake lock keeps the phone from falling back asleep. If Android
  refuses to start the service at all (Android 12 with exact alarms switched
  off, say), a "could not ring" notification says so, with the one sound the
  app can still make.
- **Notifications switched off** hide the ringing notification and its
  full-screen intent. So does its category (*Ringing alarm*) by itself, when
  it is off, silent or without *Pop on screen*: Android opens a screen only
  for a notification of high importance. The app warns of either. Opening Clip
  Alarm while an alarm rings always goes to the alarm screen, so Stop and
  Snooze stay within reach.
- **Ring limit.** After a set time (default 10 minutes) the alarm stops by
  itself, and Settings' *Last alarm* says so.
- **Two notifications, no more.** The ringing one has to be there: Android
  runs a service in the background only with its notification, whose
  full-screen intent is also what opens the alarm screen on a locked phone.
  "Could not ring" replaces an alarm that Android refuses. Notices for a
  snoozed, a missed and a timed-out alarm went after 0.13: the alarm list
  shows and cancels a snooze, and *Last alarm* tells the rest.
- Times are kept as hour and minute in the phone's time zone, and the next
  ring is recomputed after a time change, a time zone change, a reboot, and an
  app update. A time that falls in a daylight-saving gap rings later by the
  length of the gap (02:30 on a 02:00→03:00 night rings at 03:30).

## 4. Playing the video, and Premium

### 4.1 In-app player (default)

`RingActivity` shows the video with YouTube's official IFrame Player API in a
WebView (`VideoPlayer`). This works on the lock screen, and the app has fine
control over the volume.

- The page is loaded with an `https://app.clipalarm/` base address, so the
  player receives a Referer identifying the app (YouTube refuses embeds with no
  Referer, error 153).
- Volume: Android reports how loud each step of the media volume is on the
  speaker (`getStreamVolumeDb`; the standard curve runs from -58 dB at 1 % of
  the range through -40 dB at 20 % and -17 dB at 60 % to 0 at the top, so the
  steps are already close to even in decibels). The alarm's levels are read on
  that curve, and the ring follows a straight line in decibels from the start
  level to the top. When the alarm screen shows, the media volume is set to the
  first step at or above the top level, and the player's own volume
  (`setVolume`, a plain gain) follows the line under it. A phone in use, which
  shows the heads-up only, keeps its volume. YouTube takes whole numbers only
  (10.5 is 10, 0.5 is silence), so the quietest it plays is 1, 40 dB under that
  step, and the lowest numbers are coarse steps (1 to 2 is 6 dB, 2 to 3 is
  3.5 dB).
  The line starts no lower than that floor, so a start further down begins
  there, in the app and in the YouTube app alike (5 % to 100 %: -40 dB, step 3,
  not step 1): a video moved to the YouTube app keeps its loudness. Before
  0.13 the YouTube app took the line from the start level itself, up to 13 dB
  under what the app had played. The phone's media volume goes back to what
  it was once the ring's video is quiet (`MediaVolume`): WebView lets its
  sound out for up to 0.25 s after the alarm screen destroys it, and a player
  that loses the audio focus is faded out for about 2.4 s before it is told to
  pause, so the YouTube app gets a pause key first. The volume waits for
  Android's list of playing media players to empty, at most 3 s; that list
  does not say whose a player is, so another app's music makes it wait the
  3 s. The ringing service stays until the volume is back: Android 17 ignores,
  without a word, a volume set by an app with nothing on screen and no
  foreground service (Android 16 only logs it: `dumpsys audio`, "AudioHardening
  … would be ignored"). A volume that goes back later starts the service again
  for that moment. For apps that target Android 17 a service started by an
  alarm no longer counts, so this app targets 16: targeting 17 would take the
  volume at ring start, and the YouTube app's ramp, out of its hands. Before 0.12 the media volume sat at the top step and the player went
  from start/top to 100 %, which started louder than the slider's start level
  and did not match the YouTube app's ramp.
- The video starts muted (`mute: 1`). When the player becomes ready, YouTube
  still has the volume it stored last time (100 after a ring that reached the
  top) and takes a new one only up to 2 seconds later; a phone that starts
  playback sooner (the Galaxy S23: 0.4 s after ready) played that first moment
  at full volume. From ready on, one loop on the page checks YouTube's volume
  every 0.1 s and puts the ramp's back whenever they differ; the ramp's changes
  from the app reach YouTube the same way. The page unmutes once YouTube
  reports the ramp's volume (or after 3 seconds regardless, so it is never
  left silent), and reports "playing" only from then on, so the backup tone
  stops only on a video that can be heard. Unmuting raises a volume under 5
  to 5 (YouTube's own floor), so the page sets the ramp's volume again
  straight after, without waiting for the loop.
- When the video ends, it starts again from the chosen start time.
- With no connection at ring time (a phone just out of a long sleep may need
  a few seconds to reconnect Wi-Fi), the backup tone plays, and the player
  loads again as soon as Android reports a working connection, and every 15
  seconds meanwhile; the video takes over when it starts. The same for
  YouTube's player error 5, and for a page whose player is not ready 30
  seconds after it loaded. A video that cannot play at all (removed, or not
  allowed in other apps) is not tried again.
- The player follows YouTube's rules for embeds: it is fully visible when it
  autoplays, and ads and player controls are left alone. If you leave the
  alarm screen without stopping the alarm, the video stops and the backup tone
  plays until you stop it from the notification. The power button does not
  count as leaving: like Back, it does not end the alarm, and the screen
  turns straight back on (a short screen wake lock), so the video goes on.
  YouTube ignores "play" in a page that does not show, and Android starts the
  alarm screen a moment (0.1 s) before its page counts as visible. So the page
  remembers that the video is to play, and says it again once it shows.
  Dark mode, text size, language or rotation changing in mid-ring leave the
  alarm screen and its video as they are (`configChanges`); what Android
  rebuilds the screen for all the same counts as leaving it and coming back.

**Premium in the in-app player.** YouTube skips ads in embedded players when
the player can see a signed-in Premium session (YouTube cookies). The app has
its own sign-in: *Settings → YouTube account → Sign in* opens YouTube in an
in-app browser that shares its cookies with the alarm player. The settings
screen shows whether the app is signed in, and *Sign out* deletes the cookies.

**Caveat.** Google's policy is to refuse Google sign-in inside in-app
browsers ("This browser or app may not be secure"). Whether it refuses on a
given phone is up to Google. The app does not disguise itself as a browser to
get around this. If Google refuses, use the YouTube app player below.

### 4.2 YouTube app player (Premium for sure)

Per alarm, *Play in: YouTube app*. The video plays in the official YouTube
app, which is already signed in to your account, so Premium applies and there
are no ads.

- Android lets the YouTube app show only after the phone is unlocked. So:
  - **Phone unlocked** when the alarm rings: the YouTube app opens straight
    away.
  - **Phone locked**: the alarm screen plays the video in the in-app player
    meanwhile, with a *Continue in YouTube* button. As soon as you unlock
    (fingerprint or face, while the alarm screen is showing), the video moves
    to the YouTube app at the same position.
  - **Unlocked with the alarm screen left** (Home on the lock screen, say): the
    backup tone rings on. Android opens another app only from a screen that
    shows, and says nothing when it does not; the video moves once the alarm
    screen is opened again, from the notification.
- Volume: the app cannot reach the YouTube app's own player volume, so it
  ramps the phone's media volume one step at a time instead: the step nearest
  the same straight line in decibels, so the steps come about evenly (about
  15 steps on most phones, 3 to 7 dB apart; coarser than in-app, still
  steady), and a video moved from the app's player mid-ring keeps its
  loudness to within half a step. Before 0.12 the steps followed percentages
  of the range on a curve already counted in decibels, so they crawled for
  the first half of the ramp and rushed through the rest (5 % to 60 % over
  two minutes: step 2 at 34 s, step 3 at 59 s, then six steps in the last
  minute).
- Snooze and Stop stay available in the notification. Either pauses YouTube
  (`YouTubeApp`: a pause key, then the audio focus) and puts the media volume
  back. YouTube takes neither while it still opens and loads the video, and
  would begin to play once the alarm is over. So if no media plays yet, the
  ringing service stays, without its notification, for up to 30 seconds after
  YouTube was opened, and pauses what begins to play, over and over until that
  has held for 2 seconds: YouTube can miss a pause in the moment a video
  starts. With
  *Solve a sum to stop* the notification has only Snooze: unlocking still
  hands the video to YouTube, and stopping the alarm takes the sum on the
  alarm screen (the notification opens it).
- YouTube shows a video that it has open already the way it was left: paused,
  after a snooze or since the day before. So as long as nothing plays, the app
  sends it a play button, every 2.5 seconds for up to 30 seconds after it was
  opened. The button goes to YouTube alone, as a broadcast that YouTube takes
  from headphones: Android's own play key would start whichever app played last.
- If no media is playing 40 seconds after the handoff (no network in the
  YouTube app, say), or for 20 seconds later on, the backup tone starts; it
  stops as soon as media plays again.
- Without the YouTube app installed, the video plays in Clip Alarm and the
  alarm screen says so.
- The YouTube app does not loop the video: when it ends, YouTube's autoplay
  moves on to another video, or, with autoplay off, playback stops and the
  backup tone starts 20 seconds later. Choose a video longer than the time
  you usually take to stop the alarm.

## 5. Choosing the video

- **Share** from the YouTube app (or any app sharing a YouTube link) to Clip
  Alarm: a small chooser offers *New alarm* or one of the existing alarms.
- **Paste a link**: `youtube.com/watch?v=`, `youtu.be/`, `/shorts/`,
  `/live/`, `/embed/`, `m.` and `music.youtube.com`, with `t=90`, `t=1m30s`
  or `start=`.
- **Browse YouTube**: an in-app browser on `m.youtube.com`; when the page is a
  video, *Use this clip* takes it. Above the page, a search box takes words
  (YouTube's results for them) or a link (its video, at its start time), and
  chips search in one tap: *All* is YouTube's home page, *Piano*, *Nature*
  and *Lo-Fi* look for wake-up piano, morning birds and morning lo-fi.
- The title and channel come from YouTube's public oEmbed endpoint (no API
  key). *Test* plays the alarm now, with its ramp, from the editing screen.
- The list and the editor show the video's thumbnail, YouTube's public
  320×180 image (`i.ytimg.com/vi/<id>/mqdefault.jpg`), downloaded once into
  the app's cache folder.

## 6. Screens

The look comes from the Google Stitch project *Clip Alarm Android App*: its
design system and mockups (the list, editor, settings and browse screens as
"Dark Celestial") are copied into [stitch/](stitch/), with the sample photos
left out (gray boxes stand in for them). The app uses the design's colors (a
pearl-gray page, silver cards and smoky-blue tonal layers with slate-blue
buttons; a misty slate in dark mode, following the phone's setting), its
type scale and fonts, rounded cards and pill buttons. Every screen has its
own header in place of an action bar. Two more takes on the alarm list
(Coral Dusk, a warm dark theme with large thumbnails, and Celestial Sketch, a
light one over a drawn night sky) are kept beside the mockups and not used.

Behind every screen but the alarm's own is the page's pattern: moons,
planets, suns and stars in fine lines on the page's color, a light and a
dark tile (1024 px, in `drawable(-night)-xxhdpi`, so about 340dp) repeated
from the window's corner and still while the content scrolls, under a 12%
wash of the page's color. The screens run edge to edge: the pattern goes on
under the status bar, and the bar along the bottom (*Add alarm*; *Cancel*,
*Test*, *Save*; *Use this clip*) keeps its own color down under the
navigation bar, without Android's veil behind the three buttons, or sits on
the keyboard when one is open. (Android 10 keeps the screens between its bars.) Headers are
transparent. Cards and groups of settings are 65% of their color over the
pattern blurred by 2dp, as the mockups' backdrop blur has it, with a 1dp edge
in the outline color at 40% (45% in dark mode, `card_border`): the tone
alone barely set them apart from the pattern. Android cannot
blur what lies behind a view in its own window, so each card draws a blurred
copy of the tile (`drawable(-night)-nodpi/celestial_frost`, made by
[tools/celestial/frost.py](../tools/celestial/frost.py), stored at half
size) at its own place on the page, and draws it again whenever the card
moves, a scroll included (`Frost.java`): the same picture, with no blurring
while the app runs.

The fonts are bundled: **Fraunces** for screen titles and alarm times,
**Plus Jakarta Sans** for everything else. They are static cuts of the
Google Fonts variable files, Latin letters only (about 190 KB in all), with
their OFL licenses in the APK's `assets/licenses/`;
[tools/fonts/build_fonts.py](../tools/fonts/build_fonts.py) rebuilds them
the same, byte for byte. Text in other scripts uses the phone's fonts.

- **Alarms**: a card per alarm (time in large Fraunces figures, days and
  label, switch, the video's thumbnail and title; an alarm that is off steps
  down to the page's color, with muted text), the time until the next alarm, a red card for
  each setting the alarms need and lack, and a full-width *Add alarm*. A
  long press on an alarm opens its options: *Cancel snooze* while it is
  snoozed, *Skip next ring* (a repeating
  alarm that is on; the ring after it rings as usual, the row says "skips
  Mon", and *Don't skip* takes it back; a new time or days, or the switch,
  clears it; the skip is kept as the ring's date, so after a time-zone
  change Monday's ring is still the one skipped), *Test*, *Duplicate* (the
  editor, as a new alarm with
  everything copied) and *Delete* (asks first).
- **Edit alarm**: cards for the time (hour and minute boxes with arrows; a
  tap on a box types the number, with only keys that keep it a time, and a
  full hour moves on to the minute; a drag up or down on a box steps it, one
  step per 12dp with a tick), the *Repeat* line naming the
  chosen days ("Once", "Mon–Fri", "Sat, Sun", "Every day"; three or more
  days in a row as a range, here and in the list) over the day buttons, and
  the label; the video
  with *Browse YouTube* and *Paste link*, and its start time; *Play in*
  (this app or the YouTube app); fade-in, start and top volume; snooze
  length, vibration and *Solve a sum to stop*. *Cancel*, *Test* and *Save* along the bottom,
  *Delete alarm* (red, with a trash-can icon) centered under the last card.
- **Alarm screen**: always dark, and upright on a phone: a large clock, label and video title, the
  video in a rounded 16:9 frame (never under 200dp), a status line, *slide
  to stop*, and under it *Snooze · 10 min* and *YouTube* (Continue in
  YouTube) as pills, each shown only when it applies. Slide to stop is a red
  handle on a dark track with *Slide to stop* and three chevrons: slid at
  least 70% of the way and let go it stops the alarm, let go sooner it
  slides back, and a tap only nudges it. It follows the finger that took it
  and no other. Screen readers see a *Stop alarm*
  button. Right to left it starts at the right and slides leftward. The
  volume keys snooze, as *Snooze* does; with snooze off they nudge the
  slider. Either way they do not change the volume here. Only this screen
  hears them: with the screen off or another app in front, the phone's own
  volume handling applies. For an alarm with *Solve a sum to stop*, the slide
  brings up a sum of two numbers from 12 to 89 (neither a multiple of ten)
  and a phone keypad (left to right in every language) in the slider's
  place; the label, video title and status line make way and the clock
  shrinks, so the player keeps its 200dp. Typing as many digits as the
  answer has checks it: right stops the alarm, wrong shakes the sum and
  clears it. The sum and its hint are read out by screen readers as they
  change, and a keyboard's digits type too. Snooze stays, and the ringing
  notification has no Stop.
- **Settings**: YouTube account (signed in or not, sign in, switch, sign
  out), ring limit (a tonal pill that opens a list), backup tone (Android's
  sound picker), a row for each phone setting alarms need (notifications,
  full-screen alarms, exact alarms, battery optimisation): green with a
  check mark when allowed, red with *Fix* when not; *Last alarm*, what the
  last alarm (not a Test) did: when it rang, the phone's state then (screen,
  lock, unlocked since a restart, notifications off or silent, full-screen
  alarms off, connection) and each change of what
  played, with the time into the ring and why the backup tone played, or
  that it was missed or could not ring, as selectable text; and the version.
- **Browse YouTube**: the search box and chips over YouTube's mobile site,
  and *Use this clip* with a check mark (see 5).
- **Home-screen widget** (*Next alarm*, 3×1, resizable; not in the
  mockups): a silver card with the next ring's time, and beside it *Next
  alarm* over the day and label ("Mon · Weekend", with *Snoozed* for a
  snoozed ring), or *No alarm is on.*; a tap opens the alarm list. It names
  the day of the week, not "tomorrow" or "in 8 h", so it is never out of
  date and needs no timed updates: the app updates it whenever it books or
  cancels an alarm (an edit, a switch, a ring, a snooze, a reboot or a
  clock change) and when the language changes. Launchers draw widgets in
  the phone's fonts, not the app's, so the time is in the phone's serif,
  the nearest to Fraunces.

Where the app differs from the mockups, on purpose: the alarm screen's
clock is twice the mockup's size; the editor's time boxes have arrows, take
typing and step when dragged, and the box being typed in takes the
highlight (the mockup shows only the numbers, the hour highlighted); the app
says "video" where the mockups say "clip", except in Browse YouTube; touch
targets are at least 48dp; there is no light/dark toggle in the app, it
follows the phone; the account card shows no name or email, which the app
cannot see; when a switch is on in light mode its track takes the primary
color, since the mockup's white on lavender is hard to see. On the alarm
screen, a tap on the slider does not stop the alarm (the mockup's does), so
a hand that lands on the screen in the dark cannot end it, and Snooze reads
"10 min", not "10m", as elsewhere in the app. Browse YouTube has no list of
suggested clips: the mockup's list needs the YouTube Data API and a key, so
the chips search YouTube's own site instead.

Where the fonts differ: Fraunces has no tabular figures, so times keep the
font's own digit widths (the editor's time boxes are wide enough not to
shift as the numbers change); the video's start time uses the phone's monospace font in place of
Source Code Pro; Android's own dialogs (ring limit, sound picker) keep the
phone's fonts.

## 7. Permissions

| Permission | Why |
|---|---|
| `INTERNET` | the video, the title lookup, thumbnails |
| `ACCESS_NETWORK_STATE` | load the video again as soon as a connection works |
| `USE_EXACT_ALARM` / `SCHEDULE_EXACT_ALARM` (≤ API 32) | ring on time |
| `USE_FULL_SCREEN_INTENT` | the alarm screen over the lock screen |
| `POST_NOTIFICATIONS` | the ringing notification, which opens the alarm screen (asked at first start) |
| `FOREGROUND_SERVICE`, `…_MEDIA_PLAYBACK` | keep ringing in the background |
| `WAKE_LOCK`, `VIBRATE`, `RECEIVE_BOOT_COMPLETED` | wake up, vibrate, survive reboots |

On Android 14+ the full-screen permission can be off for sideloaded apps; the
app checks `canUseFullScreenIntent()` and links to the setting. Without it a
ring on a locked phone is only a notification: the screen stays dark, Android
also refuses the service's own attempt to open the alarm screen (a background
activity start), and the backup tone rings until the phone is unlocked and the
alarm opened. Android 17 on the Galaxy S23 had it off for this app, installed
from a file. Whether that Android also makes the switch a *restricted setting*
for such apps is not confirmed (no "Allow restricted settings" in App info's ⋮
menu there). If it does, App info → ⋮ → *Allow restricted settings* lifts it
once the switch has been tried. The warning on the alarm list and the note
under Settings' checks say so and open App info; the Last alarm report says
"full-screen alarms off".

## 8. Not done, on purpose

- No disguising the in-app browser as Chrome to get past Google's sign-in
  block, and no copying cookies out of other apps.
- No downloading or caching of YouTube videos (YouTube's terms forbid it), so
  the video needs a network connection at ring time.
- No playlists yet (one video per alarm).

## 9. Status

Built in steps, one commit each. See `CHANGELOG.md` for what each change
did and how it was checked. First release: index 1, v0.1
(`releases/clip-alarm-001-v0.1.apk`).

Checked on emulators (Android 14 with WebView 113; Android 16 with WebView
153 and the YouTube app): rings on time, wakes the screen and shows over a
PIN lock; the video plays in the app with the ramp; the YouTube app mode
hands the video over after the unlock, at the moment it had reached; snooze,
stop and the ring limit work; the backup tone takes over when offline, on a
player error, when the screen is left, and when nothing plays after a
handoff; a ring that passed during a force stop or a boot is delivered
once.

Not checkable here, to try on the phone (Galaxy S23):

- **Signing in to YouTube inside the app** (Settings → YouTube account). Google
  may refuse sign-in in an embedded browser. If it does, use *Play in: YouTube
  app*: it plays with the account of the YouTube app, so Premium means no ads.
- **Samsung's own settings**: allow the app's full-screen notifications and
  exclude it from battery optimization (Settings in the app lists both), so
  Samsung's battery manager does not stop it overnight.
- A real night: a repeating alarm across a reboot, and the alarm over the
  Samsung lock screen.

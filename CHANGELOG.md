# Changelog

Every published APK is kept locally in `releases/` under its index, the
`versionCode` from [`version.properties`](version.properties):
`releases/clip-alarm-002-v0.2.apk` is index 2, version 0.2. The APKs are not
in Git; each release below lists its file and SHA-256. The app shows the
installed version in Settings, as "Version 0.2 (2)".

Changes not yet in a published APK are listed under *Unreleased*.

## Unreleased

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


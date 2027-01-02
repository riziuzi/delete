# Bamboo core tests

Schedule, sessions, study blocks, app blocking, check-in answers, the wake-up alarm and sleep, tried by themselves after every push to master that touches Bamboo.

They run in a workflow of their own, `.github/workflows/bamboo-core-tests.yml`. **They never stop the APK**: "Build Bamboo" does not know about them. The result is on the page of the run (GitHub, Actions, "Bamboo core tests"), with every failed case in words.

## Two halves

1. **Pretended phone** (`phone/`): Bamboo's own Kotlin code, 69 files of it, compiled together with small stand-ins for Android (alarms, notes, volume, Do Not Disturb, other apps, the clock). The clock is pretended too, so a whole day passes in a moment. The Kotlin compiler comes from Gradle's own folder; no Android build is needed.
2. **Real pages, with a finger** (`web/`): Bamboo's own pages in a real browser (Chromium, moved by Playwright), joined to the first half. A finger taps, holds and drags on the page, and the Kotlin code answers, as on the phone.

`web/edge.mjs` measures whether any word leaves the screen, on small and large phones and with short and very long subject names. The phone's own pages (check-in, alarm, sleep, blocked app) are measured the same way in `bamboo/src/test/java/com/riziuzi/bamboo/ui/EdgeTest.kt`.

Not in here: sound, voice, camera, push-ups, the look of real Android pages, and phones that close apps. The emulator tour of "Build Bamboo" and a real phone are for that.

## The result of a case

- **right**: it was played through, and what had to be true was true.
- **known**: it is wrong, and it is written down in `known-open.txt` with its number in the list of problems. It does not fail the run.
- **FAILED**: it is wrong and not in `known-open.txt`. The run turns red.
- **FIXED**: it stands in `known-open.txt`, but it is right now. Take the line out.
- **Open question**: nobody has decided what is right, or it is decided and not built yet. The run only tells what happens today.

## Switch a known open bug on

`known-open.txt` holds the state after the ten repairs of 1 January 2027, `known-open-build90.txt` that of the unchanged build 90.

Take a line out of `known-open.txt`. From then on the case has to stay right. To make all of them count once, start the workflow by hand with "strict" ticked, or run with `KNOWN=strict`.

## A rule that was chosen is not a bug

Many cases hold a rule that was chosen on purpose, for example: nobody answers a check-in, so the block ends, and what was answered before stays (C-08). When such a case fails, the code has changed, not the wish. Ask before changing the case.

A chosen rule can also be replaced by a newer decision, before the code follows. Such a case is written with `old(...)` and not with `case(...)`. It stands in the list of open questions as "Until now: ... Replaced: ...", it only tells whether the app still does it the old way, and it can never fail the run. On 1 January 2027 these are S-21, S-23, S-24 and S-31 (no answer used to end the whole session, now it ends only its own block), S-25, C-03, C-12, C-13 and C-19 (a spoken no used to count as not done) and S-26 (the next block after a stop by hand). When the new way is built, replace each of them by a case for the new rule.

## Run it by hand

```
./gradlew --version                 # once, gets Gradle
bash ci/core-tests/run.sh           # everything, about 3 minutes
ONLY=W-5,L- bash ci/core-tests/run.sh   # only the cases whose number begins like this
DIARY=1 ONLY=L-15 bash ci/core-tests/phone/run.sh   # with a diary of the pretended phone
```

## Write a new case

Pretended phone, in `phone/tests/`:

```kotlin
case("P-90", "A block of 45 minutes ends after 45 minutes") {
    phone("08:00"); plan(study("Maths", "09:00", "09:45")); go("09:46"); yes(running == null)
}
```

Page, in `web/schedule.mjs`:

```js
test('W-90', 'The plus, then Study block: a block appears', async h => {
  await h.start('08:00', [night('22:00', '06:00')]); await h.pen(); await h.press('[data-add]'); await h.press('[data-kind="focus"]');
  await sleep(900); await h.settle(); same(2, h.r.plan.length);
});
```

A file of the app that a new case needs goes into `phone/files.txt`. If it uses a part of Android that has no stand-in yet, add that to `phone/fake/`.

When the app's code starts to use a new part of Android, the first half stops with a compile error. That is no bug of the app: add the missing stand-in.

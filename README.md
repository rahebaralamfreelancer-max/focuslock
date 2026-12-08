<p align="center">
    <img src="focuslock%20logo.png" alt="FocusLock logo" width="120">
</p>

<h1 align="center">FocusLock</h1>

<p align="center"><b>Fewer Reels. Fewer Shorts. Your hours back.</b></p>

---

## About

**FocusLock** is a free Android app that helps you stop doomscrolling without deleting the apps you need.

- **Hides the Reels and Shorts buttons** in Instagram and YouTube
- **Sends you back** if a Reel or Short opens some other way, like from your feed, Explore or a link
- **Locks Instagram** during the hours you choose, like 10 PM to 7 AM. The hours can't be changed while the lock is on.

Your feed, DMs, stories and normal YouTube videos keep working.

## Privacy

- Never logs into your Instagram or YouTube account
- Never changes the Instagram or YouTube apps
- Has **no internet permission**, so nothing can ever leave your phone

## How it works

FocusLock uses Android's Accessibility feature to read the screen of Instagram and YouTube only. When the Reels viewer or Shorts player opens, it presses Back for you. It covers the Reels and Shorts buttons with a plain box that matches the app's colour, so tapping that spot does nothing.

---

## Build it yourself

### 1. Put the code on GitHub

1. Download or fork this repository.
2. Make sure the top level shows `.github`, `app`, `gradle`, `build.gradle`, `gradlew`, `settings.gradle` and this README.

**If the `.github` folder is missing** (no workflow appears in the Actions tab):
**Add file** → **Create new file** → type the name `.github/workflows/build.yml` → paste the contents of that file → **Commit changes**.

### 2. Let GitHub build the app (about 5 minutes)

1. Open the **Actions** tab. A build called "Build FocusLock" starts automatically.
2. **Green tick** means it worked. Click the run → scroll to **Artifacts** → download **FocusLock-app**.
3. **Red cross** means it failed. Click it → click the failed step → copy the red error text.

To rebuild without changing anything: Actions → Build FocusLock → **Run workflow**.

### 3. Install it on your phone

1. Get the downloaded zip onto your phone (log in to GitHub in your phone's browser and download it there, or use Google Drive).
2. Open the **Files** app, unzip it, and tap `app-debug.apk`.
3. Allow installs from that source when asked.
4. If **Play Protect** warns you: **More details** → **Install anyway**. It warns because the app isn't from the Play Store.

Updates install the same way, over the old version. Your settings are kept.

### 4. Switch it on

1. Open **FocusLock** → tap **Turn on blocker** → find FocusLock in the list → switch it on → **Allow**.
2. **Switch greyed out / "Restricted setting"?** Android does this for apps installed from a file:
   Settings → Apps → FocusLock → **⋮** (top right) → **Allow restricted settings** → then go back and switch it on.
3. **Stop your phone from killing it:** in FocusLock tap **Open FocusLock app settings** → Battery → **No restrictions / Unrestricted**.
   On Xiaomi, Redmi, POCO, Realme, Oppo or Vivo, also turn on **Autostart**.

### 5. Test checklist

- [ ] Instagram: the Reels button is covered and tapping that spot does nothing
- [ ] Open a Reel from your feed or Explore → you're sent back
- [ ] YouTube: the Shorts button is covered; opening a Short from Home → you're sent back
- [ ] Feed, DMs, stories and normal YouTube videos still work
- [ ] Switch your phone between light and dark mode → the cover still matches
- [ ] Set lock hours to start in 2 minutes → open Instagram after that → the "locked" screen appears
- [ ] During lock hours, the hours can't be changed
- [ ] Restart your phone → everything still works

### 6. When an Instagram or YouTube update breaks it

1. In FocusLock, turn on **Debug mode**.
2. Open the screen that isn't being blocked (for example, the Reels tab) and wait 3 seconds.
3. Go back to FocusLock → **Show last recording** → **Copy**.
4. Use the recording to update the names in `app/src/main/java/com/focuslock/app/BlockerService.java`, in the section called **Screen element names**.
5. Turn debug mode off when you're done.

---

## Notes

- Hiding the button uses its English label ("Reels", "Shorts"). If your phone is set to another language, the Back-press still works, but the label in `BlockerService.java` needs changing for the button cover.
- You can always switch FocusLock off in Settings → Accessibility. It's a speed bump, not a prison.
- Files that matter most: `BlockerService.java` (the blocker), `Cover.java` (the box over the button), `MainActivity.java` (the settings screen), `Prefs.java` (saved settings and lock-hours maths).

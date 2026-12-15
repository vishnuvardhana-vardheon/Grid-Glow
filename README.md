# Grid Glow

A neon block-puzzle game for Android, written in Kotlin with Jetpack Compose and a custom real-time renderer.

Drag pieces onto an 8×8 board, fill rows and columns to clear them, and chain clears into combos.

## Features

**Gameplay**
- 4 modes: **Classic** (endless), **Blitz** (120 s, clears add time), **Daily Challenge** (same seeded pieces for everyone), **Adventure** (100 levels with target scores, move limits, obstacles and 1 to 3 stars)
- **Weekly Cup**: best Blitz score of the week, with its own leaderboard
- Combo system, multi-line bonuses, perfect-clear bonus
- Power-ups: **Bomb** (blast 3×3), **Rotate** (turn a piece), **Shuffle** (new tray). Earned in play, bought with coins
- Smart piece generator: difficulty rises with score, and at least one piece always fits when any could
- Second chance (revive) via rewarded ad or coins, once per game
- Auto-save and resume for Classic and Blitz
- First-run tutorial, 17 achievements, lifetime stats

**First launch**
- Animated sign-in screen: a 3D block cube assembles and tumbles. **Continue with Google** (Firebase Auth), or **Play as guest** (kept so Play reviewers and offline players can always get in)

**v3: engagement and clarity**
- **Gems**: sparkling collectibles inside pieces. Clear their line to collect them (+25 pts each), and they fly into the HUD. Every 15 gems fills a **gem chest** with a variable treasure (usually good, sometimes great)
- **Fever mode**: a ×5 combo triggers FEVER ×2 for 5 moves, with a golden board, rainbow frame and a faster music layer
- **Adventure v3**: a winding **Journey map**, gem-goal levels every third level, a "roller coaster" difficulty curve (a spike every 5th level, then a breather), automatically easier retries after repeated failures, and a **win streak** that grants a bonus bomb at 3+ wins
- **Goal gradient**: a live "🎯 N to beat your best" tracker and a near-miss result ("So close! Only N points…")
- **Hands-on coaching**: an animated hand demonstrates the first move on the real board, with no text walls
- **Block styles** (cosmetics): Glossy, Jelly, Neon, Crystal, with live previews in the shop
- **Simpler home**: one primary Play button, a single Journey card for "what's next", three one-tap modes, then the chest and missions. Rewards burst as coins that fly into your balance

**Progression (v2)**
- **Undo** and **Hint** power-ups. The hint uses a solver that ranks moves by line clears, edge contact and holes left. New players get free auto-hints after 12 s idle
- **Daily missions**: 3 per day (easy, medium, hard) with coin rewards and a bonus chest
- **Lucky Wheel**: a free spin daily plus up to 3 ad spins, with weighted prizes and a jackpot
- **Player XP and levels** with coin rewards, plus a power-up bundle every 5 levels
- Mid-game **NEW BEST** celebration with confetti
- Magnetic snapping, so near-miss drops still land

**Graphics and motion**
- New visual identity: rounded game fonts (Baloo 2, Baloo Tammudu 2 for Telugu, Fredoka for display), 3D "candy" buttons that sink on press with a glint sweep, glass cards, springy staggered entrances
- GPU aurora shader background (AGSL, Android 13+) with fallback gradients
- Cleared blocks swell, then shatter into tumbling glossy shards, with light beams racing along the cleared lines
- Slow-motion and a camera zoom punch on 3+ line clears, combo fire along the board edge, and score orbs that arc into the HUD
- Shimmer sweeps across placed blocks, lines one block from complete glow softly, and the board crumbles block by block at game over
- Custom renderer: glossy bevelled "3D" blocks with glow, cached as bitmaps for 60 fps
- Whole board tilts in 3D with the phone's gravity sensor (toggle in settings), and flips in when a game starts
- Cleared blocks spin out in 3D, staggered from the centre, with particle bursts, shockwave rings, screen shake and flashes
- Drag preview with snap ghost and glowing highlight of the lines about to clear
- Animated nebula and parallax starfield background, 6 colour themes

**Sound design (v2)**
- Stereo-panned effects: a block's sound comes from where it landed on the board
- Layered clears: a pentatonic chime that climbs with the combo, glass shatter, bass hit and whoosh
- Two adaptive music moods, calm menu and driving game: bass line, hats, sidechain-ducked pads, ping-pong delay, and a filter that opens with your combo
- Every sound is synthesised on device: no audio files
- Line-clear chimes climb a pentatonic scale as the combo grows
- Generative ambient music (pads, pluck arpeggio, soft kick, echo) whose intensity reacts to your combo
- Haptic patterns for pick-up, place, clear (scaled by lines) and bombs

**Retention**
- 7-day login reward calendar (day 7 jackpot) with optional ad to double
- Daily Challenge streaks, a gentle 7 pm reminder notification only if you haven't played that day
- In-app review prompt once players are engaged

**Monetisation**
- **Coins**: earned from games, achievements, daily rewards and rewarded ads. Spent on themes, power-ups and revives
- **AdMob**: banner on menus only (never over the board), interstitial at most every 3 games with a 150 s cooldown and never in a player's first 3 games, opt-in rewarded ads
- **Google Play Billing**: 3 coin packs, a one-time Starter Bundle and Remove Ads
- All prices and rewards tunable from **Firebase Remote Config** without an update

**Platform**
- Google sign-in (Credential Manager) with Firebase Auth, Firestore leaderboards (Classic, Blitz, Today, Weekly Cup, Adventure stars), cloud save
- Optional Google Play Games Services v2 achievements and leaderboards
- Firebase Analytics and Crashlytics
- Google UMP consent (GDPR / US states) with in-app privacy options
- In-app account deletion (Play policy)
- English, Hindi and Telugu
- Edge-to-edge, splash screen, adaptive and themed icon, target SDK 36

The app builds and runs without any of the cloud configuration below: it then uses Google's test ad IDs and plays offline.

## Building

CI builds automatically. Every push to `main` runs `.github/workflows/android.yml`, which runs the unit tests and produces:
- `GridGlow-vN.apk`: install directly on a phone
- `GridGlow-vN.aab`: upload to Play Console

Download them from the workflow run's **Artifacts** section. The version code is the run number, so every build can be uploaded to Play.

Locally (JDK 17 + Android SDK 36):

```bash
./gradlew testDebugUnitTest assembleDebug        # debug APK
./gradlew assembleRelease bundleRelease           # release APK + AAB (needs signing env vars)
```

## Setup checklist

Add these under **GitHub → Settings → Secrets and variables → Actions**.

| Secret | What it is |
|---|---|
| `KEYSTORE_BASE64` | Upload keystore, base64-encoded |
| `KEYSTORE_PASSWORD` | Keystore password |
| `KEY_ALIAS` | `upload` |
| `KEY_PASSWORD` | Key password (same as keystore password) |
| `GOOGLE_SERVICES_JSON` | Full contents of `google-services.json` from Firebase |
| `ADMOB_APP_ID` | `ca-app-pub-XXXX~YYYY` |
| `ADMOB_BANNER_ID` | Banner ad unit ID |
| `ADMOB_INTERSTITIAL_ID` | Interstitial ad unit ID |
| `ADMOB_REWARDED_ID` | Rewarded ad unit ID |
| `PLAY_GAMES_APP_ID` | Optional: Play Games Services project ID (numbers only) |

Optional repository **variable** `PRIVACY_POLICY_URL` (defaults to `PRIVACY.md` in this repo).

### Firebase
1. Create a Firebase project and add an Android app with package `com.vardheon.gridglow`.
2. Add the SHA-1 and SHA-256 of your **upload key** and of the **Play app signing key** (Play Console → Test and release → App integrity).
3. Enable **Authentication → Google**, **Firestore**, **Remote Config**, **Crashlytics**.
4. Download `google-services.json` and paste its contents into the `GOOGLE_SERVICES_JSON` secret.
5. Deploy `firestore.rules`: paste into Firestore → Rules, or run `firebase deploy --only firestore:rules`.

### Play Console in-app products
Create these one-time products (IDs must match):

| Product ID | Contents | Suggested price (INR) |
|---|---|---|
| `coins_small` | 500 coins | ₹19 |
| `coins_medium` | 1,500 coins + 2 bombs | ₹49 |
| `coins_large` | 5,000 coins + 6 bombs | ₹129 |
| `starter_bundle` | 1,200 coins + 3 bombs, once | ₹29 |
| `remove_ads` | Removes banner and interstitial ads | ₹99 |

Coin packs are consumed after granting; Starter Bundle and Remove Ads are permanent and restored on reinstall.

### Remote Config keys (all optional)
`interstitial_every_games`, `interstitial_cooldown_sec`, `reward_ad_coins`, `price_bomb`, `price_rotate`, `price_shuffle`, `price_revive`, `price_theme_<id>` (aurora, sunset, candy, emerald, frost), `login_day_1` … `login_day_7`, `achievement_coins`, `max_game_coins`.

### Play Games Services (optional)
Create achievements and leaderboards in Play Console, export **games-ids.xml** (Get resources), and save it as `app/src/main/res/values/games-ids.xml`. Names the game looks for: `achievement_first_clear`, `achievement_combo3`, … (the IDs in `Achievements.kt`) and `leaderboard_classic`, `leaderboard_blitz`, `leaderboard_adventure_stars`.

## Project layout

```
app/src/main/java/com/vardheon/gridglow/
  game/     GameEngine (rules, scoring, generator, levels), Shapes
  render/   GameView (renderer, input, motion), BlockPainter, Effects, Themes
  audio/    SoundEngine (synth SFX + generative music), Haptics
  ui/       Compose screens: Home, Game, Levels, Shop, Leaderboard, Achievements, Settings
  ads/      AdMob + UMP consent
  data/     Prefs, Economy, Billing, Achievements, Reminders
  online/   Firebase auth/leaderboards/cloud save, Remote Config, Analytics, Play Games
```

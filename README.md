# NativePHP Wear OS Companion (`mgahed/nativephp-wear-os`)

A reusable **NativePHP Mobile** plugin that adds an **Android Wear OS** companion app (`:wear` Gradle module) to any Laravel / NativePHP Mobile project, powered by **Jetpack Compose for Wear OS**, **Wear OS Tiles**, and Google's **Wearable Data Layer API**.

---

## Why This Architecture?

NativePHP Mobile bundles a compiled PHP runtime (`libphp.a`) for `arm64-v8a` phones, whereas many Wear OS smartwatches (including **Samsung Galaxy Watch 7 `SM_L310`**) run a 32-bit `armeabi-v7a` userland and have tight RAM/battery budgets.

Instead of embedding PHP on the watch, `mgahed/nativephp-wear-os`:
1. Keeps **PHP & Laravel on the phone (`:app`)**.
2. Generates a lightweight, pure **Kotlin + Jetpack Compose for Wear OS** companion module (`:wear`) with **zero PHP/NDK dependencies**.
3. Syncs declarative JSON screens, theme colors, and live state from PHP to the watch over **Wearable `DataClient` + `MessageClient`**, and routes watch tap/counter actions back to Laravel.

---

## Target Devices & Requirements

| Component | Target / Requirement |
|---|---|
| **Watch OS** | Wear OS 3.0+ (`minSdk = 30`, `targetSdk = 34`, `compileSdk = 36`) |
| **Watch CPU ABIs** | All Android ABIs — **`armeabi-v7a`** (e.g. Galaxy Watch 7 `SM_L310`), **`arm64-v8a`**, `x86`, `x86_64` |
| **Phone Android** | Android 10+ (`minSdk = 29`) with Google Play Services (`play-services-wearable:18.2.0`) |
| **PHP / Laravel** | PHP `^8.3`, `nativephp/mobile` `^3.0 \| ^4.0` |
| **iOS** | Manifest declares `min_version: 18.0` for NativePHP plugin validation; Wear OS features are Android-only |

---

## Features

- **Zero-Kotlin Declarative Watch UI:** Push `info`, `list`, `counter`, `deck`, and `compass` screens directly from PHP via `WearOs::syncScreens()`.
- **Two-Way Real-Time + Offline Sync:**
  - **Phone → Watch:** Non-blocking background sync via `DataClient` (persisted state) + `MessageClient` (instant push when connected).
  - **Watch → Phone:** Dispatches `WatchActionReceived` live when the phone app is open, and queues actions in `SharedPreferences` when the phone app is closed so `WearOs::flushPendingActions()` replays them on next open.
- **Wear OS Tile (`NativeWearTileService`):** Glanceable watch Tile (like a mobile home-screen widget) automatically populated from your primary screen, supporting a compact **2×3 pill grid** (up to 6 items) with `highlighted` item emphasis and auto-refresh on data change.
- **Native Watch Gestures & Navigation:**
  - `SwipeDismissableNavHost` for native Wear OS swipe-right back navigation on every screen.
  - Rotary crown / touch bezel scrolling (`onRotaryScrollEvent`) on `list` and `info` screens.
  - `VerticalPager` on `deck` screens so horizontal swipe-to-dismiss back gestures remain unobstructed.
  - Accessibility & primary-key focus (`KEYCODE_DPAD_CENTER`, `KEYCODE_ENTER`, `KEYCODE_SPACE`, `KEYCODE_MEDIA_PLAY_PAUSE`) for Wear OS Universal Gestures / Double Pinch on `counter` and `deck` screens.
- **Automatic Branding & Signing Sync:**
  - Copies `mipmap-*/ic_launcher*` and `drawable/ic_launcher*` from `:app` into `:wear`.
  - Syncs `applicationId`, `versionCode`, `versionName`, and `release` `signingConfigs` from `:app/build.gradle.kts`.

---

## Installation

### 1. Local Path Repository (Development)

In your NativePHP project's `composer.json`:

```json
{
    "repositories": [
        {
            "type": "path",
            "url": "../nativephp-wear-os",
            "options": {
                "symlink": false
            }
        }
    ],
    "require": {
        "mgahed/nativephp-wear-os": "@dev"
    }
}
```

Then install:

```bash
composer require mgahed/nativephp-wear-os:@dev
```

*(Once published to Packagist, omit the `repositories` block and run `composer require mgahed/nativephp-wear-os`.)*

### 2. Register the Plugin in `NativeServiceProvider`

Add `WearOsServiceProvider` to `app/Providers/NativeServiceProvider.php`:

```php
public function plugins(): array
{
    return [
        // ...
        \Mgahed\NativeWearOs\WearOsServiceProvider::class,
    ];
}
```

### 3. Publish Configuration (Optional)

```bash
php artisan vendor:publish --tag=native-wear-os-config
```

This creates `config/native-wear-os.php`:

```php
return [
    'app_name' => env('WEAR_OS_APP_NAME'),

    'theme' => [
        'background' => '#061510',
        'surface'    => '#0E2920',
        'primary'    => '#22C55E',
        'accent'     => '#F59E0B',
        'on_surface' => '#F8FAFC',
        'muted'      => '#94A3B8',
    ],

    'default_screens' => [
        [
            'id' => 'home',
            'title' => 'Connected',
            'subtitle' => 'Open phone app to sync',
            'type' => 'info',
            'body' => 'Waiting for data from your phone app.',
        ],
    ],
];
```

`default_screens` is bundled into `:wear/src/main/assets/default_config.json` during `pre_compile` so the watch displays clean UI immediately on first launch before the phone syncs.

---

## Usage Guide

### 1. Syncing Declarative Screens (`WearOs::syncScreens`)

Use `Mgahed\NativeWearOs\Facades\WearOs` to push your watch UI from anywhere in PHP (recommended: build heavy payloads in a background `AsyncTask` so phone UI navigation stays instant):

```php
use Mgahed\NativeWearOs\Facades\WearOs;

WearOs::syncScreens([
    // ...screens (see types below)
]);
```

#### Screen Type: `list`
Displays a scrollable `ScalingLazyColumn` of cards. Items can navigate to another screen (`navigate_to`), dispatch an action to the phone (`action` + `payload`), and be marked `highlighted: true` (emphasized in the Wear OS Tile).

```php
[
    'id' => 'schedule',
    'title' => 'Today Schedule',
    'subtitle' => 'Next: Standup 10:00',
    'type' => 'list',
    'items' => [
        [
            'title' => 'Standup',
            'subtitle' => 'Next',
            'badge' => '10:00',
            'highlighted' => true,
        ],
        [
            'title' => 'Review',
            'badge' => '14:00',
            'navigate_to' => 'review_details', // Opens screen with id 'review_details'
        ],
        [
            'title' => 'Ping Phone',
            'action' => 'ping.send',
            'payload' => ['source' => 'watch'],
        ],
    ],
]
```

> **Tip:** Set `'in_menu' => false` on sub-screens opened via `navigate_to` so they don't appear in the watch's root menu.

#### Screen Type: `counter`
Displays a circular progress ring (`CircularProgressIndicator`) with a large count readout and a primary action button. Tapping sends `action` with `['screen_id' => ..., 'count' => ...]` to the phone.

```php
[
    'id' => 'water',
    'title' => 'Water Intake',
    'subtitle' => '4 / 8',
    'type' => 'counter',
    'count' => 4,
    'target' => 8,
    'action' => 'water.increment',
    'label' => '+1',
]
```

#### Screen Type: `deck`
Displays a vertical swipeable deck (`VerticalPager`) of scrollable cards with per-card counters. Automatically opens on the first incomplete card and advances to the next card upon completion.

```php
[
    'id' => 'flashcards',
    'title' => 'Daily Review',
    'subtitle' => '1 / 5',
    'type' => 'deck',
    'in_menu' => false,
    'cards' => [
        [
            'id' => 'card_1',
            'title' => 'Card 1',
            'text' => 'Longer scrollable body text goes here.',
            'count' => 3,
            'target' => 3,
            'mode' => 'decrement', // 'decrement' (counts down to 0) or 'increment' (counts up to target)
            'action' => 'card.tap',
            'payload' => ['card_id' => 1, 'target' => 3],
        ],
    ],
]
```

#### Screen Type: `compass`
Uses the watch's `Sensor.TYPE_ROTATION_VECTOR` magnetometer/orientation sensor to point a compass needle toward `target_bearing` (degrees clockwise from True North) and highlights when aligned within ±10°.

```php
[
    'id' => 'waypoint',
    'title' => 'Target',
    'subtitle' => '135° SE',
    'type' => 'compass',
    'target_bearing' => 135.4,
    'target_label' => '12.5 km',
]
```

#### Screen Type: `info`
Displays a scrollable title, subtitle, and centered body text.

```php
[
    'id' => 'about',
    'title' => 'Status',
    'subtitle' => 'All systems ready',
    'type' => 'info',
    'body' => 'Synced from your phone app.',
]
```

---

### 2. Receiving Watch Actions on the Phone (`WatchActionReceived`)

When the user taps a `counter`, `deck` card, or `list` item on the watch, the phone receives `/nativephp/action` in `PhoneWearListenerService` and queues it into `SharedPreferences` (plus sends a wake-up signal if the app is in the foreground).

1. **Listen for the event in `AppServiceProvider::boot()`:**

```php
use Illuminate\Support\Facades\Event;
use Mgahed\NativeWearOs\Events\WatchActionReceived;
use Mgahed\NativeWearOs\Facades\WearOs;

Event::listen(WatchActionReceived::class, function (WatchActionReceived $event): void {
    match ($event->action) {
        'sync.request' => WearOs::syncScreens(/* ... */),
        'water.increment' => /* update DB & re-sync */,
        default => null,
    };
});
```

2. **Flush queued actions in NativePHP `NativeComponent` screens:**

Because NativePHP's native event bridge routes `#[On(...)]` to the active `NativeComponent` rather than Laravel's global `Event::listen`, add a listener on your screen (or shared trait) and call `WearOs::flushPendingActions()` on `mount()` / `onResume()`:

```php
use Mgahed\NativeWearOs\Events\WatchActionReceived;
use Mgahed\NativeWearOs\Facades\WearOs;
use Native\Mobile\Attributes\On;

#[On(WatchActionReceived::class)]
public function handleWatchAction(): void
{
    WearOs::flushPendingActions();
    // Refresh component state from DB if needed
}
```

---

### 3. Additional Helper Methods

```php
use Mgahed\NativeWearOs\Facades\WearOs;

// Push arbitrary JSON state to /nativephp/state
WearOs::syncState(['custom' => 'value']);

// Send a one-off message to all connected watches
WearOs::sendMessage('/nativephp/custom', ['hello' => 'watch']);

// List connected watches: [['id' => '...', 'displayName' => 'Galaxy Watch7', 'isNearby' => true]]
$nodes = WearOs::connectedNodes();

// Ask connected watches to open MainActivity
WearOs::launchWatchApp();
```

---

### 4. Wear OS Tile (`NativeWearTileService`)

The Tile is registered automatically in `:wear` and reads the **first screen** in `state.screens`:
- If `type === 'list'` with 4–6 items, it renders a compact **2×3 rounded pill grid** sized for circular screens, highlighting any item with `highlighted: true` (or a non-empty `subtitle`).
- If `type === 'list'` with 1–3 items, it renders stacked full-width cards.
- If `type === 'counter'`, it renders the current `count / target` readout.
- Whenever `WearOs::syncScreens()` updates the watch, `WatchStateStore` calls `TileService.getUpdater(...).requestUpdate(...)` to refresh the Tile automatically.

To add it on the watch: swipe to the end of your watch's Tiles and tap **+** to select your app's Tile.

---

## Building, Signing & Installing on a Watch

> **Important:** Google Play Services Wearable Data Layer (`DataClient` / `MessageClient`) **requires both the phone APK (`:app`) and watch APK (`:wear`) to have the exact same `applicationId` and signing certificate**.
> - **Debug:** Install debug builds on both phone (`php artisan native:run android <phone-udid>`) and watch (`php artisan native-wear-os:install <watch-udid>`).
> - **Release:** Build release APKs for both using the same keystore (`MYAPP_UPLOAD_STORE_FILE`, etc.), passing `--release` to `native-wear-os:install`.

### Artisan Commands

```bash
# Validate the plugin manifest
php artisan native:plugin:validate ../nativephp-wear-os

# Scaffold/sync nativephp/android/wear/ (also runs automatically during native:run / native:package pre_compile)
php artisan native-wear-os:prepare

# Build :wear:assembleDebug and install on a connected Wear OS watch via adb
php artisan native-wear-os:install <watch-adb-serial>

# Build and install release APK
php artisan native-wear-os:install <watch-adb-serial> --release

# Build a signed Wear OS App Bundle (.aab) for Google Play Console (Wear OS track)
# Uses :app's versionCode + 100000 so it never collides with the phone .aab
php artisan native-wear-os:bundle --output=dist
```

### Publishing to Google Play Console

1. In Google Play Console, enable the Wear OS form factor under **Test and release → Setup → Advanced settings → Form factors → Add form factor → Wear OS**.
2. Build your phone bundle with `php artisan native:package android --build-type=bundle`.
3. Build your watch bundle with `php artisan native-wear-os:bundle --output=dist` (outputs `dist/wear-release.aab`, signed with the same `MYAPP_UPLOAD_*` keystore and `applicationId` as `:app`, with a distinct `versionCode`).
4. Upload `dist/wear-release.aab` to the **Wear OS** release track in Play Console.

---

## License

MIT

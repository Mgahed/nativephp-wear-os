# NativePHP Wear OS Companion Plugin (`mgahed/nativephp-wear-os`)

A reusable **NativePHP Mobile** plugin that scaffolds and builds a native **Android Wear OS** companion module (`:wear`) using **Jetpack Compose for Wear OS** and **Wearable Data Layer** sync.

Because the `:wear` module has **no PHP/NDK dependency**, it runs natively on both **32-bit (`armeabi-v7a`, e.g. Galaxy Watch 7)** and **64-bit (`arm64-v8a`)** Wear OS watches.

## Installation (Local Path Repository)

In your NativePHP app's `composer.json`:

```json
{
    "repositories": [
        {
            "type": "path",
            "url": "../nativephp-wear-os",
            "options": { "symlink": false }
        }
    ],
    "require": {
        "mgahed/nativephp-wear-os": "@dev"
    }
}
```

Then register the plugin in `app/Providers/NativeServiceProvider.php`:

```php
\Mgahed\NativeWearOs\WearOsServiceProvider::class,
```

## Usage

### Sync Declarative Watch Screens from PHP

```php
use Mgahed\NativeWearOs\Facades\WearOs;

WearOs::syncScreens([
    [
        'id' => 'prayers',
        'title' => 'Today Prayers',
        'subtitle' => 'Next: Asr 15:10',
        'type' => 'list',
        'items' => [
            ['title' => 'Fajr', 'badge' => '04:45'],
            ['title' => 'Dhuhr', 'badge' => '11:58'],
            ['title' => 'Asr', 'badge' => '15:10'],
        ],
    ],
    [
        'id' => 'tasbeeh',
        'title' => 'SubhanAllah',
        'subtitle' => 'Tap to count',
        'type' => 'counter',
        'count' => 12,
        'target' => 33,
        'action' => 'tasbeeh.increment',
        'label' => '+1',
    ],
]);
```

### Listen for Watch Actions in Laravel

```php
use Illuminate\Support\Facades\Event;
use Mgahed\NativeWearOs\Events\WatchActionReceived;

Event::listen(WatchActionReceived::class, function (WatchActionReceived $event) {
    // $event->action === 'tasbeeh.increment'
    // $event->payload === ['screen_id' => 'tasbeeh', 'count' => 13]
});
```

## Building & Installing on Galaxy Watch / Wear OS

```bash
# Prepare :wear module (also runs automatically during native:run pre_compile)
php artisan native-wear-os:prepare

# Build :wear APK and install onto your connected Wear OS watch
php artisan native-wear-os:install adb-RFAX73QSS5F-UiTf1Y._adb-tls-connect._tcp
```

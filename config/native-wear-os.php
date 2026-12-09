<?php

return [
    /*
    |--------------------------------------------------------------------------
    | Watch App Display Name
    |--------------------------------------------------------------------------
    |
    | Shown in the Wear OS launcher. Defaults to APP_NAME when null.
    |
    */
    'app_name' => env('WEAR_OS_APP_NAME'),

    /*
    |--------------------------------------------------------------------------
    | Watch Theme Colors (Hex)
    |--------------------------------------------------------------------------
    */
    'theme' => [
        'background' => '#061510',
        'surface' => '#0E2920',
        'primary' => '#22C55E',
        'accent' => '#F59E0B',
        'on_surface' => '#F8FAFC',
        'muted' => '#94A3B8',
    ],

    /*
    |--------------------------------------------------------------------------
    | Default Offline Screens
    |--------------------------------------------------------------------------
    |
    | Bundled into the :wear APK so the watch shows useful UI immediately on
    | first launch before the phone app syncs live data.
    |
    */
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

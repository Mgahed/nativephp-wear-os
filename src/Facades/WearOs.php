<?php

namespace Mgahed\NativeWearOs\Facades;

use Illuminate\Support\Facades\Facade;

/**
 * @method static array syncState(array $data)
 * @method static array syncScreens(array $screens, array $extra = [])
 * @method static array sendMessage(string $path, array $payload = [])
 * @method static array connectedNodes()
 * @method static array launchWatchApp()
 *
 * @see \Mgahed\NativeWearOs\WearOs
 */
class WearOs extends Facade
{
    protected static function getFacadeAccessor(): string
    {
        return \Mgahed\NativeWearOs\WearOs::class;
    }
}

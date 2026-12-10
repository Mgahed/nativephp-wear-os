<?php

namespace Mgahed\NativeWearOs;

use Illuminate\Support\ServiceProvider;
use Mgahed\NativeWearOs\Commands\BundleWearAppCommand;
use Mgahed\NativeWearOs\Commands\InstallWearAppCommand;
use Mgahed\NativeWearOs\Commands\PrepareWearModuleCommand;

class WearOsServiceProvider extends ServiceProvider
{
    public function register(): void
    {
        $this->mergeConfigFrom(__DIR__.'/../config/native-wear-os.php', 'native-wear-os');

        $this->app->singleton(WearOs::class, static fn (): WearOs => new WearOs);
    }

    public function boot(): void
    {
        if ($this->app->runningInConsole()) {
            $this->publishes([
                __DIR__.'/../config/native-wear-os.php' => config_path('native-wear-os.php'),
            ], 'native-wear-os-config');

            $this->commands([
                PrepareWearModuleCommand::class,
                InstallWearAppCommand::class,
                BundleWearAppCommand::class,
            ]);
        }
    }
}

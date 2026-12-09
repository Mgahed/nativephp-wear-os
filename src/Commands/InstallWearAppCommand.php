<?php

namespace Mgahed\NativeWearOs\Commands;

use Illuminate\Console\Command;
use Illuminate\Support\Facades\Process;

class InstallWearAppCommand extends Command
{
    protected $signature = 'native-wear-os:install {udid? : ADB device serial/UDID of the Wear OS watch} {--release : Build and install the release APK instead of debug}';

    protected $description = 'Build the :wear Wear OS companion APK and install it on a connected Wear OS device.';

    public function handle(): int
    {
        $this->call('native-wear-os:prepare');

        $androidRoot = base_path('nativephp/android');
        if (! is_dir($androidRoot.'/wear')) {
            $this->components->error('Wear OS module not found. Run php artisan native:run android first to generate nativephp/android.');

            return self::FAILURE;
        }

        $variant = $this->option('release') ? 'Release' : 'Debug';
        $gradleTask = ":wear:assemble{$variant}";

        $this->components->info("Building {$gradleTask}...");
        $env = [];
        if ($javaHome = $this->resolveJavaHome()) {
            $env['JAVA_HOME'] = $javaHome;
        }
        $build = Process::path($androidRoot)
            ->env($env)
            ->timeout(300)
            ->run(['./gradlew', $gradleTask], function (string $type, string $output): void {
                $this->output->write($output);
            });

        if (! $build->successful()) {
            $this->components->error('Gradle build failed for :wear.');

            return self::FAILURE;
        }

        $apkSubpath = $this->option('release')
            ? 'wear/build/outputs/apk/release/wear-release.apk'
            : 'wear/build/outputs/apk/debug/wear-debug.apk';
        $apkPath = $androidRoot.'/'.$apkSubpath;

        if (! is_file($apkPath)) {
            $this->components->error("Expected Wear APK not found at {$apkPath}.");

            return self::FAILURE;
        }

        $adb = $this->resolveAdb();
        if ($adb === null) {
            $this->components->warn("APK built at {$apkPath}, but adb was not found on PATH or ANDROID_HOME.");

            return self::SUCCESS;
        }

        $udid = $this->argument('udid');
        $cmd = [$adb];
        if (is_string($udid) && $udid !== '') {
            $cmd[] = '-s';
            $cmd[] = $udid;
        }
        $cmd[] = 'install';
        $cmd[] = '-r';
        $cmd[] = $apkPath;

        $this->components->info('Installing Wear OS APK via adb...');
        $install = Process::timeout(120)->run($cmd, function (string $type, string $output): void {
            $this->output->write($output);
        });

        if (! $install->successful()) {
            $this->components->error('Failed to install Wear OS APK. Pass the watch UDID explicitly if multiple devices are connected.');

            return self::FAILURE;
        }

        $this->components->info('Wear OS companion app installed successfully.');

        return self::SUCCESS;
    }

    private function resolveAdb(): ?string
    {
        $candidates = array_filter([
            getenv('ANDROID_HOME') ? rtrim((string) getenv('ANDROID_HOME'), '/').'/platform-tools/adb' : null,
            getenv('ANDROID_SDK_ROOT') ? rtrim((string) getenv('ANDROID_SDK_ROOT'), '/').'/platform-tools/adb' : null,
            (getenv('HOME') ?: '').'/Library/Android/sdk/platform-tools/adb',
            (getenv('HOME') ?: '').'/Android/Sdk/platform-tools/adb',
        ]);

        foreach ($candidates as $candidate) {
            if (is_file($candidate) && is_executable($candidate)) {
                return $candidate;
            }
        }

        $which = Process::run(['which', 'adb']);

        return $which->successful() ? trim($which->output()) : null;
    }

    private function resolveJavaHome(): ?string
    {
        $existing = getenv('JAVA_HOME');
        if (is_string($existing) && $existing !== '' && is_dir($existing)) {
            return $existing;
        }

        $candidates = [
            '/Applications/Android Studio.app/Contents/jbr/Contents/Home',
            '/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home',
            '/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home',
            '/opt/homebrew/opt/openjdk/libexec/openjdk.jdk/Contents/Home',
        ];

        foreach ($candidates as $candidate) {
            if (is_dir($candidate)) {
                return $candidate;
            }
        }

        return null;
    }
}

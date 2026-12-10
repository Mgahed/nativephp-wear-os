<?php

namespace Mgahed\NativeWearOs\Commands;

use Illuminate\Console\Command;
use Illuminate\Support\Facades\File;

class PrepareWearModuleCommand extends Command
{
    protected $signature = 'native-wear-os:prepare
        {--platform= : Target platform (ios/android)}
        {--build-path= : NativePHP build directory}
        {--plugin-path= : Plugin root directory}
        {--app-id= : Application bundle ID}
        {--version-code= : Override Wear OS versionCode}
        {--config= : Build config JSON}
        {--plugins= : Plugins JSON}';

    protected $description = 'Scaffold and sync the :wear Android Wear OS companion Gradle module for NativePHP.';

    public function handle(): int
    {
        $platform = $this->option('platform');
        if (is_string($platform) && $platform !== '' && $platform !== 'android') {
            return self::SUCCESS;
        }

        $androidRoot = $this->resolveAndroidRoot();
        if (! is_dir($androidRoot)) {
            $this->components->info('Android project not generated yet — skipping :wear module preparation.');

            return self::SUCCESS;
        }

        $appGradle = $androidRoot.'/app/build.gradle.kts';
        $applicationId = $this->resolveApplicationId($appGradle);
        $overrideVersion = $this->option('version-code') ?? config('native-wear-os.version_code');
        $versionCode = is_numeric($overrideVersion) && (int) $overrideVersion > 0
            ? (int) $overrideVersion
            : $this->resolveVersionCode($appGradle) + 100000;
        $versionName = $this->resolveVersionName($appGradle);
        $appName = (string) (config('native-wear-os.app_name') ?: config('app.name', 'NativePHP Watch'));

        $templateDir = dirname(__DIR__, 2).'/resources/wear-template';
        $targetDir = $androidRoot.'/wear';

        File::ensureDirectoryExists($targetDir);
        $this->copyTemplateDirectory($templateDir, $targetDir, [
            '{{APPLICATION_ID}}' => $applicationId,
            '{{APP_NAME}}' => htmlspecialchars($appName, ENT_XML1 | ENT_QUOTES, 'UTF-8'),
            '{{VERSION_CODE}}' => (string) $versionCode,
            '{{VERSION_NAME}}' => $versionName,
        ]);

        $this->copyLauncherIcons($androidRoot.'/app/src/main/res', $targetDir.'/src/main/res');

        // Write default offline screen/theme config into :wear assets
        $assetsDir = $targetDir.'/src/main/assets';
        File::ensureDirectoryExists($assetsDir);
        $defaultConfig = json_encode([
            'app_name' => $appName,
            'theme' => config('native-wear-os.theme', []),
            'screens' => config('native-wear-os.default_screens', []),
        ], JSON_PRETTY_PRINT | JSON_UNESCAPED_UNICODE | JSON_UNESCAPED_SLASHES);

        if (is_string($defaultConfig)) {
            File::put($assetsDir.'/default_config.json', $defaultConfig);
        }

        $this->ensureIncludedInSettings($androidRoot.'/settings.gradle.kts');

        $this->components->info("Wear OS module [:wear] prepared for {$applicationId}.");

        return self::SUCCESS;
    }

    private function copyLauncherIcons(string $appResDir, string $wearResDir): void
    {
        if (! is_dir($appResDir)) {
            return;
        }

        foreach (File::directories($appResDir) as $dir) {
            $name = basename($dir);
            if (! str_starts_with($name, 'mipmap-')) {
                continue;
            }

            $dest = $wearResDir.'/'.$name;
            File::ensureDirectoryExists($dest);
            foreach (File::files($dir) as $file) {
                if (str_starts_with($file->getFilename(), 'ic_launcher')) {
                    File::copy($file->getPathname(), $dest.'/'.$file->getFilename());
                }
            }
        }

        $drawableSrc = $appResDir.'/drawable';
        if (is_dir($drawableSrc)) {
            $drawableDest = $wearResDir.'/drawable';
            File::ensureDirectoryExists($drawableDest);
            foreach (File::files($drawableSrc) as $file) {
                if (str_starts_with($file->getFilename(), 'ic_launcher')) {
                    File::copy($file->getPathname(), $drawableDest.'/'.$file->getFilename());
                }
            }
        }
    }

    /**
     * @param  array<string, string>  $replacements
     */
    private function copyTemplateDirectory(string $source, string $destination, array $replacements): void
    {
        foreach (File::allFiles($source) as $file) {
            $relativePath = $file->getRelativePathname();
            $destPath = $destination.'/'.$relativePath;
            File::ensureDirectoryExists(dirname($destPath));

            $contents = File::get($file->getPathname());
            $rendered = str_replace(array_keys($replacements), array_values($replacements), $contents);
            File::put($destPath, $rendered);
        }
    }

    private function resolveAndroidRoot(): string
    {
        $buildPath = $this->option('build-path');
        if (is_string($buildPath) && $buildPath !== '') {
            if (is_dir($buildPath.'/app')) {
                return $buildPath;
            }
            if (is_dir($buildPath.'/android/app')) {
                return $buildPath.'/android';
            }
        }

        return base_path('nativephp/android');
    }

    private function resolveApplicationId(string $appGradlePath): string
    {
        $appId = $this->option('app-id');
        if (is_string($appId) && $appId !== '') {
            return $appId;
        }

        if (is_file($appGradlePath)) {
            $content = File::get($appGradlePath);
            if (preg_match('/applicationId\s*=\s*"([^"]+)"/', $content, $matches)) {
                return $matches[1];
            }
        }

        return (string) config('nativephp.app_id', 'com.example.nativephp');
    }

    private function resolveVersionCode(string $appGradlePath): int
    {
        $gradleCode = 1;
        if (is_file($appGradlePath)) {
            $content = File::get($appGradlePath);
            if (preg_match('/versionCode\s*=\s*(\d+)/', $content, $matches)) {
                $gradleCode = (int) $matches[1];
            }
        }

        $envCode = (int) (config('nativephp.version_code') ?: env('NATIVEPHP_APP_VERSION_CODE', 0));

        return max($gradleCode, $envCode);
    }

    private function resolveVersionName(string $appGradlePath): string
    {
        if (is_file($appGradlePath)) {
            $content = File::get($appGradlePath);
            if (preg_match('/versionName\s*=\s*"([^"]+)"/', $content, $matches)) {
                return $matches[1];
            }
        }

        return '1.0.0';
    }

    private function ensureIncludedInSettings(string $settingsPath): void
    {
        if (! is_file($settingsPath)) {
            return;
        }

        $content = File::get($settingsPath);
        if (str_contains($content, 'include(":wear")') || str_contains($content, "include(':wear')")) {
            return;
        }

        $updated = rtrim($content)."\ninclude(\":wear\")\n";
        File::put($settingsPath, $updated);
    }
}

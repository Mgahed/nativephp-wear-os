<?php

namespace Mgahed\NativeWearOs\Commands;

use Illuminate\Console\Command;
use Illuminate\Support\Facades\File;
use Illuminate\Support\Facades\Process;

class BundleWearAppCommand extends Command
{
    protected $signature = 'native-wear-os:bundle
        {--output=dist : Output directory relative to project root (or absolute path)}
        {--version-code= : Override Wear OS versionCode}';

    protected $description = 'Build a signed Android App Bundle (.aab) for the :wear Wear OS companion module.';

    public function handle(): int
    {
        $prepareArgs = [];
        if ($vc = $this->option('version-code')) {
            $prepareArgs['--version-code'] = $vc;
        }
        $this->call('native-wear-os:prepare', $prepareArgs);

        $androidRoot = base_path('nativephp/android');
        if (! is_dir($androidRoot.'/wear')) {
            $this->components->error('Wear OS module not found. Run php artisan native:run android first to generate nativephp/android.');

            return self::FAILURE;
        }

        $env = [];
        if ($javaHome = $this->resolveJavaHome()) {
            $env['JAVA_HOME'] = $javaHome;
        }

        $this->components->info('Building :wear:bundleRelease...');
        $build = Process::path($androidRoot)
            ->env($env)
            ->timeout(300)
            ->run(['./gradlew', ':wear:bundleRelease'], function (string $type, string $output): void {
                $this->output->write($output);
            });

        if (! $build->successful()) {
            $this->components->error('Gradle :wear:bundleRelease failed.');

            return self::FAILURE;
        }

        $aabSource = $androidRoot.'/wear/build/outputs/bundle/release/wear-release.aab';
        if (! is_file($aabSource)) {
            $this->components->error("Expected Wear AAB not found at {$aabSource}.");

            return self::FAILURE;
        }

        $outputOpt = (string) $this->option('output');
        $outputDir = str_starts_with($outputOpt, '/') ? $outputOpt : base_path($outputOpt);
        File::ensureDirectoryExists($outputDir);

        $destPath = rtrim($outputDir, '/').'/wear-release.aab';
        File::copy($aabSource, $destPath);

        $sizeMb = round(filesize($destPath) / 1048576, 2);
        $this->components->info("Wear OS AAB built: {$destPath} ({$sizeMb} MB)");

        return self::SUCCESS;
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

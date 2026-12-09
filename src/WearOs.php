<?php

namespace Mgahed\NativeWearOs;

class WearOs
{
    /**
     * Sync arbitrary JSON state to paired Wear OS watches via Wearable DataClient.
     *
     * @param  array<string, mixed>  $data
     * @return array<string, mixed>
     */
    public function syncState(array $data): array
    {
        return $this->call('NativeWearOs.SyncState', [
            'payload' => $data,
            'timestamp' => (int) round(microtime(true) * 1000),
        ], ['synced' => false]);
    }

    /**
     * Sync declarative Wear OS screens and theme to the watch companion app.
     *
     * Each screen supports:
     * - id (string)
     * - title (string)
     * - subtitle (string, optional)
     * - type: 'info' | 'list' | 'counter'
     * - body (string, for 'info')
     * - items (list of ['title' => string, 'subtitle' => string, 'badge' => string], for 'list')
     * - count (int), target (int), action (string), label (string) (for 'counter')
     *
     * @param  list<array<string, mixed>>  $screens
     * @param  array<string, mixed>  $extra
     * @return array<string, mixed>
     */
    public function syncScreens(array $screens, array $extra = []): array
    {
        return $this->syncState(array_merge([
            'app_name' => config('native-wear-os.app_name') ?: config('app.name', 'NativePHP'),
            'theme' => config('native-wear-os.theme', []),
            'screens' => array_values($screens),
        ], $extra));
    }

    /**
     * Send a one-off message to all connected Wear OS watches.
     *
     * @param  array<string, mixed>  $payload
     * @return array<string, mixed>
     */
    public function sendMessage(string $path, array $payload = []): array
    {
        $normalizedPath = '/'.ltrim($path, '/');

        return $this->call('NativeWearOs.SendMessage', [
            'path' => $normalizedPath,
            'payload' => $payload,
        ], ['sent' => false]);
    }

    /**
     * List connected Wear OS watches.
     *
     * @return list<array{id: string, displayName: string, isNearby: bool}>
     */
    public function connectedNodes(): array
    {
        $res = $this->call('NativeWearOs.GetConnectedNodes', [], ['nodes' => []]);

        return is_array($res['nodes'] ?? null) ? array_values($res['nodes']) : [];
    }

    /**
     * Launch the Wear OS companion app on connected watches.
     *
     * @return array<string, mixed>
     */
    public function launchWatchApp(): array
    {
        return $this->call('NativeWearOs.LaunchWatchApp', [], ['launched' => false]);
    }

    /**
     * Flush any watch actions received while the phone app was closed and dispatch them as WatchActionReceived.
     *
     * @return int Number of flushed actions
     */
    public function flushPendingActions(): int
    {
        $res = $this->call('NativeWearOs.FlushPendingActions', [], ['actions' => []]);
        $actions = $res['actions'] ?? [];
        if (! is_array($actions)) {
            return 0;
        }

        $count = 0;
        foreach ($actions as $item) {
            if (! is_array($item) || empty($item['action'])) {
                continue;
            }
            \Mgahed\NativeWearOs\Events\WatchActionReceived::dispatch(
                (string) $item['action'],
                is_array($item['payload'] ?? null) ? $item['payload'] : [],
                isset($item['sourceNodeId']) ? (string) $item['sourceNodeId'] : null,
            );
            $count++;
        }

        return $count;
    }

    /**
     * @param  array<string, mixed>  $payload
     * @param  array<string, mixed>  $fallback
     * @return array<string, mixed>
     */
    private function call(string $method, array $payload, array $fallback): array
    {
        if (! function_exists('nativephp_call')) {
            return $fallback;
        }

        $encoded = json_encode($payload, JSON_UNESCAPED_UNICODE | JSON_UNESCAPED_SLASHES);
        $raw = nativephp_call($method, $encoded === false ? '{}' : $encoded);
        if (! is_string($raw) || $raw === '') {
            return $fallback;
        }

        $decoded = json_decode($raw, true);

        return is_array($decoded) ? $decoded : $fallback;
    }
}

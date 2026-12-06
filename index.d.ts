export interface HotUpdateInfo { app: string; platform: 'android' | 'ios'; version: string; appKey: string; storedSequence: number; activeSequence: number; restartPending: boolean; activationError?: string }
export interface HotUpdateResult { status: 'no-update' | 'already-applied' | 'deferred' | 'applied'; sequence?: number; restartRequired: boolean; fileCount?: number; downloadedFiles?: number; downloadedBytes?: number; reusedFiles?: number; activation?: HotUpdateInfo }
export interface HotUpdateBuildInventory { framework: 'cordova' | 'capacitor'; fileName: string; base64: string; sha256: string }
export interface HotUpdatePluginInventory { schema: 1; framework: 'cordova' | 'capacitor'; plugins: Record<string, string> }
export interface HotUpdateRemoteConfig { schema: 1; plugins: Record<string, { version: string; settings: Record<string, unknown> }> }
export interface HotUpdateCompatibility { compatible: boolean; missing: { id: string; expected: string }[]; mismatched: { id: string; expected: string; actual: string }[] }
export const HotUpdate: { getInfo(): Promise<HotUpdateInfo>; getProgress(): Promise<Record<string, unknown>>; getBuildInventory(): Promise<HotUpdateBuildInventory>; getInstalledPlugins(): Promise<HotUpdatePluginInventory>; getRemotePluginConfig(): Promise<HotUpdateRemoteConfig>; checkAndApply(options: { endpoint: string }): Promise<HotUpdateResult> };

export function validatePluginCompatibility(required: Record<string, string>): Promise<HotUpdateCompatibility>;
export function applyRemotePluginConfig(handlers: Record<string, (settings: Record<string, unknown>) => void | Promise<void>>): Promise<{ applied: string[]; skipped: string[] }>;

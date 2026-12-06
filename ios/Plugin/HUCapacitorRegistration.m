#import <Capacitor/Capacitor.h>
CAP_PLUGIN(HUCapacitorPlugin, "HotUpdate",
    CAP_PLUGIN_METHOD(getInfo, CAPPluginReturnPromise);
    CAP_PLUGIN_METHOD(getProgress, CAPPluginReturnPromise);
    CAP_PLUGIN_METHOD(getBuildInventory, CAPPluginReturnPromise);
    CAP_PLUGIN_METHOD(getInstalledPlugins, CAPPluginReturnPromise);
    CAP_PLUGIN_METHOD(getRemotePluginConfig, CAPPluginReturnPromise);
    CAP_PLUGIN_METHOD(checkAndApply, CAPPluginReturnPromise);
)

package com.company.hotupdatecapacitor;

import com.getcapacitor.BridgeActivity;
import com.getcapacitor.CapConfig;
import com.getcapacitor.ServerPath;
import java.io.File;

/** Use as the base class of the application's MainActivity. */
public class HotUpdateActivity extends BridgeActivity {
    @Override protected void load() {
        if(config==null)config=CapConfig.loadDefault(this);
        String key=config.getPluginConfiguration("HotUpdate").getString("appKey");
        // Other live-update providers must not be installed. Clear Capacitor's
        // old deploy pointer before the Bridge makes its first request.
        getSharedPreferences(com.getcapacitor.plugin.WebView.WEBVIEW_PREFS_NAME,MODE_PRIVATE)
            .edit().remove(com.getcapacitor.plugin.WebView.CAP_SERVER_PATH).commit();
        File path=UpdateEngine.get(this).prepare(key,config.getServerUrl()!=null&&!config.getServerUrl().isEmpty());
        if(path!=null)bridgeBuilder.setServerPath(new ServerPath(ServerPath.PathType.BASE_PATH,path.getAbsolutePath()));
        super.load();
    }
}

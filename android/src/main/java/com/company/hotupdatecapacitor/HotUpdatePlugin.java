package com.company.hotupdatecapacitor;

import com.getcapacitor.JSObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.json.JSONObject;

@CapacitorPlugin(name="HotUpdate")
public class HotUpdatePlugin extends Plugin {
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private NativeUpdateUI ui;
    private UpdateEngine engine;
    @Override public void load(){engine=UpdateEngine.get(getContext());ui=new NativeUpdateUI(getActivity());}
    private void resolve(PluginCall call,JSONObject value)throws Exception{call.resolve(new JSObject(value.toString()));}
    @PluginMethod public void getInfo(PluginCall call){try{resolve(call,engine.info());}catch(Exception e){call.reject(UpdateEngine.message(e));}}
    @PluginMethod public void getProgress(PluginCall call){try{resolve(call,engine.progress());}catch(Exception e){call.reject(UpdateEngine.message(e));}}
    @PluginMethod public void getBuildInventory(PluginCall call){worker.execute(()->{try{resolve(call,engine.advancedInventory());}catch(Exception e){call.reject(UpdateEngine.message(e));}});}
    @PluginMethod public void getInstalledPlugins(PluginCall call){worker.execute(()->{try{resolve(call,engine.installedPlugins());}catch(Exception e){call.reject(UpdateEngine.message(e));}});}
    @PluginMethod public void getRemotePluginConfig(PluginCall call){worker.execute(()->{try{resolve(call,engine.remotePluginConfig());}catch(Exception e){call.reject(UpdateEngine.message(e));}});}
    @PluginMethod public void checkAndApply(PluginCall call){
        String url=call.getString("endpoint");if(url==null){call.reject("HTTPS endpoint required");return;}
        worker.execute(()->{try{resolve(call,engine.check(url,ui));}catch(Exception e){call.reject(UpdateEngine.message(e));}});
    }
    @Override protected void handleOnPause(){if(ui!=null)ui.pause();}
    @Override protected void handleOnResume(){if(ui!=null)ui.resume();}
    @Override protected void handleOnDestroy(){if(ui!=null)ui.destroy();worker.shutdownNow();}
}

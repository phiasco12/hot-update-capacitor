package com.company.hotupdatecapacitor;

import android.content.Context;
import android.content.pm.PackageInfo;
import android.net.Uri;
import android.util.AtomicFile;
import android.util.Base64;
import org.json.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import android.system.Os;
import android.system.OsConstants;
import android.system.ErrnoException;
import java.security.*;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.X509EncodedKeySpec;
import java.util.*;
import javax.net.ssl.HttpsURLConnection;

/** Owns the verified, immutable launch snapshot for this process. */
final class UpdateEngine {
    private static final String ROOT="MIICIjANBgkqhkiG9w0BAQEFAAOCAg8AMIICCgKCAgEAuWiGjooIe163OAxRupO1XJueH4R8BQV6a8+fge3YxSPQRCdHZlAIdA6ksd7M5KJvdcS2NxVaegYebZH8uskeFJ2pTHoSJl0csRjQhXns2+tTK/6MeAdlWIOR+1FZyQEw7EnWqmXkwG2gpYRFTcaBnDrpvIKHmhe7l2Ta+DIH2SA4zR9cUNrvlDBCc7QMoS03un8UWAzUwGh6IsEj/vAehINF9OlKIjvkn61vwQ9O1GReAAB/eHQNQXJVTEnS/+Bigo2oQsLnVuJQcXmZj10sX4gCxMTEsfzsVWkdkpvgQxrmYVQyW7Y/EaxPRbKx8EMoQKiWNA/Ybxf+VJ5DXJV7VgMm8ct3Gd7umxOOOl2JPbHXtEgSrp797R05l3Oflubil6Ism4g8S2F4AuK08NOhxSrgr2FSAmXTO7whPcF+WubcSZ9UYRKjLETae7yOhRf61SUr4aShpb0j+8eBIp5KzKWK0J2lFz9FORm6ThazNI3j64N7ngbGoJe1XjK3r6QZ5gPGLvkjD6rpo0AmxV9VkFmJO6YD6lMZWzNDFi1426OjY6jLlpFCbd78om+L0Qa/lWtFpiZmpEVmBv8U35lvlSGM2ctjh+rTFWEWDNs+DYLauY9Ps1/7PBTOhbBh7fNEfmc3jx7cCEaTwXcIiGdd1WQjueqCODZcjSYNrTa6gC0CAwEAAQ==";
    private static final int ENVELOPE_MAX=1024*1024, BLOB_MAX=64*1024*1024;
    private static final long RELEASE_MAX=256L*1024*1024, CACHE_MAX=512L*1024*1024, MAX_SEQ=9007199254740991L;
    private static UpdateEngine instance;
    private final Context context;
    private File directory, blobs;
    private AtomicFile stateFile;
    private JSONObject identity=new JSONObject(), state=new JSONObject();
    private JSONObject activeManifest;
    private File launchDirectory;
    private String startupError, activationError;
    private boolean prepared, busy, staged;
    private volatile JSONObject progress=new JSONObject();
    private UpdateEngine(Context context){this.context=context.getApplicationContext();}
    static synchronized UpdateEngine get(Context c){if(instance==null)instance=new UpdateEngine(c);return instance;}
    static void require(boolean ok,String message)throws Exception{if(!ok)throw new IOException(message);}
    static long now(){return System.currentTimeMillis()/1000;}
    static long integer(JSONObject j,String name)throws Exception{Object v=j.get(name);require(v instanceof Integer || v instanceof Long,"Invalid integer: "+name);long n=((Number)v).longValue();require(n>=0 && n<=MAX_SEQ,"Integer out of range");return n;}
    static String str(JSONObject j,String k)throws Exception{Object v=j.get(k);require(v instanceof String,"Invalid string: "+k);return (String)v;}
    static byte[] utf8(String x){return x.getBytes(StandardCharsets.UTF_8);}
    static JSONObject json(byte[] x)throws Exception{return new JSONObject(new String(x,StandardCharsets.UTF_8));}
    static byte[] decode(String x,int max)throws Exception{require(x.length()<=max,"Invalid base64 size");byte[] b=Base64.decode(x,Base64.NO_WRAP);require(b.length>0 && Base64.encodeToString(b,Base64.NO_WRAP).equals(x),"Invalid base64");return b;}
    static String hash(byte[] b)throws Exception{return hex(MessageDigest.getInstance("SHA-256").digest(b));}
    static String hex(byte[] b){StringBuilder s=new StringBuilder();for(byte x:b)s.append(String.format(Locale.ROOT,"%02x",x&255));return s.toString();}
    static boolean pathOK(String path){
        if(path.length()>240||!path.matches("[A-Za-z0-9_-][A-Za-z0-9_./-]*")||!path.toLowerCase(Locale.ROOT).matches(".*\\.(js|css|html|htm|json|png|jpg|jpeg|gif|webp|ico)"))return false;
        String lower=path.toLowerCase(Locale.ROOT);
        if(lower.equals("cordova.js")||lower.equals("cordova_plugins.js")||lower.startsWith("plugins/")||lower.startsWith("__hotupdate__/")||lower.equals("capacitor.js")||lower.equals("capacitor.config.json")||lower.equals("capacitor.plugins.json"))return false;
        for(String s:path.split("/",-1))if(s.isEmpty()||s.equals(".")||s.equals(".."))return false;
        return true;
    }
    static void verifySignature(byte[] payload,byte[] signature,String key)throws Exception{
        PublicKey k=KeyFactory.getInstance("RSA").generatePublic(new X509EncodedKeySpec(decode(key,8192)));
        int bits=((RSAPublicKey)k).getModulus().bitLength();require(bits>=3072 && bits<=8192,"Invalid RSA key size");
        Signature s=Signature.getInstance("SHA256withRSA");s.initVerify(k);s.update(payload);require(s.verify(signature),"Invalid RSA signature");
    }
    static JSONObject certificate(JSONObject envelope,String key)throws Exception{byte[] raw=decode(str(envelope,"payload"),16384);verifySignature(raw,decode(str(envelope,"signature"),2048),key);return json(raw);}
    static final class Release{final JSONObject manifest;final String digest;Release(JSONObject p,String d){manifest=p;digest=d;}}
    private Release verify(byte[] envelope)throws Exception{
        require(envelope.length>0&&envelope.length<=ENVELOPE_MAX,"Invalid envelope size");JSONObject outer=json(envelope);
        JSONObject issuer=certificate(outer.getJSONObject("issuer"),ROOT);
        require("hu-issuer-v1".equals(str(issuer,"purpose"))&&integer(issuer,"expires")>now(),"Invalid or expired issuer");
        JSONObject cert=certificate(outer.getJSONObject("app_certificate"),str(issuer,"public_key"));
        require("hu-app-v1".equals(str(cert,"purpose"))&&str(identity,"appKey").equals(str(cert,"app_key")),"Application certificate binding mismatch");
        byte[] raw=decode(str(outer,"payload"),ENVELOPE_MAX);verifySignature(raw,decode(str(outer,"signature"),2048),str(cert,"public_key"));JSONObject p=json(raw);
        for(String k:new String[]{"app","platform","version"})require(str(identity,k).equals(str(cert,k))&&str(identity,k).equals(str(p,k)),"Wrong certificate or manifest target");
        require(integer(p,"format")==4&&integer(p,"sequence")>0&&integer(p,"expires")>now(),"Invalid or expired release");
        JSONArray files=p.getJSONArray("files");require(files.length()<=1000,"Too many files");long total=0;Set<String> paths=new HashSet<>();Map<String,Long> sizes=new HashMap<>();
        for(int i=0;i<files.length();i++){
            JSONObject e=files.getJSONObject(i);String path=str(e,"path"), h=str(e,"sha256");long size=integer(e,"size");
            require(HUAdvanced.validateEntry(e,pathOK(path),"capacitor",this::openBundledAsset)&&paths.add(path.toLowerCase(Locale.ROOT))&&h.matches("[0-9a-f]{64}")&&size>0&&size<=BLOB_MAX&&(total+=size)<=RELEASE_MAX,"Invalid replacement entry");
            Long old=sizes.put(h,size);require(old==null||old==size,"Conflicting blob sizes");
            try(InputStream original=context.getAssets().open("public/"+path)){ /* existing bundled file only */ }
        }
        return new Release(p,hash(raw));
    }
    private File blob(JSONObject e)throws Exception{return new File(blobs,str(e,"sha256"));}
    private boolean validBlob(JSONObject e)throws Exception{
        File f=blob(e);long expected=integer(e,"size");if(!f.isFile()||isSymlink(f)||f.length()!=expected)return false;
        try(InputStream in=new FileInputStream(f)){return hashStream(in,expected).equals(str(e,"sha256"));}
    }
    private static String hashStream(InputStream in,long expected)throws Exception{MessageDigest d=MessageDigest.getInstance("SHA-256");byte[] b=new byte[65536];long n=0;int k;while((k=in.read(b))!=-1){n+=k;require(n<=expected,"File length exceeded");d.update(b,0,k);}require(n==expected,"File length mismatch");return hex(d.digest());}
    private static boolean isSymlink(File f)throws Exception{try{return OsConstants.S_ISLNK(Os.lstat(f.getAbsolutePath()).st_mode);}catch(ErrnoException e){if(e.errno==OsConstants.ENOENT)return false;throw e;}}
    private static long contentLength(HttpsURLConnection c)throws Exception{String value=c.getHeaderField("Content-Length");return value==null?-1:Long.parseLong(value);}
    private static void copyFile(File from,File to)throws Exception{require(!isSymlink(from)&&!isSymlink(to),"Unexpected symbolic link");try(InputStream in=new FileInputStream(from);OutputStream out=new FileOutputStream(to)){byte[] b=new byte[65536];int n;while((n=in.read(b))!=-1)out.write(b,0,n);}}
    private static void mkdir(File f)throws Exception{require(f.isDirectory()||f.mkdirs(),"Cannot create directory");}
    private static void remove(File f)throws Exception{if(!f.exists())return;if(f.isDirectory()&&!isSymlink(f)){File[] kids=f.listFiles();require(kids!=null,"Cannot list directory");for(File k:kids)remove(k);}require(f.delete(),"Cannot remove file");}
    private static byte[] read(InputStream in,int limit)throws Exception{ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] b=new byte[32768];int n;while((n=in.read(b))!=-1){require(n<=limit-out.size(),"Response too large");out.write(b,0,n);}return out.toByteArray();}
    private static void writeAtomic(AtomicFile f,byte[] data)throws Exception{FileOutputStream out=f.startWrite();try{out.write(data);f.finishWrite(out);}catch(Exception e){f.failWrite(out);throw e;}}
    private void copyAssets(String from,File to,long[] bytes)throws Exception{
        String[] names=context.getAssets().list(from);require(names!=null,"Cannot list bundled assets");
        if(names.length>0){mkdir(to);for(String n:names){require(!n.equals(".")&&!n.equals("..")&&!n.contains("/"),"Invalid bundled filename");copyAssets(from+"/"+n,new File(to,n),bytes);}}
        else {mkdir(to.getParentFile());try(InputStream in=context.getAssets().open(from);OutputStream out=new FileOutputStream(to)){byte[] b=new byte[65536];int n;while((n=in.read(b))!=-1){bytes[0]+=n;require(bytes[0]<=1024L*1024*1024,"Bundled asset limit exceeded");out.write(b,0,n);}}}
    }
    // Called before Bridge.Builder.create(). No WebView exists yet. No persisted
    // Capacitor path is trusted; a new tree is rebuilt from the signed manifest.
    synchronized File prepare(String binding,boolean remote){
        if(prepared)return launchDirectory;prepared=true;
        try{
            require(!remote,"Remote server.url is unsupported");require(binding!=null&&binding.matches("hu_[0-9a-f]{32}"),"Missing or invalid HotUpdate appKey");
            PackageInfo pkg=context.getPackageManager().getPackageInfo(context.getPackageName(),0);
            require(pkg.versionName!=null&&!pkg.versionName.isEmpty(),"Native version missing");
            identity.put("app",context.getPackageName()).put("platform","android").put("version",pkg.versionName).put("appKey",binding);
            String scope=hash(utf8(context.getPackageName()+"|"+binding+"|"+pkg.versionName+"|"+(android.os.Build.VERSION.SDK_INT>=28?pkg.getLongVersionCode():pkg.versionCode)+"|"+pkg.lastUpdateTime));
            File root=new File(context.getNoBackupFilesDir(),"HotUpdateCapacitor");mkdir(root);directory=new File(root,scope);mkdir(directory);blobs=new File(directory,"blobs");mkdir(blobs);
            File[] old=root.listFiles();if(old!=null)for(File f:old)if(!f.equals(directory))remove(f);
            stateFile=new AtomicFile(new File(directory,"state.json"));
            File tree=new File(directory,"launch"), stage=new File(directory,"stage");remove(tree);remove(stage);
            if(!stateFile.getBaseFile().exists()&&!new File(directory,"state.json.bak").exists())return null;
            try(InputStream in=stateFile.openRead()){state=json(read(in,2*ENVELOPE_MAX));}
            require(integer(state,"sequence")>0&&str(state,"digest").matches("[0-9a-f]{64}"),"Invalid saved replay state");
            try{
                Release r=verify(decode(str(state,"envelope"),2*ENVELOPE_MAX));require(r.digest.equals(str(state,"digest"))&&integer(r.manifest,"sequence")==integer(state,"sequence"),"Saved replay state mismatch");
                JSONArray files=r.manifest.getJSONArray("files");for(int i=0;i<files.length();i++)require(validBlob(files.getJSONObject(i)),"Corrupted saved file");
                if(files.length()>0){
                    mkdir(stage);copyAssets("public",stage,new long[]{0});
                    for(int i=0;i<files.length();i++){JSONObject e=files.getJSONObject(i);File dest=new File(stage,str(e,"path"));require(dest.isFile(),"Missing original asset");copyFile(blob(e),dest);try(InputStream in=new FileInputStream(dest)){require(hashStream(in,integer(e,"size")).equals(str(e,"sha256")),"Launch copy verification failed");}}
                    require(new File(stage,"index.html").isFile(),"Missing launch index.html");require(stage.renameTo(tree),"Cannot activate verified tree");launchDirectory=tree;
                }
                activeManifest=r.manifest;
            }catch(Exception e){activationError=message(e);remove(stage);remove(tree);launchDirectory=null;}
        }catch(Exception e){startupError=message(e);}
        return launchDirectory;
    }
    synchronized JSONObject info()throws Exception{require(prepared,"Native startup hook missing");require(startupError==null,startupError);JSONObject o=new JSONObject(identity.toString());o.put("storedSequence",state.optLong("sequence",0)).put("activeSequence",activeManifest==null?0:activeManifest.optLong("sequence",0)).put("restartPending",staged);if(activationError!=null)o.put("activationError",activationError);return o;}
    JSONObject progress(){return progress;}
    private void updateProgress(NativeUpdateUI ui,String phase,int done,int count,long bytes,long total)throws Exception{progress=new JSONObject().put("phase",phase).put("processedFiles",done).put("totalFiles",count).put("downloadedBytes",bytes).put("totalDownloadBytes",total).put("percent",phase.equals("complete")?100:total==0?0:Math.min(100,bytes*100/total));ui.progress(bytes,total,phase);}
    // Random installation ID for monthly usage. Never use hardware or advertising IDs.
    // Keep it outside the version-scoped update cache and Android Auto Backup.
    private static String huInstallationId;
    private static synchronized String installationId(Context context) {
        if (huInstallationId != null) return huInstallationId;
        try {
            java.io.File dir = context.getNoBackupFilesDir();
            if (dir == null || !dir.isDirectory()) return null;
            android.util.AtomicFile file = new android.util.AtomicFile(new java.io.File(dir, "hotupdate-installation-v1"));
            try {
                String existing = new String(file.readFully(), java.nio.charset.StandardCharsets.US_ASCII);
                if (existing.matches("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}")) {
                    huInstallationId = existing; return existing;
                }
            } catch (java.io.FileNotFoundException missing) {
                // First launch. Other I/O failures are handled without blocking update checks.
            }
            String id = java.util.UUID.randomUUID().toString();
            java.io.FileOutputStream stream = null;
            try {
                stream = file.startWrite();
                stream.write(id.getBytes(java.nio.charset.StandardCharsets.US_ASCII));
                file.finishWrite(stream);
                stream = null;
                // A failed atomic write must not generate a new count on each launch.
                String stored = new String(file.readFully(), java.nio.charset.StandardCharsets.US_ASCII);
                if (!id.equals(stored)) return null;
                huInstallationId = id; return id;
            } catch (Exception failure) {
                if (stream != null) file.failWrite(stream);
                return null;
            }
        } catch (Exception ignored) { return null; }
    }
    private URL endpoint(String endpoint,String blob)throws Exception{
        URI u=new URI(endpoint);require("https".equalsIgnoreCase(u.getScheme())&&u.getHost()!=null&&u.getUserInfo()==null&&u.getFragment()==null,"HTTPS endpoint required");
        Uri base=Uri.parse(endpoint);Uri.Builder b=base.buildUpon().clearQuery();for(String n:base.getQueryParameterNames())if(!Arrays.asList("app","platform","version","appKey","blob","huAdvanced","huInstallation").contains(n))for(String v:base.getQueryParameters(n))b.appendQueryParameter(n,v);
        for(String n:new String[]{"app","platform","version","appKey"})b.appendQueryParameter(n,str(identity,n));b.appendQueryParameter("huAdvanced","1");if(blob!=null)b.appendQueryParameter("blob",blob);return new URL(b.build().toString());
    }
    private interface Bytes{void count(long n)throws Exception;}
    private byte[] request(URL u,int limit,boolean allowEmpty,Bytes callback,long deadline)throws Exception{
        HttpsURLConnection c=(HttpsURLConnection)u.openConnection();c.setInstanceFollowRedirects(false);c.setUseCaches(false);c.setConnectTimeout(15000);c.setReadTimeout(15000);c.setRequestProperty("User-Agent","HotUpdate-Capacitor-Android/1.0.2");c.setRequestProperty("Accept-Encoding","identity");
        if(allowEmpty){String installation=installationId(context);if(installation!=null)c.setRequestProperty("X-HotUpdate-Installation",installation);}
        try{int code=c.getResponseCode();if(allowEmpty&&code==204)return null;require(code==200,"Update server HTTP "+code);require(contentLength(c)<=limit,"Response too large");
            try(InputStream in=c.getInputStream()){ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] b=new byte[32768];int n;while((n=in.read(b))!=-1){require(android.os.SystemClock.elapsedRealtime()<deadline,"Download deadline exceeded");require(n<=limit-out.size(),"Response too large");out.write(b,0,n);if(callback!=null)callback.count(out.size());}return out.toByteArray();}
        }finally{c.disconnect();}
    }
    private void reserve(JSONArray incoming)throws Exception{
        Set<String> keep=new HashSet<>();if(state.has("envelope")){JSONObject o=json(decode(str(state,"envelope"),2*ENVELOPE_MAX));JSONArray old=json(decode(str(o,"payload"),ENVELOPE_MAX)).getJSONArray("files");for(int i=0;i<old.length();i++)keep.add(str(old.getJSONObject(i),"sha256"));}
        for(int i=0;i<incoming.length();i++)keep.add(str(incoming.getJSONObject(i),"sha256"));long used=0;File[] all=blobs.listFiles();require(all!=null,"Cannot inspect blob cache");for(File f:all){if(!keep.contains(f.getName()))remove(f);else used+=f.length();}Set<String> seen=new HashSet<>();for(int i=0;i<incoming.length();i++){JSONObject e=incoming.getJSONObject(i);if(seen.add(str(e,"sha256"))&&!validBlob(e))used+=integer(e,"size");}require(used<=CACHE_MAX,"Blob cache limit reached");
    }
    JSONObject check(String url,NativeUpdateUI ui)throws Exception{
        synchronized(this){info();require(!busy,"Update in progress");if(staged)return new JSONObject().put("status","already-applied").put("restartRequired",true).put("activation",info());busy=true;}
        boolean accepted=false;
        try{
            long deadline=android.os.SystemClock.elapsedRealtime()+300000;byte[] envelope=request(endpoint(url,null),ENVELOPE_MAX,true,null,deadline);
            if(envelope==null)return new JSONObject().put("status","no-update").put("restartRequired",false).put("activation",info());
            Release r=verify(envelope);long seq=integer(r.manifest,"sequence"),old=state.optLong("sequence",0);require(seq>=old&&(seq!=old||r.digest.equals(state.optString("digest"))),"Replay or conflicting release rejected");
            JSONArray files=r.manifest.getJSONArray("files");long total=0;Set<String> seen=new HashSet<>();for(int i=0;i<files.length();i++){JSONObject e=files.getJSONObject(i);if(seen.add(str(e,"sha256"))&&!validBlob(e))total+=integer(e,"size");}
            boolean changed=seq!=old,repair=!changed&&(total>0||activeManifest==null||activeManifest.optLong("sequence")!=seq);
            if(!changed&&!repair)return new JSONObject().put("status","already-applied").put("sequence",seq).put("restartRequired",false).put("activation",info());
            if(!ui.confirm(total,repair))return new JSONObject().put("status","deferred").put("sequence",seq).put("restartRequired",false);
            accepted=true;deadline=android.os.SystemClock.elapsedRealtime()+300000;reserve(files);long bytes=0;int downloaded=0,reused=0;
            for(int i=0;i<files.length();i++){
                JSONObject e=files.getJSONObject(i);require(android.os.SystemClock.elapsedRealtime()<deadline,"Download deadline exceeded");
                if(!validBlob(e)){
                    int size=(int)integer(e,"size");final long patchDeadline=deadline;final long[] patchBytes={0};
                    byte[] data=HUAdvanced.tryDelta(e,blobs,this::openBundledAsset,(patchHash,patchSize)->{
                        byte[] patch=request(endpoint(url,patchHash),patchSize,false,null,patchDeadline);patchBytes[0]+=patch.length;return patch;
                    });
                    bytes+=patchBytes[0];
                    if(data==null){final long base=bytes,all=total;final int done=i;data=request(endpoint(url,str(e,"sha256")),size,false,n->updateProgress(ui,"downloading",done,files.length(),base+n,all),deadline);bytes+=size;}
                    require(data.length==size&&hash(data).equals(str(e,"sha256")),"Downloaded file hash or size mismatch");writeAtomic(new AtomicFile(blob(e)),data);downloaded++;
                }else reused++;
                updateProgress(ui,"verifying",i+1,files.length(),bytes,total);
            }
            for(int i=0;i<files.length();i++)require(validBlob(files.getJSONObject(i)),"Verified file unavailable");require(integer(r.manifest,"expires")>now()&&android.os.SystemClock.elapsedRealtime()<deadline,"Release expired or deadline exceeded");
            JSONObject next=new JSONObject().put("sequence",seq).put("digest",r.digest).put("envelope",Base64.encodeToString(envelope,Base64.NO_WRAP));writeAtomic(stateFile,utf8(next.toString()));synchronized(this){state=next;staged=true;}
            updateProgress(ui,"complete",files.length(),files.length(),bytes,total);ui.success(()->{});
            return new JSONObject().put("status","applied").put("sequence",seq).put("restartRequired",true).put("fileCount",files.length()).put("downloadedFiles",downloaded).put("downloadedBytes",bytes).put("reusedFiles",reused).put("activation",info());
        }catch(Exception e){if(accepted)ui.failure();throw e;}finally{synchronized(this){busy=false;}}
    }
    private InputStream openBundledAsset(String path)throws Exception{return context.getAssets().open("public/"+path);}
    synchronized JSONObject advancedInventory()throws Exception{
        info();byte[] data=HUAdvanced.asset(this::openBundledAsset,HUAdvanced.INVENTORY,HUAdvanced.INVENTORY_MAX);HUAdvanced.parseInventory(data);
        return new JSONObject().put("framework","capacitor").put("fileName",HUAdvanced.INVENTORY).put("base64",Base64.encodeToString(data,Base64.NO_WRAP)).put("sha256",HUBytePatch.hash(data));
    }
    synchronized JSONObject installedPlugins()throws Exception{
        info();return HUAdvanced.parseInventory(HUAdvanced.asset(this::openBundledAsset,HUAdvanced.INVENTORY,HUAdvanced.INVENTORY_MAX));
    }
    synchronized JSONObject remotePluginConfig()throws Exception{
        info();byte[] data=null;
        if(activeManifest!=null){JSONArray files=activeManifest.getJSONArray("files");for(int i=0;i<files.length();i++){JSONObject entry=files.getJSONObject(i);if(HUAdvanced.CONFIG.equals(str(entry,"path"))){require(validBlob(entry),"Verified remote configuration unavailable");data=HUAdvanced.file(blob(entry),HUAdvanced.CONFIG_MAX);require(data!=null,"Verified remote configuration unavailable");break;}}}
        if(data==null)try{data=HUAdvanced.asset(this::openBundledAsset,HUAdvanced.CONFIG,HUAdvanced.CONFIG_MAX);}catch(FileNotFoundException absent){}
        return HUAdvanced.parseConfig(data);
    }
    static String message(Exception e){return e.getMessage()==null?e.getClass().getSimpleName():e.getMessage();}
}

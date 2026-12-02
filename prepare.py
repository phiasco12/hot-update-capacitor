from pathlib import Path
import re, base64, subprocess, sys
root=Path(__file__).resolve().parent
source=Path(sys.argv[1]).expanduser() if len(sys.argv)>1 else Path.home()/ 'Downloads/hot-update-poc 2/plugin/src/android/HotUpdate.java'
if not source.is_file(): raise SystemExit('STOP: supply the path to your working Cordova HotUpdate.java as the first argument.')
keys=re.findall(r'\bPLATFORM_ROOT_PUBLIC_KEY\s*=\s*"([A-Za-z0-9+/=]+)"',source.read_text())
if len(keys)!=1: raise SystemExit('STOP: expected exactly one platform public key in the working Cordova source.')
key=keys[0]; der=base64.b64decode(key,validate=True)
subprocess.run(['openssl','pkey','-pubin','-inform','DER','-noout'],input=der,check=True)
p=root/'android/src/main/java/com/company/hotupdatecapacitor/UpdateEngine.java'
s=p.read_text(); marker='__PLATFORM_ROOT_PUBLIC_KEY__'
if s.count(marker)==1: p.write_text(s.replace(marker,key))
elif ('ROOT="'+key+'"') not in s: raise SystemExit('STOP: different or missing embedded public key.')
print('SUCCESS: existing public trust key installed. Cordova unchanged.')

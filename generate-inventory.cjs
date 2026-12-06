#!/usr/bin/env node
'use strict';
// Run from the application project after installing the exact native plugin
// dependencies, after building web assets, and before `npx cap sync`.
const fs=require('node:fs'),path=require('node:path');
try{
    const [webDir,...ids]=process.argv.slice(2);
    if(!webDir||!ids.length)throw new Error('Usage: node node_modules/hot-update-capacitor/generate-inventory.cjs <webDir> <plugin-package-id> [...]');
    const root=process.cwd(),out=path.resolve(root,webDir);
    if(out===root||!out.startsWith(root+path.sep)||!fs.statSync(out).isDirectory())throw new Error('Use your existing webDir inside this application project');
    const plugins=Object.create(null);
    for(const id of [...new Set(ids)].sort()){
        if(!/^(?:@[A-Za-z0-9_.-]+\/)?[A-Za-z0-9][A-Za-z0-9_.-]{0,149}$/.test(id)||['__proto__','constructor','prototype'].includes(id)||id.split('/').some(p=>p==='.'||p==='..'))throw new Error('Invalid package ID: '+id);
        const manifest=JSON.parse(fs.readFileSync(path.join(root,'node_modules',id,'package.json'),'utf8'));
        if(manifest.name!==id||typeof manifest.version!=='string'||!/^[A-Za-z0-9][A-Za-z0-9_.+-]{0,63}$/.test(manifest.version))throw new Error('Cannot determine exact installed version: '+id);
        plugins[id]=manifest.version;
    }
    const name=path.join(out,'hotupdate-native-inventory.json');
    fs.writeFileSync(name,JSON.stringify({schema:1,framework:'capacitor',plugins},null,2)+'\n');
    console.log('Wrote '+name+'; keep this exact file with the native build.');
    console.log('This inventory describes the selected installed package versions; ensure those packages are actually synced and compiled into the native build.');
}catch(e){console.error(e.message);process.exitCode=1;}

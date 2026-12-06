'use strict';
const own = (o,k) => Object.prototype.hasOwnProperty.call(o,k);
const object = v => v!==null && typeof v==='object' && !Array.isArray(v);
const safeID = id => typeof id==='string' && /^(?:@[A-Za-z0-9_.-]+\/)?[A-Za-z0-9][A-Za-z0-9_.-]{0,149}$/.test(id) && !['__proto__','constructor','prototype'].includes(id);
const version = v => typeof v==='string' && /^[A-Za-z0-9][A-Za-z0-9_.+-]{0,63}$/.test(v);
function validateRequirements(required,inventory){
    if(!object(required)||!object(inventory)||inventory.schema!==1||!object(inventory.plugins))throw new Error('Invalid plugin requirements or inventory');
    const missing=[],mismatched=[];
    for(const [id,expected] of Object.entries(required)){
        if(!safeID(id)||!version(expected))throw new Error('Invalid exact plugin requirement: '+id);
        if(!own(inventory.plugins,id))missing.push({id,expected});
        else if(inventory.plugins[id]!==expected)mismatched.push({id,expected,actual:inventory.plugins[id]});
    }
    return {compatible:missing.length===0&&mismatched.length===0,missing,mismatched};
}
function validateSettings(value,depth=0){
    if(depth>12)throw new Error('Configuration is too deeply nested');
    if(value===null||typeof value==='boolean'||typeof value==='string'||(typeof value==='number'&&Number.isFinite(value)))return;
    if(Array.isArray(value)){if(value.length>1000)throw new Error('Configuration array too large');for(const x of value)validateSettings(x,depth+1);return;}
    if(!object(value)||Object.keys(value).length>1000)throw new Error('Invalid configuration object');
    for(const [k,v] of Object.entries(value)){if(!k||k.length>128||['__proto__','constructor','prototype'].includes(k))throw new Error('Unsafe configuration key');validateSettings(v,depth+1);}
}
function createPluginTools(native){
    return {
        async validatePluginCompatibility(required){return validateRequirements(required,await native.getInstalledPlugins());},
        async applyRemotePluginConfig(handlers){
            if(!object(handlers))throw new Error('Register explicit configuration handlers');
            const config=await native.getRemotePluginConfig();
            if(!object(config)||config.schema!==1||!object(config.plugins)||Object.keys(config.plugins).length>256||Object.keys(config).some(k=>k!=='schema'&&k!=='plugins'))throw new Error('Invalid remote plugin configuration');
            const entries=Object.entries(config.plugins),required=Object.create(null);
            for(const [id,p] of entries){
                if(!safeID(id)||!object(p)||!version(p.version)||!object(p.settings)||Object.keys(p).some(k=>k!=='version'&&k!=='settings'))throw new Error('Invalid plugin configuration: '+id);
                validateSettings(p.settings);required[id]=p.version;
            }
            if(!entries.length)return {applied:[],skipped:[]};
            const check=validateRequirements(required,await native.getInstalledPlugins());
            if(!check.compatible)throw new Error('Remote configuration is incompatible with the installed build');
            // The configuration is data only: never dispatch arbitrary methods,
            // eval code, or interpret settings as executable expressions.
            const applied=[],skipped=[];
            for(const [id,p] of entries){
                if(!own(handlers,id)||typeof handlers[id]!=='function'){skipped.push(id);continue;}
                await handlers[id](p.settings);applied.push(id);
            }
            return {applied,skipped};
        }
    };
}
module.exports={createPluginTools};

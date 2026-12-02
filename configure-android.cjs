// Run from the host project after Capacitor has generated its Android project.
const fs = require('node:fs');
const path = require('node:path');
const root = path.resolve(process.argv[2] || 'android');
const source = path.join(root, 'app', 'src', 'main', 'java');
function find(dir) {
  return fs.readdirSync(dir, {withFileTypes:true}).flatMap(e => {
    const p = path.join(dir, e.name);
    return e.isDirectory() ? find(p) : e.isFile() && e.name === 'MainActivity.java' ? [p] : [];
  });
}
const files = find(source);
if (files.length !== 1) throw new Error('Expected exactly one generated Java MainActivity; custom/Kotlin activities require manual integration.');
const file = files[0];
let text = fs.readFileSync(file, 'utf8');
const parent = 'com.company.hotupdatecapacitor.HotUpdateActivity';
const declaration = /\bclass\s+MainActivity\s+extends\s+(?:com\.getcapacitor\.)?BridgeActivity\b/g;
if (new RegExp('\\bclass\\s+MainActivity\\s+extends\\s+' + parent.replace(/\./g,'\\.')+'\\b').test(text)) {
  console.log('Hot Update startup already configured.');
} else {
  if ([...text.matchAll(declaration)].length !== 1) throw new Error('Unexpected MainActivity superclass; refusing to change custom activity.');
  text = text.replace(declaration, 'class MainActivity extends ' + parent);
  fs.writeFileSync(file, text);
  console.log('Hot Update startup configured: ' + file);
}

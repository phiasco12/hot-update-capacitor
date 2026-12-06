const { registerPlugin } = require('@capacitor/core');
exports.HotUpdate = registerPlugin('HotUpdate');

const tools = require('./plugin-tools.cjs').createPluginTools(exports.HotUpdate);
exports.validatePluginCompatibility = tools.validatePluginCompatibility;
exports.applyRemotePluginConfig = tools.applyRemotePluginConfig;

import { registerPlugin } from '@capacitor/core';
export const HotUpdate = registerPlugin('HotUpdate');

import pluginTools from './plugin-tools.cjs';
const tools = pluginTools.createPluginTools(HotUpdate);
export const validatePluginCompatibility = tools.validatePluginCompatibility;
export const applyRemotePluginConfig = tools.applyRemotePluginConfig;

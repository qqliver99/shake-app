// What the page may ask of the Mac. The same names as on Android, so the page is the same code.
'use strict';
const { ipcRenderer, contextBridge, webFrame } = require('electron');
if (webFrame.registerURLSchemeAsPrivileged) webFrame.registerURLSchemeAsPrivileged('shake'); // the old engine needs telling before it will fetch files that arrived
const ask = name => (...a) => ipcRenderer.sendSync('native', name, a), tell = name => (...a) => { ipcRenderer.send('native', name, a); };
const Native = { desk: true, legacy: Number(process.versions.chrome.split('.')[0]) < 110 };
for (const n of ['writeFile', 'sendFile', 'saveFile', 'info']) Native[n] = ask(n);
for (const n of ['start', 'link', 'blue', 'sendBytes', 'allowFiles', 'dropFile', 'dropIncoming', 'fullscreen', 'keep', 'notify', 'alerts', 'badge', 'words', 'keySettings', 'menu', 'leave', 'allow', 'locate', 'dance']) Native[n] = tell(n);
Native.listen = f => { ipcRenderer.on('event', (e, ...a) => f(...a)); };
if (contextBridge && process.contextIsolated) contextBridge.exposeInMainWorld('Native', Native); else window.Native = Native;

const { app, BrowserWindow, Menu, clipboard, shell, ipcMain, nativeImage, nativeTheme, protocol, net, safeStorage, screen } = require('electron');
const path = require('node:path');
const fs = require('node:fs');
const { pathToFileURL } = require('node:url');

const isDev = !app.isPackaged;
const isMac = process.platform === 'darwin';
const devServerUrl = process.env.ELECTRON_DEV_SERVER_URL || 'http://localhost:5173';
const buildDir = path.join(__dirname, '../build');
const appUrl = 'app://local/';

// redirectToLogin() (authRedirect.ts) navigates this window straight to the
// login UI, which redirects back to https://chat.lhamacorp.com/auth/callback
// on success - both legs must stay inside this window (same as the previous
// Tauri build, which had no navigation guard) or the OAuth round trip
// finishes in the system browser instead of coming back to the app.
const authNavigationOrigins = ['https://login.lhamacorp.com', 'https://chat.lhamacorp.com'];

function isAuthNavigation(url) {
	return authNavigationOrigins.some((origin) => url === origin || url.startsWith(`${origin}/`));
}

// SvelteKit's static fallback page (build/index.html) uses root-absolute
// asset paths ("/_app/...") since it must work at any URL depth on a real
// server. Those paths resolve against the filesystem root under file://,
// so we serve the build dir through a custom scheme instead - it behaves
// like an http root, and unmatched paths fall back to index.html for
// client-side routing.
protocol.registerSchemesAsPrivileged([
	{
		scheme: 'app',
		privileges: { standard: true, secure: true, supportFetchAPI: true, corsEnabled: true }
	}
]);

// The app is fully controlled through its own UI, so there's no visible
// File/Edit/View/Window menu bar. On macOS, though, Cmd+C/V/X/A/Z are only
// routed to the focused web content if the app menu declares matching
// roles - an app with no menu at all loses those shortcuts entirely, which
// broke pasting into the chat input. Keep a bare Edit role menu on macOS
// (it lives in the system menu bar, not an in-window one) and drop the
// menu entirely elsewhere, where those shortcuts work natively.
if (isMac) {
	Menu.setApplicationMenu(
		Menu.buildFromTemplate([
			{ role: 'appMenu' },
			{
				label: 'Edit',
				submenu: [
					{ role: 'undo' },
					{ role: 'redo' },
					{ type: 'separator' },
					{ role: 'cut' },
					{ role: 'copy' },
					{ role: 'paste' },
					{ role: 'selectAll' }
				]
			}
		])
	);
} else {
	Menu.setApplicationMenu(null);
}

let mainWindow = null;

// Small on-disk JSON store (mirrors the durable file-backed store the
// Tauri build used) - keeps auth data available across restarts even if
// localStorage inside the renderer doesn't persist reliably.
const storeFile = path.join(app.getPath('userData'), 'auth.json');

function readJsonFile(file) {
	try {
		return JSON.parse(fs.readFileSync(file, 'utf8'));
	} catch {
		return {};
	}
}

function readStore() {
	return readJsonFile(storeFile);
}

function writeStore(data) {
	fs.mkdirSync(path.dirname(storeFile), { recursive: true });
	fs.writeFileSync(storeFile, JSON.stringify(data), 'utf8');
}

// Long-lived secrets (the refresh token) live in their own file, encrypted
// with the OS keychain via safeStorage, instead of next to the access token in
// auth.json. On Linux without a real keyring Chromium falls back to a
// hard-coded key ("basic_text"), which is no protection at all - there the
// value is stored as-is (same exposure as auth.json, owner-only file mode) so
// the user can still stay signed in across restarts.
const secretFile = path.join(app.getPath('userData'), 'secrets.json');

function canEncryptSecrets() {
	try {
		if (!safeStorage.isEncryptionAvailable()) return false;
		if (typeof safeStorage.getSelectedStorageBackend === 'function') {
			return !['basic_text', 'unknown'].includes(safeStorage.getSelectedStorageBackend());
		}
		return true;
	} catch {
		return false;
	}
}

function readSecrets() {
	return readJsonFile(secretFile);
}

function writeSecrets(data) {
	fs.mkdirSync(path.dirname(secretFile), { recursive: true });
	fs.writeFileSync(secretFile, JSON.stringify(data), { encoding: 'utf8', mode: 0o600 });
}

// Window size/position survive restarts via a small JSON file. Kept apart
// from auth.json so a corrupt or stale entry here can never affect sign-in.
const windowStateFile = path.join(app.getPath('userData'), 'window-state.json');
const defaultWindowSize = { width: 800, height: 600 };

function readWindowState() {
	const s = readJsonFile(windowStateFile);
	return Number.isFinite(s.width) && Number.isFinite(s.height) ? s : null;
}

function writeWindowState(win) {
	if (win.isDestroyed() || win.isMinimized() || win.isFullScreen()) return;
	try {
		// getNormalBounds ignores maximized/fullscreen geometry, so un-maximizing
		// later still restores the user's chosen size.
		const state = { ...win.getNormalBounds(), isMaximized: win.isMaximized() };
		fs.mkdirSync(path.dirname(windowStateFile), { recursive: true });
		fs.writeFileSync(windowStateFile, JSON.stringify(state), 'utf8');
	} catch {
		// Losing the window size is not worth surfacing an error.
	}
}

// A saved position is only reused while it still lands on a connected display
// (a monitor may have been unplugged since); otherwise let the OS place it.
function restoredWindowBounds() {
	const saved = readWindowState();
	if (!saved) return { bounds: { ...defaultWindowSize }, isMaximized: false };
	const bounds = { width: saved.width, height: saved.height };
	if (Number.isFinite(saved.x) && Number.isFinite(saved.y)) {
		const visible = screen.getAllDisplays().some(({ workArea: a }) => {
			return (
				saved.x < a.x + a.width &&
				saved.x + saved.width > a.x &&
				saved.y < a.y + a.height &&
				saved.y + saved.height > a.y
			);
		});
		if (visible) {
			bounds.x = saved.x;
			bounds.y = saved.y;
		}
	}
	return { bounds, isMaximized: saved.isMaximized === true };
}

function createWindow() {
	const restored = restoredWindowBounds();
	mainWindow = new BrowserWindow({
		title: 'Chat',
		...restored.bounds,
		resizable: true,
		fullscreen: false,
		// Shown on first paint instead of as an empty window; the color covers the gap
		// until then (#ffffff / #0c0c10 are the light and dark --app-bg).
		show: false,
		backgroundColor: nativeTheme.shouldUseDarkColors ? '#0c0c10' : '#ffffff',
		icon: path.join(__dirname, '../build-resources/icon.png'),
		webPreferences: {
			preload: path.join(__dirname, 'preload.cjs'),
			contextIsolation: true,
			nodeIntegration: false,
			sandbox: true
		}
	});

	// window.open()/target=_blank must open in the OS browser, not a second
	// app window - deny in-app window creation and hand the URL to shell.
	mainWindow.webContents.setWindowOpenHandler(({ url }) => {
		shell.openExternal(url);
		return { action: 'deny' };
	});

	// Electron has no default context menu: provide cut/copy/paste for inputs
	// and copy/save for selected text, links and images.
	mainWindow.webContents.on('context-menu', (_event, params) => {
		const items = [];
		if (params.isEditable) {
			items.push(
				{ role: 'undo', enabled: params.editFlags.canUndo },
				{ role: 'redo', enabled: params.editFlags.canRedo },
				{ type: 'separator' },
				{ role: 'cut', enabled: params.editFlags.canCut },
				{ role: 'copy', enabled: params.editFlags.canCopy },
				{ role: 'paste', enabled: params.editFlags.canPaste },
				{ type: 'separator' },
				{ role: 'selectAll', enabled: params.editFlags.canSelectAll }
			);
		} else if (params.selectionText) {
			items.push({ role: 'copy' });
		}
		if (params.mediaType === 'image' && params.srcURL) {
			if (items.length) items.push({ type: 'separator' });
			items.push(
				{
					label: 'Save Image As…',
					click: () => mainWindow?.webContents.downloadURL(params.srcURL)
				},
				{
					label: 'Copy Image',
					click: () => mainWindow?.webContents.copyImageAt(params.x, params.y)
				}
			);
		}
		if (params.linkURL) {
			if (items.length) items.push({ type: 'separator' });
			items.push({ label: 'Copy Link', click: () => clipboard.writeText(params.linkURL) });
		}
		if (items.length) Menu.buildFromTemplate(items).popup({ window: mainWindow });
	});

	mainWindow.webContents.on('will-navigate', (event, url) => {
		if (isDev && url.startsWith(devServerUrl)) return;
		if (!isDev && url.startsWith('app://')) return;
		if (isAuthNavigation(url)) return;
		event.preventDefault();
		shell.openExternal(url);
	});

	if (isDev) {
		mainWindow.loadURL(devServerUrl);
	} else {
		mainWindow.loadURL(appUrl);
	}

	const win = mainWindow;
	const showWindow = () => {
		if (win.isDestroyed() || win.isVisible()) return;
		if (restored.isMaximized) win.maximize();
		win.show();
	};
	win.once('ready-to-show', showWindow);
	// Never leave the user without a window if the first paint doesn't come.
	setTimeout(showWindow, 3000);

	let saveTimer = null;
	const scheduleSave = () => {
		clearTimeout(saveTimer);
		saveTimer = setTimeout(() => {
			if (mainWindow) writeWindowState(mainWindow);
		}, 500);
	};
	mainWindow.on('resize', scheduleSave);
	mainWindow.on('move', scheduleSave);
	mainWindow.on('close', () => {
		clearTimeout(saveTimer);
		writeWindowState(mainWindow);
	});

	mainWindow.on('closed', () => {
		mainWindow = null;
	});
}

ipcMain.handle('store:get', (_event, key) => readStore()[key]);
ipcMain.handle('store:set', (_event, key, value) => {
	const data = readStore();
	data[key] = value;
	writeStore(data);
});
ipcMain.handle('store:delete', (_event, key) => {
	const data = readStore();
	delete data[key];
	writeStore(data);
});

ipcMain.handle('secret:get', (_event, key) => {
	const entry = readSecrets()[key];
	if (!entry) return undefined;
	if (typeof entry.plain === 'string') return entry.plain;
	if (typeof entry.enc === 'string') {
		try {
			return safeStorage.decryptString(Buffer.from(entry.enc, 'base64'));
		} catch (error) {
			console.error('Failed to decrypt stored secret:', error);
		}
	}
	return undefined;
});
ipcMain.handle('secret:set', (_event, key, value) => {
	if (typeof value !== 'string') return;
	const data = readSecrets();
	data[key] = canEncryptSecrets()
		? { enc: safeStorage.encryptString(value).toString('base64') }
		: { plain: value };
	writeSecrets(data);
});
ipcMain.handle('secret:delete', (_event, key) => {
	const data = readSecrets();
	delete data[key];
	writeSecrets(data);
});

let overlayDot = null;

ipcMain.handle('badge:set', (_event, count) => {
	const unread = typeof count === 'number' && count > 0 ? count : 0;

	if (process.platform === 'darwin' || process.platform === 'linux') {
		app.setBadgeCount(unread);
		return;
	}

	if (process.platform === 'win32' && mainWindow) {
		if (unread > 0) {
			overlayDot ??= nativeImage.createFromPath(path.join(__dirname, '../build-resources/overlay-dot.png'));
			mainWindow.setOverlayIcon(overlayDot, `${unread} unread message${unread === 1 ? '' : 's'}`);
		} else {
			mainWindow.setOverlayIcon(null, '');
		}
	}
});

// macOS auto-update bypasses electron-updater/Squirrel.Mac entirely (see
// macUpdater.cjs) because Squirrel.Mac requires a paid Apple Developer ID
// signature to validate updates. Windows/Linux use electron-updater.
// Both are loaded on the first update check, not at startup.
let macUpdater = null;
let autoUpdater = null;

function getMacUpdater() {
	macUpdater ??= require('./macUpdater.cjs');
	return macUpdater;
}

function getAutoUpdater() {
	if (autoUpdater) return autoUpdater;
	({ autoUpdater } = require('electron-updater'));
	autoUpdater.autoDownload = true;
	autoUpdater.autoInstallOnAppQuit = false;
	let downloading = false;
	const sendProgress = (percent) => mainWindow?.webContents.send('updater:progress', percent);
	autoUpdater.on('update-available', () => {
		if (downloading) return;
		downloading = true;
		sendProgress(0);
	});
	autoUpdater.on('download-progress', ({ percent }) => sendProgress(Math.floor(percent)));
	autoUpdater.on('update-downloaded', () => {
		downloading = false;
		mainWindow?.webContents.send('updater:ready');
	});
	autoUpdater.on('error', (error) => {
		console.error('Auto updater error:', error);
		if (downloading) sendProgress(null);
		downloading = false;
	});
	return autoUpdater;
}

async function checkForUpdate() {
	if (isMac) return getMacUpdater().checkForUpdate(mainWindow);
	try {
		const result = await getAutoUpdater().checkForUpdates();
		// The 'error' event already reports a failed download.
		result?.downloadPromise?.catch(() => {});
		return !!result;
	} catch (error) {
		console.error('Update check failed:', error);
		return false;
	}
}

// Every full page load (e.g. the sign-in round trip) asks for a check; reuse a recent one.
const UPDATE_CHECK_REUSE_MS = 2 * 60 * 1000;
let lastUpdateCheck = null;

ipcMain.handle('updater:check', () => {
	if (isDev) return false;
	// A check still running (a long download on macOS) is always shared; a failed one is not reused.
	const { pending, at } = lastUpdateCheck ?? {};
	if (!lastUpdateCheck || (!pending && Date.now() - at > UPDATE_CHECK_REUSE_MS)) {
		const check = { at: Date.now(), pending: true };
		check.result = checkForUpdate().then((ok) => {
			check.pending = false;
			if (!ok && lastUpdateCheck === check) lastUpdateCheck = null;
			return ok;
		});
		lastUpdateCheck = check;
	}
	return lastUpdateCheck.result;
});

ipcMain.handle('updater:quit-and-install', () => {
	if (isMac) {
		getMacUpdater().quitAndInstall();
		return;
	}
	getAutoUpdater().quitAndInstall();
});

app.whenReady().then(() => {
	protocol.handle('app', async (request) => {
		const { pathname } = new URL(request.url);
		let filePath = path.normalize(path.join(buildDir, decodeURIComponent(pathname)));

		const isFile = filePath.startsWith(buildDir) && (await fs.promises.stat(filePath).catch(() => null))?.isFile();
		if (!isFile) {
			filePath = path.join(buildDir, 'index.html');
		}

		return net.fetch(pathToFileURL(filePath).toString());
	});

	createWindow();

	app.on('activate', () => {
		if (BrowserWindow.getAllWindows().length === 0) {
			createWindow();
		}
	});
});

app.on('window-all-closed', () => {
	if (process.platform !== 'darwin') {
		app.quit();
	}
});

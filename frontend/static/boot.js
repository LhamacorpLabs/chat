// Runs before the first paint (see src/app.html). Keep the theme part in sync with src/lib/stores/theme.ts.
(function () {
	var stored = localStorage.getItem('theme');
	var theme = stored || (window.matchMedia && window.matchMedia('(prefers-color-scheme: dark)').matches ? 'dark' : 'light');
	document.documentElement.setAttribute('data-theme', theme);
	// Named palettes (themes.css) layer on top; each pins its own mode.
	var palettes = { nord: 'dark', dracula: 'dark', gruvbox: 'dark', 'solarized-light': 'light', 'rose-dawn': 'light' };
	var palette = localStorage.getItem('palette');
	if (palette && palettes[palette]) {
		document.documentElement.setAttribute('data-theme', palettes[palette]);
		document.documentElement.setAttribute('data-palette', palette);
	}

	// Loaded without blocking the first paint (the system font shows until it arrives).
	var fonts = document.getElementById('web-fonts');
	if (fonts) {
		fonts.addEventListener('load', function () {
			fonts.media = 'all';
		});
	}
})();

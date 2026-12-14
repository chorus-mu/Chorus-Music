import tailwindcss from '@tailwindcss/vite';
import adapter from '@sveltejs/adapter-static';
import { sveltekit } from '@sveltejs/kit/vite';
import { defineConfig } from 'vite';
import { fileURLToPath } from 'node:url';

const iconsDef = fileURLToPath(new URL('./src/lib/icons/definitions.ts', import.meta.url));
const iconsSvelte = fileURLToPath(new URL('./src/lib/icons/index.ts', import.meta.url));

export default defineConfig({
	server: {
		port: 5183,
		strictPort: true
	},
	resolve: {
		alias: {
			'@hugeicons/core-free-icons': iconsDef,
			'@hugeicons/svelte': iconsSvelte
		}
	},
	optimizeDeps: {
		exclude: ['@hugeicons/core-free-icons', '@hugeicons/svelte'],
		include: [
			'@tauri-apps/api/app',
			'@tauri-apps/api/core',
			'@tauri-apps/api/event',
			'@tauri-apps/api/webview',
			'@tauri-apps/api/window',
			'@tauri-apps/plugin-clipboard-manager',
			'@tauri-apps/plugin-dialog',
			'@tauri-apps/plugin-process',
			'@tauri-apps/plugin-updater',
			'bits-ui',
			'mode-watcher',
			'tailwind-merge',
			'tailwind-variants'
		]
	},
	plugins: [
		{
			name: 'limusic-dev-referrer-policy',
			configureServer(server) {
				server.middlewares.use((_req, res, next) => {
					res.setHeader('Referrer-Policy', 'no-referrer');
					next();
				});
			}
		},
		tailwindcss(),
		sveltekit({
			alias: {
				'$lib': 'src/lib',
				'@hugeicons/core-free-icons': 'src/lib/icons/definitions.ts',
				'@hugeicons/svelte': 'src/lib/icons/index.ts'
			},
			compilerOptions: {
				// Force runes mode for the project, except for libraries. Can be removed in svelte 6.
				runes: ({ filename }) => filename.split(/[/\\]/).includes('node_modules') ? undefined : true
			},
			// SPA fallback so the dynamic /playlist/[id] route resolves on direct load. context/18.
			adapter: adapter({ fallback: 'index.html' })
		})
	]
});

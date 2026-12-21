export type UnlistenFn = () => void;

interface ChorusEventBridge {
  on<T = unknown>(event: string, cb: (payload: T) => void): UnlistenFn;
}

declare global {
  interface Window {
    __CHORUS_EVENTS__?: ChorusEventBridge;
  }
}

/**
 * Same-origin custom-protocol HTTP IPC (`POST /__ipc/<cmd>`).
 * Drop-in replacement for `@tauri-apps/api/core` `invoke`.
 */
const IPC_BASE =
  typeof window !== 'undefined' && window.location.origin.startsWith('http://localhost:')
    ? 'http://chorus.localhost'
    : '';

export async function invoke<T = unknown>(
  cmd: string,
  args: Record<string, unknown> = {},
): Promise<T> {
  const res = await fetch(`${IPC_BASE}/__ipc/${encodeURIComponent(cmd)}`, {
    method: 'POST',
    headers: { 'content-type': 'application/json' },
    body: JSON.stringify(args ?? {}),
  });
  const text = await res.text();
  if (!res.ok) {
    throw new Error(text || `IPC command failed (${res.status}): ${cmd}`);
  }
  return (text ? JSON.parse(text) : undefined) as T;
}

/**
 * Drop-in replacement for `@tauri-apps/api/event` `listen`.
 */
export async function listen<T = unknown>(
  event: string,
  handler: (event: { event: string; payload: T }) => void,
): Promise<UnlistenFn> {
  if (!window.__CHORUS_EVENTS__) {
    return () => {};
  }
  return window.__CHORUS_EVENTS__.on<T>(event, (payload) => {
    handler({ event, payload });
  });
}

export function convertFileSrc(filePath: string, protocol = 'chorus-asset'): string {
  const encoded = encodeURIComponent(filePath);
  return `${protocol}://localhost/${encoded}`;
}

export async function getVersion(): Promise<string> {
  try {
    const info = await invoke<{ version?: string }>('app_info');
    return info?.version ?? '0.1.0';
  } catch {
    return '0.1.0';
  }
}

export async function writeText(text: string): Promise<void> {
  if (navigator?.clipboard?.writeText) {
    await navigator.clipboard.writeText(text);
    return;
  }
  await invoke('clipboard_write', { text });
}

/**
 * Drop-in replacements for `@tauri-apps/plugin-dialog` `open` / `save`.
 */
export async function open(options: Record<string, unknown> = {}): Promise<string | string[] | null> {
  return invoke<string | string[] | null>('dialog_open', options);
}

export async function save(options: Record<string, unknown> = {}): Promise<string | null> {
  return invoke<string | null>('dialog_save', options);
}

export async function relaunch(): Promise<void> {
  await invoke('app_relaunch');
}

export function getCurrentWebview() {
  return {
    async setZoom(factor: number): Promise<void> {
      await invoke('webview_set_zoom', { factor });
    },
  };
}

export function getCurrentWindow() {
  const label =
    typeof window !== 'undefined' &&
    new URLSearchParams(window.location.search).get('window') === 'mini'
      ? 'mini'
      : 'main';
  return {
    label,
    async minimize() {
      await invoke('window_minimize');
    },
    async maximize() {
      await invoke('window_maximize');
    },
    async unmaximize() {
      await invoke('window_unmaximize');
    },
    async toggleMaximize() {
      await invoke('window_toggle_maximize');
    },
    async close() {
      await invoke('window_close');
    },
    async hide() {
      await invoke('window_hide');
    },
    async show() {
      await invoke('window_show');
    },
    async setFocus() {
      await invoke('window_focus');
    },
    async setTitle(title: string) {
      await invoke('window_set_title', { title });
    },
    async setFullscreen(fullscreen: boolean) {
      await invoke('window_set_fullscreen', { fullscreen });
    },
    async isFullscreen(): Promise<boolean> {
      return invoke<boolean>('window_is_fullscreen').catch(() => false);
    },
    async isMaximized(): Promise<boolean> {
      return invoke<boolean>('window_is_maximized').catch(() => false);
    },
    async startDragging() {
      await invoke('window_start_dragging');
    },
    async startResizeDragging(direction: string) {
      await invoke('window_start_resize_dragging', { direction });
    },
    async onResized(cb: () => void): Promise<UnlistenFn> {
      return listen('window:resized', cb);
    },
    async onCloseRequested(cb: (event: { preventDefault: () => void }) => void): Promise<UnlistenFn> {
      return listen('window:close-requested', () => {
        cb({ preventDefault: () => {} });
      });
    },
  };
}

/**
 * Drop-in stubs for `@tauri-apps/plugin-updater` `check` / `Update`.
 */
export class Update {
  version = '';
  body?: string;
  date?: string;
  constructor(meta?: { version?: string; body?: string; date?: string }) {
    if (!meta) return;
    if (meta.version !== undefined) this.version = meta.version;
    if (meta.body !== undefined) this.body = meta.body;
    if (meta.date !== undefined) this.date = meta.date;
  }
  async downloadAndInstall(_onEvent?: (event: unknown) => void): Promise<void> {}
}

export async function check(_options?: Record<string, unknown>): Promise<Update | null> {
  return null;
}

export interface IconDefinition {
    viewBox: string;
    elements: Array<[string, Record<string, string>]>;
    [index: number]: [string, Record<string, string>];
    length: number;
}

function createIcon(viewBox: string, elements: Array<[string, Record<string, string>]>): IconDefinition {
    const def = elements as any;
    def.viewBox = viewBox;
    def.elements = elements;
    return def;
}

// ==========================================
// 1. NAVIGATION & APP CORE
// ==========================================

export const Home01Icon: IconDefinition = createIcon("0 0 24 24", [
    ["path", {"d": "M12,4.44l7,6.09V20h-4v-5v-1h-1h-4H9v1v5H5v-9.47L12,4.44M12,3.12l-8,6.96V21h6v-6h4v6h6V10.08L12,3.12L12,3.12z", "fill": "currentColor"}]
]);

export const ExploreIcon: IconDefinition = createIcon("0 0 24 24", [
    ["path", {"d": "M9.8,9.8l-3.83,8.23l8.23,-3.83l3.83,-8.23L9.8,9.8zM13.08,12.77c-0.21,0.29 -0.51,0.48 -0.86,0.54c-0.07,0.01 -0.15,0.02 -0.22,0.02c-0.28,0 -0.54,-0.08 -0.77,-0.25c-0.29,-0.21 -0.48,-0.51 -0.54,-0.86c-0.06,-0.35 0.02,-0.71 0.23,-0.99c0.21,-0.29 0.51,-0.48 0.86,-0.54c0.35,-0.06 0.7,0.02 0.99,0.23c0.29,0.21 0.48,0.51 0.54,0.86C13.37,12.13 13.29,12.48 13.08,12.77z", "fill": "currentColor"}],
    ["path", {"d": "M12,3c4.96,0 9,4.04 9,9s-4.04,9 -9,9s-9,-4.04 -9,-9S7.04,3 12,3M12,2C6.48,2 2,6.48 2,12s4.48,10 10,10s10,-4.48 10,-10S17.52,2 12,2L12,2z", "fill": "currentColor"}]
]);

// Search lens: Optical ring with 45-degree precision ergonomic grip handle
export const Search01Icon: IconDefinition = createIcon("0 0 24 24", [
    ["path", {"d": "M10 2.5a7.5 7.5 0 0 1 5.92 12.1l4.74 4.75a1 1 0 0 1-1.42 1.41l-4.74-4.74A7.5 7.5 0 1 1 10 2.5zm0 2a5.5 5.5 0 1 0 0 11 5.5 5.5 0 0 0 0-11z", "fill": "currentColor"}]
]);
export const SearchIcon: IconDefinition = Search01Icon;
export const SearchList01Icon: IconDefinition = createIcon("0 0 24 24", [
    ["path", {"d": "M4 5h7a1 1 0 0 1 0 2H4a1 1 0 1 1 0-2zm0 5h5a1 1 0 0 1 0 2H4a1 1 0 0 1 0-2zm0 5h4a1 1 0 0 1 0 2H4a1 1 0 0 1 0-2zm12-4.5a4.5 4.5 0 1 0-2.83 4.19l2.71 2.72a1 1 0 0 0 1.41-1.42l-2.71-2.71A4.48 4.48 0 0 0 16 10.5zm-2.5 0a2.5 2.5 0 1 1 5 0 2.5 2.5 0 0 1-5 0z", "fill": "currentColor"}]
]);

export const LibraryIcon: IconDefinition = createIcon("0 0 24 24", [
    ["path", {"d": "M16,6v2h-2v5c0,1.1 -0.9,2 -2,2s-2,-0.9 -2,-2s0.9,-2 2,-2c0.37,0 0.7,0.11 1,0.28V6H16z", "fill": "currentColor"}],
    ["path", {"d": "M18,20H4V6H3v15h15V20zM21,3H6v15h15V3zM7,4h13v13H7V4z", "fill": "currentColor"}]
]);

// Stats & Frequency spectrum: Ascending acoustic equalizer bars with trend pulse
export const Chart02Icon: IconDefinition = createIcon("0 0 24 24", [
    ["path", {"d": "M3 19a1 1 0 0 1 1-1h16a1 1 0 1 1 0 2H4a1 1 0 0 1-1-1zm2-7a1 1 0 0 1 1-1h2a1 1 0 0 1 1 1v4H5v-4zm5-5a1 1 0 0 1 1-1h2a1 1 0 0 1 1 1v9h-4V7zm5-3a1 1 0 0 1 1-1h2a1 1 0 0 1 1 1v12h-4V4z", "fill": "currentColor"}]
]);

// Settings & Preferences:
export const Settings01Icon: IconDefinition = createIcon("0 0 24 24", [
    ["path", {"d": "M19.43,12.98c0.04,-0.32 0.07,-0.64 0.07,-0.98 0,-0.34 -0.03,-0.66 -0.07,-0.98l2.11,-1.65c0.19,-0.15 0.24,-0.42 0.12,-0.64l-2,-3.46c-0.09,-0.16 -0.26,-0.25 -0.44,-0.25 -0.06,0 -0.12,0.01 -0.17,0.03l-2.49,1c-0.52,-0.4 -1.08,-0.73 -1.69,-0.98l-0.38,-2.65C14.46,2.18 14.25,2 14,2h-4c-0.25,0 -0.46,0.18 -0.49,0.42l-0.38,2.65c-0.61,0.25 -1.17,0.59 -1.69,0.98l-2.49,-1c-0.06,-0.02 -0.12,-0.03 -0.18,-0.03 -0.17,0 -0.34,0.09 -0.43,0.25l-2,3.46c-0.13,0.22 -0.07,0.49 0.12,0.64l2.11,1.65c-0.04,0.32 -0.07,0.65 -0.07,0.98 0,0.33 0.03,0.66 0.07,0.98l-2.11,1.65c-0.19,0.15 -0.24,0.42 -0.12,0.64l2,3.46c0.09,0.16 0.26,0.25 0.44,0.25 0.06,0 0.12,-0.01 0.17,-0.03l2.49,-1c0.52,0.4 1.08,0.73 1.69,0.98l0.38,2.65c0.03,0.24 0.24,0.42 0.49,0.42h4c0.25,0 0.46,-0.18 0.49,-0.42l0.38,-2.65c0.61,-0.25 1.17,-0.59 1.69,-0.98l2.49,1c0.06,0.02 0.12,0.03 0.18,0.03 0.17,0 0.34,-0.09 0.43,-0.25l2,-3.46c0.12,-0.22 0.07,-0.49 -0.12,-0.64l-2.11,-1.65zM17.45,11.27c0.04,0.31 0.05,0.52 0.05,0.73 0,0.21 -0.02,0.43 -0.05,0.73l-0.14,1.13 0.89,0.7 1.08,0.84 -0.7,1.21 -1.27,-0.51 -1.04,-0.42 -0.9,0.68c-0.43,0.32 -0.84,0.56 -1.25,0.73l-1.06,0.43 -0.16,1.13 -0.2,1.35h-1.4l-0.19,-1.35 -0.16,-1.13 -1.06,-0.43c-0.43,-0.18 -0.83,-0.41 -1.23,-0.71l-0.91,-0.7 -1.06,0.43 -1.27,0.51 -0.7,-1.21 1.08,-0.84 0.89,-0.7 -0.14,-1.13c-0.03,-0.31 -0.05,-0.54 -0.05,-0.74s0.02,-0.43 0.05,-0.73l0.14,-1.13 -0.89,-0.7 -1.08,-0.84 0.7,-1.21 1.27,0.51 1.04,0.42 0.9,-0.68c0.43,-0.32 0.84,-0.56 1.25,-0.73l1.06,-0.43 0.16,-1.13 0.2,-1.35h1.39l0.19,1.35 0.16,1.13 1.06,0.43c0.43,0.18 0.83,0.41 1.23,0.71l0.91,0.7 1.06,-0.43 1.27,-0.51 0.7,1.21 -1.07,0.85 -0.89,0.7 0.14,1.13zM12,8c-2.21,0 -4,1.79 -4,4s1.79,4 4,4 4,-1.79 4,-4 -1.79,-4 -4,-4zM12,14c-1.1,0 -2,-0.9 -2,-2s0.9,-2 2,-2 2,0.9 2,2 -0.9,2 -2,2z", "fill": "currentColor"}]
]);

// Settings02Icon: Equalizer mixer console sliders (General settings tuning)
export const Settings02Icon: IconDefinition = createIcon("0 0 24 24", [
    ["path", {
        "d": "M4 21v-7M4 10V3M12 21v-9M12 8V3M20 21v-5M20 12V3M1 14h6M9 8h6M17 16h6",
        "fill": "none",
        "stroke": "currentColor",
        "stroke-width": "2",
        "stroke-linecap": "round",
        "stroke-linejoin": "round"
    }]
]);

// Sidebar layout toggle: Browser / app window with left navigation column
export const SidebarLeftIcon: IconDefinition = createIcon("0 0 24 24", [
    ["path", {"d": "M4 3a2 2 0 0 0-2 2v14a2 2 0 0 0 2 2h16a2 2 0 0 0 2-2V5a2 2 0 0 0-2-2H4zm0 2h4v14H4V5zm6 14V5h10v14H10z", "fill": "currentColor"}]
]);

// ==========================================
// 2. PLAYBACK CONTROLS
// ==========================================

// --- PRESERVED UNTOUCHED (USER LOVES THESE) ---
export const PlayIcon: IconDefinition = createIcon("0 0 960 960", [
    ["path", {"d": "M320,760v-560l440,280 -440,280ZM400,480ZM400,614 L610,480 400,346v268Z", "fill": "currentColor"}]
]);
export const Play01Icon: IconDefinition = PlayIcon;

export const PauseIcon: IconDefinition = createIcon("0 0 960 960", [
    ["path", {"d": "M520,760v-560h240v560L520,760ZM200,760v-560h240v560L200,760ZM600,680h80v-400h-80v400ZM280,680h80v-400h-80v400ZM280,280v400,-400ZM600,280v400,-400Z", "fill": "currentColor"}]
]);

export const NextIcon: IconDefinition = createIcon("0 0 960 960", [
    ["path", {"d": "M660,720v-480h80v480h-80ZM220,720v-480l360,240 -360,240ZM300,480ZM300,570 L436,480 300,390v180Z", "fill": "currentColor"}]
]);

export const PreviousIcon: IconDefinition = createIcon("0 0 960 960", [
    ["path", {"d": "M220,720v-480h80v480h-80ZM740,720L380,480l360,-240v480ZM660,480ZM660,570v-180l-136,90 136,90Z", "fill": "currentColor"}]
]);

export const GoForward15SecIcon: IconDefinition = createIcon("0 0 24 24", [
    ["path", {"d": "M12 5V1l5 5-5 5V7c-3.31 0-6 2.69-6 6s2.69 6 6 6 6-2.69 6-6h2c0 4.42-3.58 8-8 8s-8-3.58-8-8 3.58-8 8-8zm-1.8 11h-.85v-3.26l-1.01.31v-.59l1.81-.61h.05V16zm3.92-1.95c0 .32-.06.6-.17.84-.11.24-.27.43-.47.57-.2.14-.44.2-.72.2-.33 0-.61-.09-.83-.26-.22-.17-.37-.43-.44-.76l.72-.25c.04.2.13.36.26.47.13.11.29.16.48.16.2 0 .36-.07.49-.22.13-.15.19-.36.19-.64 0-.29-.06-.5-.19-.65-.13-.15-.3-.22-.52-.22-.13 0-.26.03-.38.09-.12.06-.21.15-.27.27l-.69-.1.32-2.82h2.51v.67h-1.93l-.15 1.48c.11-.06.22-.1.35-.13.13-.03.26-.04.4-.04.35 0 .64.09.87.28.23.19.38.45.47.78.09.33.13.72.13 1.18z", "fill": "currentColor"}]
]);

export const GoBackward15SecIcon: IconDefinition = createIcon("0 0 24 24", [
    ["path", {"d": "M12 5V1L7 6l5 5V7c3.31 0 6 2.69 6 6s-2.69 6-6 6-6-2.69-6-6H4c0 4.42 3.58 8 8 8s8-3.58 8-8-3.58-8-8-8zm-1.8 11h-.85v-3.26l-1.01.31v-.59l1.81-.61h.05V16zm3.92-1.95c0 .32-.06.6-.17.84-.11.24-.27.43-.47.57-.2.14-.44.2-.72.2-.33 0-.61-.09-.83-.26-.22-.17-.37-.43-.44-.76l.72-.25c.04.2.13.36.26.47.13.11.29.16.48.16.2 0 .36-.07.49-.22.13-.15.19-.36.19-.64 0-.29-.06-.5-.19-.65-.13-.15-.3-.22-.52-.22-.13 0-.26.03-.38.09-.12.06-.21.15-.27.27l-.69-.1.32-2.82h2.51v.67h-1.93l-.15 1.48c.11-.06.22-.1.35-.13.13-.03.26-.04.4-.04.35 0 .64.09.87.28.23.19.38.45.47.78.09.33.13.72.13 1.18z", "fill": "currentColor"}]
]);
// --- END PRESERVED ---

// PlayCircle: Clean rounded disk play button
export const PlayCircleIcon: IconDefinition = createIcon("0 0 24 24", [
    ["path", {"d": "M12 2a10 10 0 1 0 10 10A10 10 0 0 0 12 2zm-2 14.5v-9l6.5 4.5z", "fill": "currentColor"}]
]);

// Shuffle: Fluid S-curve crossing tracks with directional arrowheads
export const ShuffleIcon: IconDefinition = createIcon("0 0 24 24", [
    ["path", {
        "d": "M2 18h1.4c1.3 0 2.5-.6 3.3-1.7l6.1-8.6c.7-1.1 2-1.7 3.3-1.7H22M18 2l4 4-4 4M2 6h1.4c1.3 0 2.5.6 3.3 1.7l6.1 8.6c.7 1.1 2 1.7 3.3 1.7H22M18 14l4 4-4 4",
        "fill": "none",
        "stroke": "currentColor",
        "stroke-width": "2",
        "stroke-linecap": "round",
        "stroke-linejoin": "round"
    }]
]);

// Repeat All: Clean, balanced reciprocal loop arrows
export const RepeatIcon: IconDefinition = createIcon("0 0 24 24", [
    ["path", {
        "d": "M17 2l4 4-4 4M3 11V9a4 4 0 0 1 4-4h14M7 22l-4-4 4-4M21 13v2a4 4 0 0 1-4 4H3",
        "fill": "none",
        "stroke": "currentColor",
        "stroke-width": "2",
        "stroke-linecap": "round",
        "stroke-linejoin": "round"
    }]
]);

// Repeat One: Orbital loop with clean centered numeral '1'
export const RepeatOne01Icon: IconDefinition = createIcon("0 0 24 24", [
    ["path", {
        "d": "M17 2l4 4-4 4M3 11V9a4 4 0 0 1 4-4h14M7 22l-4-4 4-4M21 13v2a4 4 0 0 1-4 4H3M11 10.5l1.5-1.5v6",
        "fill": "none",
        "stroke": "currentColor",
        "stroke-width": "2",
        "stroke-linecap": "round",
        "stroke-linejoin": "round"
    }]
]);

// Queue: Up-next play sequence list with music note indicator
export const Queue01Icon: IconDefinition = createIcon("0 0 24 24", [
    ["path", {"d": "M3 6a1 1 0 0 1 1-1h11a1 1 0 1 1 0 2H4a1 1 0 0 1-1-1zm0 5a1 1 0 0 1 1-1h7a1 1 0 1 1 0 2H4a1 1 0 0 1-1-1zm0 5a1 1 0 0 1 1-1h5a1 1 0 1 1 0 2H4a1 1 0 0 1-1-1zm16-7.5v6.2A2.8 2.8 0 1 1 17 12V9.8l3-.8a1 1 0 0 1 1 1v-.5z", "fill": "currentColor"}]
]);

// Radio / Station: Broadcast transmitter tower radiating wireless sound pulses
export const Radio02Icon: IconDefinition = createIcon("0 0 24 24", [
    ["path", {"d": "M12 10a2.5 2.5 0 1 0 0 5 2.5 2.5 0 0 0 0-5zm-5.66-2.34a1 1 0 0 1 1.42 1.42 5 5 0 0 0 0 7.07 1 1 0 0 1-1.42 1.41 7 7 0 0 1 0-9.9zm11.32 0a7 7 0 0 1 0 9.9 1 1 0 0 1-1.42-1.41 5 5 0 0 0 0-7.07 1 1 0 0 1 1.42-1.42zm-14.14-2.83a1 1 0 0 1 1.41 1.41 9 9 0 0 0 0 12.73 1 1 0 0 1-1.41 1.41 11 11 0 0 1 0-15.55zm16.97 0a11 11 0 0 1 0 15.55 1 1 0 1 1-1.41-1.41 9 9 0 0 0 0-12.73 1 1 0 0 1 1.41-1.41z", "fill": "currentColor"}]
]);

// Favorite Heart: Romantic curvature-continuous heart contour
export const FavouriteIcon: IconDefinition = createIcon("0 0 24 24", [
    ["path", {"d": "M12 21.35l-1.45-1.32C5.4 15.36 2 12.28 2 8.5 2 5.42 4.42 3 7.5 3c1.74 0 3.41.81 4.5 2.09C13.09 3.81 14.76 3 16.5 3 19.58 3 22 5.42 22 8.5c0 3.78-3.4 6.86-8.55 11.54L12 21.35z", "fill": "currentColor"}]
]);

// Studio Microphone: Condenser capsule on studio swivel suspension stand
export const Mic01Icon: IconDefinition = createIcon("0 0 24 24", [
    ["path", {"d": "M12 2a3.5 3.5 0 0 0-3.5 3.5v6a3.5 3.5 0 0 0 7 0v-6A3.5 3.5 0 0 0 12 2zm-5 9.5a1 1 0 0 0-2 0 7 7 0 0 0 6 6.93V21H9a1 1 0 1 0 0 2h6a1 1 0 1 0 0-2h-2v-2.57A7 7 0 0 0 19 11.5a1 1 0 1 0-2 0 5 5 0 0 1-10 0z", "fill": "currentColor"}]
]);
export const MicVocalIcon: IconDefinition = createIcon("0 0 24 24", [
    ["path", {"d": "M12 2a3.5 3.5 0 0 0-3.5 3.5v6a3.5 3.5 0 0 0 7 0v-6A3.5 3.5 0 0 0 12 2zm-5 9.5a1 1 0 0 0-2 0 7 7 0 0 0 6 6.93V21H9a1 1 0 1 0 0 2h6a1 1 0 1 0 0-2h-2v-2.57A7 7 0 0 0 19 11.5a1 1 0 1 0-2 0 5 5 0 0 1-10 0z", "fill": "currentColor"}]
]);

// Synchronized Lyrics typography: Typography serif letter 'A' with stanza lines
export const TextFontIcon: IconDefinition = createIcon("0 0 24 24", [
    ["path", {"d": "M4 4a1 1 0 0 1 1-1h7a1 1 0 0 1 1 1v2a1 1 0 1 1-2 0V5H9v12h1.5a1 1 0 1 1 0 2h-5a1 1 0 1 1 0-2H7V5H5v1a1 1 0 1 1-2 0V4zm11 5a1 1 0 0 1 1-1h4a1 1 0 1 1 0 2h-4a1 1 0 0 1-1-1zm0 4a1 1 0 0 1 1-1h4a1 1 0 1 1 0 2h-4a1 1 0 0 1-1-1zm0 4a1 1 0 0 1 1-1h4a1 1 0 1 1 0 2h-4a1 1 0 0 1-1-1z", "fill": "currentColor"}]
]);

// Infinite Autoplay: Continuous lemniscate ribbon loop
export const InfinityIcon: IconDefinition = createIcon("0 0 24 24", [
    ["path", {"d": "M7.5 7a5 5 0 0 0-3.54 8.54A5 5 0 0 0 7.5 17c1.78 0 3.33-.93 4.5-2.22A6.67 6.67 0 0 1 16.5 17a5 5 0 0 0 0-10c-1.78 0-3.33.93-4.5 2.22A6.67 6.67 0 0 1 7.5 7zm0 2c1.23 0 2.37.7 3.32 1.78l.47.53-.47.53A4.7 4.7 0 0 1 7.5 15a3 3 0 0 1 0-6zm9 0a3 3 0 0 1 0 6 4.7 4.7 0 0 1-3.32-1.16l-.47-.53.47-.53A4.7 4.7 0 0 1 16.5 9z", "fill": "currentColor"}]
]);

// Parametric Pitch & Tempo Tuning: Vertical equalizer slider tracks
export const PreferenceVerticalIcon: IconDefinition = createIcon("0 0 24 24", [
    ["path", {"d": "M6 3a1 1 0 0 1 1 1v4.1a2.5 2.5 0 0 1 0 4.8V20a1 1 0 1 1-2 0v-7.1a2.5 2.5 0 0 1 0-4.8V4a1 1 0 0 1 1-1zm6 0a1 1 0 0 1 1 1v8.1a2.5 2.5 0 0 1 0 4.8V20a1 1 0 1 1-2 0v-2.1a2.5 2.5 0 0 1 0-4.8V4a1 1 0 0 1 1-1zm6 0a1 1 0 0 1 1 1v1.1a2.5 2.5 0 0 1 0 4.8V20a1 1 0 1 1-2 0V9.9a2.5 2.5 0 0 1 0-4.8V4a1 1 0 0 1 1-1z", "fill": "currentColor"}]
]);

// Volume Controls:
// Volume High: Acoustic speaker cone with dual radiating sound waves
export const VolumeHighIcon: IconDefinition = createIcon("0 0 24 24", [
    ["path", {"d": "M14 3.23a1 1 0 0 0-1.07.13L7.6 7.5H4a2 2 0 0 0-2 2v5a2 2 0 0 0 2 2h3.6l5.33 4.14A1 1 0 0 0 14 20.77v-17.54zm3.5 4.2a1 1 0 0 1 1.41-.12 7 7 0 0 1 0 9.38 1 1 0 0 1-1.42-1.4 5 5 0 0 0 0-6.58 1 1 0 0 1 .01-1.28zm2.83-2.83a1 1 0 0 1 1.41 0 11 11 0 0 1 0 14.8 1 1 0 1 1-1.41-1.42 9 9 0 0 0 0-11.96 1 1 0 0 1 0-1.42z", "fill": "currentColor"}]
]);

// Volume Mute: Speaker cone with clean diagonal silence slash
export const VolumeMute02Icon: IconDefinition = createIcon("0 0 24 24", [
    ["path", {"d": "M3.7 2.3a1 1 0 0 0-1.4 1.4l18 18a1 1 0 0 0 1.4-1.4l-3.26-3.26A10.93 10.93 0 0 0 21.74 12a1 1 0 0 0-1.98-.32 8.94 8.94 0 0 1-1.74 3.9L14 11.56V3.23a1 1 0 0 0-1.6-.8l-4.57 3.56L4.7 2.86l-1-.56zm3.9 5.2l6.4 6.4V20.77a1 1 0 0 1-1.6.8L7.6 16.5H4a2 2 0 0 1-2-2v-5a2 2 0 0 1 2-2h3.6z", "fill": "currentColor"}]
]);

// Video / Music Video View:
export const Video01Icon: IconDefinition = createIcon("0 0 24 24", [
    ["path", {"d": "M3 5a2 2 0 0 0-2 2v10a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2v-2.5l4.2 2.8A1 1 0 0 0 23 16.5v-9a1 1 0 0 0-1.8-.8L17 9.5V7a2 2 0 0 0-2-2H3zm0 2h12v10H3V7zm18 3.5v3l-4-2.67v-2.66l4 2.33z", "fill": "currentColor"}]
]);
export const VideoOffIcon: IconDefinition = createIcon("0 0 24 24", [
    ["path", {"d": "M3.7 2.3a1 1 0 0 0-1.4 1.4l2.1 2.1A2 2 0 0 0 3 7v10a2 2 0 0 0 2 2h10.9l3.4 3.4a1 1 0 0 0 1.4-1.4L3.7 2.3zM5 8.41l8.59 8.59H5V8.41zm12 5.18l4.2 2.8A1 1 0 0 0 23 15.5v-9a1 1 0 0 0-1.8-.8L17 8.5V7a2 2 0 0 0-2-2H8.41l2 2H15v4.59l2 2z", "fill": "currentColor"}]
]);

// ==========================================
// 3. LIBRARY TABS & AUDIO MEDIA
// ==========================================

// All vault: 3 cascading overlapping media cards (Library "All" tab)
export const SquareStackIcon: IconDefinition = createIcon("0 0 24 24", [
    ["path", {"d": "M5 3a2 2 0 0 0-2 2v10a1 1 0 1 0 2 0V5h10a1 1 0 1 0 0-2H5zm3 4a2 2 0 0 0-2 2v10a1 1 0 1 0 2 0V9h10a1 1 0 1 0 0-2H8zm3 4a2 2 0 0 0-2 2v8a2 2 0 0 0 2 2h10a2 2 0 0 0 2-2v-8a2 2 0 0 0-2-2H11zm0 2h10v8H11v-8z", "fill": "currentColor"}]
]);

// Playlists: Lined playlist journal ledger with music note badge
export const Playlist02Icon: IconDefinition = createIcon("0 0 24 24", [
    ["path", {"d": "M4 3a2 2 0 0 0-2 2v14a2 2 0 0 0 2 2h16a2 2 0 0 0 2-2V5a2 2 0 0 0-2-2H4zm1 3h8v2H5V6zm0 4h8v2H5v-2zm0 4h5v2H5v-2zm12-4.5V14a2 2 0 1 1-1.5-1.94V8.5h2z", "fill": "currentColor"}]
]);
export const PlayListIcon: IconDefinition = Playlist02Icon;

// Albums (MusicNoteSquare02Icon): Cardboard album cover sleeve with vinyl record slipping out
export const MusicNoteSquare02Icon: IconDefinition = createIcon("0 0 24 24", [
    ["path", {"d": "M3 3a2 2 0 0 0-2 2v14a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2v-1.1a7.5 7.5 0 0 0 6-7.4 7.5 7.5 0 0 0-6-7.4V5a2 2 0 0 0-2-2H3zm0 2h12v14H3V5zm14 3.12A5.5 5.5 0 0 1 20.5 12a5.5 5.5 0 0 1-3.5 3.88V8.12zM17 10.5a1.5 1.5 0 0 1 1.5 1.5 1.5 1.5 0 0 1-1.5 1.5V10.5z", "fill": "currentColor"}]
]);

// Disc / Vinyl records:
export const CdIcon: IconDefinition = createIcon("0 0 24 24", [
    ["path", {"d": "M12 2a10 10 0 1 0 10 10A10 10 0 0 0 12 2zm0 3a7 7 0 1 1-7 7 7 7 0 0 1 7-7zm0 4a3 3 0 1 0 3 3 3 3 0 0 0-3-3zm0 2a1 1 0 1 1-1 1 1 1 0 0 1 1-1z", "fill": "currentColor"}]
]);
export const Vynil02Icon: IconDefinition = CdIcon;
export const Vynil03Icon: IconDefinition = CdIcon;

// Songs: Elegant beamed eighth-notes
export const MusicNote01Icon: IconDefinition = createIcon("0 0 24 24", [
    ["path", {"d": "M19.5 3.5a1 1 0 0 0-.8-.48L9.7 4.15A2 2 0 0 0 8 6.13V15.3A3.5 3.5 0 1 0 10 18.5V9.77l8-1.07v5.6A3.5 3.5 0 1 0 20 17.5V4.5a1 1 0 0 0-.5-1zm-13 16.5a1.5 1.5 0 1 1 1.5-1.5 1.5 1.5 0 0 1-1.5 1.5zm10-1a1.5 1.5 0 1 1 1.5-1.5 1.5 1.5 0 0 1-1.5 1.5z", "fill": "currentColor"}]
]);

// Local Files Storage: Computer NVMe/HDD storage drive with circuit traces and LED
export const HardDriveIcon: IconDefinition = createIcon("0 0 24 24", [
    ["path", {"d": "M4 4a2 2 0 0 0-2 2v12a2 2 0 0 0 2 2h16a2 2 0 0 0 2-2V6a2 2 0 0 0-2-2H4zm0 2h16v8H4V6zm14 10a1.25 1.25 0 1 1-1.25 1.25A1.25 1.25 0 0 1 18 16zm-4 0a1.25 1.25 0 1 1-1.25 1.25A1.25 1.25 0 0 1 14 16z", "fill": "currentColor"}]
]);

// History: Counter-clockwise rewind arrow around precision clock face
export const HistoryIcon: IconDefinition = createIcon("0 0 24 24", [
    ["path", {
        "d": "M3 12a9 9 0 1 0 9-9 9.75 9.75 0 0 0-6.74 2.74L3 8",
        "fill": "none",
        "stroke": "currentColor",
        "stroke-width": "2",
        "stroke-linecap": "round",
        "stroke-linejoin": "round"
    }],
    ["path", {
        "d": "M3 3v5h5",
        "fill": "none",
        "stroke": "currentColor",
        "stroke-width": "2",
        "stroke-linecap": "round",
        "stroke-linejoin": "round"
    }],
    ["path", {
        "d": "M12 7v5l4 2",
        "fill": "none",
        "stroke": "currentColor",
        "stroke-width": "2",
        "stroke-linecap": "round",
        "stroke-linejoin": "round"
    }]
]);

// Daily Discover & Magic Recommendation: 4-pointed constellation star
export const SparklesIcon: IconDefinition = createIcon("0 0 24 24", [
    ["path", {"d": "M12 2c.4 3.7 2.3 5.6 6 6-3.7.4-5.6 2.3-6 6-.4-3.7-2.3-5.6-6-6 3.7-.4 5.6-2.3 6-6zm7 11c.2 1.8 1.2 2.8 3 3-1.8.2-2.8 1.2-3 3-.2-1.8-1.2-2.8-3-3 1.8-.2 2.8-1.2 3-3zm-13 1c.2 1.5 1 2.3 2.5 2.5-1.5.2-2.3 1-2.5 2.5-.2-1.5-1-2.3-2.5-2.5 1.5-.2 2.3-1 2.5-2.5z", "fill": "currentColor"}]
]);

// ==========================================
// 4. ARTISTS, COMMUNITY & SOCIAL
// ==========================================

// Solo Artist / Performer: Vocalist profile with radiating acoustic sound waves
export const UserIcon: IconDefinition = createIcon("0 0 24 24", [
    ["circle", {"cx": "9", "cy": "7", "r": "4", "fill": "none", "stroke": "currentColor", "stroke-width": "2", "stroke-linecap": "round", "stroke-linejoin": "round"}],
    ["path", {
        "d": "M2 21v-2a5 5 0 0 1 10 0v2",
        "fill": "none",
        "stroke": "currentColor",
        "stroke-width": "2",
        "stroke-linecap": "round",
        "stroke-linejoin": "round"
    }],
    ["path", {
        "d": "M16 6a3 3 0 0 1 0 6M19.5 4a7 7 0 0 1 0 10",
        "fill": "none",
        "stroke": "currentColor",
        "stroke-width": "2",
        "stroke-linecap": "round"
    }]
]);

// Band / Musical Ensemble / Artists: Performing duo in unison
export const UserSharingIcon: IconDefinition = createIcon("0 0 24 24", [
    ["path", {
        "d": "M17 21v-2a4 4 0 0 0-4-4H5a4 4 0 0 0-4 4v2",
        "fill": "none",
        "stroke": "currentColor",
        "stroke-width": "2",
        "stroke-linecap": "round",
        "stroke-linejoin": "round"
    }],
    ["circle", {
        "cx": "9",
        "cy": "7",
        "r": "4",
        "fill": "none",
        "stroke": "currentColor",
        "stroke-width": "2",
        "stroke-linecap": "round",
        "stroke-linejoin": "round"
    }],
    ["path", {
        "d": "M23 21v-2a4 4 0 0 0-3-3.87M16 3.13a4 4 0 0 1 0 7.75",
        "fill": "none",
        "stroke": "currentColor",
        "stroke-width": "2",
        "stroke-linecap": "round",
        "stroke-linejoin": "round"
    }]
]);
export const UserGroupIcon: IconDefinition = UserSharingIcon;
export const UserMultipleIcon: IconDefinition = UserSharingIcon;
export const UserMultiple02Icon: IconDefinition = UserSharingIcon;

// Verified Followed Artist: Profile with verification checkmark
export const UserCheck01Icon: IconDefinition = createIcon("0 0 24 24", [
    ["path", {
        "d": "M16 21v-2a4 4 0 0 0-4-4H5a4 4 0 0 0-4 4v2",
        "fill": "none",
        "stroke": "currentColor",
        "stroke-width": "2",
        "stroke-linecap": "round",
        "stroke-linejoin": "round"
    }],
    ["circle", {
        "cx": "8.5",
        "cy": "7",
        "r": "4",
        "fill": "none",
        "stroke": "currentColor",
        "stroke-width": "2",
        "stroke-linecap": "round",
        "stroke-linejoin": "round"
    }],
    ["path", {
        "d": "M17 11l2 2 4-4",
        "fill": "none",
        "stroke": "currentColor",
        "stroke-width": "2",
        "stroke-linecap": "round",
        "stroke-linejoin": "round"
    }]
]);

// Blocked / Disliked Artist: Profile with ban slash
export const UserBlock01Icon: IconDefinition = createIcon("0 0 24 24", [
    ["path", {
        "d": "M16 21v-2a4 4 0 0 0-4-4H5a4 4 0 0 0-4 4v2",
        "fill": "none",
        "stroke": "currentColor",
        "stroke-width": "2",
        "stroke-linecap": "round",
        "stroke-linejoin": "round"
    }],
    ["circle", {
        "cx": "8.5",
        "cy": "7",
        "r": "4",
        "fill": "none",
        "stroke": "currentColor",
        "stroke-width": "2",
        "stroke-linecap": "round",
        "stroke-linejoin": "round"
    }],
    ["circle", {
        "cx": "19",
        "cy": "11",
        "r": "3",
        "fill": "none",
        "stroke": "currentColor",
        "stroke-width": "1.8"
    }],
    ["path", {
        "d": "M17 13l4-4",
        "fill": "none",
        "stroke": "currentColor",
        "stroke-width": "1.8",
        "stroke-linecap": "round"
    }]
]);

// Superstar Featured Artist: Profile with star badge
export const UserStar01Icon: IconDefinition = createIcon("0 0 24 24", [
    ["path", {
        "d": "M16 21v-2a4 4 0 0 0-4-4H5a4 4 0 0 0-4 4v2",
        "fill": "none",
        "stroke": "currentColor",
        "stroke-width": "2",
        "stroke-linecap": "round",
        "stroke-linejoin": "round"
    }],
    ["circle", {
        "cx": "8.5",
        "cy": "7",
        "r": "4",
        "fill": "none",
        "stroke": "currentColor",
        "stroke-width": "2",
        "stroke-linecap": "round",
        "stroke-linejoin": "round"
    }],
    ["path", {
        "d": "M19 8l1 2 2.2.3-1.6 1.6.4 2.1-2-1-2 1 .4-2.1-1.6-1.6L18 10z",
        "fill": "none",
        "stroke": "currentColor",
        "stroke-width": "1.5",
        "stroke-linejoin": "round"
    }]
]);

// Favorite Artist: Profile with heart badge
export const UserLove02Icon: IconDefinition = createIcon("0 0 24 24", [
    ["path", {
        "d": "M16 21v-2a4 4 0 0 0-4-4H5a4 4 0 0 0-4 4v2",
        "fill": "none",
        "stroke": "currentColor",
        "stroke-width": "2",
        "stroke-linecap": "round",
        "stroke-linejoin": "round"
    }],
    ["circle", {
        "cx": "8.5",
        "cy": "7",
        "r": "4",
        "fill": "none",
        "stroke": "currentColor",
        "stroke-width": "2",
        "stroke-linecap": "round",
        "stroke-linejoin": "round"
    }],
    ["path", {
        "d": "M19 10a1.5 1.5 0 0 0-1.5 1.5c0 1.5 2 3 2 3s2-1.5 2-3A1.5 1.5 0 0 0 20 10c-.5 0-.8.3-1 .6-.2-.3-.5-.6-1-.6z",
        "fill": "none",
        "stroke": "currentColor",
        "stroke-width": "1.5"
    }]
]);

export const UserListIcon: IconDefinition = createIcon("0 0 24 24", [
    ["path", {
        "d": "M16 21v-2a4 4 0 0 0-4-4H5a4 4 0 0 0-4 4v2",
        "fill": "none",
        "stroke": "currentColor",
        "stroke-width": "2",
        "stroke-linecap": "round",
        "stroke-linejoin": "round"
    }],
    ["circle", {
        "cx": "8.5",
        "cy": "7",
        "r": "4",
        "fill": "none",
        "stroke": "currentColor",
        "stroke-width": "2",
        "stroke-linecap": "round",
        "stroke-linejoin": "round"
    }],
    ["path", {
        "d": "M17 9h5M17 13h5M17 17h3",
        "fill": "none",
        "stroke": "currentColor",
        "stroke-width": "2",
        "stroke-linecap": "round"
    }]
]);


// External platform badges:
export const DiscordIcon: IconDefinition = createIcon("0 0 24 24", [
    ["path", {"d": "M19.27 5.33C17.94 4.71 16.5 4.26 15 4a.09.09 0 0 0-.07.03c-.18.33-.39.76-.53 1.09a16.09 16.09 0 0 0-4.8 0c-.14-.34-.35-.76-.54-1.09-.01-.02-.04-.03-.07-.03-1.5.26-2.93.71-4.27 1.33-.01 0-.02.01-.03.02-2.72 4.07-3.47 8.03-3.1 11.95 0 .02.01.04.03.05 1.8 1.32 3.53 2.12 5.24 2.65.03.01.06 0 .07-.02.4-.55.76-1.13 1.07-1.74.02-.04 0-.08-.04-.09-.57-.22-1.11-.48-1.64-.78-.04-.02-.04-.08-.01-.11.11-.08.22-.17.33-.25.02-.02.05-.02.07-.01 3.44 1.57 7.15 1.57 10.55 0 .02-.01.05-.01.07.01.11.09.22.17.33.26.04.03.04.09-.01.11-.52.31-1.07.56-1.64.78-.04.01-.05.06-.04.09.32.61.68 1.19 1.07 1.74.03.01.06.02.09.01 1.72-.53 3.45-1.33 5.25-2.65.02-.01.03-.03.03-.05.44-4.53-.73-8.46-3.1-11.95-.01-.01-.02-.02-.04-.02zM8.52 14.91c-1.03 0-1.89-.95-1.89-2.12s.84-2.12 1.89-2.12c1.06 0 1.9.96 1.89 2.12 0 1.17-.84 2.12-1.89 2.12zm6.97 0c-1.03 0-1.89-.95-1.89-2.12s.84-2.12 1.89-2.12c1.06 0 1.9.96 1.89 2.12 0 1.17-.83 2.12-1.89 2.12z", "fill": "currentColor"}]
]);

export const SpotifyIcon: IconDefinition = createIcon("0 0 24 24", [
    ["path", {"d": "M12 2a10 10 0 1 0 10 10A10 10 0 0 0 12 2zm4.59 14.42a.63.63 0 0 1-.86.21c-2.36-1.44-5.33-1.77-8.82-.97a.63.63 0 1 1-.28-1.22c3.82-.88 7.1-.51 9.75 1.12a.63.63 0 0 1 .21.86zm1.22-2.72a.78.78 0 0 1-1.08.26c-2.7-1.66-6.81-2.14-10.01-1.17a.78.78 0 0 1-.46-1.5c3.65-1.11 8.2-.57 11.29 1.33a.78.78 0 0 1 .26 1.08zm.11-2.83c-3.24-1.92-8.58-2.1-11.67-1.16a.94.94 0 1 1-.55-1.8c3.55-1.08 9.45-.87 13.18 1.34a.94.94 0 1 1-.96 1.62z", "fill": "currentColor"}]
]);

export const YoutubeIcon: IconDefinition = createIcon("0 0 24 24", [
    ["path", {"d": "M21.58 7.19a2.5 2.5 0 0 0-1.77-1.77C18.25 5 12 5 12 5s-6.25 0-7.81.42a2.5 2.5 0 0 0-1.77 1.77C2 8.75 2 12 2 12s0 3.25.42 4.81a2.5 2.5 0 0 0 1.77 1.77C5.75 19 12 19 12 19s6.25 0 7.81-.42a2.5 2.5 0 0 0 1.77-1.77C22 15.25 22 12 22 12s0-3.25-.42-4.81zM10 15V9l5.2 3-5.2 3z", "fill": "currentColor"}]
]);

// ==========================================
// 5. ACTIONS, TRACK MANIPULATION & TOOLS
// ==========================================

// Add / Plus: Bold geometric cross
export const Add01Icon: IconDefinition = createIcon("0 0 24 24", [
    ["path", {"d": "M19 11h-6V5a1 1 0 0 0-2 0v6H5a1 1 0 0 0 0 2h6v6a1 1 0 0 0 2 0v-6h6a1 1 0 0 0 0-2z", "fill": "currentColor"}]
]);
export const PlusSignIcon: IconDefinition = Add01Icon;

// Delete / Trash: Slender bin with lifted lid handle and vertical ribs
export const Delete02Icon: IconDefinition = createIcon("0 0 24 24", [
    ["path", {"d": "M19 6h-3.5l-1-1.5h-5L8.5 6H5a1 1 0 0 0 0 2h1v12a2 2 0 0 0 2 2h8a2 2 0 0 0 2-2V8h1a1 1 0 1 0 0-2zm-3 14H8V8h8v12zm-5-10a1 1 0 0 0-1 1v7a1 1 0 1 0 2 0v-7a1 1 0 0 0-1-1zm4 0a1 1 0 0 0-1 1v7a1 1 0 1 0 2 0v-7a1 1 0 0 0-1-1z", "fill": "currentColor"}]
]);

// Edit / Rename: Angled drafting pencil with eraser
export const PencilEdit02Icon: IconDefinition = createIcon("0 0 24 24", [
    ["path", {"d": "M3 17.25V21h3.75L17.81 9.94l-3.75-3.75L3 17.25zM20.71 7.04a1 1 0 0 0 0-1.41l-2.34-2.34a1 1 0 0 0-1.41 0l-1.83 1.83 3.75 3.75 1.83-1.83z", "fill": "currentColor"}]
]);

// Pin / Unpin:
export const PinIcon: IconDefinition = createIcon("0 0 24 24", [
    ["path", {"d": "M16 12V4h1V2H7v2h1v8l-2 2v2h5v6h2v-6h5v-2l-2-2z", "fill": "currentColor"}]
]);
export const PinOffIcon: IconDefinition = createIcon("0 0 24 24", [
    ["path", {"d": "M3.7 2.3a1 1 0 0 0-1.4 1.4l4.2 4.2V12l-2 2v2h5v6h2v-6h3.6l3.2 3.2a1 1 0 0 0 1.4-1.4L3.7 2.3zM16 12l-.9-1 1.9-2V4h1V2H7.4l2 2H16v6z", "fill": "currentColor"}]
]);

// Share: Outward 3-node network branch
export const Share08Icon: IconDefinition = createIcon("0 0 24 24", [
    ["path", {"d": "M18 16.08a3 3 0 0 0-2.39 1.2l-6.99-4.08a3.17 3.17 0 0 0 0-2.4l6.99-4.08a3 3 0 1 0-.96-1.64l-6.99 4.08a3 3 0 1 0 0 5.68l6.99 4.08a3 3 0 1 0 3.35-2.84z", "fill": "currentColor"}]
]);

// Link / Hyperlink: Interlocking chain loops
export const Link01Icon: IconDefinition = createIcon("0 0 24 24", [
    ["path", {"d": "M3.9 12c0-1.71 1.39-3.1 3.1-3.1h4V7H7a5 5 0 0 0 0 10h4v-1.9H7a3.1 3.1 0 0 1-3.1-3.1zM8 13h8v-2H8v2zm9-6h-4v1.9h4a3.1 3.1 0 0 1 0 6.2h-4V17h4a5 5 0 0 0 0-10z", "fill": "currentColor"}]
]);
export const Link04Icon: IconDefinition = Link01Icon;
export const LinkSquare02Icon: IconDefinition = Link01Icon;

// Copy / Duplicate: Layered document sheets with folded corner
export const Copy01Icon: IconDefinition = createIcon("0 0 24 24", [
    ["path", {"d": "M16 1H4a2 2 0 0 0-2 2v14h2V3h12V1zm3 4H8a2 2 0 0 0-2 2v14a2 2 0 0 0 2 2h11a2 2 0 0 0 2-2V7a2 2 0 0 0-2-2zm0 16H8V7h11v14z", "fill": "currentColor"}]
]);
export const CopyIcon: IconDefinition = Copy01Icon;
export const ClipboardIcon: IconDefinition = createIcon("0 0 24 24", [
    ["path", {"d": "M19 3h-4.18C14.4 1.84 13.3 1 12 1s-2.4.84-2.82 2H5a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h14a2 2 0 0 0 2-2V5a2 2 0 0 0-2-2zm-7 0a1 1 0 1 1 0 2 1 1 0 0 1 0-2zm7 18H5V5h2v2h10V5h2v16z", "fill": "currentColor"}]
]);

// Download / Save Offline Sanctuary: Offline tray with downward plunge arrow
export const Download04Icon: IconDefinition = createIcon("0 0 24 24", [
    ["path", {"d": "M19 9h-4V3H9v6H5l7 7 7-7zm-14 9a1 1 0 0 0 0 2h14a1 1 0 1 0 0-2H5z", "fill": "currentColor"}]
]);

// Cloud storage & upload/sync:
export const CloudIcon: IconDefinition = createIcon("0 0 24 24", [
    ["path", {"d": "M19.35 10.04A7.5 7.5 0 0 0 5 12a5 5 0 0 0 1 9.9h13a4.5 4.5 0 0 0 .35-8.98l0-.88z", "fill": "currentColor"}]
]);
export const CloudUploadIcon: IconDefinition = createIcon("0 0 24 24", [
    ["path", {"d": "M19.35 10.04A7.5 7.5 0 0 0 5 12a5 5 0 0 0 1 9.9h5v-5.6l-1.8 1.8a1 1 0 0 1-1.4-1.4l3.5-3.5a1 1 0 0 1 1.4 0l3.5 3.5a1 1 0 0 1-1.4 1.4L13 16.3V21.9h6a4.5 4.5 0 0 0 .35-8.98l0-.88z", "fill": "currentColor"}]
]);
export const CloudSyncIcon: IconDefinition = createIcon("0 0 24 24", [
    ["path", {"d": "M19.35 10.04A7.5 7.5 0 0 0 5 12a5 5 0 0 0 1 9.9h13a4.5 4.5 0 0 0 .35-8.98zm-4.35 6.46a3.5 3.5 0 1 1 0-5 1 1 0 0 1 1.4 1.4 1.5 1.5 0 1 0 0 2.2l-.9-.9h2.5V17l-.8-.8z", "fill": "currentColor"}]
]);

// More Options (3-dots capsule):
export const MoreVerticalIcon: IconDefinition = createIcon("0 0 24 24", [
    ["path", {"d": "M12 8a2 2 0 1 0 0-4 2 2 0 0 0 0 4zm0 6a2 2 0 1 0 0-4 2 2 0 0 0 0 4zm0 6a2 2 0 1 0 0-4 2 2 0 0 0 0 4z", "fill": "currentColor"}]
]);
export const MoreHorizontalIcon: IconDefinition = createIcon("0 0 24 24", [
    ["path", {"d": "M8 12a2 2 0 1 1-4 0 2 2 0 0 1 4 0zm6 0a2 2 0 1 1-4 0 2 2 0 0 1 4 0zm6 0a2 2 0 1 1-4 0 2 2 0 0 1 4 0z", "fill": "currentColor"}]
]);

// Sort: Ascending / Descending bars & arrows
export const Sorting01Icon: IconDefinition = createIcon("0 0 24 24", [
    ["path", {"d": "M3 18h6v-2H3v2zM3 6v2h18V6H3zm0 7h12v-2H3v2z", "fill": "currentColor"}]
]);
export const ArrowUpDownIcon: IconDefinition = createIcon("0 0 24 24", [
    ["path", {"d": "M9 3L5 6.99h3V14h2V6.99h3L9 3zm7 14.01V10h-2v7.01h-3L15 21l4-3.99h-3z", "fill": "currentColor"}]
]);
export const ArrowDownWideNarrowIcon: IconDefinition = createIcon("0 0 24 24", [
    ["path", {"d": "M3 6h18v2H3V6zm0 5h14v2H3v-2zm0 5h10v2H3v-2z", "fill": "currentColor"}]
]);
export const ArrowUpNarrowWideIcon: IconDefinition = createIcon("0 0 24 24", [
    ["path", {"d": "M3 16h18v2H3v-2zm0-5h14v2H3v-2zm0-5h10v2H3V6z", "fill": "currentColor"}]
]);

// Checks & Dismiss:
export const CheckmarkCircle02Icon: IconDefinition = createIcon("0 0 24 24", [
    ["path", {"d": "M12 2a10 10 0 1 0 10 10A10 10 0 0 0 12 2zm-2 15l-5-5 1.41-1.41L10 14.17l7.59-7.59L19 8l-9 9z", "fill": "currentColor"}]
]);
export const CheckmarkCircle03Icon: IconDefinition = CheckmarkCircle02Icon;
export const Tick02Icon: IconDefinition = createIcon("0 0 24 24", [
    ["path", {"d": "M9 16.2L4.8 12l-1.4 1.4L9 19 21 7l-1.4-1.4L9 16.2z", "fill": "currentColor"}]
]);

export const Cancel01Icon: IconDefinition = createIcon("0 0 24 24", [
    ["path", {"d": "M19 6.41L17.59 5 12 10.59 6.41 5 5 6.41 10.59 12 5 17.59 6.41 19 12 13.41 17.59 19 19 17.59 13.41 12z", "fill": "currentColor"}]
]);
export const MinusSignIcon: IconDefinition = createIcon("0 0 24 24", [
    ["path", {"d": "M19 13H5v-2h14v2z", "fill": "currentColor"}]
]);

// On Repeat (Circular queue reload):
export const ListRestartIcon: IconDefinition = createIcon("0 0 24 24", [
    ["path", {"d": "M13 3a9 9 0 0 0-9 9H1l3.9 3.9.1.1L9 12H6a7 7 0 1 1 7 7 6.9 6.9 0 0 1-4.9-2.1l-1.4 1.4A8.9 8.9 0 0 0 13 21a9 9 0 0 0 0-18zm-1 5v5l4.3 2.5.7-1.2-3.5-2.1V8H12z", "fill": "currentColor"}]
]);

// Time & Clocks:
export const Clock01Icon: IconDefinition = createIcon("0 0 24 24", [
    ["path", {"d": "M12 2a10 10 0 1 0 10 10A10 10 0 0 0 12 2zm0 18a8 8 0 1 1 8-8 8 8 0 0 1-8 8zm.5-13H11v6l5.25 3.15.75-1.23-4.5-2.67z", "fill": "currentColor"}]
]);
export const Timer01Icon: IconDefinition = Clock01Icon;

// Translation & Phonetic speech:
export const TranslateIcon: IconDefinition = createIcon("0 0 24 24", [
    ["path", {"d": "M12.87 15.07l-2.54-2.51.08-.08c1.7-1.9 2.9-4.09 3.51-6.48H17V4h-7V2H8v2H1v2h10.91c-.52 1.91-1.55 3.65-2.96 5.15A10.7 10.7 0 0 1 4.69 7.91H2.69a12.8 12.8 0 0 0 3.04 4.51L2.91 17.21l1.42 1.42 4.79-4.79 2.89 2.86.86-1.63M18.5 10h-2L12 22h2l1.12-3h4.75L21 22h2l-4.5-12m-2.63 7l1.63-4.33L19.12 17h-3.25z", "fill": "currentColor"}]
]);
export const CharacterPhoneticIcon: IconDefinition = createIcon("0 0 24 24", [
    ["path", {"d": "M20 2H4a2 2 0 0 0-2 2v14a2 2 0 0 0 2 2h14l4 4V4a2 2 0 0 0-2-2zm-9 13.5H9.2l-.7-2.1H5.5l-.7 2.1H3.1l2.5-7h2.2l2.5 7zm6 0h-1.8V9h1.8v6.5zm-5.7-3.7l-.9-2.7-.9 2.7h1.8z", "fill": "currentColor"}]
]);

// Color & Palette Appearance:
export const ColorPickerIcon: IconDefinition = createIcon("0 0 24 24", [
    ["path", {"d": "M20.71 5.63l-2.34-2.34a1 1 0 0 0-1.41 0l-3.12 3.12-1.93-1.91-1.41 1.41 1.42 1.42L3 16.25V21h4.75l8.92-8.92 1.42 1.42 1.41-1.41-1.92-1.92 3.12-3.12a1 1 0 0 0 .01-1.42zM6.92 19L5 17.08l8.06-8.06 1.92 1.92L6.92 19z", "fill": "currentColor"}]
]);
export const PaintBoardIcon: IconDefinition = createIcon("0 0 24 24", [
    ["path", {"d": "M12 3a9 9 0 0 0-9 9c0 4.97 4.03 9 9 9a2.5 2.5 0 0 0 2.5-2.5c0-.64-.26-1.22-.68-1.65-.41-.42-.67-1.01-.67-1.65 0-1.38 1.12-2.5 2.5-2.5H17a4 4 0 0 0 4-4c0-4.97-4.03-9-9-9zm-5.5 9a1.5 1.5 0 1 1 3 0 1.5 1.5 0 0 1-3 0zm3-4a1.5 1.5 0 1 1 3 0 1.5 1.5 0 0 1-3 0zm5 0a1.5 1.5 0 1 1 3 0 1.5 1.5 0 0 1-3 0zm3 4a1.5 1.5 0 1 1 3 0 1.5 1.5 0 0 1-3 0z", "fill": "currentColor"}]
]);

// Keyboard shortcuts:
export const KeyboardIcon: IconDefinition = createIcon("0 0 24 24", [
    ["path", {"d": "M20 5H4a2 2 0 0 0-2 2v10a2 2 0 0 0 2 2h16a2 2 0 0 0 2-2V7a2 2 0 0 0-2-2zm-9 3h2v2h-2V8zm0 3h2v2h-2v-2zM8 8h2v2H8V8zm0 3h2v2H8v-2zm-1 2H5v-2h2v2zm0-3H5V8h2v2zm9 7H8v-2h8v2zm0-4h-2v-2h2v2zm0-3h-2V8h2v2zm3 3h-2v-2h2v2zm0-3h-2V8h2v2z", "fill": "currentColor"}]
]);

// Database / Storage:
export const Database02Icon: IconDefinition = createIcon("0 0 24 24", [
    ["path", {"d": "M12 3c-4.42 0-8 1.79-8 4v10c0 2.21 3.58 4 8 4s8-1.79 8-4V7c0-2.21-3.58-4-8-4zm0 2c3.87 0 6 1.5 6 2s-2.13 2-6 2-6-1.5-6-2 2.13-2 6-2zm6 12c0 .5-2.13 2-6 2s-6-1.5-6-2v-2.2c1.61.78 3.73 1.2 6 1.2s4.39-.42 6-1.2V17zm0-4c0 .5-2.13 2-6 2s-6-1.5-6-2v-2.2c1.61.78 3.73 1.2 6 1.2s4.39-.42 6-1.2V13z", "fill": "currentColor"}]
]);

// Computer / Device:
export const ComputerIcon: IconDefinition = createIcon("0 0 24 24", [
    ["path", {"d": "M20 3H4a2 2 0 0 0-2 2v10a2 2 0 0 0 2 2h6l-2 3v1h8v-1l-2-3h6a2 2 0 0 0 2-2V5a2 2 0 0 0-2-2zm0 12H4V5h16v10z", "fill": "currentColor"}]
]);
export const SmartPhone01Icon: IconDefinition = createIcon("0 0 24 24", [
    ["path", {"d": "M17 1H7a2 2 0 0 0-2 2v18a2 2 0 0 0 2 2h10a2 2 0 0 0 2-2V3a2 2 0 0 0-2-2zm0 18H7V5h10v14z", "fill": "currentColor"}]
]);
export const ComputerPhoneSyncIcon: IconDefinition = createIcon("0 0 24 24", [
    ["path", {"d": "M4 6h16v8h2V5a1 1 0 0 0-1-1H3a1 1 0 0 0-1 1v11a1 1 0 0 0 1 1h5v-2H4V6zm14 4h-4a1 1 0 0 0-1 1v8a1 1 0 0 0 1 1h4a1 1 0 0 0 1-1v-8a1 1 0 0 0-1-1zm-1 8h-2v-6h2v6z", "fill": "currentColor"}]
]);

// Offline / Network:
export const NoInternetIcon: IconDefinition = createIcon("0 0 24 24", [
    ["path", {"d": "M23.64 7c-.45-.34-4.93-4-11.64-4-2.58 0-4.87.6-6.72 1.48l1.45 1.45C8.25 5.37 10.05 5 12 5c5.38 0 9.17 2.8 9.58 3.12L12 19.98l-3.3-4.11-1.42 1.42 4.02 5.02a1 1 0 0 0 1.4 0l9.54-11.89c.39-.5.39-1.2 0-1.7-.1-.13-.3-.3-.2-.72zM2.81 2.81L1.39 4.22l2.36 2.36C2.26 7.42 1.3 8.32 1.27 8.35a1 1 0 0 0 0 1.42l4.89 6.09 1.42-1.42L3.6 9.38C4.5 8.65 6.75 7 10 7c.72 0 1.41.08 2.07.22l2.42 2.42C13.56 9.77 12.8 10 12 10c-1.8 0-3.3.8-4.12 1.48l4.12 5.14 1.42-1.42-3.1-3.86a2 2 0 0 1 1.68-.34l7.68 7.68 1.41-1.41L2.81 2.81z", "fill": "currentColor"}]
]);

// Moods, Genres & Discovery:
export const SmileIcon: IconDefinition = createIcon("0 0 24 24", [
    ["path", {"d": "M12 2a10 10 0 1 0 10 10A10 10 0 0 0 12 2zm0 18a8 8 0 1 1 8-8 8 8 0 0 1-8 8zm3.5-9a1.5 1.5 0 1 0-1.5-1.5A1.5 1.5 0 0 0 15.5 11zm-7 0a1.5 1.5 0 1 0-1.5-1.5A1.5 1.5 0 0 0 8.5 11zm3.5 6.5c2.33 0 4.31-1.46 5.11-3.5H6.89c.8 2.04 2.78 3.5 5.11 3.5z", "fill": "currentColor"}]
]);
export const FireIcon: IconDefinition = createIcon("0 0 24 24", [
    ["path", {"d": "M13.5.67s.74 2.65.74 4.8c0 2.06-1.35 3.73-3.41 3.73-2.07 0-3.63-1.67-3.63-3.73l.03-.36C5.21 7.51 4 10.62 4 14c0 4.42 3.58 8 8 8s8-3.58 8-8C20 8.61 17.41 3.8 13.5.67zM11.71 19c-1.78 0-3.22-1.4-3.22-3.14 0-1.62 1.05-2.76 2.81-3.12 1.77-.36 3.6-1.21 4.62-2.58.39 1.29.59 2.65.59 4.04 0 2.65-2.15 4.8-4.8 4.8z", "fill": "currentColor"}]
]);
export const Coffee02Icon: IconDefinition = createIcon("0 0 24 24", [
    ["path", {"d": "M4 19h14a1 1 0 1 0 0-2H4a1 1 0 1 0 0 2zm16-12h-2V5a2 2 0 0 0-2-2H4a2 2 0 0 0-2 2v8a4 4 0 0 0 4 4h8a4 4 0 0 0 4-4v-1h2a3 3 0 0 0 3-3V9a2 2 0 0 0-3-2zm1 3a1 1 0 0 1-1 1h-2V9h2a1 1 0 0 1 1 1z", "fill": "currentColor"}]
]);
export const GuitarIcon: IconDefinition = createIcon("0 0 24 24", [
    ["path", {"d": "M12 3v10.55c-.59-.34-1.27-.55-2-.55-2.21 0-4 1.79-4 4s1.79 4 4 4 4-1.79 4-4V7h4V3h-6z", "fill": "currentColor"}]
]);

// Dayparts & Celestial Themes:
// Light mode: Radiant sun with central disk and 8 symmetric rays
export const Sun01Icon: IconDefinition = createIcon("0 0 24 24", [
    ["circle", {"cx": "12", "cy": "12", "r": "4", "fill": "none", "stroke": "currentColor", "stroke-width": "2"}],
    ["path", {
        "d": "M12 2v2M12 20v2M4.93 4.93l1.41 1.41M17.66 17.66l1.41 1.41M2 12h2M20 12h2M6.34 17.66l-1.41 1.41M19.07 4.93l-1.41 1.41",
        "fill": "none",
        "stroke": "currentColor",
        "stroke-width": "2",
        "stroke-linecap": "round",
        "stroke-linejoin": "round"
    }]
]);
export const Sun03Icon: IconDefinition = Sun01Icon;

// Dark mode: Matching slender crescent moon
export const Moon02Icon: IconDefinition = createIcon("0 0 24 24", [
    ["path", {
        "d": "M21 12.79A9 9 0 1 1 11.21 3 7 7 0 0 0 21 12.79z",
        "fill": "none",
        "stroke": "currentColor",
        "stroke-width": "2",
        "stroke-linecap": "round",
        "stroke-linejoin": "round"
    }]
]);

export const SunriseIcon: IconDefinition = createIcon("0 0 24 24", [
    ["path", {"d": "M12 4a1 1 0 0 1 1-1v-1a1 1 0 1 0-2 0v1a1 1 0 0 1 1 1zm8.07 2.93a1 1 0 0 0-1.41 0l-.71.71a1 1 0 1 0 1.41 1.41l.71-.71a1 1 0 0 0 0-1.41zM5.34 6.93a1 1 0 0 0 0 1.41l.71.71a1 1 0 1 0 1.41-1.41l-.71-.71a1 1 0 0 0-1.41 0zM12 8a6 6 0 0 0-6 6h12a6 6 0 0 0-6-6zm-9 9a1 1 0 1 0 0 2h18a1 1 0 1 0 0-2H3z", "fill": "currentColor"}]
]);
export const SunsetIcon: IconDefinition = createIcon("0 0 24 24", [
    ["path", {"d": "M12 14a6 6 0 0 0 6-6H6a6 6 0 0 0 6 6zm0 4a1 1 0 0 1-1 1v1a1 1 0 1 0 2 0v-1a1 1 0 0 1-1-1zm8.07-4.07a1 1 0 0 0-1.41-1.41l-.71.71a1 1 0 1 0 1.41 1.41l.71-.71zM5.34 13.93a1 1 0 0 0 1.41 1.41l.71-.71a1 1 0 1 0-1.41-1.41l-.71.71zM3 19a1 1 0 1 0 0 2h18a1 1 0 1 0 0-2H3z", "fill": "currentColor"}]
]);

// Windows & Sizing:
export const FullScreenIcon: IconDefinition = createIcon("0 0 24 24", [
    ["path", {"d": "M7 14H5v5h5v-2H7v-3zm-2-4h2V7h3V5H5v5zm12 7h-3v2h5v-5h-2v3zM14 5v2h3v3h2V5h-5z", "fill": "currentColor"}]
]);
export const Maximize01Icon: IconDefinition = FullScreenIcon;
export const MaximizeScreenIcon: IconDefinition = FullScreenIcon;

export const Minimize01Icon: IconDefinition = createIcon("0 0 24 24", [
    ["path", {"d": "M19 3H5a2 2 0 0 0-2 2v14a2 2 0 0 0 2 2h14a2 2 0 0 0 2-2V5a2 2 0 0 0-2-2zm0 16H5V5h14v14zm-2-8h-4v4h4v-4z", "fill": "currentColor"}]
]);
export const MinimizeIcon: IconDefinition = Minimize01Icon;
export const MinimizeScreenIcon: IconDefinition = Minimize01Icon;

// Bento Dashboard & Shortcuts:
export const DashboardSquare02Icon: IconDefinition = createIcon("0 0 24 24", [
    ["path", {"d": "M4 4h6v6H4V4zm10 0h6v6h-6V4zM4 14h6v6H4v-6zm10 0h6v6h-6v-6z", "fill": "currentColor"}]
]);
export const DashboardSquareEditIcon: IconDefinition = createIcon("0 0 24 24", [
    ["path", {"d": "M4 4h6v6H4V4zm10 0h6v6h-6V4zM4 14h6v6H4v-6zm9 3.5l4-4 2.5 2.5-4 4H13v-2.5z", "fill": "currentColor"}]
]);

// Bookmarks & Playlists saved:
export const Bookmark02Icon: IconDefinition = createIcon("0 0 24 24", [
    ["path", {"d": "M17 3H7a2 2 0 0 0-2 2v16l7-3 7 3V5a2 2 0 0 0-2-2z", "fill": "currentColor"}]
]);
export const BookmarkAdd02Icon: IconDefinition = createIcon("0 0 24 24", [
    ["path", {"d": "M17 3H7a2 2 0 0 0-2 2v16l7-3 7 3V5a2 2 0 0 0-2-2zm-4 5v2h2v2h-2v2h-2v-2H9v-2h2V8h2z", "fill": "currentColor"}]
]);
export const BookPlusIcon: IconDefinition = BookmarkAdd02Icon;
export const BookmarkCheck02Icon: IconDefinition = createIcon("0 0 24 24", [
    ["path", {"d": "M17 3H7a2 2 0 0 0-2 2v16l7-3 7 3V5a2 2 0 0 0-2-2zm-6.2 11.2l-2.5-2.5 1.4-1.4 1.1 1.1 3.5-3.5 1.4 1.4-4.9 4.9z", "fill": "currentColor"}]
]);
export const BookmarkMinus02Icon: IconDefinition = createIcon("0 0 24 24", [
    ["path", {"d": "M17 3H7a2 2 0 0 0-2 2v16l7-3 7 3V5a2 2 0 0 0-2-2zm-2 9H9v-2h6v2z", "fill": "currentColor"}]
]);

// Directional Navigation Arrows:
export const ArrowLeft01Icon: IconDefinition = createIcon("0 0 24 24", [
    ["path", {"d": "M20 11H7.83l5.59-5.59L12 4l-8 8 8 8 1.41-1.41L7.83 13H20v-2z", "fill": "currentColor"}]
]);
export const ArrowLeft02Icon: IconDefinition = createIcon("0 0 24 24", [
    ["path", {"d": "M15.41 16.59L10.83 12l4.58-4.59L14 6l-6 6 6 6 1.41-1.41z", "fill": "currentColor"}]
]);
export const ArrowRight01Icon: IconDefinition = createIcon("0 0 24 24", [
    ["path", {"d": "M12 4l-1.41 1.41L16.17 11H4v2h12.17l-5.58 5.59L12 20l8-8-8-8z", "fill": "currentColor"}]
]);
export const ArrowRight02Icon: IconDefinition = createIcon("0 0 24 24", [
    ["path", {"d": "M8.59 16.59L13.17 12 8.59 7.41 10 6l6 6-6 6-1.41-1.41z", "fill": "currentColor"}]
]);
export const ArrowDown01Icon: IconDefinition = createIcon("0 0 24 24", [
    ["path", {"d": "M20 12l-1.41-1.41L13 16.17V4h-2v12.17l-5.58-5.59L4 12l8 8 8-8z", "fill": "currentColor"}]
]);
export const ArrowDown02Icon: IconDefinition = createIcon("0 0 24 24", [
    ["path", {"d": "M16.59 8.59L12 13.17 7.41 8.59 6 10l6 6 6-6z", "fill": "currentColor"}]
]);
export const ArrowDownBigIcon: IconDefinition = ArrowDown01Icon;
export const ArrowUp01Icon: IconDefinition = createIcon("0 0 24 24", [
    ["path", {"d": "M4 12l1.41 1.41L11 7.83V20h2V7.83l5.58 5.59L20 12l-8-8-8 8z", "fill": "currentColor"}]
]);
export const ArrowUpBigIcon: IconDefinition = ArrowUp01Icon;
export const ArrowUpRight01Icon: IconDefinition = createIcon("0 0 24 24", [
    ["path", {"d": "M19 5h-7v2h3.59L6 16.59 7.41 18 17 8.41V12h2V5z", "fill": "currentColor"}]
]);
export const ArrowDownRight01Icon: IconDefinition = createIcon("0 0 24 24", [
    ["path", {"d": "M19 12h-2v3.59L7.41 6 6 7.41 15.59 17H12v2h7v-7z", "fill": "currentColor"}]
]);
export const ArrowTurnBackwardIcon: IconDefinition = createIcon("0 0 24 24", [
    ["path", {"d": "M12.5 8c-2.65 0-5.05.99-6.9 2.6L2 7v9h9l-3.62-3.62c1.39-1.16 3.16-1.88 5.12-1.88 3.54 0 6.55 2.31 7.6 5.5l2.37-.78C21.08 11.03 17.15 8 12.5 8z", "fill": "currentColor"}]
]);

// Refresh:
export const Refresh01Icon: IconDefinition = createIcon("0 0 24 24", [
    ["path", {"d": "M17.65 6.35A7.958 7.958 0 0 0 12 4c-4.42 0-7.99 3.58-7.99 8s3.57 8 7.99 8c3.73 0 6.84-2.55 7.73-6h-2.08A5.99 5.99 0 0 1 12 18c-3.31 0-6-2.69-6-6s2.69-6 6-6c1.66 0 3.14.69 4.22 1.78L13 11h7V4l-2.35 2.35z", "fill": "currentColor"}]
]);
export const Refresh03Icon: IconDefinition = Refresh01Icon;
export const RefreshIcon: IconDefinition = Refresh01Icon;

// General utility & remaining badges:
export const SentIcon: IconDefinition = createIcon("0 0 24 24", [
    ["path", {"d": "M2.01 21L23 12 2.01 3 2 10l15 2-15 2z", "fill": "currentColor"}]
]);
export const Globe02Icon: IconDefinition = createIcon("0 0 24 24", [
    ["path", {"d": "M12 2a10 10 0 1 0 10 10A10 10 0 0 0 12 2zm7.93 9h-3.18a15.7 15.7 0 0 0-1.22-5.06A8.02 8.02 0 0 1 19.93 11zm-5.96 0h-3.94a13.7 13.7 0 0 1 1.97-5.87A13.7 13.7 0 0 1 13.97 11zm-5.94 0H4.07a8.02 8.02 0 0 1 4.41-5.06A15.7 15.7 0 0 0 8.03 11zm-3.96 2h3.96a15.7 15.7 0 0 0 1.22 5.06A8.02 8.02 0 0 1 4.07 13zm5.96 0h3.94a13.7 13.7 0 0 1-1.97 5.87A13.7 13.7 0 0 1 10.03 13zm5.94 0h3.96a8.02 8.02 0 0 1-4.41 5.06A15.7 15.7 0 0 0 15.97 13z", "fill": "currentColor"}]
]);
export const Alert02Icon: IconDefinition = createIcon("0 0 24 24", [
    ["path", {"d": "M1 21h22L12 2 1 21zm12-3h-2v-2h2v2zm0-4h-2v-4h2v4z", "fill": "currentColor"}]
]);
export const AlertCircleIcon: IconDefinition = createIcon("0 0 24 24", [
    ["path", {"d": "M12 2a10 10 0 1 0 10 10A10 10 0 0 0 12 2zm1 15h-2v-2h2v2zm0-4h-2V7h2v6z", "fill": "currentColor"}]
]);
export const InformationCircleIcon: IconDefinition = createIcon("0 0 24 24", [
    ["path", {"d": "M12 2a10 10 0 1 0 10 10A10 10 0 0 0 12 2zm1 15h-2v-6h2v6zm0-8h-2V7h2v2z", "fill": "currentColor"}]
]);
export const DriveIcon: IconDefinition = createIcon("0 0 24 24", [
    ["path", {"d": "M7.37 16L15.06 2.76h-3.69L0 22.4h3.69L7.37 16z", "fill": "currentColor"}],
    ["path", {"d": "M7.37 16L3.69 22.4h15.25l3.68-6.4H7.37z", "fill": "currentColor"}],
    ["path", {"d": "M22.62 16L15.06 2.76H7.37L22.62 16z", "fill": "currentColor"}]
]);
export const Tap01Icon: IconDefinition = createIcon("0 0 24 24", [
    ["path", {"d": "M9 11.24V7.5a2.5 2.5 0 0 1 5 0v3.74a4 4 0 1 1-5 0zm9.84 4.63l-4.54-2.26a1.5 1.5 0 0 0-.54-.11H13v-6a1.5 1.5 0 0 0-3 0v10.74l-3.43-.72a1 1 0 0 0-1.03.31l-.79.8 4.94 4.94c.27.27.65.43 1.06.43h6.79a1.5 1.5 0 0 0 1.44-1.28l.75-5.27a1.5 1.5 0 0 0-.89-1.58z", "fill": "currentColor"}]
]);
export const MagicWand01Icon: IconDefinition = createIcon("0 0 24 24", [
    ["path", {"d": "M19 9l1.25-2.75L23 5l-2.75-1.25L19 1l-1.25 2.75L15 5l2.75 1.25L19 9zm-7.5.5L9 4 6.5 9.5 1 12l5.5 2.5L9 20l2.5-5.5L17 12l-5.5-2.5zM19 15l-1.25 2.75L15 19l2.75 1.25L19 23l1.25-2.75L23 19l-2.75-1.25L19 15z", "fill": "currentColor"}]
]);
export const ScissorIcon: IconDefinition = createIcon("0 0 24 24", [
    ["path", {"d": "M9.64 7.64c.23-.5.36-1.05.36-1.64 0-2.21-1.79-4-4-4S2 3.79 2 6s1.79 4 4 4c.59 0 1.14-.13 1.64-.36L10 12l-2.36 2.36C7.14 14.13 6.59 14 6 14c-2.21 0-4 1.79-4 4s1.79 4 4 4 4-1.79 4-4c0-.59-.13-1.14-.36-1.64L12 14l7 7h3v-1L9.64 7.64zM6 8a2 2 0 1 1 0-4 2 2 0 0 1 0 4zm0 12a2 2 0 1 1 0-4 2 2 0 0 1 0 4z", "fill": "currentColor"}]
]);
export const DragDropVerticalIcon: IconDefinition = createIcon("0 0 24 24", [
    ["path", {"d": "M9 6a1.5 1.5 0 1 1-3 0 1.5 1.5 0 0 1 3 0zm0 6a1.5 1.5 0 1 1-3 0 1.5 1.5 0 0 1 3 0zm0 6a1.5 1.5 0 1 1-3 0 1.5 1.5 0 0 1 3 0zm9-12a1.5 1.5 0 1 1-3 0 1.5 1.5 0 0 1 3 0zm0 6a1.5 1.5 0 1 1-3 0 1.5 1.5 0 0 1 3 0zm0 6a1.5 1.5 0 1 1-3 0 1.5 1.5 0 0 1 3 0z", "fill": "currentColor"}]
]);
export const PlayListAddIcon: IconDefinition = createIcon("0 0 24 24", [
    ["path", {"d": "M3 6a1 1 0 0 1 1-1h11a1 1 0 1 1 0 2H4a1 1 0 0 1-1-1zm0 5a1 1 0 0 1 1-1h11a1 1 0 1 1 0 2H4a1 1 0 0 1-1-1zm0 5a1 1 0 0 1 1-1h7a1 1 0 1 1 0 2H4a1 1 0 0 1-1-1zm15 1v-3a1 1 0 1 1 2 0v3h3a1 1 0 1 1 0 2h-3v3a1 1 0 1 1-2 0v-3h-3a1 1 0 1 1 0-2h3z", "fill": "currentColor"}]
]);
export const PlayListRemoveIcon: IconDefinition = createIcon("0 0 24 24", [
    ["path", {"d": "M3 6a1 1 0 0 1 1-1h11a1 1 0 1 1 0 2H4a1 1 0 0 1-1-1zm0 5a1 1 0 0 1 1-1h11a1 1 0 1 1 0 2H4a1 1 0 0 1-1-1zm0 5a1 1 0 0 1 1-1h7a1 1 0 1 1 0 2H4a1 1 0 0 1-1-1zm13 2a1 1 0 0 1 1-1h6a1 1 0 1 1 0 2h-6a1 1 0 0 1-1-1z", "fill": "currentColor"}]
]);
export const StarAward02Icon: IconDefinition = createIcon("0 0 24 24", [
    ["path", {"d": "M12 17.27L18.18 21l-1.64-7.03L22 9.24l-7.19-.61L12 2 9.19 8.63 2 9.24l5.46 4.73L5.82 21z", "fill": "currentColor"}]
]);
export const Flag02Icon: IconDefinition = createIcon("0 0 24 24", [
    ["path", {"d": "M14.4 6L14 4H5v17h2v-7h5.6l.4 2h7V6z", "fill": "currentColor"}]
]);
export const FileImportIcon: IconDefinition = createIcon("0 0 24 24", [
    ["path", {"d": "M20 6h-8l-2-2H4a2 2 0 0 0-2 2v12a2 2 0 0 0 2 2h16a2 2 0 0 0 2-2V8a2 2 0 0 0-2-2zm0 12H4V8h16v10zm-8-2l4-4h-3V9h-2v3H8l4 4z", "fill": "currentColor"}]
]);
export const ImageAdd02Icon: IconDefinition = createIcon("0 0 24 24", [
    ["path", {"d": "M19 5v14H5V5h14m0-2H5a2 2 0 0 0-2 2v14a2 2 0 0 0 2 2h14a2 2 0 0 0 2-2V5a2 2 0 0 0-2-2zm-4.86 8.86l-3 3.87L9 13.14 6 17h12l-3.86-5.14z", "fill": "currentColor"}]
]);
export const LayerAddIcon: IconDefinition = createIcon("0 0 24 24", [
    ["path", {"d": "M12 2L1 7l11 5 9-4.09V13h2V7L12 2zm0 13l-9-4.09V14l9 5 9-5v-3.09l-9 4.09zm0 4l-9-4.09V18l9 5 9-5v-3.09l-9 4.09z", "fill": "currentColor"}]
]);
export const MergeIcon: IconDefinition = createIcon("0 0 24 24", [
    ["path", {"d": "M17 20.41L18.41 19 15 15.59 13.59 17 17 20.41zM7.5 8H11v5.59L5.59 19 7 20.41l6-6V8h3.5L12 3.5 7.5 8z", "fill": "currentColor"}]
]);
export const UnfoldMoreIcon: IconDefinition = createIcon("0 0 24 24", [
    ["path", {"d": "M12 5.83L15.17 9l1.41-1.41L12 3 7.41 7.59 8.83 9 12 5.83zm0 12.34L8.83 15l-1.41 1.41L12 21l4.59-4.59L15.17 15 12 18.17z", "fill": "currentColor"}]
]);
export const ViewIcon: IconDefinition = createIcon("0 0 24 24", [
    ["path", {"d": "M12 4.5C7 4.5 2.73 7.61 1 12c1.73 4.39 6 7.5 11 7.5s9.27-3.11 11-7.5c-1.73-4.39-6-7.5-11-7.5zM12 17a5 5 0 1 1 0-10 5 5 0 0 1 0 10zm0-8a3 3 0 1 0 0 6 3 3 0 0 0 0-6z", "fill": "currentColor"}]
]);
export const ViewOffSlashIcon: IconDefinition = createIcon("0 0 24 24", [
    ["path", {"d": "M12 7a5 5 0 0 1 5 5c0 .65-.13 1.26-.36 1.83l2.92 2.92c1.51-1.26 2.7-2.89 3.43-4.75-1.73-4.39-6-7.5-11-7.5-1.4 0-2.74.25-3.98.7l2.16 2.16C10.74 7.13 11.35 7 12 7zM2 4.27l2.28 2.28.46.46C3.08 8.3 1.78 10.02 1 12c1.73 4.39 6 7.5 11 7.5 1.55 0 3.03-.3 4.38-.84l.42.42L19.73 22 21 20.73 3.27 3 2 4.27zM7.53 9.8l1.55 1.55c-.05.21-.08.43-.08.65a3 3 0 0 0 3 3c.22 0 .44-.03.65-.08l1.55 1.55c-.67.33-1.41.53-2.2.53a5 5 0 0 1-5-5c0-.79.2-1.53.53-2.2z", "fill": "currentColor"}]
]);
export const SquareIcon: IconDefinition = createIcon("0 0 24 24", [
    ["path", {"d": "M18 4H6a2 2 0 0 0-2 2v12a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V6a2 2 0 0 0-2-2zm0 14H6V6h12v12z", "fill": "currentColor"}]
]);
export const SquareArrowLeft01Icon: IconDefinition = ArrowLeft01Icon;
export const SquareArrowRight01Icon: IconDefinition = ArrowRight01Icon;
export const SquareArrowRightDoubleIcon: IconDefinition = createIcon("0 0 24 24", [
    ["path", {"d": "M4 18l8.5-6L4 6v12zm9-12v12l8.5-6L13 6z", "fill": "currentColor"}]
]);
export const ArrowExpand01Icon: IconDefinition = FullScreenIcon;
export const IterationCcwIcon: IconDefinition = createIcon("0 0 24 24", [
    ["path", {"d": "M12 5V1L7 6l5 5V7a6 6 0 1 1-6 6H4a8 8 0 1 0 8-8z", "fill": "currentColor"}]
]);
export const CursorMagicSelection04Icon: IconDefinition = createIcon("0 0 24 24", [
    ["path", {"d": "M12 2a1 1 0 0 1 1 1v2.07A8.02 8.02 0 0 1 18.93 11H21a1 1 0 1 1 0 2h-2.07A8.02 8.02 0 0 1 13 18.93V21a1 1 0 1 1-2 0v-2.07A8.02 8.02 0 0 1 5.07 13H3a1 1 0 1 1 0-2h2.07A8.02 8.02 0 0 1 11 5.07V3a1 1 0 0 1 1-1zm0 5a5 5 0 1 0 0 10 5 5 0 0 0 0-10z", "fill": "currentColor"}]
]);
export const CameraVideoIcon: IconDefinition = Video01Icon;

export default {
    Add01Icon,
    Alert02Icon,
    AlertCircleIcon,
    ArrowDown01Icon,
    ArrowDown02Icon,
    ArrowDownBigIcon,
    ArrowDownRight01Icon,
    ArrowDownWideNarrowIcon,
    ArrowExpand01Icon,
    ArrowLeft01Icon,
    ArrowLeft02Icon,
    ArrowRight01Icon,
    ArrowRight02Icon,
    ArrowTurnBackwardIcon,
    ArrowUp01Icon,
    ArrowUpBigIcon,
    ArrowUpDownIcon,
    ArrowUpNarrowWideIcon,
    ArrowUpRight01Icon,
    BookPlusIcon,
    Bookmark02Icon,
    BookmarkAdd02Icon,
    BookmarkCheck02Icon,
    BookmarkMinus02Icon,
    CameraVideoIcon,
    Cancel01Icon,
    CdIcon,
    CharacterPhoneticIcon,
    Chart02Icon,
    CheckmarkCircle02Icon,
    CheckmarkCircle03Icon,
    ClipboardIcon,
    Clock01Icon,
    CloudIcon,
    CloudSyncIcon,
    CloudUploadIcon,
    Coffee02Icon,
    ColorPickerIcon,
    ComputerIcon,
    ComputerPhoneSyncIcon,
    Copy01Icon,
    CopyIcon,
    CursorMagicSelection04Icon,
    DashboardSquare02Icon,
    DashboardSquareEditIcon,
    Database02Icon,
    Delete02Icon,
    DiscordIcon,
    Download04Icon,
    DragDropVerticalIcon,
    DriveIcon,
    FavouriteIcon,
    FileImportIcon,
    FireIcon,
    Flag02Icon,
    FullScreenIcon,
    Globe02Icon,
    GoBackward15SecIcon,
    GoForward15SecIcon,
    GuitarIcon,
    HardDriveIcon,
    HistoryIcon,
    Home01Icon,
    ImageAdd02Icon,
    InfinityIcon,
    InformationCircleIcon,
    IterationCcwIcon,
    KeyboardIcon,
    LayerAddIcon,
    LibraryIcon,
    Link01Icon,
    Link04Icon,
    LinkSquare02Icon,
    ListRestartIcon,
    MagicWand01Icon,
    Maximize01Icon,
    MaximizeScreenIcon,
    MergeIcon,
    Mic01Icon,
    MicVocalIcon,
    Minimize01Icon,
    MinimizeIcon,
    MinimizeScreenIcon,
    MinusSignIcon,
    Moon02Icon,
    MoreHorizontalIcon,
    MoreVerticalIcon,
    MusicNote01Icon,
    MusicNoteSquare02Icon,
    NextIcon,
    NoInternetIcon,
    PaintBoardIcon,
    PauseIcon,
    PencilEdit02Icon,
    PinIcon,
    PinOffIcon,
    PlayCircleIcon,
    PlayIcon,
    PlayListAddIcon,
    PlayListIcon,
    PlayListRemoveIcon,
    Playlist02Icon,
    PlusSignIcon,
    PreferenceVerticalIcon,
    PreviousIcon,
    Queue01Icon,
    Radio02Icon,
    Refresh01Icon,
    Refresh03Icon,
    RefreshIcon,
    RepeatIcon,
    RepeatOne01Icon,
    ScissorIcon,
    Search01Icon,
    SearchIcon,
    SearchList01Icon,
    SentIcon,
    Settings01Icon,
    Settings02Icon,
    Share08Icon,
    ShuffleIcon,
    SidebarLeftIcon,
    SmartPhone01Icon,
    SmileIcon,
    Sorting01Icon,
    SparklesIcon,
    SpotifyIcon,
    SquareArrowLeft01Icon,
    SquareArrowRight01Icon,
    SquareArrowRightDoubleIcon,
    SquareIcon,
    SquareStackIcon,
    StarAward02Icon,
    Sun01Icon,
    Sun03Icon,
    SunriseIcon,
    SunsetIcon,
    Tap01Icon,
    TextFontIcon,
    Tick02Icon,
    Timer01Icon,
    TranslateIcon,
    UnfoldMoreIcon,
    UserBlock01Icon,
    UserCheck01Icon,
    UserGroupIcon,
    UserIcon,
    UserListIcon,
    UserLove02Icon,
    UserMultiple02Icon,
    UserMultipleIcon,
    UserSharingIcon,
    UserStar01Icon,
    Video01Icon,
    VideoOffIcon,
    ViewIcon,
    ViewOffSlashIcon,
    VolumeHighIcon,
    VolumeMute02Icon,
    Vynil02Icon,
    Vynil03Icon,
    YoutubeIcon
};

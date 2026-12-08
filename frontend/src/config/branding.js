/**
 * Central branding configuration — the "Aurora" identity.
 *
 * Components must read brand values from here instead of hardcoding names,
 * colors or paths so the brand can be updated in one place. Every color
 * exists in a light and a dark variant under the same token name, so a
 * component styled with `rgb(var(--v-theme-…))` works in both themes.
 */
const shared = {
  categoryHealth: '#D64673',
  categoryEnvironment: '#2E9A6A',
  categorySocial: '#4A7FB5',
  categoryAnimals: '#E8942A',
  categoryEmergency: '#D63D2B'
}

/**
 * "Warm", refreshed: the same terracotta / green / sunlight family, but brighter
 * and cleaner — a luminous persimmon, a fresh leaf green, golden sun on a light
 * warm-white canvas, with deep warm ink for text. `deep1..3` feed the dark
 * "sunset" gradient used by footer / call-to-action panels.
 */
const palette = {
  light: {
    primary: '#DB5233', secondary: '#2C8F63', accent: '#FFB62E',
    success: '#238A58', info: '#2F7FB3', warning: '#D18A0E', error: '#C7352A',
    background: '#FFFAF4', surface: '#FFFFFF', surfaceVariant: '#FFEEDF', surfaceOperational: '#FBF3EA',
    textPrimary: '#2A1B17', textSecondary: '#6A564D', border: '#F2E3D3',
    deep1: '#3A1A12', deep2: '#8A3320', deep3: '#E2603A',
    ...shared
  },
  dark: {
    primary: '#FF8A6A', secondary: '#6FD6A1', accent: '#FFC857',
    success: '#6FD6A1', info: '#86BFE6', warning: '#FFC857', error: '#FF9A8D',
    background: '#171110', surface: '#221916', surfaceVariant: '#2D211D', surfaceOperational: '#1C1513',
    textPrimary: '#FBEFE6', textSecondary: '#C2AEA2', border: '#3B2C26',
    deep1: '#260F09', deep2: '#5A2314', deep3: '#B24A2A',
    ...shared, categorySocial: '#86AEDB'
  }
}

export const branding = {
  appName: 'OneHelp',
  logoPath: '/branding/logo.svg',
  themes: palette,
  // Mirrors the mobile-first breakpoints from the project guidelines.
  breakpoints: {
    mobile: 320,
    tablet: 768,
    desktop: 1280
  }
}

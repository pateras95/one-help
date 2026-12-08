import { createVuetify } from 'vuetify'
import 'vuetify/styles'
import '@mdi/font/css/materialdesignicons.css'
import { branding } from '@/config/branding'
import { THEME_STORAGE_KEY } from '@/constants/theme'

/**
 * Builds a Vuetify theme from the central branding config. `on-*` colors
 * are set explicitly so the contrast of text on brand fills is
 * deliberate rather than left to Vuetify's heuristic (amber, for one,
 * would otherwise get white text).
 */
function buildTheme(name, dark) {
  const colors = branding.themes[name]
  return {
    dark,
    colors: {
      ...colors,
      'on-background': colors.textPrimary,
      'on-surface': colors.textPrimary,
      'on-primary': dark ? '#2B1209' : '#FFFFFF',
      'on-secondary': dark ? '#0F2418' : '#FFFFFF',
      'on-accent': '#2B1B06'
    }
  }
}

function initialTheme() {
  try {
    const stored = window.localStorage.getItem(THEME_STORAGE_KEY)
    if (stored === 'light' || stored === 'dark') return stored
  } catch {
    // fall through to system preference
  }
  return window.matchMedia?.('(prefers-color-scheme: dark)').matches ? 'dark' : 'light'
}

export const vuetify = createVuetify({
  theme: {
    defaultTheme: initialTheme(),
    themes: {
      light: buildTheme('light', false),
      dark: buildTheme('dark', true)
    }
  },
  display: {
    mobileBreakpoint: 'sm',
    thresholds: {
      xs: 0,
      sm: branding.breakpoints.tablet,
      md: branding.breakpoints.desktop,
      lg: 1920,
      xl: 2560
    }
  },
  defaults: {
    VBtn: { rounded: 'pill', class: 'text-none', style: 'letter-spacing: 0; font-weight: 600;' },
    VCard: { rounded: 'xl', variant: 'flat', border: true },
    VTextField: { variant: 'outlined', density: 'comfortable', rounded: 'lg' },
    VTextarea: { variant: 'outlined', density: 'comfortable', rounded: 'lg' },
    VSelect: { variant: 'outlined', density: 'comfortable', rounded: 'lg' },
    VAutocomplete: { variant: 'outlined', density: 'comfortable', rounded: 'lg' },
    VChip: { rounded: 'pill' },
    VDialog: { maxWidth: 560 },
    VMenu: { rounded: 'lg' }
  }
})

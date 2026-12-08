/**
 * Central branding configuration — the "Aurora" identity.
 *
 * Components must read brand values from here instead of hardcoding names,
 * colors or paths so the brand can be updated in one place. Every color
 * exists in a light and a dark variant under the same token name, so a
 * component styled with `rgb(var(--v-theme-…))` works in both themes.
 */
const shared = {
  categoryHealth: '#E11D74',
  categoryEnvironment: '#10B981',
  categorySocial: '#6366F1',
  categoryAnimals: '#F59E0B',
  categoryEmergency: '#EF4444'
}

export const branding = {
  appName: 'OneHelp',
  logoPath: '/branding/logo.svg',
  themes: {
    light: {
      primary: '#4F46E5',
      secondary: '#F43F5E',
      accent: '#F59E0B',
      success: '#059669',
      info: '#0284C7',
      warning: '#D97706',
      error: '#DC2626',
      background: '#F6F7FB',
      surface: '#FFFFFF',
      surfaceVariant: '#EEF0FF',
      surfaceOperational: '#F1F3F9',
      textPrimary: '#0F1226',
      textSecondary: '#5A6078',
      border: '#E3E6EF',
      ...shared
    },
    dark: {
      primary: '#8B87FF',
      secondary: '#FB7185',
      accent: '#FBBF24',
      success: '#34D399',
      info: '#38BDF8',
      warning: '#FBBF24',
      error: '#F87171',
      background: '#0B0D1A',
      surface: '#14172A',
      surfaceVariant: '#1B1F38',
      surfaceOperational: '#10132A',
      textPrimary: '#EEF0FF',
      textSecondary: '#A3A9C6',
      border: '#272B47',
      ...shared,
      categorySocial: '#818CF8'
    }
  },
  // Mirrors the mobile-first breakpoints from the project guidelines.
  breakpoints: {
    mobile: 320,
    tablet: 768,
    desktop: 1280
  }
}

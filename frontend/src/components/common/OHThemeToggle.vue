<script setup>
import { useI18n } from 'vue-i18n'
import { useThemeStore } from '@/stores/theme.store'

const { t } = useI18n()
const theme = useThemeStore()
</script>

<template>
  <VBtn
    :icon="theme.isDark ? 'mdi-weather-sunny' : 'mdi-weather-night'"
    variant="text"
    size="small"
    class="oh-theme-toggle"
    :aria-label="`${t('navigation.themeToggle')}: ${theme.isDark ? t('navigation.themeLight') : t('navigation.themeDark')}`"
    @click="theme.toggle()"
  />
</template>

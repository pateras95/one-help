<script setup>
defineProps({
  title: {
    type: String,
    required: true
  },
  subtitle: {
    type: String,
    default: ''
  },
  eyebrow: {
    type: String,
    default: ''
  }
})
</script>

<template>
  <header class="oh-page-header">
    <div class="oh-page-header__text">
      <span v-if="eyebrow" class="oh-eyebrow mb-1 d-inline-flex">{{ eyebrow }}</span>
      <h1 class="oh-page-title text-textPrimary">{{ title }}</h1>
      <p v-if="subtitle" class="oh-page-header__subtitle">{{ subtitle }}</p>
    </div>
    <div v-if="$slots.actions" class="oh-page-header__actions">
      <slot name="actions" />
    </div>
  </header>
</template>

<style scoped>
.oh-page-header {
  display: flex;
  flex-wrap: wrap;
  align-items: flex-end;
  justify-content: space-between;
  gap: var(--oh-space-sm) var(--oh-space-md);
  margin-bottom: var(--oh-space-md);
}

.oh-page-header__subtitle {
  margin: 4px 0 0;
  font-size: 0.95rem;
  color: rgb(var(--v-theme-textSecondary));
  max-width: 70ch;
}

.oh-page-header__actions {
  display: flex;
  flex-wrap: wrap;
  gap: var(--oh-space-sm);
}
</style>

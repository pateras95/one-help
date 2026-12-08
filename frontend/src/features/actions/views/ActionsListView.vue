<script setup>
import { onMounted, watch } from 'vue'
import { useI18n } from 'vue-i18n'
import { useRoute, useRouter } from 'vue-router'
import DefaultLayout from '@/layouts/DefaultLayout.vue'
import OHPageHeader from '@/components/common/OHPageHeader.vue'
import OHButton from '@/components/common/OHButton.vue'
import LoadingState from '@/components/feedback/LoadingState.vue'
import EmptyState from '@/components/feedback/EmptyState.vue'
import ErrorState from '@/components/feedback/ErrorState.vue'
import ActionCard from '@/features/actions/components/ActionCard.vue'
import { useActionsStore } from '@/features/actions/stores/actions.store'
import { ACTION_CATEGORIES, isValidCategoryId } from '@/constants/actionCategories'
import { ROUTES } from '@/constants/routes'

const { t } = useI18n()
const route = useRoute()
const router = useRouter()
const actionsStore = useActionsStore()

const dateOptions = [
  { value: 'all', titleKey: 'actions.filters.dateAll' },
  { value: 'today', titleKey: 'actions.filters.dateToday' },
  { value: 'week', titleKey: 'actions.filters.dateThisWeek' },
  { value: 'month', titleKey: 'actions.filters.dateThisMonth' }
]

const sortOptions = [
  { value: 'soonest', titleKey: 'actions.filters.sortSoonest' },
  { value: 'newest', titleKey: 'actions.filters.sortNewest' }
]

let isApplyingQuery = false

onMounted(() => {
  isApplyingQuery = true
  const queryCategory = route.query.category
  const querySearch = route.query.search
  actionsStore.initFromQuery({
    category: typeof queryCategory === 'string' && isValidCategoryId(queryCategory) ? queryCategory : '',
    search: typeof querySearch === 'string' ? querySearch : ''
  })
  isApplyingQuery = false
})

// Keeps the URL shareable and refresh-persistent for category/search,
// without spamming browser history on every keystroke (uses replace).
watch(
  () => [actionsStore.category, actionsStore.search],
  ([nextCategory, nextSearch]) => {
    if (isApplyingQuery) return
    const query = {}
    if (nextCategory) query.category = nextCategory
    if (nextSearch) query.search = nextSearch
    router.replace({ path: ROUTES.ACTIONS, query })
  }
)

</script>

<template>
  <DefaultLayout>
    <OHPageHeader :title="t('actions.page.title')" :subtitle="t('actions.page.intro')" />

    <div class="oh-toolbar">
      <VTextField
        class="oh-toolbar__search"
        :model-value="actionsStore.search"
        :label="t('actions.filters.searchLabel')"
        :placeholder="t('actions.filters.searchPlaceholder')"
        prepend-inner-icon="mdi-magnify"
        density="compact"
        clearable
        hide-details
        @update:model-value="actionsStore.setSearch($event ?? '')"
      />
      <VSelect
        class="oh-toolbar__select"
        :model-value="actionsStore.datePreset"
        :label="t('actions.filters.dateLabel')"
        prepend-inner-icon="mdi-calendar-outline"
        :items="dateOptions.map((option) => ({ value: option.value, title: t(option.titleKey) }))"
        density="compact"
        hide-details
        @update:model-value="actionsStore.setDatePreset($event)"
      />
      <VSelect
        class="oh-toolbar__select"
        :model-value="actionsStore.sort"
        :label="t('actions.filters.sortLabel')"
        prepend-inner-icon="mdi-sort"
        :items="sortOptions.map((option) => ({ value: option.value, title: t(option.titleKey) }))"
        density="compact"
        hide-details
        @update:model-value="actionsStore.setSort($event)"
      />
    </div>

    <!-- One-click category filter -->
    <div class="oh-cats" role="group" :aria-label="t('actions.filters.categoryLabel')">
      <button
        type="button"
        class="oh-cat"
        :class="{ 'oh-cat--active': !actionsStore.category }"
        :aria-pressed="!actionsStore.category"
        @click="actionsStore.setCategory('')"
      >
        {{ t('actions.filters.categoryAll') }}
      </button>
      <button
        v-for="c in ACTION_CATEGORIES"
        :key="c.id"
        type="button"
        class="oh-cat"
        :class="{ 'oh-cat--active': actionsStore.category === c.id }"
        :style="{ '--cat': `var(--v-theme-${c.accent})` }"
        :aria-pressed="actionsStore.category === c.id"
        @click="actionsStore.setCategory(actionsStore.category === c.id ? '' : c.id)"
      >
        <VIcon :icon="c.icon" size="16" aria-hidden="true" />
        {{ t(c.labelKey) }}
      </button>
    </div>

    <div class="oh-results-bar">
      <span class="text-body-2 text-textSecondary">
        {{ t('actions.results.count', actionsStore.actions.length, { count: actionsStore.actions.length }) }}
      </span>
      <OHButton
        v-if="actionsStore.hasActiveFilters"
        variant="text"
        size="small"
        prepend-icon="mdi-filter-remove-outline"
        @click="actionsStore.resetFilters"
      >
        {{ t('actions.filters.reset') }}
      </OHButton>
    </div>

    <LoadingState v-if="actionsStore.loading" :label="t('actions.results.loading')" />

    <ErrorState
      v-else-if="actionsStore.error"
      :title="t('actions.results.errorTitle')"
      :message="t('actions.results.errorMessage')"
      @retry="actionsStore.fetchActions"
    />

    <EmptyState
      v-else-if="actionsStore.actions.length === 0"
      :title="t('actions.results.emptyTitle')"
      :message="t('actions.results.emptyMessage')"
      icon="mdi-hand-heart-outline"
      :tone="actionsStore.hasActiveFilters ? 'search' : 'neutral'"
    />

    <VRow v-else dense>
      <VCol
        v-for="action in actionsStore.actions"
        :key="action.id"
        cols="12"
        sm="6"
        lg="4"
        xl="3"
      >
        <ActionCard :action="action" />
      </VCol>
    </VRow>
  </DefaultLayout>
</template>

<style scoped>
.oh-toolbar { display: flex; flex-wrap: wrap; gap: var(--oh-space-sm); margin-bottom: var(--oh-space-sm); }
.oh-toolbar__search { flex: 1 1 260px; }
.oh-toolbar__select { flex: 0 1 200px; min-width: 150px; }

.oh-cats { display: flex; gap: 8px; overflow-x: auto; padding-bottom: 4px; margin-bottom: var(--oh-space-sm); scrollbar-width: none; }
.oh-cats::-webkit-scrollbar { display: none; }
.oh-cat {
  --cat: var(--v-theme-primary);
  flex: 0 0 auto;
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 6px 14px;
  border-radius: 999px;
  border: 1px solid rgb(var(--v-theme-border));
  background: rgb(var(--v-theme-surface));
  color: rgb(var(--v-theme-textPrimary));
  font: inherit;
  font-size: 0.85rem;
  font-weight: 600;
  cursor: pointer;
  transition: background var(--oh-transition-fast), border-color var(--oh-transition-fast), color var(--oh-transition-fast);
}
.oh-cat .v-icon { color: rgb(var(--cat)); }
.oh-cat:hover { border-color: rgba(var(--cat), 0.6); }
.oh-cat--active { background: rgb(var(--cat)); border-color: rgb(var(--cat)); color: #fff; }
.oh-cat--active .v-icon { color: #fff; }

.oh-results-bar { display: flex; align-items: center; justify-content: space-between; min-height: 32px; margin-bottom: var(--oh-space-xs); }
</style>

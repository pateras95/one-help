<script setup>
import { computed, onMounted, watch } from 'vue'
import { useI18n } from 'vue-i18n'
import { useRoute } from 'vue-router'
import DefaultLayout from '@/layouts/DefaultLayout.vue'
import OHCard from '@/components/common/OHCard.vue'
import OHButton from '@/components/common/OHButton.vue'
import SignalStatusBadge from '@/components/common/SignalStatusBadge.vue'
import LoadingState from '@/components/feedback/LoadingState.vue'
import ErrorState from '@/components/feedback/ErrorState.vue'
import EmptyState from '@/components/feedback/EmptyState.vue'
import { useActionsStore } from '@/features/actions/stores/actions.store'
import { getActionCategory } from '@/constants/actionCategories'
import { ROUTES } from '@/constants/routes'
import ParticipationPanel from '@/features/participation/components/ParticipationPanel.vue'
import ActionsMap from '@/features/map/components/ActionsMap.vue'
import { hasValidCoordinates } from '@/features/map/utils/mapCoordinates'
import { buildDirectionsUrl } from '@/features/map/utils/externalDirections'
import ReportActionCard from '@/features/actions/components/ReportActionCard.vue'

const { t, locale } = useI18n()
const route = useRoute()
const actionsStore = useActionsStore()

const category = computed(() =>
  actionsStore.currentAction ? getActionCategory(actionsStore.currentAction.categoryId) : null
)

// registeredCount/status are computed server-side from real confirmed
// participations (ADR-5) — the store's currentAction is already
// authoritative, no client-side overlay is needed or correct anymore.
// After a join/cancel, ParticipationPanel's `@changed` re-fetches this
// action so the displayed count/status stay live.
const displayAction = computed(() => actionsStore.currentAction)

const formattedDate = computed(() => {
  if (!displayAction.value) return ''
  const formatter = new Intl.DateTimeFormat(locale.value === 'en' ? 'en-GB' : 'el-GR', {
    weekday: 'long',
    day: 'numeric',
    month: 'long'
  })
  return formatter.format(new Date(displayAction.value.date))
})

const directionsUrl = computed(() => {
  if (!displayAction.value || !hasValidCoordinates(displayAction.value)) return null
  return buildDirectionsUrl(displayAction.value.latitude, displayAction.value.longitude)
})


const capacityPercent = computed(() => {
  const a = displayAction.value
  if (!a || !a.capacity) return 0
  return Math.min(100, Math.round((a.registeredCount / a.capacity) * 100))
})

function load() {
  actionsStore.fetchActionById(route.params.actionId)
}

onMounted(load)
watch(() => route.params.actionId, load)
</script>

<template>
  <DefaultLayout>
    <OHButton
      variant="text"
      prepend-icon="mdi-arrow-left"
      class="mb-4"
      :to="ROUTES.ACTIONS"
    >
      {{ t('actions.details.back') }}
    </OHButton>

    <LoadingState v-if="actionsStore.currentActionLoading" :label="t('actions.details.loading')" />

    <ErrorState
      v-else-if="actionsStore.currentActionError"
      :title="t('actions.details.errorTitle')"
      :message="t('actions.details.errorMessage')"
      @retry="load"
    />

    <EmptyState
      v-else-if="!actionsStore.currentAction"
      :title="t('actions.details.notFoundTitle')"
      :message="t('actions.details.notFoundMessage')"
      icon="mdi-map-marker-question-outline"
    >
      <OHButton class="mt-4" color="primary" :to="ROUTES.ACTIONS">
        {{ t('actions.details.back') }}
      </OHButton>
    </EmptyState>

    <template v-else>
      <header class="oh-ad-header">
        <div v-if="category" class="oh-icon-well oh-ad-header__icon" :class="`bg-${category.accent}`">
          <VIcon :icon="category.icon" size="26" color="white" aria-hidden="true" />
        </div>
        <div class="oh-ad-header__text">
          <div class="d-flex flex-wrap align-center ga-2 mb-2">
            <span v-if="category" class="oh-eyebrow">{{ t(category.labelKey) }}</span>
            <SignalStatusBadge color="textSecondary" :label="t(`actions.status.${displayAction.status}`)" />
            <SignalStatusBadge
              v-if="displayAction.urgency !== 'normal'"
              emphasis="solid"
              :color="displayAction.urgency === 'urgent' ? 'error' : 'warning'"
              :label="t(`actions.urgency.${displayAction.urgency}`)"
            />
          </div>
          <h1 class="oh-ad-title">{{ displayAction.title }}</h1>
          <p class="oh-ad-by">
            <VIcon icon="mdi-account-group-outline" size="16" aria-hidden="true" />
            {{ displayAction.organization }}
          </p>
        </div>
      </header>

      <!-- Key facts at a glance -->
      <ul class="oh-ad-facts" role="list">
        <li class="oh-ad-fact">
          <VIcon icon="mdi-calendar-blank-outline" size="22" color="primary" aria-hidden="true" />
          <div>
            <span class="oh-ad-fact__label">{{ t('actions.details.whenTitle') }}</span>
            <span class="oh-ad-fact__value"><span class="text-capitalize">{{ formattedDate }}</span> · {{ displayAction.startTime }}<template v-if="displayAction.endTime">–{{ displayAction.endTime }}</template></span>
          </div>
        </li>
        <li class="oh-ad-fact">
          <VIcon icon="mdi-map-marker-outline" size="22" color="primary" aria-hidden="true" />
          <div>
            <span class="oh-ad-fact__label">{{ t('actions.details.whereTitle') }}</span>
            <span class="oh-ad-fact__value">{{ displayAction.locationName }}, {{ displayAction.municipality }}</span>
          </div>
        </li>
        <li class="oh-ad-fact">
          <VIcon icon="mdi-account-multiple-outline" size="22" color="primary" aria-hidden="true" />
          <div class="oh-ad-fact__grow">
            <span class="oh-ad-fact__label">{{ t('actions.details.participantsTitle') }}</span>
            <span class="oh-ad-fact__value">
              {{ t('actions.card.participants', { registered: displayAction.registeredCount, capacity: displayAction.capacity }) }}
            </span>
            <span class="oh-action-details__capacity-track">
              <span class="oh-action-details__capacity-fill bg-success" :style="{ width: `${capacityPercent}%` }" />
            </span>
          </div>
        </li>
      </ul>

      <div class="oh-ad-layout">
        <div class="oh-ad-main">
          <OHCard class="oh-ad-card">
            <h2 class="oh-ad-card__title">{{ t('actions.details.aboutTitle') }}</h2>
            <p class="text-body-1 text-textSecondary mb-0">{{ displayAction.description }}</p>
          </OHCard>

          <OHCard v-if="displayAction.requiredEquipment.length" class="oh-ad-card">
            <h2 class="oh-ad-card__title">{{ t('actions.details.requirementsTitle') }}</h2>
            <ul class="oh-ad-equipment" role="list">
              <li v-for="item in displayAction.requiredEquipment" :key="item">
                <VIcon icon="mdi-check-circle-outline" size="18" color="success" aria-hidden="true" />
                {{ item }}
              </li>
            </ul>
          </OHCard>

          <OHCard class="oh-ad-card oh-ad-card--flush">
            <div class="oh-ad-card__pad">
              <h2 class="oh-ad-card__title mb-0">{{ t('actions.details.whereTitle') }}</h2>
              <p class="text-body-2 text-textSecondary mt-1 mb-0">
                {{ displayAction.locationName }}, {{ displayAction.municipality }}
              </p>
            </div>
            <template v-if="hasValidCoordinates(displayAction)">
              <div class="oh-action-details__mini-map">
                <ActionsMap :actions="[displayAction]" />
              </div>
              <div class="oh-ad-card__pad d-flex flex-wrap ga-2">
                <OHButton
                  variant="tonal"
                  size="small"
                  prepend-icon="mdi-map-outline"
                  :to="`${ROUTES.MAP}?action=${displayAction.id}`"
                >
                  {{ t('map.actionDetails.openFullMap') }}
                </OHButton>
                <OHButton
                  variant="tonal"
                  size="small"
                  prepend-icon="mdi-directions"
                  :href="directionsUrl"
                  target="_blank"
                  rel="noopener noreferrer"
                  :aria-label="t('map.actionDetails.directionsAriaLabel', { title: displayAction.title })"
                >
                  {{ t('map.actionDetails.directions') }}
                </OHButton>
              </div>
            </template>
            <p v-else class="oh-ad-card__pad text-caption text-textSecondary mb-0">
              {{ t('map.actionDetails.noCoordinatesNote') }}
            </p>
          </OHCard>
        </div>

        <aside class="oh-ad-side">
          <ParticipationPanel :action="displayAction" @changed="load" />

          <OHCard v-if="displayAction.organizationDetails" class="oh-ad-card">
            <h2 class="oh-ad-card__title">{{ t('actions.details.organizationTitle') }}</h2>
            <p class="font-weight-bold mb-0">{{ displayAction.organizationDetails.name }}</p>
            <p v-if="displayAction.organizationDetails.organizationType" class="text-caption text-textSecondary mb-2">
              {{ t(`organizationTypes.${displayAction.organizationDetails.organizationType}`) }}
            </p>
            <p class="text-body-2 text-textSecondary mb-3">{{ displayAction.organizationDetails.description }}</p>

            <div class="oh-ad-contact">
              <div>
                <VIcon icon="mdi-email-outline" size="18" aria-hidden="true" />
                <a :href="`mailto:${displayAction.organizationDetails.contactEmail}`">{{ displayAction.organizationDetails.contactEmail }}</a>
              </div>
              <div v-if="displayAction.organizationDetails.phone">
                <VIcon icon="mdi-phone-outline" size="18" aria-hidden="true" />
                <span>{{ displayAction.organizationDetails.phone }}</span>
              </div>
              <div v-if="displayAction.organizationDetails.website">
                <VIcon icon="mdi-web" size="18" aria-hidden="true" />
                <a :href="displayAction.organizationDetails.website" target="_blank" rel="noopener noreferrer">{{ displayAction.organizationDetails.website }}</a>
              </div>
              <div v-if="displayAction.organizationDetails.municipality">
                <VIcon icon="mdi-map-marker-outline" size="18" aria-hidden="true" />
                <span>{{ displayAction.organizationDetails.municipality }}</span>
              </div>
            </div>
          </OHCard>

          <ReportActionCard :action-id="displayAction.id" />
        </aside>
      </div>
    </template>
  </DefaultLayout>
</template>

<style scoped>
.oh-ad-header { display: flex; align-items: flex-start; gap: var(--oh-space-md); margin-bottom: var(--oh-space-lg); }
.oh-ad-header__icon { width: 60px; height: 60px; box-shadow: var(--oh-shadow-sm); }
.oh-ad-header__text { min-width: 0; }
.oh-ad-title {
  font-size: clamp(1.5rem, 1.2rem + 1.4vw, 2.2rem);
  line-height: 1.15;
  letter-spacing: -0.025em;
  font-weight: 800;
  margin: 0;
  color: rgb(var(--v-theme-textPrimary));
}
.oh-ad-by { display: flex; align-items: center; gap: 6px; margin: 6px 0 0; font-size: 0.9rem; color: rgb(var(--v-theme-textSecondary)); }

/* Facts strip */
.oh-ad-facts {
  list-style: none;
  margin: 0 0 var(--oh-space-lg);
  padding: 0;
  display: grid;
  grid-template-columns: 1fr;
  gap: 1px;
  border-radius: var(--oh-radius-lg);
  border: 1px solid rgb(var(--v-theme-border));
  background: rgb(var(--v-theme-border));
  overflow: hidden;
}
@media (min-width: 640px) { .oh-ad-facts { grid-template-columns: repeat(2, 1fr); } .oh-ad-fact:last-child { grid-column: 1 / -1; } }
@media (min-width: 1000px) { .oh-ad-facts { grid-template-columns: 1.3fr 1.3fr 1fr; } .oh-ad-fact:last-child { grid-column: auto; } }
.oh-ad-fact {
  display: flex;
  align-items: flex-start;
  gap: 12px;
  padding: 14px 18px;
  background: rgb(var(--v-theme-surface));
}
.oh-ad-fact > div { display: flex; flex-direction: column; min-width: 0; }
.oh-ad-fact__grow { flex: 1; }
.oh-ad-fact__label { font-size: 0.7rem; font-weight: 700; letter-spacing: 0.05em; text-transform: uppercase; color: rgb(var(--v-theme-textSecondary)); }
.oh-ad-fact__value { font-size: 0.95rem; font-weight: 600; color: rgb(var(--v-theme-textPrimary)); overflow-wrap: anywhere; }

/* Layout */
.oh-ad-layout { display: grid; grid-template-columns: 1fr; gap: var(--oh-space-md); align-items: start; }
@media (min-width: 960px) { .oh-ad-layout { grid-template-columns: minmax(0, 1fr) 360px; } }
.oh-ad-main, .oh-ad-side { display: flex; flex-direction: column; gap: var(--oh-space-md); min-width: 0; }
@media (min-width: 960px) { .oh-ad-side { position: sticky; top: calc(var(--oh-header-height) + 16px); } }

.oh-ad-card { padding: 20px; }
.oh-ad-card--flush { padding: 0; overflow: hidden; }
.oh-ad-card__pad { padding: 16px 20px; }
.oh-ad-card__title { font-size: 1rem; font-weight: 700; letter-spacing: -0.01em; margin: 0 0 8px; line-height: 1.3; }

.oh-ad-equipment { list-style: none; margin: 0; padding: 0; display: grid; grid-template-columns: repeat(auto-fill, minmax(220px, 1fr)); gap: 8px 16px; font-size: 0.92rem; }
.oh-ad-equipment li { display: flex; align-items: center; gap: 8px; }

.oh-ad-contact { display: grid; gap: 6px; font-size: 0.875rem; color: rgb(var(--v-theme-textSecondary)); }
.oh-ad-contact > div { display: flex; align-items: center; gap: 8px; min-width: 0; overflow-wrap: anywhere; }

.oh-action-details__mini-map { height: 260px; }

.oh-action-details__capacity-track {
  display: block;
  height: 5px;
  margin-top: 6px;
  border-radius: 999px;
  background: rgb(var(--v-theme-border));
  overflow: hidden;
}
.oh-action-details__capacity-fill { display: block; height: 100%; border-radius: 999px; }
</style>

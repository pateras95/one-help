<script setup>
import { computed, onMounted, ref } from 'vue'
import { useI18n } from 'vue-i18n'
import DefaultLayout from '@/layouts/DefaultLayout.vue'
import OHSection from '@/components/common/OHSection.vue'
import OHButton from '@/components/common/OHButton.vue'
import WarmScene from '@/components/common/WarmScene.vue'
import { getPublicStats } from '@/features/stats/stats.service'
import { ROUTES } from '@/constants/routes'
import { ACTION_CATEGORIES } from '@/constants/actionCategories'

const { t, locale } = useI18n()

const trustKeys = ['trust1', 'trust2', 'trust3']
const steps = [
  { key: 'step1', icon: 'mdi-magnify' },
  { key: 'step2', icon: 'mdi-account-check-outline' },
  { key: 'step3', icon: 'mdi-hand-heart-outline' }
]

// The last two words of the headline are set in the accent color with a hand-drawn underline.
const headline = computed(() => {
  const words = t('home.hero.headline').split(' ')
  if (words.length < 4) return { lead: t('home.hero.headline'), accent: '' }
  return { lead: words.slice(0, -2).join(' '), accent: words.slice(-2).join(' ') }
})

// Real, anonymous community totals. If the call fails or everything is still zero, the
// section simply invites the visitor to be first — it never shows made-up numbers.
const stats = ref(null)
onMounted(async () => {
  try {
    stats.value = await getPublicStats()
  } catch {
    stats.value = null
  }
})
const number = computed(() => new Intl.NumberFormat(locale.value === 'en' ? 'en-GB' : 'el-GR', { maximumFractionDigits: 1 }))
const statItems = computed(() => {
  if (!stats.value) return []
  const s = stats.value
  return [
    { key: 'hours', icon: 'mdi-clock-heart-outline', value: s.volunteerHours, tone: 'primary' },
    { key: 'actions', icon: 'mdi-hand-heart-outline', value: s.actions, tone: 'secondary' },
    { key: 'volunteers', icon: 'mdi-account-multiple-outline', value: s.volunteers, tone: 'accent' },
    { key: 'organizations', icon: 'mdi-domain', value: s.organizations, tone: 'info' }
  ]
})
// Zeros are not shown as numbers — a stat only appears once there is something real to say.
const visibleStats = computed(() => statItems.value.filter((item) => item.value > 0))

function categoryTarget(categoryId) {
  return { path: ROUTES.ACTIONS, query: { category: categoryId } }
}
</script>

<template>
  <DefaultLayout>
    <!-- Hero -->
    <section class="oh-hero">
      <span class="oh-hero__aurora" aria-hidden="true" />
      <div class="oh-hero__grid">
        <div class="oh-hero__copy oh-reveal">
          <span class="oh-eyebrow mb-3">
            <VIcon icon="mdi-heart" size="12" aria-hidden="true" />
            {{ t('home.hero.eyebrow') }}
          </span>
          <h1 class="oh-display text-textPrimary">
            {{ headline.lead }}
            <span v-if="headline.accent" class="oh-hero__accent">
              {{ headline.accent }}
              <svg class="oh-hero__squiggle" viewBox="0 0 220 14" preserveAspectRatio="none" aria-hidden="true">
                <path d="M3 9c26-9 42 7 70 0s44-8 72-1 46 6 72-2" />
              </svg>
            </span>
          </h1>

          <p class="text-body-1 text-textSecondary mt-5 oh-measure oh-hero__lead">{{ t('home.hero.lead') }}</p>

          <div class="d-flex flex-column flex-sm-row ga-3 mt-6">
            <OHButton
              color="primary"
              size="x-large"
              prepend-icon="mdi-hand-heart"
              :to="ROUTES.ACTIONS"
              :aria-label="t('home.hero.primaryCtaAriaLabel')"
            >
              {{ t('home.hero.primaryCta') }}
            </OHButton>
            <OHButton
              variant="text"
              size="x-large"
              append-icon="mdi-arrow-right"
              :to="ROUTES.ABOUT"
              :aria-label="t('home.hero.secondaryCtaAriaLabel')"
            >
              {{ t('home.hero.secondaryCta') }}
            </OHButton>
          </div>

          <ul class="oh-hero__trust mt-6" role="list">
            <li v-for="key in trustKeys" :key="key">
              <VIcon icon="mdi-check-circle" size="18" color="secondary" aria-hidden="true" />
              <span>{{ t(`home.hero.${key}`) }}</span>
            </li>
          </ul>
        </div>

        <div class="oh-hero__visual oh-reveal oh-reveal--delay-2">
          <WarmScene />
        </div>
      </div>
    </section>

    <!-- Together, so far -->
    <section class="oh-impact">
      <div class="oh-impact__head">
        <h2 class="oh-section-title">{{ t('home.impact.title') }}</h2>
        <p class="text-body-2 text-textSecondary">{{ t('home.impact.subtitle') }}</p>
      </div>
      <ul class="oh-impact__grid" role="list">
        <li v-for="item in visibleStats" :key="item.key" class="oh-impact__card" :style="{ '--tone': `var(--v-theme-${item.tone})` }">
          <span class="oh-impact__bubble"><VIcon :icon="item.icon" size="24" aria-hidden="true" /></span>
          <span class="oh-impact__value">{{ number.format(item.value) }}</span>
          <span class="oh-impact__label">{{ t(`home.impact.${item.key}`) }}</span>
        </li>
        <li class="oh-impact__card oh-impact__card--next">
          <RouterLink :to="ROUTES.ACTIONS" class="oh-impact__next">
            <VIcon icon="mdi-heart" size="30" aria-hidden="true" />
            <span class="oh-impact__next-text">{{ t('home.impact.next') }}</span>
            <span class="oh-impact__next-cta">
              {{ t('home.impact.nextCta') }}
              <VIcon icon="mdi-arrow-right" size="18" aria-hidden="true" />
            </span>
          </RouterLink>
        </li>
      </ul>
    </section>

    <!-- Manifesto -->
    <figure class="oh-manifesto">
      <span class="oh-manifesto__mark" aria-hidden="true">“</span>
      <blockquote>{{ t('home.manifesto.quote') }}</blockquote>
      <figcaption>{{ t('home.manifesto.cite') }}</figcaption>
    </figure>

    <!-- Categories -->
    <OHSection center :title="t('home.categories.title')" :subtitle="t('home.categories.subtitle')" class="oh-home-section">
      <div class="oh-categories" role="list">
        <RouterLink
          v-for="category in ACTION_CATEGORIES"
          :key="category.id"
          :to="categoryTarget(category.id)"
          class="oh-category-tile oh-card-interactive"
          :style="{ '--accent': `var(--v-theme-${category.accent})` }"
          role="listitem"
          :aria-label="t('home.categories.viewActionsAriaLabel', { category: t(category.labelKey) })"
        >
          <VIcon :icon="category.icon" size="140" class="oh-category-tile__watermark" aria-hidden="true" />
          <div class="oh-icon-well oh-category-tile__well">
            <VIcon :icon="category.icon" size="26" color="white" aria-hidden="true" />
          </div>
          <div class="oh-category-tile__body">
            <p class="oh-category-tile__label">{{ t(category.labelKey) }}</p>
            <p class="oh-category-tile__description">{{ t(category.descriptionKey) }}</p>
          </div>
          <VIcon icon="mdi-arrow-top-right" size="22" class="oh-category-tile__arrow" aria-hidden="true" />
        </RouterLink>
      </div>
    </OHSection>

    <!-- How it works -->
    <OHSection center :title="t('home.howItWorks.title')" :subtitle="t('home.howItWorks.subtitle')" class="oh-home-section">
      <ol class="oh-journey">
        <li v-for="(step, index) in steps" :key="step.key" class="oh-journey__step">
          <div class="oh-journey__marker">
            <VIcon :icon="step.icon" size="26" color="white" aria-hidden="true" />
            <span class="oh-journey__number" aria-hidden="true">{{ index + 1 }}</span>
          </div>
          <h3 class="oh-journey__title">{{ t(`home.howItWorks.steps.${step.key}.title`) }}</h3>
          <p class="text-body-2 text-textSecondary">{{ t(`home.howItWorks.steps.${step.key}.description`) }}</p>
        </li>
      </ol>
    </OHSection>

    <!-- Closing call -->
    <section class="oh-cta-panel">
      <span class="oh-cta-panel__glow" aria-hidden="true" />
      <div class="oh-cta-panel__text">
        <h2 class="oh-headline text-white mb-3">{{ t('home.cta.title') }}</h2>
        <p class="text-body-1 oh-cta-panel__message mb-5">{{ t('home.cta.message') }}</p>
        <OHButton
          color="white"
          variant="flat"
          size="x-large"
          class="oh-cta-panel__button"
          prepend-icon="mdi-hand-heart"
          :to="ROUTES.ACTIONS"
          :aria-label="t('home.hero.primaryCtaAriaLabel')"
        >
          {{ t('home.cta.button') }}
        </OHButton>
      </div>
      <div class="oh-cta-panel__art" aria-hidden="true"><WarmScene variant="mini" /></div>
    </section>
  </DefaultLayout>
</template>

<style scoped>
/* ---------- Hero ---------- */
.oh-hero { position: relative; isolation: isolate; padding-block: 0 var(--oh-space-xl); }
.oh-hero__aurora {
  position: absolute;
  inset: -120px -20vw auto -20vw;
  height: 700px;
  background: var(--oh-gradient-wash);
  filter: blur(10px);
  z-index: -1;
  pointer-events: none;
}
.oh-hero__grid { display: grid; grid-template-columns: 1fr; gap: var(--oh-space-lg); align-items: center; }
@media (min-width: 960px) { .oh-hero__grid { grid-template-columns: 1.05fr 0.95fr; } }

.oh-hero__accent { position: relative; display: inline-block; color: rgb(var(--v-theme-primary)); white-space: nowrap; }
.oh-hero__squiggle { position: absolute; left: 0; right: 0; bottom: -0.18em; width: 100%; height: 0.3em; overflow: visible; }
.oh-hero__squiggle path { fill: none; stroke: rgb(var(--v-theme-accent)); stroke-width: 4; stroke-linecap: round; }
.oh-hero__lead { font-size: 1.1rem !important; line-height: 1.7; }

.oh-hero__trust { list-style: none; padding: 0; margin-bottom: 0; display: flex; flex-wrap: wrap; gap: 8px 22px; }
.oh-hero__trust li { display: inline-flex; align-items: center; gap: 8px; font-size: 0.9rem; font-weight: 500; color: rgb(var(--v-theme-textSecondary)); }
.oh-hero__visual { max-width: 540px; width: 100%; margin-inline: auto; }

/* ---------- Together, so far ---------- */
.oh-impact { margin-top: var(--oh-space-lg); }
.oh-impact__head { text-align: center; margin-bottom: var(--oh-space-md); }
.oh-impact__head p { margin: 4px 0 0; }
.oh-impact__grid { list-style: none; margin: 0; padding: 0; display: grid; grid-template-columns: repeat(auto-fit, minmax(190px, 1fr)); gap: var(--oh-space-md); }
.oh-impact__card {
  --tone: var(--v-theme-primary);
  position: relative;
  overflow: hidden;
  display: flex;
  flex-direction: column;
  gap: 2px;
  padding: var(--oh-space-md) var(--oh-space-lg);
  border-radius: 28px 28px 28px 8px;
  background: radial-gradient(110% 100% at 100% 0%, rgba(var(--tone), 0.16), transparent 60%), rgb(var(--v-theme-surface));
  border: 1px solid rgb(var(--v-theme-border));
}
.oh-impact__bubble {
  width: 46px;
  height: 46px;
  display: grid;
  place-items: center;
  margin-bottom: 8px;
  border-radius: 50% 50% 50% 14%;
  color: rgb(var(--tone));
  background: rgba(var(--tone), 0.16);
}
.oh-impact__value { font-family: var(--oh-font-display); font-size: 2.6rem; font-weight: 700; line-height: 1; color: rgb(var(--v-theme-textPrimary)); }
.oh-impact__label { font-size: 0.9rem; color: rgb(var(--v-theme-textSecondary)); }
.oh-impact__card--next { padding: 0; background: var(--oh-gradient-brand); border-color: transparent; box-shadow: 0 14px 28px -14px rgba(var(--v-theme-primary), 0.7); }
.oh-impact__next { display: flex; flex-direction: column; gap: 6px; height: 100%; padding: var(--oh-space-md) var(--oh-space-lg); color: #fff; text-decoration: none; }
.oh-impact__next .v-icon { color: #fff !important; }
.oh-impact__next-text { font-family: var(--oh-font-display); font-size: 1.3rem; font-weight: 700; line-height: 1.2; }
.oh-impact__next-cta { margin-top: auto; display: inline-flex; align-items: center; gap: 6px; font-weight: 600; font-size: 0.9rem; opacity: 0.95; }
.oh-impact__card--next:hover { transform: translateY(-3px); }
.oh-impact__card--next { transition: transform var(--oh-transition-base); }

/* ---------- Manifesto ---------- */
.oh-manifesto { position: relative; margin: 64px auto var(--oh-space-xl); max-width: 820px; text-align: center; padding: 0 var(--oh-space-md); }
.oh-manifesto blockquote { margin: 0; font-family: var(--oh-font-display); font-size: clamp(1.5rem, 1.1rem + 1.6vw, 2.25rem); line-height: 1.3; font-weight: 600; color: rgb(var(--v-theme-textPrimary)); }
.oh-manifesto figcaption { margin-top: var(--oh-space-md); font-size: 0.85rem; letter-spacing: 0.06em; text-transform: uppercase; color: rgb(var(--v-theme-primary)); font-weight: 700; }
.oh-manifesto__mark { position: absolute; top: -34px; left: 50%; transform: translateX(-50%); font-family: var(--oh-font-display); font-size: 6rem; line-height: 1; color: rgb(var(--v-theme-accent)); opacity: 0.55; pointer-events: none; }

/* ---------- Sections ---------- */
.oh-home-section { margin-top: var(--oh-space-xl) !important; }

/* ---------- Categories ---------- */
.oh-categories { display: grid; grid-template-columns: 1fr; gap: var(--oh-space-md); margin-top: var(--oh-space-md); text-align: left; }
@media (min-width: 600px) { .oh-categories { grid-template-columns: repeat(2, 1fr); } }
@media (min-width: 1100px) { .oh-categories { grid-template-columns: repeat(5, 1fr); } }
.oh-category-tile {
  position: relative;
  overflow: hidden;
  display: flex;
  flex-direction: column;
  justify-content: space-between;
  gap: var(--oh-space-md);
  min-height: 160px;
  padding: var(--oh-space-md);
  border-radius: 28px 28px 28px 8px;
  text-decoration: none;
  color: rgb(var(--v-theme-textPrimary));
  border: 1px solid rgb(var(--v-theme-border));
  background: radial-gradient(120% 90% at 100% 0%, rgba(var(--accent), 0.2), transparent 62%), rgb(var(--v-theme-surface));
}
.oh-category-tile__well { background: rgb(var(--accent)); box-shadow: 0 10px 20px -10px rgba(var(--accent), 0.8); }
.oh-category-tile__watermark { position: absolute !important; right: -24px; bottom: -34px; color: rgb(var(--accent)) !important; opacity: 0.1; transform: rotate(-12deg); pointer-events: none; }
.oh-category-tile__label { font-family: var(--oh-font-display); font-size: 1.15rem; font-weight: 700; margin: 0 0 4px; }
.oh-category-tile__description { margin: 0; font-size: 0.88rem; color: rgb(var(--v-theme-textSecondary)); }
.oh-category-tile__arrow { position: absolute !important; top: var(--oh-space-md); right: var(--oh-space-md); color: rgb(var(--v-theme-textSecondary)); opacity: 0; transform: translate(-6px, 6px); transition: opacity var(--oh-transition-base), transform var(--oh-transition-base); }
.oh-category-tile:hover .oh-category-tile__arrow, .oh-category-tile:focus-visible .oh-category-tile__arrow { opacity: 1; transform: none; }

/* ---------- Journey ---------- */
.oh-journey { list-style: none; padding: 0; margin: var(--oh-space-md) 0 0; display: grid; grid-template-columns: 1fr; gap: var(--oh-space-lg); text-align: center; position: relative; }
@media (min-width: 800px) {
  .oh-journey { grid-template-columns: repeat(3, 1fr); }
  .oh-journey::before { content: ''; position: absolute; top: 34px; left: 16%; right: 16%; border-top: 3px dotted rgba(var(--v-theme-accent), 0.8); z-index: 0; }
}
.oh-journey__step { position: relative; z-index: 1; display: flex; flex-direction: column; align-items: center; }
.oh-journey__marker { position: relative; width: 68px; height: 68px; display: grid; place-items: center; border-radius: 50% 50% 50% 14%; background: rgb(var(--v-theme-primary)); box-shadow: 0 12px 22px -10px rgba(var(--v-theme-primary), 0.7); transform: rotate(-4deg); }
.oh-journey__number { position: absolute; top: -6px; right: -6px; width: 24px; height: 24px; border-radius: 50%; display: grid; place-items: center; font-size: 0.78rem; font-weight: 800; background: rgb(var(--v-theme-accent)); color: rgb(var(--v-theme-on-accent)); }
.oh-journey__title { font-family: var(--oh-font-display); font-size: 1.15rem; font-weight: 700; margin: var(--oh-space-md) 0 4px; }
.oh-journey__step p { max-width: 30ch; margin: 0; }

/* ---------- Closing call ---------- */
.oh-cta-panel {
  position: relative;
  isolation: isolate;
  overflow: hidden;
  margin-top: var(--oh-space-xl);
  padding: var(--oh-space-lg);
  border-radius: 36px 36px 36px 10px;
  background: var(--oh-gradient-operational);
  display: grid;
  gap: var(--oh-space-md);
  align-items: center;
  box-shadow: var(--oh-shadow-lg);
}
@media (min-width: 800px) { .oh-cta-panel { grid-template-columns: 1.1fr 0.9fr; padding: var(--oh-space-xl); } }
.oh-cta-panel__glow { position: absolute; inset: -40% -10% auto auto; width: 60%; aspect-ratio: 1; border-radius: 50%; background: radial-gradient(circle, rgba(var(--v-theme-accent), 0.5), transparent 70%); z-index: -1; }
.oh-cta-panel__message { color: rgba(255, 255, 255, 0.86); max-width: 46ch; }
.oh-cta-panel__button { color: rgb(var(--v-theme-deep2)) !important; }
.oh-cta-panel__art { max-width: 340px; width: 100%; justify-self: center; }
</style>

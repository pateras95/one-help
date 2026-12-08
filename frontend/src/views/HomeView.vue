<script setup>
import { computed } from 'vue'
import { useI18n } from 'vue-i18n'
import DefaultLayout from '@/layouts/DefaultLayout.vue'
import OHSection from '@/components/common/OHSection.vue'
import OHButton from '@/components/common/OHButton.vue'
import { ROUTES } from '@/constants/routes'
import { ACTION_CATEGORIES } from '@/constants/actionCategories'

const { t } = useI18n()

const trustKeys = ['trust1', 'trust2', 'trust3']

const steps = [
  { key: 'step1', icon: 'mdi-magnify' },
  { key: 'step2', icon: 'mdi-account-check-outline' },
  { key: 'step3', icon: 'mdi-hand-heart-outline' }
]

// The last two words of the headline get the gradient fill — a single
// emphasized phrase, whatever the locale's wording is.
const headline = computed(() => {
  const words = t('home.hero.headline').split(' ')
  if (words.length < 4) return { lead: t('home.hero.headline'), accent: '' }
  return { lead: words.slice(0, -2).join(' '), accent: words.slice(-2).join(' ') }
})

function categoryTarget(categoryId) {
  return { path: ROUTES.ACTIONS, query: { category: categoryId } }
}
</script>

<template>
  <DefaultLayout>
    <section class="oh-hero">
      <span class="oh-hero__aurora" aria-hidden="true" />
      <span class="oh-hero__dots oh-grid-bg" aria-hidden="true" />

      <div class="oh-hero__grid">
        <div class="oh-hero__copy oh-reveal">
          <span class="oh-eyebrow mb-5">
            <VIcon icon="mdi-star-four-points" size="12" aria-hidden="true" />
            {{ t('home.hero.eyebrow') }}
          </span>
          <h1 class="oh-display text-textPrimary">
            {{ headline.lead }}
            <span v-if="headline.accent" class="oh-gradient-text">{{ headline.accent }}</span>
          </h1>

          <p class="text-body-1 text-textSecondary mt-6 oh-measure oh-hero__lead">
            {{ t('home.hero.lead') }}
          </p>

          <div class="d-flex flex-column flex-sm-row ga-3 mt-8">
            <OHButton
              color="primary"
              size="x-large"
              append-icon="mdi-arrow-right"
              :to="ROUTES.ACTIONS"
              :aria-label="t('home.hero.primaryCtaAriaLabel')"
            >
              {{ t('home.hero.primaryCta') }}
            </OHButton>
            <OHButton
              variant="outlined"
              size="x-large"
              class="oh-hero__secondary"
              :to="ROUTES.ABOUT"
              :aria-label="t('home.hero.secondaryCtaAriaLabel')"
            >
              {{ t('home.hero.secondaryCta') }}
            </OHButton>
          </div>

          <ul class="oh-hero__trust mt-9" role="list">
            <li v-for="key in trustKeys" :key="key">
              <VIcon icon="mdi-check-circle" size="18" color="success" aria-hidden="true" />
              <span>{{ t(`home.hero.${key}`) }}</span>
            </li>
          </ul>
        </div>

        <!-- Decorative product preview: purely visual, hidden from AT. -->
        <div class="oh-hero__visual oh-reveal oh-reveal--delay-2" aria-hidden="true">
          <div class="oh-preview oh-preview--main oh-glass">
            <div class="oh-preview__row">
              <div class="oh-icon-well bg-categoryEnvironment">
                <VIcon icon="mdi-leaf" size="26" color="white" />
              </div>
              <div class="oh-preview__lines">
                <span class="oh-preview__line oh-preview__line--title" />
                <span class="oh-preview__line" />
              </div>
            </div>
            <div class="oh-preview__chips">
              <span
                v-for="category in ACTION_CATEGORIES.slice(1, 4)"
                :key="category.id"
                class="oh-preview__chip"
                :style="{ '--chip': `var(--v-theme-${category.accent})` }"
              >
                <VIcon :icon="category.icon" size="14" />
                {{ t(category.labelKey) }}
              </span>
            </div>
            <div class="oh-preview__progress"><span /></div>
          </div>

          <div class="oh-preview oh-preview--qr oh-glass">
            <VIcon icon="mdi-qrcode-scan" size="44" color="primary" />
            <span class="oh-preview__ok">
              <VIcon icon="mdi-check" size="16" color="white" />
            </span>
          </div>

          <div class="oh-preview oh-preview--people oh-glass">
            <span class="oh-avatar oh-avatar--1" />
            <span class="oh-avatar oh-avatar--2" />
            <span class="oh-avatar oh-avatar--3" />
            <VIcon icon="mdi-hand-heart" size="22" color="secondary" class="ml-2" />
          </div>
        </div>
      </div>
    </section>

    <OHSection
      center
      eyebrow="OneHelp"
      :title="t('home.categories.title')"
      :subtitle="t('home.categories.subtitle')"
      class="oh-home-section"
    >
      <div class="oh-categories" role="list">
        <RouterLink
          v-for="(category, index) in ACTION_CATEGORIES"
          :key="category.id"
          :to="categoryTarget(category.id)"
          class="oh-category-tile oh-card-interactive"
          :class="{ 'oh-category-tile--wide': index === 0 }"
          :style="{ '--accent': `var(--v-theme-${category.accent})` }"
          role="listitem"
          :aria-label="t('home.categories.viewActionsAriaLabel', { category: t(category.labelKey) })"
        >
          <VIcon :icon="category.icon" size="150" class="oh-category-tile__watermark" aria-hidden="true" />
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

    <OHSection
      center
      eyebrow="OneHelp"
      :title="t('home.howItWorks.title')"
      :subtitle="t('home.howItWorks.subtitle')"
      class="oh-home-section"
    >
      <ol class="oh-journey">
        <li v-for="(step, index) in steps" :key="step.key" class="oh-journey__step">
          <span class="oh-journey__number" aria-hidden="true">0{{ index + 1 }}</span>
          <div class="oh-icon-well oh-icon-well--lg oh-journey__icon">
            <VIcon :icon="step.icon" size="28" color="white" aria-hidden="true" />
          </div>
          <h3 class="text-h6 font-weight-bold mt-5">
            {{ t(`home.howItWorks.steps.${step.key}.title`) }}
          </h3>
          <p class="text-body-2 text-textSecondary mt-2">
            {{ t(`home.howItWorks.steps.${step.key}.description`) }}
          </p>
        </li>
      </ol>
    </OHSection>

    <section class="oh-cta-panel">
      <span class="oh-cta-panel__glow" aria-hidden="true" />
      <span class="oh-cta-panel__dots oh-grid-bg" aria-hidden="true" />
      <div class="oh-cta-panel__text">
        <h2 class="oh-headline text-white mb-3">{{ t('home.cta.title') }}</h2>
        <p class="text-body-1 oh-cta-panel__message mb-0">{{ t('home.cta.message') }}</p>
      </div>
      <OHButton
        color="white"
        variant="flat"
        size="x-large"
        class="oh-cta-panel__button"
        append-icon="mdi-arrow-right"
        :to="ROUTES.ACTIONS"
        :aria-label="t('home.hero.primaryCtaAriaLabel')"
      >
        {{ t('home.cta.button') }}
      </OHButton>
    </section>
  </DefaultLayout>
</template>

<style scoped>
/* ---------- Hero ---------- */

.oh-hero {
  position: relative;
  isolation: isolate;
  padding-block: 0 var(--oh-space-2xl);
}

@media (min-width: 960px) {
  .oh-hero { padding-block: 0 var(--oh-space-3xl); }
}

.oh-hero__aurora {
  position: absolute;
  inset: -120px -20vw auto -20vw;
  height: 760px;
  background: var(--oh-gradient-wash);
  filter: blur(20px);
  z-index: -2;
  pointer-events: none;
}

.oh-hero__dots {
  position: absolute;
  inset: -60px -10vw 0 -10vw;
  z-index: -1;
  pointer-events: none;
}

.oh-hero__grid {
  display: grid;
  grid-template-columns: 1fr;
  gap: var(--oh-space-2xl);
  align-items: center;
}

@media (min-width: 960px) {
  .oh-hero__grid {
    grid-template-columns: 1.1fr 0.9fr;
    gap: var(--oh-space-xl);
  }
}

.oh-hero__lead { font-size: 1.125rem !important; line-height: 1.65; }

.oh-hero__secondary {
  background: rgb(var(--v-theme-surface));
  border-color: rgb(var(--v-theme-border)) !important;
}

.oh-hero__trust {
  list-style: none;
  padding: 0;
  margin-bottom: 0;
  display: flex;
  flex-wrap: wrap;
  gap: 10px 22px;
}
.oh-hero__trust li {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  font-size: 0.9rem;
  font-weight: 500;
  color: rgb(var(--v-theme-textSecondary));
}

/* ---------- Hero preview ---------- */

.oh-hero__visual {
  position: relative;
  min-height: 380px;
}

.oh-preview {
  position: absolute;
  border-radius: var(--oh-radius-xl);
  box-shadow: var(--oh-shadow-lg);
  animation: oh-float 7s ease-in-out infinite;
}

.oh-preview--main {
  inset: 24px 0 auto 6%;
  padding: 22px;
  display: flex;
  flex-direction: column;
  gap: 18px;
}

.oh-preview__row { display: flex; align-items: center; gap: 14px; }
.oh-preview__lines { flex: 1; display: grid; gap: 8px; }
.oh-preview__line {
  height: 9px;
  width: 70%;
  border-radius: 99px;
  background: rgba(var(--v-theme-textPrimary), 0.1);
}
.oh-preview__line--title { height: 12px; width: 90%; background: rgba(var(--v-theme-textPrimary), 0.22); }

.oh-preview__chips { display: flex; flex-wrap: wrap; gap: 8px; }
.oh-preview__chip {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 6px 12px;
  border-radius: 99px;
  font-size: 0.78rem;
  font-weight: 600;
  color: rgb(var(--chip));
  background: rgba(var(--chip), 0.14);
}

.oh-preview__progress {
  height: 8px;
  border-radius: 99px;
  background: rgba(var(--v-theme-textPrimary), 0.08);
  overflow: hidden;
}
.oh-preview__progress span {
  display: block;
  height: 100%;
  width: 68%;
  border-radius: inherit;
  background: var(--oh-gradient-brand);
}

.oh-preview--qr {
  right: -2%;
  bottom: 64px;
  width: 104px;
  height: 104px;
  display: flex;
  align-items: center;
  justify-content: center;
  animation-delay: -2.5s;
}
.oh-preview__ok {
  position: absolute;
  top: -8px;
  right: -8px;
  width: 28px;
  height: 28px;
  border-radius: 50%;
  display: flex;
  align-items: center;
  justify-content: center;
  background: rgb(var(--v-theme-success));
  box-shadow: 0 6px 14px -4px rgba(var(--v-theme-success), 0.7);
}

.oh-preview--people {
  left: 0;
  bottom: 20px;
  padding: 12px 16px;
  display: flex;
  align-items: center;
  animation-delay: -4.5s;
}
.oh-avatar {
  width: 32px;
  height: 32px;
  border-radius: 50%;
  border: 2px solid rgb(var(--v-theme-surface));
  margin-left: -10px;
}
.oh-avatar:first-child { margin-left: 0; }
.oh-avatar--1 { background: linear-gradient(135deg, #818cf8, #4f46e5); }
.oh-avatar--2 { background: linear-gradient(135deg, #fda4af, #f43f5e); }
.oh-avatar--3 { background: linear-gradient(135deg, #fcd34d, #f59e0b); }

@media (max-width: 959px) {
  .oh-hero__visual { min-height: 340px; max-width: 480px; margin-inline: auto; width: 100%; }
}

/* ---------- Section rhythm ---------- */

.oh-home-section { margin-top: var(--oh-space-2xl) !important; }

/* ---------- Categories (bento) ---------- */

.oh-categories {
  display: grid;
  grid-template-columns: 1fr;
  gap: var(--oh-space-md);
  margin-top: var(--oh-space-xl);
  text-align: left;
}

@media (min-width: 600px) {
  .oh-categories { grid-template-columns: repeat(2, 1fr); }
  .oh-category-tile--wide { grid-column: span 2; }
}

@media (min-width: 1100px) {
  .oh-categories { grid-template-columns: repeat(6, 1fr); }
  .oh-category-tile { grid-column: span 2; }
  .oh-category-tile--wide { grid-column: span 3; }
  .oh-category-tile:nth-child(2) { grid-column: span 3; }
}

.oh-category-tile {
  --accent-rgb: var(--accent);
  position: relative;
  overflow: hidden;
  display: flex;
  flex-direction: column;
  justify-content: space-between;
  gap: var(--oh-space-lg);
  min-height: 200px;
  padding: var(--oh-space-lg);
  border-radius: var(--oh-radius-xl);
  text-decoration: none;
  color: rgb(var(--v-theme-textPrimary));
  border: 1px solid rgb(var(--v-theme-border));
  background:
    radial-gradient(120% 90% at 100% 0%, rgba(var(--accent), 0.16), transparent 60%),
    rgb(var(--v-theme-surface));
}

.oh-category-tile__well {
  background: rgb(var(--accent));
  box-shadow: 0 12px 24px -10px rgba(var(--accent), 0.7);
}

.oh-category-tile__watermark {
  position: absolute !important;
  right: -24px;
  bottom: -34px;
  color: rgb(var(--accent)) !important;
  opacity: 0.1;
  transform: rotate(-12deg);
  pointer-events: none;
}

.oh-category-tile__label { font-size: 1.15rem; font-weight: 700; margin: 0 0 4px; letter-spacing: -0.01em; }
.oh-category-tile__description { margin: 0; font-size: 0.9rem; color: rgb(var(--v-theme-textSecondary)); max-width: 34ch; }

.oh-category-tile__arrow {
  position: absolute !important;
  top: var(--oh-space-lg);
  right: var(--oh-space-lg);
  color: rgb(var(--v-theme-textSecondary));
  opacity: 0;
  transform: translate(-6px, 6px);
  transition: opacity var(--oh-transition-base), transform var(--oh-transition-base);
}
.oh-category-tile:hover .oh-category-tile__arrow,
.oh-category-tile:focus-visible .oh-category-tile__arrow {
  opacity: 1;
  transform: none;
}

/* ---------- Journey ---------- */

.oh-journey {
  list-style: none;
  padding: 0;
  margin: var(--oh-space-xl) 0 0;
  display: grid;
  grid-template-columns: 1fr;
  gap: var(--oh-space-md);
  text-align: left;
}

@media (min-width: 800px) {
  .oh-journey { grid-template-columns: repeat(3, 1fr); }
}

.oh-journey__step {
  position: relative;
  padding: var(--oh-space-lg);
  border-radius: var(--oh-radius-xl);
  border: 1px solid rgb(var(--v-theme-border));
  background: rgb(var(--v-theme-surface));
  overflow: hidden;
}

.oh-journey__icon { background: var(--oh-gradient-brand); box-shadow: var(--oh-shadow-glow); }

.oh-journey__number {
  position: absolute;
  top: 14px;
  right: 20px;
  font-size: 3.4rem;
  font-weight: 800;
  letter-spacing: -0.04em;
  line-height: 1;
  color: rgba(var(--v-theme-primary), 0.1);
}

/* ---------- CTA ---------- */

.oh-cta-panel {
  position: relative;
  isolation: isolate;
  overflow: hidden;
  margin-top: var(--oh-space-2xl);
  padding: var(--oh-space-xl) var(--oh-space-lg);
  border-radius: var(--oh-radius-xl);
  background: var(--oh-gradient-operational);
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  gap: var(--oh-space-lg);
  box-shadow: var(--oh-shadow-lg);
}

@media (min-width: 800px) {
  .oh-cta-panel {
    flex-direction: row;
    align-items: center;
    justify-content: space-between;
    padding: var(--oh-space-2xl);
  }
}

.oh-cta-panel__glow {
  position: absolute;
  inset: -40% -10% auto auto;
  width: 55%;
  aspect-ratio: 1;
  border-radius: 50%;
  background: radial-gradient(circle, rgba(244, 63, 94, 0.45), transparent 70%);
  z-index: -1;
}

.oh-cta-panel__dots { position: absolute; inset: 0; z-index: -1; opacity: 0.5; }
.oh-cta-panel__text { max-width: 52ch; }
.oh-cta-panel__message { color: rgba(255, 255, 255, 0.82); }
.oh-cta-panel__button { color: #312e81 !important; flex-shrink: 0; }

@media (prefers-reduced-motion: reduce) {
  .oh-preview { animation: none; }
}
</style>

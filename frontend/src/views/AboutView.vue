<script setup>
import { computed } from 'vue'
import { useI18n } from 'vue-i18n'
import DefaultLayout from '@/layouts/DefaultLayout.vue'
import OHSection from '@/components/common/OHSection.vue'
import OHCard from '@/components/common/OHCard.vue'
import OHButton from '@/components/common/OHButton.vue'
import { ROUTES } from '@/constants/routes'

const { t } = useI18n()

const whyCards = [
  { key: 'people', icon: 'mdi-account-heart-outline', color: 'primary' },
  { key: 'organizations', icon: 'mdi-account-group-outline', color: 'accent' },
  { key: 'safety', icon: 'mdi-shield-check-outline', color: 'secondary' }
]

const howItWorksSteps = [
  { key: 'register', icon: 'mdi-account-plus-outline' },
  { key: 'discover', icon: 'mdi-compass-outline' },
  { key: 'join', icon: 'mdi-calendar-check-outline' },
  { key: 'attend', icon: 'mdi-map-marker-check-outline' },
  { key: 'checkIn', icon: 'mdi-qrcode-scan' },
  { key: 'help', icon: 'mdi-hand-heart-outline' },
  { key: 'completed', icon: 'mdi-check-decagram-outline' }
]

const volunteerJourneyItems = [
  { key: 'registration', icon: 'mdi-account-plus-outline' },
  { key: 'profile', icon: 'mdi-account-circle-outline' },
  { key: 'discover', icon: 'mdi-compass-outline' },
  { key: 'join', icon: 'mdi-calendar-check-outline' },
  { key: 'qrAttendance', icon: 'mdi-qrcode-scan' },
  { key: 'myActions', icon: 'mdi-format-list-checks' }
]

const organizerChain = [
  { key: 'volunteer', icon: 'mdi-account-outline', color: 'primary', connector: null },
  { key: 'organizer', icon: 'mdi-badge-account-outline', color: 'secondary', connector: 'connectorOne' },
  { key: 'organization', icon: 'mdi-domain', color: 'accent', connector: 'connectorMany' },
  { key: 'actions', icon: 'mdi-clipboard-text-outline', color: 'success', connector: null }
]

const verifiedPoints = [
  { key: 'why', icon: 'mdi-help-circle-outline' },
  { key: 'trust', icon: 'mdi-clipboard-check-outline' },
  { key: 'protect', icon: 'mdi-account-lock-outline' }
]

const qrSteps = [
  { key: 'arrive', icon: 'mdi-walk' },
  { key: 'scan', icon: 'mdi-qrcode-scan' },
  { key: 'confirmed', icon: 'mdi-check-circle-outline' }
]

const faqKeys = ['q1', 'q2', 'q3', 'q4', 'q5', 'q6']

// The last sentence of the headline gets the gradient fill.
const headline = computed(() => {
  const parts = t('pages.about.hero.headline').split(/(?<=\.)\s+/)
  if (parts.length < 2) return { lead: parts[0], accent: '' }
  return { lead: parts.slice(0, -1).join(' '), accent: parts[parts.length - 1] }
})
</script>

<template>
  <DefaultLayout>
    <!-- Hero -->
    <section class="oh-about-hero">
      <span class="oh-about-hero__aurora" aria-hidden="true" />
      <div class="oh-about-hero__inner oh-reveal">
        <span class="oh-eyebrow mb-3">{{ t('pages.about.hero.eyebrow') }}</span>
        <h1 class="oh-about-hero__headline">
          {{ headline.lead }}
          <span v-if="headline.accent" class="oh-gradient-text">{{ headline.accent }}</span>
        </h1>
        <p class="text-body-1 text-textSecondary oh-about-hero__lead">{{ t('pages.about.hero.lead') }}</p>
        <div class="d-flex flex-column flex-sm-row justify-center ga-3 mt-5">
          <OHButton
            color="primary"
            size="x-large"
            append-icon="mdi-arrow-right"
            :to="ROUTES.ACTIONS"
            :aria-label="t('pages.about.hero.primaryCtaAriaLabel')"
          >
            {{ t('pages.about.hero.primaryCta') }}
          </OHButton>
          <OHButton
            variant="outlined"
            size="x-large"
            class="oh-about-hero__secondary"
            :to="ROUTES.REGISTER"
            :aria-label="t('pages.about.hero.secondaryCtaAriaLabel')"
          >
            {{ t('pages.about.hero.secondaryCta') }}
          </OHButton>
        </div>
      </div>
    </section>

    <!-- Why OneHelp -->
    <OHSection
      center
      :eyebrow="t('pages.about.why.eyebrow')"
      :title="t('pages.about.why.title')"
      :subtitle="t('pages.about.why.subtitle')"
      class="oh-about-section"
    >
      <div class="oh-about-cards" role="list">
        <OHCard v-for="card in whyCards" :key="card.key" class="pa-6 oh-card-interactive text-left" role="listitem">
          <div class="oh-icon-well oh-icon-well--lg" :class="`bg-${card.color}`">
            <VIcon :icon="card.icon" size="28" color="white" aria-hidden="true" />
          </div>
          <h3 class="text-h6 font-weight-bold mt-5 mb-2">{{ t(`pages.about.why.cards.${card.key}.title`) }}</h3>
          <p class="text-body-2 text-textSecondary mb-0">{{ t(`pages.about.why.cards.${card.key}.description`) }}</p>
        </OHCard>
      </div>
    </OHSection>

    <!-- How the platform works -->
    <OHSection
      center
      :eyebrow="t('pages.about.howItWorks.eyebrow')"
      :title="t('pages.about.howItWorks.title')"
      :subtitle="t('pages.about.howItWorks.subtitle')"
      class="oh-about-section"
    >
      <ol class="oh-steps">
        <li v-for="(step, index) in howItWorksSteps" :key="step.key" class="oh-steps__item">
          <span class="oh-steps__number" aria-hidden="true">{{ String(index + 1).padStart(2, '0') }}</span>
          <div class="oh-icon-well oh-steps__icon">
            <VIcon :icon="step.icon" size="24" color="white" aria-hidden="true" />
          </div>
          <h3 class="text-subtitle-1 font-weight-bold mt-4 mb-1">{{ t(`pages.about.howItWorks.steps.${step.key}.title`) }}</h3>
          <p class="text-body-2 text-textSecondary mb-0">{{ t(`pages.about.howItWorks.steps.${step.key}.description`) }}</p>
        </li>
      </ol>
    </OHSection>

    <!-- QR check-in: who shows, who scans -->
    <section class="oh-qr-band oh-about-section">
      <span class="oh-qr-band__glow" aria-hidden="true" />
      <div class="oh-qr-band__head">
        <span class="oh-eyebrow oh-qr-band__eyebrow mb-3">{{ t('pages.about.qrCheckIn.eyebrow') }}</span>
        <h2 class="oh-headline text-white mb-2">{{ t('pages.about.qrCheckIn.title') }}</h2>
        <p class="text-body-1 oh-qr-band__sub mb-0">{{ t('pages.about.qrCheckIn.subtitle') }}</p>
      </div>
      <ol class="oh-qr-band__steps" role="list">
        <li v-for="(step, index) in qrSteps" :key="step.key" class="oh-qr-band__step">
          <div class="oh-qr-band__icon">
            <VIcon :icon="step.icon" size="30" color="white" aria-hidden="true" />
            <span class="oh-qr-band__n" aria-hidden="true">{{ index + 1 }}</span>
          </div>
          <h3 class="text-subtitle-1 font-weight-bold text-white mt-4 mb-1">
            {{ t(`pages.about.qrCheckIn.steps.${step.key}.title`) }}
          </h3>
          <p class="text-body-2 oh-qr-band__sub mb-0">{{ t(`pages.about.qrCheckIn.steps.${step.key}.description`) }}</p>
        </li>
      </ol>
    </section>

    <!-- Volunteer journey -->
    <OHSection
      center
      :eyebrow="t('pages.about.volunteerJourney.eyebrow')"
      :title="t('pages.about.volunteerJourney.title')"
      :subtitle="t('pages.about.volunteerJourney.subtitle')"
      class="oh-about-section"
    >
      <div class="oh-about-grid" role="list">
        <div v-for="item in volunteerJourneyItems" :key="item.key" class="oh-about-grid__item" role="listitem">
          <div class="oh-icon-well bg-surfaceVariant">
            <VIcon :icon="item.icon" size="24" color="primary" aria-hidden="true" />
          </div>
          <h3 class="text-subtitle-1 font-weight-bold mt-4 mb-1">{{ t(`pages.about.volunteerJourney.items.${item.key}.title`) }}</h3>
          <p class="text-body-2 text-textSecondary mb-0">{{ t(`pages.about.volunteerJourney.items.${item.key}.description`) }}</p>
        </div>
      </div>
    </OHSection>

    <!-- Organizer journey -->
    <OHSection
      id="organizers"
      center
      :eyebrow="t('pages.about.organizerJourney.eyebrow')"
      :title="t('pages.about.organizerJourney.title')"
      :subtitle="t('pages.about.organizerJourney.subtitle')"
      class="oh-about-section"
    >
      <p class="text-body-1 text-textSecondary oh-measure mx-auto mb-8">{{ t('pages.about.organizerJourney.intro') }}</p>
      <div class="oh-chain" role="list">
        <template v-for="(node, index) in organizerChain" :key="node.key">
          <div class="oh-chain__node" role="listitem">
            <div class="oh-icon-well oh-icon-well--lg mx-auto" :class="`bg-${node.color}`">
              <VIcon :icon="node.icon" size="28" color="white" aria-hidden="true" />
            </div>
            <h3 class="text-subtitle-1 font-weight-bold mt-4 mb-1">{{ t(`pages.about.organizerJourney.chain.${node.key}.title`) }}</h3>
            <p class="text-body-2 text-textSecondary mb-0">{{ t(`pages.about.organizerJourney.chain.${node.key}.description`) }}</p>
          </div>
          <div v-if="index < organizerChain.length - 1" class="oh-chain__connector" aria-hidden="true">
            <VIcon icon="mdi-arrow-right-thin" size="28" color="textSecondary" class="oh-chain__arrow-icon" />
            <span v-if="node.connector" class="oh-chain__connector-label">
              {{ t(`pages.about.organizerJourney.${node.connector}`) }}
            </span>
          </div>
        </template>
      </div>
      <div class="oh-panel oh-about-note mt-8 mx-auto">
        <VIcon icon="mdi-information-outline" size="22" color="primary" aria-hidden="true" />
        <p class="text-body-2 font-weight-medium mb-0 text-left">{{ t('pages.about.organizerJourney.note') }}</p>
      </div>
    </OHSection>

    <!-- Verified organizations -->
    <section class="oh-about-verified oh-about-section">
      <div class="oh-about-verified__badge" aria-hidden="true">
        <VIcon icon="mdi-shield-check" size="72" color="white" />
      </div>
      <div>
        <span class="oh-eyebrow mb-3">{{ t('pages.about.verified.eyebrow') }}</span>
        <h2 class="oh-section-title mb-2">{{ t('pages.about.verified.title') }}</h2>
        <p class="text-body-1 text-textSecondary mb-6 oh-measure">{{ t('pages.about.verified.subtitle') }}</p>
        <ul class="oh-about-point-list" role="list">
          <li v-for="point in verifiedPoints" :key="point.key" class="oh-about-point-list__item">
            <div class="oh-icon-well bg-surface oh-about-point-list__icon">
              <VIcon :icon="point.icon" size="22" color="primary" aria-hidden="true" />
            </div>
            <div>
              <h3 class="text-subtitle-1 font-weight-bold mb-1">{{ t(`pages.about.verified.points.${point.key}.title`) }}</h3>
              <p class="text-body-2 text-textSecondary mb-0">{{ t(`pages.about.verified.points.${point.key}.description`) }}</p>
            </div>
          </li>
        </ul>
      </div>
    </section>

    <!-- FAQ -->
    <OHSection
      center
      :eyebrow="t('pages.about.faq.eyebrow')"
      :title="t('pages.about.faq.title')"
      :subtitle="t('pages.about.faq.subtitle')"
      class="oh-about-section"
    >
      <VExpansionPanels variant="accordion" class="oh-about-faq mx-auto text-left">
        <VExpansionPanel v-for="key in faqKeys" :key="key">
          <VExpansionPanelTitle class="font-weight-bold">{{ t(`pages.about.faq.items.${key}.question`) }}</VExpansionPanelTitle>
          <VExpansionPanelText class="text-body-2 text-textSecondary">{{ t(`pages.about.faq.items.${key}.answer`) }}</VExpansionPanelText>
        </VExpansionPanel>
      </VExpansionPanels>
    </OHSection>

    <!-- Final CTA -->
    <section class="oh-cta-panel oh-about-section">
      <span class="oh-cta-panel__glow" aria-hidden="true" />
      <span class="oh-cta-panel__dots oh-grid-bg" aria-hidden="true" />
      <div class="oh-cta-panel__text">
        <h2 class="oh-headline text-white mb-3">{{ t('pages.about.finalCta.title') }}</h2>
        <p class="text-body-1 oh-cta-panel__message mb-0">{{ t('pages.about.finalCta.message') }}</p>
      </div>
      <div class="d-flex flex-column flex-sm-row ga-3 flex-shrink-0">
        <OHButton
          color="white"
          variant="flat"
          size="x-large"
          class="oh-cta-panel__button"
          :to="ROUTES.ACTIONS"
          :aria-label="t('pages.about.finalCta.primaryCtaAriaLabel')"
        >
          {{ t('pages.about.finalCta.primaryCta') }}
        </OHButton>
        <OHButton
          variant="outlined"
          size="x-large"
          class="oh-cta-panel__secondary"
          :to="ROUTES.REGISTER"
          :aria-label="t('pages.about.finalCta.secondaryCtaAriaLabel')"
        >
          {{ t('pages.about.finalCta.secondaryCta') }}
        </OHButton>
      </div>
    </section>
  </DefaultLayout>
</template>

<style scoped>
.oh-about-section { margin-top: var(--oh-space-xl) !important; }

/* ---------- Hero ---------- */
.oh-about-hero { position: relative; isolation: isolate; text-align: center; padding-block: var(--oh-space-lg) 0; }
.oh-about-hero__aurora {
  position: absolute;
  inset: -120px -20vw auto -20vw;
  height: 620px;
  background: var(--oh-gradient-wash);
  filter: blur(20px);
  z-index: -1;
  pointer-events: none;
}
.oh-about-hero__inner { max-width: 860px; margin-inline: auto; display: flex; flex-direction: column; align-items: center; }
.oh-about-hero__headline {
  font-size: clamp(2rem, 1.4rem + 2.6vw, 3.25rem);
  line-height: 1.08;
  letter-spacing: -0.035em;
  font-weight: 800;
  color: rgb(var(--v-theme-textPrimary));
}
.oh-about-hero__lead { max-width: 62ch; margin-top: var(--oh-space-md); font-size: 1rem !important; line-height: 1.6; }
.oh-about-hero__secondary { background: rgb(var(--v-theme-surface)); border-color: rgb(var(--v-theme-border)) !important; }

/* ---------- Cards / grids ---------- */
.oh-about-cards { display: grid; grid-template-columns: 1fr; gap: var(--oh-space-md); margin-top: var(--oh-space-md); }
@media (min-width: 800px) { .oh-about-cards { grid-template-columns: repeat(3, 1fr); } }

.oh-about-grid { display: grid; grid-template-columns: 1fr; gap: var(--oh-space-md); margin-top: var(--oh-space-md); text-align: left; }
@media (min-width: 640px) { .oh-about-grid { grid-template-columns: repeat(2, 1fr); } }
@media (min-width: 1000px) { .oh-about-grid { grid-template-columns: repeat(3, 1fr); } }
.oh-about-grid__item {
  padding: var(--oh-space-md) var(--oh-space-lg);
  border-radius: var(--oh-radius-xl);
  border: 1px solid rgb(var(--v-theme-border));
  background: rgb(var(--v-theme-surface));
}

/* ---------- Numbered steps ---------- */
.oh-steps { list-style: none; padding: 0; margin: var(--oh-space-md) 0 0; display: grid; grid-template-columns: 1fr; gap: var(--oh-space-md); text-align: left; }
@media (min-width: 640px) { .oh-steps { grid-template-columns: repeat(2, 1fr); } }
@media (min-width: 1000px) { .oh-steps { grid-template-columns: repeat(4, 1fr); } }
.oh-steps__item {
  position: relative;
  overflow: hidden;
  padding: var(--oh-space-lg);
  border-radius: var(--oh-radius-xl);
  border: 1px solid rgb(var(--v-theme-border));
  background: rgb(var(--v-theme-surface));
}
.oh-steps__icon { background: var(--oh-gradient-brand); box-shadow: var(--oh-shadow-glow); width: 48px; height: 48px; }
.oh-steps__number {
  position: absolute;
  top: 12px;
  right: 18px;
  font-size: 2.6rem;
  font-weight: 800;
  letter-spacing: -0.04em;
  line-height: 1;
  color: rgba(var(--v-theme-primary), 0.1);
}

/* ---------- QR band ---------- */
.oh-qr-band {
  position: relative;
  isolation: isolate;
  overflow: hidden;
  padding: var(--oh-space-lg);
  border-radius: var(--oh-radius-xl);
  background: var(--oh-gradient-operational);
  box-shadow: var(--oh-shadow-lg);
}
@media (min-width: 960px) { .oh-qr-band { padding: var(--oh-space-xl); } }
.oh-qr-band__glow {
  position: absolute;
  inset: -40% -10% auto auto;
  width: 55%;
  aspect-ratio: 1;
  border-radius: 50%;
  background: radial-gradient(circle, rgba(var(--v-theme-accent), 0.45), transparent 70%);
  z-index: -1;
}
.oh-qr-band__head { max-width: 60ch; margin-bottom: var(--oh-space-md); }
.oh-qr-band__eyebrow { color: #fff; background: rgba(255, 255, 255, 0.14); border-color: rgba(255, 255, 255, 0.25); }
.oh-qr-band__sub { color: rgba(255, 255, 255, 0.82); }
.oh-qr-band__steps { list-style: none; margin: 0; padding: 0; display: grid; grid-template-columns: 1fr; gap: var(--oh-space-md); }
@media (min-width: 800px) { .oh-qr-band__steps { grid-template-columns: repeat(3, 1fr); } }
.oh-qr-band__step {
  padding: var(--oh-space-lg);
  border-radius: var(--oh-radius-lg);
  background: rgba(255, 255, 255, 0.09);
  border: 1px solid rgba(255, 255, 255, 0.16);
  -webkit-backdrop-filter: blur(8px);
  backdrop-filter: blur(8px);
}
.oh-qr-band__icon {
  position: relative;
  width: 56px;
  height: 56px;
  border-radius: var(--oh-radius-squircle);
  display: grid;
  place-items: center;
  background: rgba(255, 255, 255, 0.16);
}
.oh-qr-band__n {
  position: absolute;
  top: -8px;
  right: -8px;
  width: 22px;
  height: 22px;
  border-radius: 50%;
  display: grid;
  place-items: center;
  font-size: 0.75rem;
  font-weight: 800;
  color: rgb(var(--v-theme-deep2));
  background: #fff;
}

/* ---------- Organizer chain ---------- */
.oh-chain { display: flex; flex-direction: column; align-items: center; gap: var(--oh-space-md); text-align: center; }
.oh-chain__node {
  width: 100%;
  max-width: 280px;
  padding: var(--oh-space-lg);
  border-radius: var(--oh-radius-xl);
  border: 1px solid rgb(var(--v-theme-border));
  background: rgb(var(--v-theme-surface));
}
.oh-chain__connector { display: flex; flex-direction: column; align-items: center; color: rgb(var(--v-theme-textSecondary)); }
.oh-chain__arrow-icon { transform: rotate(90deg); }
.oh-chain__connector-label { font-size: 0.72rem; font-weight: 700; letter-spacing: 0.04em; text-transform: uppercase; }
@media (min-width: 1000px) {
  .oh-chain { flex-direction: row; align-items: stretch; justify-content: center; }
  .oh-chain__node { flex: 1 1 0; max-width: none; }
  .oh-chain__connector { justify-content: center; flex: 0 0 auto; }
  .oh-chain__arrow-icon { transform: none; }
}
.oh-about-note {
  display: flex;
  align-items: flex-start;
  gap: var(--oh-space-md);
  max-width: 720px;
  padding: var(--oh-space-md) var(--oh-space-lg);
}

/* ---------- Verified ---------- */
.oh-about-verified {
  display: grid;
  grid-template-columns: 1fr;
  gap: var(--oh-space-xl);
  align-items: center;
  padding: var(--oh-space-lg);
  border-radius: var(--oh-radius-xl);
  background: var(--oh-gradient-brand-soft);
  border: 1px solid rgb(var(--v-theme-border));
}
@media (min-width: 960px) {
  .oh-about-verified { grid-template-columns: 0.25fr 0.75fr; padding: var(--oh-space-xl); }
}
.oh-about-verified__badge {
  width: 110px;
  height: 110px;
  margin-inline: auto;
  border-radius: 36%;
  display: grid;
  place-items: center;
  background: var(--oh-gradient-brand);
  box-shadow: var(--oh-shadow-glow), var(--oh-shadow-md);
  transform: rotate(-6deg);
}
.oh-about-point-list { list-style: none; margin: 0; padding: 0; display: grid; gap: var(--oh-space-md); }
.oh-about-point-list__item { display: flex; gap: var(--oh-space-md); align-items: flex-start; }
.oh-about-point-list__icon { border: 1px solid rgb(var(--v-theme-border)); }

/* ---------- FAQ ---------- */
.oh-about-faq { max-width: 820px; margin-top: var(--oh-space-lg); }
.oh-about-faq :deep(.v-expansion-panel) { border: 1px solid rgb(var(--v-theme-border)); background: rgb(var(--v-theme-surface)); }

/* ---------- Final CTA ---------- */
.oh-cta-panel {
  position: relative;
  isolation: isolate;
  overflow: hidden;
  padding: var(--oh-space-lg);
  border-radius: var(--oh-radius-xl);
  background: var(--oh-gradient-operational);
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  gap: var(--oh-space-lg);
  box-shadow: var(--oh-shadow-lg);
}
@media (min-width: 900px) {
  .oh-cta-panel { flex-direction: row; align-items: center; justify-content: space-between; padding: var(--oh-space-xl); }
}
.oh-cta-panel__glow {
  position: absolute;
  inset: -40% -10% auto auto;
  width: 55%;
  aspect-ratio: 1;
  border-radius: 50%;
  background: radial-gradient(circle, rgba(var(--v-theme-accent), 0.5), transparent 70%);
  z-index: -1;
}
.oh-cta-panel__dots { position: absolute; inset: 0; z-index: -1; opacity: 0.5; }
.oh-cta-panel__text { max-width: 52ch; }
.oh-cta-panel__message { color: rgba(255, 255, 255, 0.82); }
.oh-cta-panel__button { color: rgb(var(--v-theme-deep2)) !important; }
.oh-cta-panel__secondary { color: #fff !important; border-color: rgba(255, 255, 255, 0.5) !important; }
</style>

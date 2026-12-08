/**
 * A small burst of hearts rising from the bottom of the screen — the "thank you"
 * moment after joining an action. Pure DOM + CSS, removed automatically, and
 * skipped entirely for visitors who prefer reduced motion.
 */
const COLORS = ['#db5233', '#ffb62e', '#2c8f63', '#d64673', '#2f7fb3']

export function celebrate(count = 18) {
  if (typeof document === 'undefined') return
  if (window.matchMedia?.('(prefers-reduced-motion: reduce)').matches) return

  const layer = document.createElement('div')
  layer.setAttribute('aria-hidden', 'true')
  layer.style.cssText = 'position:fixed;inset:0;pointer-events:none;overflow:hidden;z-index:3000'

  for (let i = 0; i < count; i += 1) {
    const heart = document.createElement('span')
    heart.textContent = '\u2665'
    const size = 16 + Math.random() * 22
    const left = 20 + Math.random() * 60
    const drift = (Math.random() - 0.5) * 160
    const delay = Math.random() * 350
    const duration = 1500 + Math.random() * 900
    heart.style.cssText =
      `position:absolute;left:${left}%;bottom:-40px;font-size:${size}px;line-height:1;` +
      `color:${COLORS[i % COLORS.length]};opacity:0;`
    heart.animate(
      [
        { transform: 'translate(0,0) scale(0.6)', opacity: 0 },
        { transform: `translate(${drift / 2}px,-35vh) scale(1)`, opacity: 1, offset: 0.35 },
        { transform: `translate(${drift}px,-85vh) scale(1.15)`, opacity: 0 }
      ],
      { duration, delay, easing: 'cubic-bezier(.2,.7,.3,1)', fill: 'forwards' }
    )
    layer.appendChild(heart)
  }

  document.body.appendChild(layer)
  setTimeout(() => layer.remove(), 3200)
}

/**
 * Cloudflare Pages Function: same-origin proxy from `/api/*` to the backend.
 *
 * The browser only ever talks to the Pages domain, so the refresh-token cookie
 * (SameSite=Strict) stays first-party and works in Safari/Firefox too — no
 * cross-site cookies, no CORS preflight. The backend URL is an environment
 * variable (BACKEND_URL, e.g. https://onehelp-backend.onrender.com).
 */
export async function onRequest({ request, env }) {
  if (!env.BACKEND_URL) {
    return new Response('BACKEND_URL is not configured', { status: 500 })
  }

  const incoming = new URL(request.url)
  const target = new URL(incoming.pathname + incoming.search, env.BACKEND_URL)

  const headers = new Headers(request.headers)
  headers.delete('host')
  headers.set('X-Forwarded-Host', incoming.host)
  headers.set('X-Forwarded-Proto', 'https')

  const hasBody = request.method !== 'GET' && request.method !== 'HEAD'
  const response = await fetch(target, {
    method: request.method,
    headers,
    body: hasBody ? request.body : undefined,
    redirect: 'manual'
  })

  // Pass status, headers (including Set-Cookie) and body straight through.
  return new Response(response.body, response)
}

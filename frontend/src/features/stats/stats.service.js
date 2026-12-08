import { httpClient } from '@/services/http'

/** Anonymous community totals for the home page — GET /public/stats. */
export async function getPublicStats() {
  const { data } = await httpClient.get('/public/stats')
  return data
}

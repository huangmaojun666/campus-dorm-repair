import axios from 'axios'
import type { components } from './openapi'

export { api } from './http'

export async function checkHealth(): Promise<boolean> {
  const response = await axios.get<components['schemas']['Health']>('/actuator/health', { timeout: 5000 })
  return response.data.status === 'UP'
}

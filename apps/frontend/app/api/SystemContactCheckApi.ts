import axios from 'axios'
import { env } from '../util/env'

export interface IContactFinding {
  systemCode: string
  systemName: string
  role: string
  personId: string
  name: string
  email: string
  status: 'ACTIVE' | 'DISABLED' | 'PENDING_MISSING' | 'MISSING' | 'UNVERIFIABLE' | 'NOT_CHECKED'
  lastAttempt: string | null
  lastSuccess: string | null
  lookupFailed: boolean
}
export interface IContactOverview {
  enabled: boolean
  run: {
    lastAttempt: string | null
    lastCompleted: string | null
    lastSuccess: string | null
    failed: boolean
    running: boolean
  }
  totalBindings: number
  findings: IContactFinding[]
}
export interface IContactCheckResponse {
  overview: IContactOverview
  queued: boolean
}
export const getSystemContactChecks = async (code: string): Promise<IContactOverview> =>
  (
    await axios.get<IContactOverview>(
      `${env.pollyBaseUrl}/system-information/${encodeURIComponent(code)}/contact-checks`
    )
  ).data
export const getContactChecks = async (): Promise<IContactCheckResponse> =>
  (await axios.get<IContactCheckResponse>(`${env.pollyBaseUrl}/admin/system-contact-checks`)).data
export const runContactChecks = async (): Promise<IContactCheckResponse> =>
  (await axios.post<IContactCheckResponse>(`${env.pollyBaseUrl}/admin/system-contact-checks/run`))
    .data

export const contactStatusText = (finding: IContactFinding): string => {
  const labels: Record<IContactFinding['status'], string> = {
    ACTIVE: 'Kontoen var aktiv ved siste vellykkede kontroll',
    DISABLED: 'Kontoen er deaktivert',
    PENDING_MISSING: 'Kontoen ble ikke funnet – avventer ny kontroll',
    MISSING: 'Kontoen finnes ikke lenger i Entra ID',
    UNVERIFIABLE: 'Kan ikke kontrolleres automatisk – kontroller personkoblingen',
    NOT_CHECKED: 'Ikke kontrollert ennå',
  }
  return finding.lookupFailed
    ? `Oppslaget feilet. Siste kjente status: ${labels[finding.status]}`
    : labels[finding.status]
}
export const contactDateText = (value: string | null): string =>
  value ? new Date(value).toLocaleString('nb-NO') : 'Ikke kontrollert ennå'
export const checksAreStale = (overview: IContactOverview): boolean =>
  !!overview.run.lastSuccess &&
  Date.now() - new Date(overview.run.lastSuccess).getTime() > 48 * 60 * 60 * 1000

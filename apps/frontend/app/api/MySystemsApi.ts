import axios from 'axios'
import { env } from '../util/env'

export const mySystemRoles = {
  ALL: 'Alle mine roller',
  OWNER: 'Systemeier',
  ADMINISTRATOR: 'Systemadministrator',
  SUPERUSER: 'Superbruker',
  IT_RESOURCE: 'Ressursperson på IT',
} as const
export type TMySystemRole = keyof typeof mySystemRoles
export interface IMySystemRef {
  code: string
  name: string
}
export interface IMyProcessRef {
  id: string
  number: number
  name: string
}
export interface IMySystemsOverview {
  systems: (IMySystemRef & { roles: Exclude<TMySystemRole, 'ALL'>[] })[]
  processes: (IMyProcessRef & { status: string; systems: IMySystemRef[] })[]
  parties: {
    id: string
    name: string
    supplierFor: IMySystemRef[]
    dataProcessorFor: IMyProcessRef[]
  }[]
}
export const getMySystems = async (role: TMySystemRole): Promise<IMySystemsOverview> =>
  (await axios.get<IMySystemsOverview>(`${env.pollyBaseUrl}/my-systems`, { params: { role } })).data

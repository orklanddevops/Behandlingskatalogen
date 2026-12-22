import axios from 'axios'
import { env } from '../util/env'
import type { IContactOverview } from './SystemContactCheckApi'

export interface ISystemResponsibilityStatus {
  enabled: boolean
  run: IContactOverview['run']
  withoutOwner: string[]
  withoutAdministrator: string[]
  ownerNeedsFollowUp: string[]
}

export const getSystemResponsibilityStatus = async (): Promise<ISystemResponsibilityStatus> =>
  (
    await axios.get<ISystemResponsibilityStatus>(
      `${env.pollyBaseUrl}/system-information/responsibility-status`
    )
  ).data

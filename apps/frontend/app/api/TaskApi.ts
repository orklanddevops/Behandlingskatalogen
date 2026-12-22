import axios from 'axios'
import { env } from '../util/env'
import type { IMySystemRef, TMySystemRole } from './MySystemsApi'
import type { ISystemContact } from './SystemInformationApi'

export interface ITask {
  key: string
  type: string
  title: string
  target: string
  href: string
  dueDate: string | null
  priority: string
  responsible: boolean
  overdue: boolean
  systems: IMySystemRef[]
}
export interface ITaskOverview {
  tasks: ITask[]
  privacyAddress: string
}
export interface INotificationPreference {
  subscribed: boolean
  available: boolean
  email: string
  message: string
}
export interface ITaskConfiguration {
  privacyOfficer: ISystemContact | null
  privacyAddress: string
  revisionIntervalMonths: number
  reminderDays: number
  senderAddress: string
  senderName: string
  replyTo: string
}
export interface ITaskSettings {
  data: ITaskConfiguration
  version: number
  credentialsConfigured: boolean
  available: boolean
  enabled: boolean
  failed: boolean
  verified: boolean
  testId: string | null
  canConfirm: boolean
  testSentAt: string | null
  confirmedAt: string | null
}
export const getMyTasks = async (role: TMySystemRole): Promise<ITaskOverview> =>
  (await axios.get<ITaskOverview>(`${env.pollyBaseUrl}/my-tasks`, { params: { role } })).data
export const getNotificationPreference = async (): Promise<INotificationPreference> =>
  (await axios.get<INotificationPreference>(`${env.pollyBaseUrl}/my-notifications`)).data
export const setNotificationPreference = async (
  subscribed: boolean
): Promise<INotificationPreference> =>
  (await axios.put<INotificationPreference>(`${env.pollyBaseUrl}/my-notifications`, { subscribed }))
    .data
export const getTaskSettings = async (): Promise<ITaskSettings> =>
  (await axios.get<ITaskSettings>(`${env.pollyBaseUrl}/admin/task-settings`)).data
export const saveTaskSettings = async (
  data: ITaskConfiguration,
  version: number
): Promise<ITaskSettings> =>
  (
    await axios.post<ITaskSettings>(`${env.pollyBaseUrl}/admin/task-settings`, {
      version,
      privacyOfficerId: data.privacyOfficer?.id ?? null,
      privacyAddress: data.privacyAddress,
      revisionIntervalMonths: data.revisionIntervalMonths,
      reminderDays: data.reminderDays,
      senderAddress: data.senderAddress,
      senderName: data.senderName,
      replyTo: data.replyTo,
    })
  ).data
export const testTaskMail = async (): Promise<ITaskSettings> =>
  (await axios.post<ITaskSettings>(`${env.pollyBaseUrl}/admin/task-settings/mail/test`)).data
export const confirmTaskMail = async (testId: string): Promise<ITaskSettings> =>
  (
    await axios.post<ITaskSettings>(`${env.pollyBaseUrl}/admin/task-settings/mail/confirm`, {
      testId,
    })
  ).data
export const enableTaskMail = async (enabled: boolean): Promise<ITaskSettings> =>
  (
    await axios.post<ITaskSettings>(`${env.pollyBaseUrl}/admin/task-settings/mail/enabled`, {
      enabled,
    })
  ).data
export const getUnassignedTasks = async (): Promise<ITask[]> =>
  (await axios.get<ITask[]>(`${env.pollyBaseUrl}/admin/task-settings/unassigned`)).data
export const getPrivacyContact = async (): Promise<{ address: string }> =>
  (await axios.get<{ address: string }>(`${env.pollyBaseUrl}/privacy-contact`)).data

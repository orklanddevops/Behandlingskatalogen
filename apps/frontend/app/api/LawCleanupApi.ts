'use client'

import axios from 'axios'
import { env } from '../util/env'

export interface IUnusedLawsPreview {
  total: number
  candidates: { code: string; shortName: string }[]
  token: string
}

export const previewUnusedLaws = async () =>
  (await axios.get<IUnusedLawsPreview>(`${env.pollyBaseUrl}/admin/law-cleanup/preview`)).data

export const deleteUnusedLaws = async (token: string) =>
  (await axios.post<{ deleted: number }>(`${env.pollyBaseUrl}/admin/law-cleanup/delete`, { token }))
    .data

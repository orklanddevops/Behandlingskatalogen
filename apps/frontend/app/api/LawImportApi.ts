'use client'
import axios from 'axios'
import { ICode } from '@/constants/codelistConstant'
import { env } from '@/util/env'

export interface ILawDocument {
  id: string
  kind: 'LAW' | 'REGULATION'
  title: string
  shortTitle: string
  url: string
  ministry: string
  legalArea: string
  dateInForce: string
  lastChanged: string
  lastCorrected: string
  available: boolean
}
export interface ILawPreview {
  document: ILawDocument
  existing: ICode[]
}
export interface ILawSearch {
  hits: ILawPreview[]
  total: number
  page: number
  pages: number
}
export interface ILawStatus {
  synchronization: {
    startedAt: string | null
    lastSuccess: string | null
    running: boolean
    lastError: string | null
    laws: number
    regulations: number
    missing: number
  }
  enabled: boolean
  queued: boolean
}
export interface ILawImported {
  created: boolean
  entry: ICode
}
const base = () => `${env.pollyBaseUrl}/admin/law-import`
export const getLawImportStatus = async () => (await axios.get<ILawStatus>(`${base()}/status`)).data
export const refreshLawSearch = async () => (await axios.post<ILawStatus>(`${base()}/sync`)).data
export const searchLaws = async (query: string, kind: string, page = 0) =>
  (await axios.get<ILawSearch>(`${base()}/search`, { params: { query, kind, page } })).data
export const previewLaw = async (id: string) =>
  (await axios.get<ILawPreview>(`${base()}/documents/${encodeURIComponent(id)}`)).data
export const importLaw = async (id: string) =>
  (await axios.post<ILawImported>(`${base()}/documents/${encodeURIComponent(id)}`)).data

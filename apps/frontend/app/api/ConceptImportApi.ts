import axios from 'axios'
import { env } from '@/util/env'
import { IConcept, IConceptData } from './ConceptApi'

export interface IRemoteConcept {
  id: string
  uri: string
  url: string
  publisher: string
  modified: string
  sourceStatus: string
  language: string
  data: IConceptData
  relations: { type: string; uri: string }[]
  problems: string[]
  existingConceptId: string | null
}
export interface IRemoteConceptSearch {
  hits: { id: string; name: string; definition: string; publisher: string; url: string }[]
  page: number
  pages: number
  total: number
}
const base = `${env.pollyBaseUrl}/admin/concept-import`
export const searchRemoteConcepts = async (
  query: string,
  page = 0
): Promise<IRemoteConceptSearch> =>
  (await axios.get<IRemoteConceptSearch>(`${base}/search`, { params: { query, page } })).data
export const previewRemoteConcept = async (id: string): Promise<IRemoteConcept> =>
  (await axios.get<IRemoteConcept>(`${base}/${encodeURIComponent(id)}`)).data
export const importRemoteConcept = async (id: string): Promise<IConcept> =>
  (await axios.post<IConcept>(`${base}/${encodeURIComponent(id)}`)).data

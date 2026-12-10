import axios from 'axios'
import { IPageResponse } from '@/constants'
import { env } from '@/util/env'

export const conceptStatuses = {
  DRAFT: 'Utkast',
  IN_REVIEW: 'Til godkjenning',
  APPROVED: 'Godkjent',
  DEPRECATED: 'Utgått',
} as const

export const conceptRelationTypes = {
  RELATED: 'Relatert begrep',
  BROADER: 'Overordnet begrep',
  NARROWER: 'Underordnet begrep',
} as const

export type TConceptStatus = keyof typeof conceptStatuses
export type TConceptRelationType = keyof typeof conceptRelationTypes

export interface IConceptData {
  name: string
  definition: string
  explanation: string
  examples: string
  sources: string
  relations: { targetId: string; type: TConceptRelationType }[]
  lastRevised: string | null
  domain: string
  owner: string
  status: TConceptStatus
}

export interface IConcept {
  id: string
  version: number | null
  data: IConceptData
  updatedAt: string | null
  updatedBy: string | null
  origin?: {
    sourceId: string
    sourceUri: string
    sourceUrl: string
    publisher: string
    sourceModified: string
    sourceStatus: string
    language: string
    importedAt: string
    relations: { type: string; uri: string }[]
  } | null
}

export const emptyConcept = (): IConcept => ({
  id: '',
  version: null,
  updatedAt: null,
  updatedBy: null,
  data: {
    name: '',
    definition: '',
    explanation: '',
    examples: '',
    sources: '',
    relations: [],
    lastRevised: null,
    domain: '',
    owner: '',
    status: 'DRAFT',
  },
})

export const searchConcepts = async (
  query = '',
  status: TConceptStatus | '' = '',
  page = 0,
  domain = ''
): Promise<IPageResponse<IConcept>> =>
  (
    await axios.get<IPageResponse<IConcept>>(`${env.pollyBaseUrl}/concepts`, {
      params: { query, status: status || undefined, page, size: 20, domain },
    })
  ).data

export const getConcept = async (id: string): Promise<IConcept> =>
  (await axios.get<IConcept>(`${env.pollyBaseUrl}/concepts/${encodeURIComponent(id)}`)).data

export const saveConcept = async (concept: IConcept): Promise<IConcept> => {
  const request = { version: concept.version, data: concept.data }
  return (
    concept.id
      ? await axios.put<IConcept>(
          `${env.pollyBaseUrl}/concepts/${encodeURIComponent(concept.id)}`,
          request
        )
      : await axios.post<IConcept>(`${env.pollyBaseUrl}/concepts`, request)
  ).data
}

export const getConceptSuggestions = async (
  query: string,
  field: 'NAME' | 'DOMAIN',
  status: TConceptStatus | '' = '',
  domain = ''
): Promise<string[]> =>
  (
    await axios.get<string[]>(`${env.pollyBaseUrl}/concepts/suggestions`, {
      params: { query, field, status: status || undefined, domain },
    })
  ).data

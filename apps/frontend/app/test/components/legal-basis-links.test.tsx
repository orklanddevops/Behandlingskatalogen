/** @jest-environment jsdom */
import { act } from 'react'
import { createRoot } from 'react-dom/client'
import { LegalBasisView } from '../../components/common/LegalBasis'
import { EListName } from '../../constants/codelistConstant'
import { ICodelistProps } from '../../provider/kodeverkProvider'

jest.mock('../../util/env', () => ({ env: {} }))

test.each([
  [
    'LOV_2025_06_20_107',
    'Mineralloven',
    'Regulerer mineralressurser.',
    'https://lovdata.no/lov/2025-06-20-107',
  ],
  [
    'FORSKRIFT_2020_01_01_1',
    'Eksempelforskriften',
    'En beskrivelse av forskriften.',
    'https://lovdata.no/forskrift/2020-01-01-1',
  ],
  ['LEGACY', 'Eldre lovkode', '2021-06-18-97', 'https://lovdata.no/lov/2021-06-18-97'],
])('law name, paragraph and chapter link to Lovdata for %s', async (code, name, details, url) => {
  ;(globalThis as any).IS_REACT_ACT_ENVIRONMENT = true
  const container = document.createElement('div')
  const root = createRoot(container)
  const utils = {
    valid: () => true,
    getShortname: (list: EListName) => (list === EListName.NATIONAL_LAW ? name : 'Art. 6(1)c'),
    getDescription: () => details,
  } as unknown as ICodelistProps
  try {
    await act(async () =>
      root.render(
        <LegalBasisView
          legalBasisForm={{
            gdpr: 'ART61C',
            nationalLaw: code,
            description: '§ 1-1 om mineralressurser og kapittel 2',
          }}
          codelistUtils={utils}
        />
      )
    )
    const rows = Array.from(container.firstElementChild!.children)
    expect(rows).toHaveLength(2)
    expect(rows[0].textContent).toBe('Art. 6(1)c')
    expect(rows[1].textContent?.replace(/\s+/g, ' ').trim()).toBe(
      name + ': § 1-1 om mineralressurser og Kapittel 2'
    )
    expect(rows[0].querySelector('a')).toBeNull()
    expect(rows[1].querySelectorAll('a')).toHaveLength(3)
    const links = Array.from(container.querySelectorAll('a'))
    expect(links.map((link) => link.getAttribute('href'))).toEqual([
      url,
      url + '/§1-1',
      url + '/KAPITTEL_2',
    ])
    expect(links[0].textContent).toBe(name)
    links.forEach((link) => {
      expect(link.getAttribute('target')).toBe('_blank')
      expect(link.getAttribute('rel')?.split(' ')).toEqual(
        expect.arrayContaining(['noopener', 'noreferrer'])
      )
    })
  } finally {
    await act(async () => root.unmount())
  }
})

test('law without a known Lovdata address remains readable as plain text', async () => {
  ;(globalThis as any).IS_REACT_ACT_ENVIRONMENT = true
  const container = document.createElement('div')
  const root = createRoot(container)
  const utils = {
    valid: () => true,
    getShortname: (list: EListName) =>
      list === EListName.NATIONAL_LAW ? 'Ukjent lov' : 'Art. 6(1)c',
    getDescription: () => 'En lokal forklaring uten Lovdata-adresse.',
  } as unknown as ICodelistProps
  try {
    await act(async () =>
      root.render(
        <LegalBasisView
          legalBasisForm={{ gdpr: 'ART61C', nationalLaw: 'UNKNOWN', description: '§ 2' }}
          codelistUtils={utils}
        />
      )
    )
    expect(container.textContent).toContain('Ukjent lov')
    expect(container.textContent).toContain('§ 2')
    expect(container.querySelector('a')).toBeNull()
  } finally {
    await act(async () => root.unmount())
  }
})

test.each([
  ['ART61C', '', undefined, ['Art. 6(1)c']],
  ['ART61C', 'UNKNOWN', undefined, ['Art. 6(1)c', 'Ukjent lov']],
  ['', '', 'Egen forklaring', ['Egen forklaring']],
])(
  'missing fields do not leave empty rows (%s, %s, %s)',
  async (gdpr, nationalLaw, description, expected) => {
    ;(globalThis as any).IS_REACT_ACT_ENVIRONMENT = true
    const container = document.createElement('div')
    const root = createRoot(container)
    const utils = {
      valid: () => false,
      getShortname: (list: EListName) =>
        list === EListName.NATIONAL_LAW ? 'Ukjent lov' : 'Art. 6(1)c',
      getDescription: () => '',
    } as unknown as ICodelistProps
    try {
      await act(async () =>
        root.render(
          <LegalBasisView
            legalBasisForm={{ gdpr, nationalLaw, description }}
            codelistUtils={utils}
          />
        )
      )
      expect(
        Array.from(container.firstElementChild!.children).map((row) => row.textContent)
      ).toEqual(expected)
    } finally {
      await act(async () => root.unmount())
    }
  }
)

test('multiple laws retain their own paragraph links under one GDPR heading', async () => {
  ;(globalThis as any).IS_REACT_ACT_ENVIRONMENT = true
  const container = document.createElement('div')
  const root = createRoot(container)
  const utils = {
    getShortname: (list: EListName, code: string) =>
      list === EListName.GDPR_ARTICLE ? 'Art. 6(1)c' : code,
    getDescription: () => '',
  } as unknown as ICodelistProps
  try {
    await act(async () =>
      root.render(
        <LegalBasisView
          legalBasisForm={{
            gdpr: 'ART61C',
            supplementaryLaws: [
              { nationalLaw: 'LOV_2021_06_18_97', description: '§ 2-1 Første hjemmel' },
              { nationalLaw: 'FORSKRIFT_2020_01_01_1', description: '§ 3 Andre hjemmel' },
            ],
          }}
          codelistUtils={utils}
        />
      )
    )
    const rows = Array.from(container.firstElementChild!.children)
    expect(rows).toHaveLength(3)
    expect(rows.map((row) => row.textContent?.replace(/\s+/g, ' ').trim())).toEqual([
      'Art. 6(1)c',
      'LOV_2021_06_18_97: § 2-1 Første hjemmel',
      'FORSKRIFT_2020_01_01_1: § 3 Andre hjemmel',
    ])
    expect(rows[1].querySelectorAll('a')).toHaveLength(2)
    expect(rows[2].querySelectorAll('a')).toHaveLength(2)
    expect(container.textContent?.match(/Art\. 6\(1\)c/g)).toHaveLength(1)
    expect(
      Array.from(container.querySelectorAll('a')).map((link) => link.getAttribute('href'))
    ).toEqual([
      'https://lovdata.no/lov/2021-06-18-97',
      'https://lovdata.no/lov/2021-06-18-97/§2-1',
      'https://lovdata.no/forskrift/2020-01-01-1',
      'https://lovdata.no/forskrift/2020-01-01-1/§3',
    ])
  } finally {
    await act(async () => root.unmount())
  }
})

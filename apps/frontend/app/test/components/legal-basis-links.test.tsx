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
            description: '§ 1-1 og kapittel 2',
          }}
          codelistUtils={utils}
        />
      )
    )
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

/** @jest-environment jsdom */
import { act } from 'react'
import { Root, createRoot } from 'react-dom/client'
import CardLegalBasis from '../../components/Process/Accordion/CardLegalBasis'
import { ILegalBasis, ILegalBasisFormValues } from '../../constants'
import {
  EListName,
  ESensitivityLevel,
  NATIONAL_LAW_GDPR_ARTICLES,
} from '../../constants/codelistConstant'
import { ICodelistProps } from '../../provider/kodeverkProvider'
import { legalBasisToFormValue } from '../../util/legalBasis'

jest.mock('../../util/env', () => ({ env: {} }))
jest.mock('shortid', () => ({ generate: () => 'test-key' }))
let container: HTMLDivElement
let root: Root
const submit = jest.fn()
const utils = {
  getShortname: (list: EListName, code: string) =>
    list === EListName.NATIONAL_LAW ? 'Lov ' + code : code,
  getDescription: () => '',
  valid: () => true,
  requiresNationalLaw: (code: string) => NATIONAL_LAW_GDPR_ARTICLES.includes(code),
  requiresDescription: (code: string) => ['ART61C', 'ART61E', 'ART61F'].includes(code),
  isArt6: (code: string) => code.startsWith('ART6'),
  isArt9: (code: string) => code.startsWith('ART9'),
  getParsedOptions: (list: EListName) =>
    (list === EListName.GDPR_ARTICLE
      ? ['ART61C', 'ART61E', 'ART61F', 'ART92G']
      : ['LOV_2021_06_18_97', 'FORSKRIFT_2020_01_01_1']
    ).map((code) => ({ id: code, label: code })),
} as unknown as ICodelistProps
beforeEach(() => {
  ;(globalThis as any).IS_REACT_ACT_ENVIRONMENT = true
  container = document.createElement('div')
  document.body.appendChild(container)
  root = createRoot(container)
  submit.mockReset()
})
afterEach(async () => {
  await act(async () => root.unmount())
  container.remove()
})
async function render(initValue: ILegalBasisFormValues, art9 = false) {
  await act(async () =>
    root.render(
      <CardLegalBasis
        initValue={initValue}
        codelistUtils={utils}
        hideCard={() => {}}
        submit={submit}
        titleSubmitButton='Lagre grunnlag'
        sensitivityLevel={art9 ? ESensitivityLevel.ART9 : ESensitivityLevel.ART6}
      />
    )
  )
}
function button(text: string) {
  return Array.from(container.querySelectorAll('button')).find((b) => b.textContent === text)!
}
async function click(text: string) {
  await act(async () => button(text).click())
}
async function icon(label: string) {
  await act(async () =>
    container.querySelector<HTMLButtonElement>(`button[aria-label="${label}"]`)!.click()
  )
}
async function input(label: string, value: string) {
  const fieldLabel = Array.from(container.querySelectorAll('label')).find(
    (l) => l.textContent === label
  )!
  expect(fieldLabel).toBeDefined()
  const field = container.querySelector<HTMLInputElement | HTMLSelectElement>(
    `[id="${fieldLabel.htmlFor}"]`
  )!
  await act(async () => {
    Object.getOwnPropertyDescriptor(
      field.tagName === 'SELECT' ? HTMLSelectElement.prototype : HTMLInputElement.prototype,
      'value'
    )!.set!.call(field, value)
    field.dispatchEvent(
      new Event(field.tagName === 'SELECT' ? 'change' : 'input', { bubbles: true })
    )
  })
}
async function addLaw(code: string, description: string) {
  await click('Legg til lov eller forskrift')
  expect(button('Lagre grunnlag').disabled).toBe(true)
  await input('Lov eller forskrift', code)
  await input('Paragraf og forklaring', description)
  await click('Legg til hjemmel')
}
test('legacy law is preserved while adding, editing and removing separate supplementary laws', async () => {
  await render({
    gdpr: 'ART61C',
    nationalLaw: 'LOV_2021_06_18_97',
    description: '§ 2-1 Eksisterende forklaring',
  })
  expect(container.querySelector('select')!.value).toBe('ART61C')
  expect(container.textContent).toContain('Eksisterende forklaring')
  await addLaw('FORSKRIFT_2020_01_01_1', '§ 3 Ny forskrift')
  await click('Lagre grunnlag')
  expect(submit).toHaveBeenLastCalledWith(
    expect.objectContaining({
      gdpr: 'ART61C',
      supplementaryLaws: [
        { nationalLaw: 'LOV_2021_06_18_97', description: '§ 2-1 Eksisterende forklaring' },
        { nationalLaw: 'FORSKRIFT_2020_01_01_1', description: '§ 3 Ny forskrift' },
      ],
    })
  )
  expect(submit.mock.calls[0][0].nationalLaw).toBeUndefined()
  await icon('Rediger hjemmel 1')
  await input('Paragraf og forklaring', '§ 4 Oppdatert forklaring')
  await click('Oppdater hjemmel')
  await icon('Fjern hjemmel 2')
  await click('Lagre grunnlag')
  expect(submit).toHaveBeenLastCalledWith(
    expect.objectContaining({
      supplementaryLaws: [
        { nationalLaw: 'LOV_2021_06_18_97', description: '§ 4 Oppdatert forklaring' },
      ],
    })
  )
  await icon('Fjern hjemmel 1')
  await click('Lagre grunnlag')
  expect(submit).toHaveBeenCalledTimes(2)
  expect(container.textContent).toContain('Artikkelen krever minst én lov eller forskrift')
})
test('article 9 accepts several laws and regulations under one GDPR selection', async () => {
  await render({ gdpr: 'ART92G', supplementaryLaws: [] }, true)
  await addLaw('LOV_2021_06_18_97', '§ 1 Loven')
  await addLaw('FORSKRIFT_2020_01_01_1', '§ 2 Forskriften')
  await click('Lagre grunnlag')
  expect(submit.mock.calls[0][0].supplementaryLaws).toHaveLength(2)
  expect(submit.mock.calls[0][0].gdpr).toBe('ART92G')
})
test('incomplete draft cannot be added and cancellation preserves the saved law', async () => {
  await render({
    gdpr: 'ART61E',
    supplementaryLaws: [{ nationalLaw: 'LOV_2021_06_18_97', description: '§ 1 Original' }],
  })
  await click('Legg til lov eller forskrift')
  await click('Legg til hjemmel')
  expect(container.textContent).toContain('Angi paragraf og forklaring')
  expect(button('Lagre grunnlag').disabled).toBe(true)
  await click('Avbryt hjemmel')
  await icon('Rediger hjemmel 1')
  await input('Paragraf og forklaring', 'Ulagret tekst')
  await click('Avbryt hjemmel')
  await click('Lagre grunnlag')
  expect(submit.mock.calls[0][0].supplementaryLaws).toEqual([
    { nationalLaw: 'LOV_2021_06_18_97', description: '§ 1 Original' },
  ])
})

test('deleting one law from a saved API response with null group description keeps the remaining law', async () => {
  const code = (list: EListName, value: string) => ({
    list,
    code: value,
    shortName: value,
    description: '',
  })
  const saved: ILegalBasis = {
    gdpr: code(EListName.GDPR_ARTICLE, 'ART61C'),
    description: null,
    supplementaryLaws: [
      {
        nationalLaw: code(EListName.NATIONAL_LAW, 'LOV_2021_06_18_97'),
        description: '§ 2-1 Behold denne',
      },
      {
        nationalLaw: code(EListName.NATIONAL_LAW, 'FORSKRIFT_2020_01_01_1'),
        description: '§ 3 Fjern denne',
      },
    ],
  }
  await render(legalBasisToFormValue(saved))
  await icon('Fjern hjemmel 2')
  await click('Lagre grunnlag')
  expect(submit).toHaveBeenCalledTimes(1)
  expect(submit).toHaveBeenCalledWith(
    expect.objectContaining({
      gdpr: 'ART61C',
      supplementaryLaws: [{ nationalLaw: 'LOV_2021_06_18_97', description: '§ 2-1 Behold denne' }],
    })
  )
  expect(container.textContent).not.toContain('description cannot be null')
})

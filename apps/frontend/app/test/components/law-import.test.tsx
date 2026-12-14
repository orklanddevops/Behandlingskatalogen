/** @jest-environment jsdom */
import { ReactNode, act } from 'react'
import { Root, createRoot } from 'react-dom/client'
import {
  ILawDocument,
  ILawStatus,
  getLawImportStatus,
  importLaw,
  previewLaw,
  refreshLawSearch,
  searchLaws,
} from '../../api/LawImportApi'
import LawImportPage from '../../components/admin/CodeList/LawImportPage'
import { EListName, IAllCodelists } from '../../constants/codelistConstant'
import { CodelistContext, ICodelistProps } from '../../provider/kodeverkProvider'
import { IUserContext, UserContext } from '../../provider/userProvider'

jest.mock('../../api/LawImportApi')
jest.mock('../../components/common/RouteLink', () => ({
  __esModule: true,
  default: ({ href, children }: { href: string; children: ReactNode }) => (
    <a href={href}>{children}</a>
  ),
}))
const document: ILawDocument = {
  id: 'LOV-2018-06-22-83',
  kind: 'LAW',
  title: 'Lov om kommuner og fylkeskommuner',
  shortTitle: 'Kommuneloven',
  url: 'https://lovdata.no/lov/2018-06-22-83',
  ministry: 'Departementet',
  legalArea: 'Forvaltningsrett',
  dateInForce: '',
  lastChanged: '',
  lastCorrected: '',
  available: true,
}
const status: ILawStatus = {
  synchronization: {
    startedAt: null,
    lastSuccess: '2026-12-14T04:00:00Z',
    running: false,
    lastError: null,
    laws: 754,
    regulations: 5203,
    missing: 0,
  },
  enabled: true,
  queued: false,
}
const entry = {
  list: EListName.NATIONAL_LAW,
  code: 'LOV_2018_06_22_83',
  shortName: 'Kommuneloven',
  description: 'Lokal beskrivelse',
}
let container: HTMLDivElement
let root: Root
const fetchData = jest.fn()
beforeEach(() => {
  ;(globalThis as any).IS_REACT_ACT_ENVIRONMENT = true
  container = window.document.createElement('div')
  window.document.body.appendChild(container)
  root = createRoot(container)
  fetchData.mockResolvedValue(undefined)
  jest.mocked(getLawImportStatus).mockResolvedValue(status)
  jest
    .mocked(searchLaws)
    .mockResolvedValue({ hits: [{ document, existing: [] }], page: 0, pages: 1, total: 1 })
  jest.mocked(previewLaw).mockResolvedValue({ document, existing: [] })
  jest.mocked(importLaw).mockResolvedValue({ created: true, entry })
  jest.mocked(refreshLawSearch).mockResolvedValue({ ...status, queued: true })
})
afterEach(async () => {
  await act(async () => root.unmount())
  container.remove()
  jest.resetAllMocks()
})
async function render(admin = true) {
  await act(async () =>
    root.render(
      <UserContext.Provider value={{ isLoaded: () => true, isAdmin: () => admin } as IUserContext}>
        <CodelistContext.Provider
          value={{
            utils: { fetchData } as unknown as ICodelistProps,
            lists: {} as IAllCodelists,
            setLists: jest.fn(),
          }}
        >
          <LawImportPage />
        </CodelistContext.Provider>
      </UserContext.Provider>
    )
  )
}
async function click(text: string) {
  const button = Array.from(container.querySelectorAll('button')).find(
    (item) => item.textContent === text
  )!
  expect(button).toBeDefined()
  await act(async () => button.dispatchEvent(new MouseEvent('click', { bubbles: true })))
}
async function search(text = 'kommune') {
  const input = container.querySelector('input')!
  await act(async () => {
    Object.getOwnPropertyDescriptor(HTMLInputElement.prototype, 'value')!.set!.call(input, text)
    input.dispatchEvent(new Event('input', { bubbles: true }))
  })
  await act(async () =>
    container
      .querySelector('form')!
      .dispatchEvent(new Event('submit', { bubbles: true, cancelable: true }))
  )
}

test('ordinary users cannot see or call Lovdata import', async () => {
  await render(false)
  expect(container.textContent).toContain('bare tilgjengelig for administratorer')
  expect(container.querySelector('form')).toBeNull()
  expect(getLawImportStatus).not.toHaveBeenCalled()
  expect(searchLaws).not.toHaveBeenCalled()
  expect(importLaw).not.toHaveBeenCalled()
})
test('administrator searches, previews and explicitly imports one server-side ID', async () => {
  await render()
  expect(searchLaws).not.toHaveBeenCalled()
  await search()
  expect(searchLaws).toHaveBeenCalledWith('kommune', 'ALL', 0)
  expect(importLaw).not.toHaveBeenCalled()
  await click('Forhåndsvis')
  expect(previewLaw).toHaveBeenCalledWith(document.id)
  expect(container.querySelector('a[href="https://lovdata.no/lov/2018-06-22-83"]')).not.toBeNull()
  await click('Legg til i kommunens lovregister')
  expect(importLaw).toHaveBeenCalledWith(document.id)
  expect(fetchData).toHaveBeenCalledWith(true)
  expect(container.textContent).toContain('Oppføringen er lagt til')
})
test('existing descriptions and aliases are shown and cannot be imported again', async () => {
  jest.mocked(previewLaw).mockResolvedValue({ document, existing: [{ ...entry, code: 'LEGACY' }] })
  await render()
  await search()
  await click('Forhåndsvis')
  expect(container.textContent).toContain('Lokal beskrivelse')
  expect(container.textContent).toContain('LEGACY')
  const button = Array.from(container.querySelectorAll('button')).find(
    (item) => item.textContent === 'Legg til i kommunens lovregister'
  )!
  expect(button.disabled).toBe(true)
  expect(importLaw).not.toHaveBeenCalled()
})
test('a concurrent import reports existing content instead of duplicating it', async () => {
  jest.mocked(importLaw).mockResolvedValue({ created: false, entry: { ...entry, code: 'OLD' } })
  await render()
  await search()
  await click('Forhåndsvis')
  await click('Legg til i kommunens lovregister')
  expect(container.textContent).toContain('Eksisterende innhold er beholdt')
  expect(container.textContent).toContain('OLD')
})
test('filter and pagination retain the submitted query and document type', async () => {
  jest
    .mocked(searchLaws)
    .mockResolvedValue({ hits: [{ document, existing: [] }], page: 0, pages: 2, total: 21 })
  await render()
  await act(async () => {
    const select = container.querySelector('select')!
    select.value = 'REGULATION'
    select.dispatchEvent(new Event('change', { bubbles: true }))
  })
  await search('forskrift')
  expect(searchLaws).toHaveBeenLastCalledWith('forskrift', 'REGULATION', 0)
  await click('Neste')
  expect(searchLaws).toHaveBeenLastCalledWith('forskrift', 'REGULATION', 1)
})
test('shows failed synchronization while preserving search and allows manual retry', async () => {
  jest.mocked(getLawImportStatus).mockResolvedValue({
    ...status,
    synchronization: {
      ...status.synchronization,
      lastError: 'Oppdateringen feilet. Siste fungerende søkegrunnlag er beholdt.',
    },
  })
  await render()
  expect(container.textContent).toContain('Siste fungerende søkegrunnlag er beholdt')
  await search()
  expect(container.textContent).toContain('Kommuneloven')
  jest.mocked(getLawImportStatus).mockResolvedValue({ ...status, queued: true })
  await click('Oppdater søkegrunnlag nå')
  expect(refreshLawSearch).toHaveBeenCalledTimes(1)
  expect(container.textContent).toContain('Oppdatering fra Lovdata pågår')
})
test('failed previews can be retried and a failed cache refresh does not undo successful import', async () => {
  jest.mocked(previewLaw).mockRejectedValueOnce(new Error('failure'))
  fetchData.mockRejectedValueOnce(new Error('cache'))
  await render()
  await search()
  await click('Forhåndsvis')
  expect(container.textContent).toContain('Kunne ikke fullføre')
  await click('Forhåndsvis')
  await click('Legg til i kommunens lovregister')
  expect(container.textContent).toContain('Importen er lagret')
  expect(container.textContent).toContain('Oppføringen er lagt til')
})
test('outdated previews cannot be imported after a later search', async () => {
  let resolve: (value: { document: ILawDocument; existing: (typeof entry)[] }) => void = () => {}
  jest.mocked(previewLaw).mockImplementationOnce(
    () =>
      new Promise((done) => {
        resolve = done
      })
  )
  await render()
  await search()
  await click('Forhåndsvis')
  await search('nytt')
  await act(async () => resolve({ document, existing: [] }))
  expect(container.querySelector('[aria-label="Forhåndsvisning av regelverk"]')).toBeNull()
})

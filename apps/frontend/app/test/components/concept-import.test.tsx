/** @jest-environment jsdom */
import { ReactNode, act } from 'react'
import { Root, createRoot } from 'react-dom/client'
import {
  IRemoteConcept,
  importRemoteConcept,
  previewRemoteConcept,
  searchRemoteConcepts,
} from '../../api/ConceptImportApi'
import ConceptImportPage from '../../components/admin/CodeList/ConceptImportPage'
import { IUserContext, UserContext } from '../../provider/userProvider'

jest.mock('../../api/ConceptImportApi')
jest.mock('../../components/common/RouteLink', () => ({
  __esModule: true,
  default: ({ href, children }: { href: string; children: ReactNode }) => (
    <a href={href}>{children}</a>
  ),
}))

const remote: IRemoteConcept = {
  id: '349d37e1-7d0b-315e-bf4f-8cc5fe0d4946',
  uri: 'https://example.org/concepts/employee',
  url: 'https://data.norge.no/concepts/349d37e1-7d0b-315e-bf4f-8cc5fe0d4946',
  publisher: 'Eksempelkommune',
  modified: '2026-01-01',
  sourceStatus: 'APPROVED',
  language: 'nb',
  data: {
    name: 'Ansatt',
    definition: 'En person som arbeider i virksomheten.',
    explanation: 'Forklaring',
    examples: 'Eksempel',
    sources: 'Kilde',
    relations: [],
    lastRevised: null,
    domain: 'HR',
    owner: '',
    status: 'DRAFT',
  },
  relations: [],
  problems: [],
  existingConceptId: null,
}
let container: HTMLDivElement
let root: Root
beforeEach(() => {
  ;(globalThis as any).IS_REACT_ACT_ENVIRONMENT = true
  container = document.createElement('div')
  document.body.appendChild(container)
  root = createRoot(container)
  jest.mocked(searchRemoteConcepts).mockResolvedValue({
    hits: [
      {
        id: remote.id,
        name: 'Ansatt',
        definition: remote.data.definition,
        publisher: remote.publisher,
        url: remote.url,
      },
    ],
    page: 0,
    pages: 1,
    total: 1,
  })
  jest.mocked(previewRemoteConcept).mockResolvedValue(remote)
  jest.mocked(importRemoteConcept).mockResolvedValue({
    id: 'local-id',
    version: 0,
    data: remote.data,
    updatedAt: null,
    updatedBy: null,
  })
})
afterEach(async () => {
  await act(async () => root.unmount())
  container.remove()
  jest.resetAllMocks()
})
async function render(admin = true) {
  const user = { isLoaded: () => true, isAdmin: () => admin } as IUserContext
  await act(async () =>
    root.render(
      <UserContext.Provider value={user}>
        <ConceptImportPage />
      </UserContext.Provider>
    )
  )
}
async function click(text: string) {
  const button = Array.from(container.querySelectorAll('button')).find(
    (item) => item.textContent === text
  )!
  expect(button).toBeDefined()
  await act(async () => {
    button.dispatchEvent(new MouseEvent('click', { bubbles: true }))
  })
}
async function search() {
  const input = container.querySelector('input')!
  await act(async () => {
    Object.getOwnPropertyDescriptor(HTMLInputElement.prototype, 'value')!.set!.call(input, 'ansatt')
    input.dispatchEvent(new Event('input', { bubbles: true }))
  })
  await act(async () => {
    container
      .querySelector('form')!
      .dispatchEvent(new Event('submit', { bubbles: true, cancelable: true }))
  })
}

test('ordinary users cannot see or call the import function', async () => {
  await render(false)
  expect(container.textContent).toContain('bare tilgjengelig for administratorer')
  expect(container.querySelector('input')).toBeNull()
  expect(searchRemoteConcepts).not.toHaveBeenCalled()
  expect(previewRemoteConcept).not.toHaveBeenCalled()
  expect(importRemoteConcept).not.toHaveBeenCalled()
})

test('admin searches, previews metadata, and explicitly imports an ID as a draft', async () => {
  await render()
  expect(searchRemoteConcepts).not.toHaveBeenCalled()
  await search()
  expect(searchRemoteConcepts).toHaveBeenCalledWith('ansatt', 0)
  expect(importRemoteConcept).not.toHaveBeenCalled()
  await click('Forhåndsvis')
  expect(previewRemoteConcept).toHaveBeenCalledWith(remote.id)
  expect(container.textContent).toContain('Opprinnelig utgiver')
  expect(container.textContent).toContain('Forklaring')
  expect(container.textContent).toContain('Eksempelkommune')
  await click('Importer som utkast')
  expect(importRemoteConcept).toHaveBeenCalledWith(remote.id)
  expect(container.textContent).toContain('Importert som utkast')
  expect(container.querySelector('a[href="/begreper/local-id"]')).not.toBeNull()
})

test('already imported concepts link to existing records and cannot be reimported', async () => {
  jest
    .mocked(previewRemoteConcept)
    .mockResolvedValue({ ...remote, existingConceptId: 'existing-id' })
  await render()
  await search()
  await click('Forhåndsvis')
  const button = Array.from(container.querySelectorAll('button')).find(
    (item) => item.textContent === 'Importer som utkast'
  )!
  expect(button.disabled).toBe(true)
  expect(container.querySelector('a[href="/begreper/existing-id"]')).not.toBeNull()
  expect(importRemoteConcept).not.toHaveBeenCalled()
})

test('rate limiting is explained without pretending the search returned no hits', async () => {
  jest
    .mocked(searchRemoteConcepts)
    .mockRejectedValueOnce({ isAxiosError: true, response: { status: 429 } })
  await render()
  await search()
  expect(container.textContent).toContain('Vent et minutt')
  expect(container.textContent).not.toContain('Ingen begreper funnet')
})

test('failed previews can be retried for the same result', async () => {
  jest.mocked(previewRemoteConcept).mockRejectedValueOnce(new Error('Temporary failure'))
  await render()
  await search()
  await click('Forhåndsvis')
  expect(container.textContent).toContain('Kunne ikke fullføre')
  await click('Forhåndsvis')
  expect(previewRemoteConcept).toHaveBeenCalledTimes(2)
  expect(container.textContent).toContain('Opprinnelig utgiver')
})

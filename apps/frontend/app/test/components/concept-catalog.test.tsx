/** @jest-environment jsdom */
import { useRouter } from 'next/navigation'
import { ReactNode, act } from 'react'
import { Root, createRoot } from 'react-dom/client'
import { IConcept, getConcept, saveConcept, searchConcepts } from '../../api/ConceptApi'
import ConceptDetail from '../../components/Concept/ConceptDetail'
import ConceptList from '../../components/Concept/ConceptList'
import { IUserContext, UserContext } from '../../provider/userProvider'

jest.mock('../../api/ConceptApi', () => ({
  ...jest.requireActual('../../api/ConceptApi'),
  getConcept: jest.fn(),
  saveConcept: jest.fn(),
  searchConcepts: jest.fn(),
}))
jest.mock('next/navigation', () => ({ useRouter: jest.fn() }))
jest.mock('../../components/common/RouteLink', () => ({
  __esModule: true,
  default: ({ href, children }: { href: string; children: ReactNode }) => (
    <a href={href}>{children}</a>
  ),
}))

const concept: IConcept = {
  id: 'a832d7c6-83b6-4442-882f-28d440b66a57',
  version: 3,
  updatedAt: null,
  updatedBy: null,
  data: {
    name: 'Tjenestemottaker',
    definition: 'Person som mottar en tjeneste.',
    explanation: 'Utfyllende forklaring.',
    examples: 'Et eksempel.',
    sources: 'Kildehenvisning',
    relations: [],
    lastRevised: '2026-01-01',
    domain: 'Helse',
    owner: 'Fagansvarlig',
    status: 'APPROVED',
  },
}
let container: HTMLDivElement
let root: Root
beforeEach(() => {
  ;(globalThis as any).IS_REACT_ACT_ENVIRONMENT = true
  container = document.createElement('div')
  document.body.appendChild(container)
  root = createRoot(container)
  jest.mocked(getConcept).mockResolvedValue(concept)
  jest.mocked(saveConcept).mockResolvedValue({ ...concept, version: 4 })
  jest
    .mocked(searchConcepts)
    .mockResolvedValue({ content: [concept], pages: 1, totalElements: 1 } as any)
  jest.mocked(useRouter).mockReturnValue({ push: jest.fn(), replace: jest.fn() } as any)
})
afterEach(async () => {
  await act(async () => root.unmount())
  container.remove()
  jest.resetAllMocks()
})
async function render(view: ReactNode, writer = true, loggedIn = true) {
  const user = {
    isLoaded: () => true,
    isLoggedIn: () => loggedIn,
    canWrite: () => writer,
  } as IUserContext
  await act(async () =>
    root.render(<UserContext.Provider value={user}>{view}</UserContext.Provider>)
  )
}
async function click(label: string) {
  const button = Array.from(container.querySelectorAll('button')).find(
    (item) => item.textContent === label
  )!
  expect(button).toBeDefined()
  await act(async () => button.dispatchEvent(new MouseEvent('click', { bubbles: true })))
}

test('reader sees every metadata field and cannot edit', async () => {
  await render(<ConceptDetail id={concept.id} />, false)
  for (const value of [
    'Tjenestemottaker',
    'Person som mottar en tjeneste.',
    'Utfyllende forklaring.',
    'Et eksempel.',
    'Kildehenvisning',
    'Fagansvarlig',
    'Helse',
    'Godkjent',
    '1. januar 2026',
  ]) {
    expect(container.textContent).toContain(value)
  }
  expect(container.textContent).not.toContain('Rediger begrep')
})

test('writer saves metadata with the original version and keeps the form on a conflict', async () => {
  await render(<ConceptDetail id={concept.id} />)
  await click('Rediger begrep')
  jest.mocked(saveConcept).mockRejectedValueOnce({ isAxiosError: true, response: { status: 409 } })
  const form = container.querySelector('form')!
  await act(async () =>
    form.dispatchEvent(new Event('submit', { bubbles: true, cancelable: true }))
  )
  expect(saveConcept).toHaveBeenCalledWith(
    expect.objectContaining({ version: 3, data: concept.data })
  )
  expect(container.textContent).toContain('En annen bruker har endret begrepet')
  expect(container.querySelector('textarea')?.value).toBe(concept.data.definition)
  await act(async () =>
    form.dispatchEvent(new Event('submit', { bubbles: true, cancelable: true }))
  )
  expect(container.textContent).toContain('Begrepet er lagret.')
  expect(container.querySelector('form')).toBeNull()
})

test('search has a real empty state and only writers can create', async () => {
  jest
    .mocked(searchConcepts)
    .mockResolvedValueOnce({ content: [], pages: 0, totalElements: 0 } as any)
  await render(<ConceptList />, false)
  expect(container.textContent).toContain('Ingen begreper funnet.')
  expect(container.textContent).not.toContain('Opprett begrep')
})

test('anonymous users do not request internal catalog data', async () => {
  await render(<ConceptList />, false, false)
  expect(container.textContent).toContain('Logg inn')
  expect(searchConcepts).not.toHaveBeenCalled()
})

test('new concepts start as drafts and expose all agreed statuses', async () => {
  await render(<ConceptDetail id='ny' />)
  const status = container.querySelector('select')!
  expect(status.value).toBe('DRAFT')
  expect(Array.from(status.options).map((option) => option.text)).toEqual([
    'Utkast',
    'Til godkjenning',
    'Godkjent',
    'Utgått',
  ])
  expect(container.textContent).toContain('Bare godkjente begreper kan velges')
})

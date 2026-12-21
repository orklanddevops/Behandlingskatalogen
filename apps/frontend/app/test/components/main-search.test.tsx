/** @jest-environment jsdom */
import { act } from 'react'
import { Root, createRoot } from 'react-dom/client'
import { searchDpProcess } from '../../api/DpProcessApi'
import {
  searchDocuments,
  searchInformationType,
  searchProcess,
  searchTeam,
} from '../../api/GetAllApi'
import { searchProcessors } from '../../api/ProcessorApi'
import MainSearch from '../../components/search/MainSearch'
import { CodelistContext, ICodelistProps } from '../../provider/kodeverkProvider'
import { IUserContext, UserContext } from '../../provider/userProvider'

jest.mock('../../api/ProcessorApi', () => ({ searchProcessors: jest.fn() }))
jest.mock('../../api/GetAllApi', () => ({
  searchDocuments: jest.fn(),
  searchInformationType: jest.fn(),
  searchProcess: jest.fn(),
  searchTeam: jest.fn(),
}))
jest.mock('../../api/DpProcessApi', () => ({ searchDpProcess: jest.fn() }))
jest.mock('../../api/NomApi', () => ({
  getAvdelingSearchItem: jest.fn().mockResolvedValue([]),
  getSeksjonSearchItem: jest.fn().mockResolvedValue([]),
}))
jest.mock('../../util/env', () => ({ env: {} }))
const mockNavigate = jest.fn()
jest.mock('../../util/router', () => ({ useNavigate: () => mockNavigate }))

let root: Root
let container: HTMLDivElement
beforeEach(() => {
  ;(globalThis as any).IS_REACT_ACT_ENVIRONMENT = true
  jest.clearAllMocks()
  container = document.createElement('div')
  document.body.appendChild(container)
  root = createRoot(container)
  for (const api of [
    searchDocuments,
    searchInformationType,
    searchProcess,
    searchTeam,
    searchDpProcess,
  ])
    jest.mocked(api).mockResolvedValue({ content: [] } as any)
  jest.mocked(searchProcessors).mockResolvedValue({
    content: [{ id: 'supplier-id', name: 'Eksempel Leverandør AS' }],
  } as any)
})
afterEach(async () => {
  await act(async () => root.unmount())
  container.remove()
})
async function render(loggedIn = true) {
  await act(async () =>
    root.render(
      <UserContext.Provider
        value={{ isLoaded: () => true, isLoggedIn: () => loggedIn } as IUserContext}
      >
        <CodelistContext.Provider
          value={{
            utils: { getCodes: () => [] } as unknown as ICodelistProps,
            lists: { codelist: {} },
            setLists: jest.fn(),
          }}
        >
          <MainSearch />
        </CodelistContext.Provider>
      </UserContext.Provider>
    )
  )
}
async function search(value: string) {
  const input = container.querySelector<HTMLInputElement>('#main-search-input')!
  await act(async () => {
    input.focus()
    Object.getOwnPropertyDescriptor(HTMLInputElement.prototype, 'value')!.set!.call(input, value)
    input.dispatchEvent(new Event('input', { bubbles: true }))
  })
}
async function filter(value: string) {
  if (!container.querySelector(`input[type="radio"][value="${value}"]`)) {
    await act(async () =>
      container.querySelector<HTMLButtonElement>('button[aria-label="Filter"]')!.click()
    )
  }
  const radio = container.querySelector<HTMLInputElement>(`input[type="radio"][value="${value}"]`)!
  expect(radio).not.toBeNull()
  await act(async () => radio.click())
}

test('global all search includes supplier results and opens the processor page', async () => {
  await render()
  await search('Eksempel')
  expect(searchProcessors).toHaveBeenCalledWith('Eksempel')
  const option = Array.from(container.querySelectorAll<HTMLElement>('[role="option"]')).find(
    (item) => item.textContent?.includes('Eksempel Leverandør AS')
  )!
  expect(option).toBeDefined()
  expect(option.textContent).toContain('Databehandler/leverandør')
  await act(async () => option.click())
  expect(mockNavigate).toHaveBeenCalledWith('/processor/supplier-id')
})
test('supplier filter searches only suppliers and keeps external parties separate', async () => {
  await render()
  await filter('processor')
  expect(container.textContent).toContain('Databehandlere og leverandører')
  await search('Eksempel')
  expect(searchProcessors).toHaveBeenCalledWith('Eksempel')
  expect(searchDocuments).not.toHaveBeenCalled()
  expect(searchProcess).not.toHaveBeenCalled()
  expect(searchInformationType).not.toHaveBeenCalled()
  expect(searchDpProcess).not.toHaveBeenCalled()
  await filter('thirdParty')
  jest.mocked(searchProcessors).mockClear()
  await search('Annen')
  expect(searchProcessors).not.toHaveBeenCalled()
})
test('short searches and signed-out users do not query the supplier API', async () => {
  await render()
  await search('Ek')
  expect(searchProcessors).not.toHaveBeenCalled()
  await render(false)
  await search('Eksempel')
  expect(searchProcessors).not.toHaveBeenCalled()
  expect(container.textContent).toContain('Logg inn')
})
test('a failed supplier request shows a search error', async () => {
  jest.mocked(searchProcessors).mockRejectedValueOnce(new Error('network'))
  await render()
  await filter('processor')
  await search('Eksempel')
  expect(container.textContent).toContain('Søket kunne ikke fullføres')
  expect(mockNavigate).not.toHaveBeenCalled()
})

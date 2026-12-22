/** @jest-environment jsdom */
import { act } from 'react'
import { Root, createRoot } from 'react-dom/client'
import { IMySystemsOverview, getMySystems } from '../../api/MySystemsApi'
import { getMyTasks, getNotificationPreference } from '../../api/TaskApi'
import SideBar from '../../components/SideBar/SideBar'
import MySystemsPage from '../../components/mainPages/MySystemsPage'
import { IUserContext, UserContext } from '../../provider/userProvider'

jest.mock('../../api/MySystemsApi', () => ({
  ...jest.requireActual('../../api/MySystemsApi'),
  getMySystems: jest.fn(),
}))
jest.mock('../../api/TaskApi')
jest.mock('../../util/router', () => ({
  useNavigate: () => jest.fn(),
  useLocation: () => ({ pathname: '/mine-systemer' }),
}))
jest.mock('next/image', () => ({ __esModule: true, default: 'img' }))

const system = { code: 'SYSTEM-1', name: 'EksempelApp', roles: ['OWNER', 'ADMINISTRATOR'] as const }
const process = {
  id: 'process-1',
  number: 103,
  name: 'Eksempelbehandling',
  status: 'NEEDS_REVISION',
  systems: [{ code: system.code, name: system.name }],
}
const overview = (): IMySystemsOverview => ({
  systems: [{ ...system, roles: [...system.roles] }],
  processes: [process],
  parties: [
    {
      id: 'party-1',
      name: 'Eksempelleverandør',
      supplierFor: [{ code: system.code, name: system.name }],
      dataProcessorFor: [process],
    },
  ],
})
let container: HTMLDivElement
let root: Root
beforeEach(() => {
  ;(globalThis as any).IS_REACT_ACT_ENVIRONMENT = true
  container = document.createElement('div')
  document.body.appendChild(container)
  root = createRoot(container)
  jest.mocked(getMyTasks).mockResolvedValue({ tasks: [], privacyAddress: '' })
  jest.mocked(getNotificationPreference).mockResolvedValue({
    subscribed: false,
    available: false,
    email: '',
    message: 'Avventer oppsett',
  })
  jest.mocked(getMySystems).mockResolvedValue(overview())
})
afterEach(async () => {
  await act(async () => root.unmount())
  container.remove()
  jest.resetAllMocks()
})
async function render(loggedIn = true, loaded = true, menu = false) {
  const user = {
    isLoggedIn: () => loggedIn,
    isLoaded: () => loaded,
    getIdent: () => '',
    getEmail: () => 'example@example.invalid',
    canWrite: () => false,
  } as IUserContext
  await act(async () =>
    root.render(
      <UserContext.Provider value={user}>
        {menu ? <SideBar themeMode='dark' /> : <MySystemsPage />}
      </UserContext.Provider>
    )
  )
}
async function tab(label: string) {
  const node = Array.from(container.querySelectorAll('[role="tab"]')).find((item) =>
    item.textContent?.startsWith(label)
  )!
  expect(node).toBeDefined()
  await act(async () => node.dispatchEvent(new MouseEvent('click', { bubbles: true })))
}
async function selectRole(value: string) {
  const select = container.querySelector('select')!
  await act(async () => {
    select.value = value
    select.dispatchEvent(new Event('change', { bubbles: true }))
  })
}
test('anonymous or still-loading users do not fetch a personal overview', async () => {
  await render(false)
  expect(getMySystems).not.toHaveBeenCalled()
  expect(container.textContent).toContain('Logg inn for å se Min side')
  await render(true, false)
  expect(getMySystems).not.toHaveBeenCalled()
})
test('signed-in readers see tasks first and the existing three tabs, role reasons and system links', async () => {
  await render()
  expect(container.querySelector('h1')?.textContent).toBe('Min side')
  expect(getMySystems).toHaveBeenCalledWith('ALL')
  expect(getMyTasks).toHaveBeenCalledWith('ALL')
  expect(container.querySelector('[role=tab][aria-selected=true]')?.textContent).toContain(
    'Mine oppgaver'
  )
  expect(container.textContent).toContain('Systemer (1)')
  expect(container.textContent).toContain('Behandlinger (1)')
  expect(container.textContent).toContain('Databehandlere og leverandører (1)')
  await tab('Systemer')
  expect(container.textContent).toContain('Dine roller:')
  expect(container.querySelector('a[href="/system/SYSTEM-1"]')).not.toBeNull()
  expect(container.textContent).not.toContain('Rediger')
})
test('the processes tab marks revision needs and explains the system connection', async () => {
  await render()
  await tab('Behandlinger')
  expect(container.textContent).toContain('Trenger revidering')
  expect(container.textContent).toContain('Bruker system:')
  expect(container.querySelector('a[href="/process/process-1"]')?.textContent).toContain('B103')
  expect(container.querySelector('a[href="/system/SYSTEM-1"]')).not.toBeNull()
})
test('a party with two functions appears once with both relationship reasons', async () => {
  await render()
  await tab('Databehandlere og leverandører')
  expect(container.querySelectorAll('a[href="/processor/party-1"]')).toHaveLength(1)
  expect(container.textContent).toContain('Leverandør til:')
  expect(container.textContent).toContain('Databehandler for:')
  expect(container.querySelector('a[href="/process/process-1"]')).not.toBeNull()
})
test('role filtering refreshes all tabs and preserves the selected tab', async () => {
  await render()
  await tab('Behandlinger')
  jest.mocked(getMySystems).mockResolvedValue({ systems: [], processes: [], parties: [] })
  await selectRole('IT_RESOURCE')
  expect(getMySystems).toHaveBeenLastCalledWith('IT_RESOURCE')
  expect(container.textContent).toContain('Ingen systemer samsvarer med den valgte rollen')
  expect(container.textContent).toContain('Behandlinger (0)')
  expect(container.textContent).toContain('Ingen behandlinger er koblet')
  expect(container.textContent).not.toContain('Eksempelbehandling')
})
test('late responses for a previous role cannot replace the current selection', async () => {
  let finish!: (value: IMySystemsOverview) => void
  jest.mocked(getMySystems).mockReturnValueOnce(
    new Promise((resolve) => {
      finish = resolve
    })
  )
  await render()
  jest.mocked(getMySystems).mockResolvedValue({ systems: [], processes: [], parties: [] })
  await selectRole('SUPERUSER')
  await act(async () => finish(overview()))
  expect(container.textContent).not.toContain('EksempelApp')
  expect(container.textContent).toContain('Systemer (0)')
})
test('logout removes the personal results', async () => {
  await render()
  await tab('Systemer')
  expect(container.textContent).toContain('EksempelApp')
  await render(false)
  expect(container.textContent).not.toContain('EksempelApp')
  expect(container.textContent).toContain('Logg inn for å se Min side')
  expect(getMySystems).toHaveBeenCalledTimes(1)
})
test('empty assignments give an explanation without falling back to the global catalog', async () => {
  jest.mocked(getMySystems).mockResolvedValue({ systems: [], processes: [], parties: [] })
  await render()
  expect(container.textContent).toContain('Du er ikke registrert med en personrolle')
  expect(container.textContent).toContain('Systemer (0)')
  expect(container.querySelector('a[href^="/system/"]')).toBeNull()
})
test('lookup failures can be retried', async () => {
  jest.mocked(getMySystems).mockRejectedValueOnce(new Error('offline'))
  await render()
  expect(container.textContent).toContain('Kunne ikke hente Min side')
  const retry = Array.from(container.querySelectorAll('button')).find(
    (node) => node.textContent === 'Prøv igjen'
  )!
  await act(async () => retry.click())
  expect(getMySystems).toHaveBeenCalledTimes(2)
  await tab('Systemer')
  expect(container.textContent).toContain('EksempelApp')
})
test('the menu link is first for signed-in users and is hidden for anonymous visitors', async () => {
  await render(true, true, true)
  expect(container.querySelector('nav a')?.textContent).toBe('Min side')
  expect(container.querySelector('nav a')?.getAttribute('href')).toBe('/mine-systemer')
  expect(container.querySelector('a[href="/mine-systemer"]')?.getAttribute('aria-current')).toBe(
    'page'
  )
  await render(false, true, true)
  expect(container.querySelector('a[href="/mine-systemer"]')).toBeNull()
})

test('the user guide keeps its existing address and uses the new menu label', async () => {
  await render(true, true, true)
  expect(container.querySelector('a[href="/veileder"]')?.textContent).toBe('Brukerveileder')
})

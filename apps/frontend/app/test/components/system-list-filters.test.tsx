/** @jest-environment jsdom */
import { act } from 'react'
import { Root, createRoot } from 'react-dom/client'
import {
  ISystemResponsibilityStatus,
  getSystemResponsibilityStatus,
} from '../../api/SystemResponsibilityApi'
import { SystemListPage } from '../../components/mainPages/ListSearchPage'
import { EListName, IAllCodelists } from '../../constants/codelistConstant'
import { CodelistContext, ICodelistProps } from '../../provider/kodeverkProvider'
import { IUserContext, UserContext } from '../../provider/userProvider'

jest.mock('../../api/SystemResponsibilityApi')
jest.mock('../../util/router', () => ({ useNavigate: () => jest.fn() }))

const status = (): ISystemResponsibilityStatus => ({
  enabled: true,
  run: {
    lastAttempt: new Date().toISOString(),
    lastCompleted: new Date().toISOString(),
    lastSuccess: new Date().toISOString(),
    failed: false,
    running: false,
  },
  withoutOwner: ['SYSTEM-1', 'SYSTEM-2'],
  withoutAdministrator: ['SYSTEM-2', 'SYSTEM-3'],
  ownerNeedsFollowUp: ['SYSTEM-4'],
})
const systems = [
  { code: 'SYSTEM-1', shortName: 'Alfa uten eier' },
  { code: 'SYSTEM-2', shortName: 'Bravo uten systeminformasjon' },
  { code: 'SYSTEM-3', shortName: 'Charlie uten administrator' },
  { code: 'SYSTEM-4', shortName: 'Delta eier må følges opp' },
  { code: 'SYSTEM-5', shortName: 'Ekko med aktiv eier' },
]
let container: HTMLDivElement
let root: Root
beforeEach(() => {
  ;(globalThis as any).IS_REACT_ACT_ENVIRONMENT = true
  container = document.createElement('div')
  document.body.appendChild(container)
  root = createRoot(container)
  jest.mocked(getSystemResponsibilityStatus).mockResolvedValue(status())
})
afterEach(async () => {
  await act(async () => root.unmount())
  container.remove()
  jest.resetAllMocks()
})
async function render(loggedIn = true) {
  const user = {
    isLoggedIn: () => loggedIn,
    isLoaded: () => true,
    getIdent: () => (loggedIn ? 'test-user' : ''),
  } as IUserContext
  const utils = {
    isLoaded: () => true,
    getCodes: (list: EListName) => (list === EListName.SYSTEM ? systems : []),
  } as unknown as ICodelistProps
  await act(async () =>
    root.render(
      <UserContext.Provider value={user}>
        <CodelistContext.Provider
          value={{ utils, lists: {} as IAllCodelists, setLists: jest.fn() }}
        >
          <SystemListPage />
        </CodelistContext.Provider>
      </UserContext.Provider>
    )
  )
}
async function filter(value: string) {
  const select = container.querySelector('select')!
  await act(async () => {
    select.value = value
    select.dispatchEvent(new Event('change', { bubbles: true }))
  })
}
const visible = () => Array.from(container.querySelectorAll('a')).map((a) => a.getAttribute('href'))
test('anonymous visitors retain the complete system list without fetching responsibility data', async () => {
  await render(false)
  expect(visible()).toHaveLength(5)
  expect(container.querySelector('select')).toBeNull()
  expect(getSystemResponsibilityStatus).not.toHaveBeenCalled()
  expect(container.textContent).toContain('Logg inn for å filtrere')
})
test('missing owner includes systems without system information and can be reset', async () => {
  await render()
  await filter('WITHOUT_OWNER')
  expect(visible()).toEqual(['/system/SYSTEM-1', '/system/SYSTEM-2'])
  expect(container.textContent).toContain('Viser 2 av 5 systemer')
  await filter('ALL')
  expect(visible()).toHaveLength(5)
})
test('missing administrator includes systems without system information', async () => {
  await render()
  await filter('WITHOUT_ADMINISTRATOR')
  expect(visible()).toEqual(['/system/SYSTEM-2', '/system/SYSTEM-3'])
  expect(container.textContent).toContain('uten registrert systemadministrator')
})
test('owner follow-up filters by owner account status', async () => {
  await render()
  await filter('OWNER_FOLLOW_UP')
  expect(visible()).toEqual(['/system/SYSTEM-4'])
  expect(container.textContent).toContain('deaktivert eller bekreftet ikke finnes i Entra ID')
})
test('a selected filter waits for its response rather than falsely claiming zero matches', async () => {
  let resolve!: (value: ISystemResponsibilityStatus) => void
  jest.mocked(getSystemResponsibilityStatus).mockReturnValue(
    new Promise((done) => {
      resolve = done
    })
  )
  await render()
  await filter('WITHOUT_OWNER')
  expect(container.textContent).not.toContain('Viser 0')
  expect(container.textContent).not.toContain('Ingen systemer samsvarer')
  expect(visible()).toHaveLength(0)
  await act(async () => resolve(status()))
  expect(visible()).toEqual(['/system/SYSTEM-1', '/system/SYSTEM-2'])
})
test('request failures can be retried without classifying unknown data as an empty result', async () => {
  jest.mocked(getSystemResponsibilityStatus).mockRejectedValueOnce(new Error('offline'))
  await render()
  await filter('WITHOUT_OWNER')
  expect(container.textContent).toContain('Kunne ikke hente filtergrunnlaget')
  expect(container.textContent).not.toContain('Ingen systemer samsvarer')
  const button = Array.from(container.querySelectorAll('button')).find(
    (node) => node.textContent === 'Prøv igjen'
  )!
  await act(async () => button.click())
  expect(getSystemResponsibilityStatus).toHaveBeenCalledTimes(2)
  expect(visible()).toEqual(['/system/SYSTEM-1', '/system/SYSTEM-2'])
})
test('disabled or failed Entra checks warn about incomplete account status while missing-owner filtering remains usable', async () => {
  const value = status()
  value.enabled = false
  value.run.failed = true
  value.run.lastSuccess = null
  jest.mocked(getSystemResponsibilityStatus).mockResolvedValue(value)
  await render()
  await filter('WITHOUT_OWNER')
  expect(visible()).toHaveLength(2)
  await filter('OWNER_FOLLOW_UP')
  expect(container.textContent).toContain('Entra-kontrollen er deaktivert')
  expect(container.textContent).toContain('Resultatene kan være ufullstendige')
  expect(container.textContent).toContain('Ingen fullført Entra-kontroll')
})
test('a genuinely empty result is clearly displayed after loading', async () => {
  jest
    .mocked(getSystemResponsibilityStatus)
    .mockResolvedValue({ ...status(), ownerNeedsFollowUp: [] })
  await render()
  await filter('OWNER_FOLLOW_UP')
  expect(container.textContent).toContain('Viser 0 av 5 systemer')
  expect(container.textContent).toContain('Ingen systemer samsvarer')
})

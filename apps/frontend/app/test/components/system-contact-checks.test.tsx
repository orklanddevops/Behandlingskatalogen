/** @jest-environment jsdom */
import { act } from 'react'
import { Root, createRoot } from 'react-dom/client'
import {
  IContactFinding,
  IContactOverview,
  getContactChecks,
  getSystemContactChecks,
  runContactChecks,
} from '../../api/SystemContactCheckApi'
import SystemContactWarnings from '../../components/SystemInformation/SystemContactWarnings'
import SystemContactChecksPage from '../../components/admin/SystemContactChecksPage'
import { IUserContext, UserContext } from '../../provider/userProvider'

jest.mock('../../api/SystemContactCheckApi', () => ({
  ...jest.requireActual('../../api/SystemContactCheckApi'),
  getContactChecks: jest.fn(),
  getSystemContactChecks: jest.fn(),
  runContactChecks: jest.fn(),
}))
jest.mock('../../util/router', () => ({ useNavigate: () => jest.fn() }))

const finding: IContactFinding = {
  systemCode: 'SYSTEM-143',
  systemName: 'Testsystem',
  role: 'Systemeier',
  personId: 'person',
  name: 'Test person',
  email: 'test@example.org',
  status: 'DISABLED',
  lastAttempt: '2026-12-20T02:30:00Z',
  lastSuccess: '2026-12-20T02:30:00Z',
  lookupFailed: false,
}
const overview = (findings: IContactFinding[] = [finding]): IContactOverview => ({
  enabled: true,
  run: {
    lastAttempt: new Date().toISOString(),
    lastCompleted: new Date().toISOString(),
    lastSuccess: new Date().toISOString(),
    failed: false,
    running: false,
  },
  totalBindings: 3,
  findings,
})
let container: HTMLDivElement
let root: Root
beforeEach(() => {
  ;(globalThis as any).IS_REACT_ACT_ENVIRONMENT = true
  container = document.createElement('div')
  document.body.appendChild(container)
  root = createRoot(container)
  jest.mocked(getContactChecks).mockResolvedValue({ overview: overview(), queued: false })
  jest.mocked(getSystemContactChecks).mockResolvedValue(overview())
})
afterEach(async () => {
  await act(async () => root.unmount())
  container.remove()
  jest.resetAllMocks()
})
const renderWarnings = async (version = 1, code = 'SYSTEM-143') => {
  await act(async () => root.render(<SystemContactWarnings systemCode={code} version={version} />))
}
const renderAdmin = async (admin = true) => {
  const user = { isAdmin: () => admin, isLoaded: () => true } as IUserContext
  await act(async () =>
    root.render(
      <UserContext.Provider value={user}>
        <SystemContactChecksPage />
      </UserContext.Provider>
    )
  )
}
const click = async (text: string) => {
  const button = Array.from(container.querySelectorAll('button')).find(
    (node) => node.textContent === text
  )!
  expect(button).toBeDefined()
  await act(async () => button.dispatchEvent(new MouseEvent('click', { bubbles: true })))
}
test('system warnings show affected role and retain the saved person name', async () => {
  await renderWarnings()
  expect(getSystemContactChecks).toHaveBeenCalledWith('SYSTEM-143')
  expect(container.textContent).toContain('Systemeier: Test person')
  expect(container.textContent).toContain('Kontoen er deaktivert')
  expect(container.textContent).toContain('Lagrede opplysninger er beholdt')
})
test('saving a new person refreshes warnings and removes obsolete findings', async () => {
  await renderWarnings()
  jest.mocked(getSystemContactChecks).mockResolvedValue(overview([]))
  await renderWarnings(2)
  expect(getSystemContactChecks).toHaveBeenCalledTimes(2)
  expect(container.textContent).not.toContain('Test person')
  expect(container.textContent).not.toContain('Personkoblinger må følges opp')
})
test('lookup errors cannot turn unknown accounts into deleted accounts', async () => {
  jest
    .mocked(getSystemContactChecks)
    .mockResolvedValue(
      overview([{ ...finding, status: 'UNVERIFIABLE', lookupFailed: true, lastSuccess: null }])
    )
  await renderWarnings()
  expect(container.textContent).toContain('Oppslaget feilet')
  expect(container.textContent).not.toContain('Kontoen finnes ikke lenger')
})
test('failed warning requests explain that stored data is retained', async () => {
  jest.mocked(getSystemContactChecks).mockRejectedValue(new Error('offline'))
  await renderWarnings()
  expect(container.textContent).toContain('Kontostatus kunne ikke hentes')
  expect(container.textContent).toContain('Lagrede personopplysninger er beholdt')
})
test('administrative overview is not fetched for non-administrators', async () => {
  await renderAdmin(false)
  expect(getContactChecks).not.toHaveBeenCalled()
  expect(container.textContent).toContain('bare tilgjengelig for administratorer')
})
test('admin overview links affected system and can start a new check', async () => {
  jest.mocked(runContactChecks).mockResolvedValue({ overview: overview(), queued: true })
  await renderAdmin()
  expect(container.querySelector('a[href="/system/SYSTEM-143"]')).not.toBeNull()
  expect(container.textContent).toContain('Systemeier')
  jest.mocked(getContactChecks).mockResolvedValue({ overview: overview(), queued: true })
  await click('Kontroller nå')
  expect(runContactChecks).toHaveBeenCalledTimes(1)
  expect(container.textContent).toContain('Kontroll mot Entra ID pågår')
  expect(
    Array.from(container.querySelectorAll('button')).find(
      (node) => node.textContent === 'Kontroller nå'
    )!.disabled
  ).toBe(true)
})
test('disabled checking cannot be started and stale results are labelled', async () => {
  const value = overview()
  value.enabled = false
  value.run.lastSuccess = '2020-01-01T00:00:00Z'
  jest.mocked(getContactChecks).mockResolvedValue({ overview: value, queued: false })
  await renderAdmin()
  expect(container.textContent).toContain('Automatisk kontroll er deaktivert')
  expect(container.textContent).toContain('Kontrollen er ufullstendig eller utdatert')
  expect(
    Array.from(container.querySelectorAll('button')).find(
      (node) => node.textContent === 'Kontroller nå'
    )!.disabled
  ).toBe(true)
})
test('admin can filter affected roles by status and person or system name', async () => {
  jest.mocked(getContactChecks).mockResolvedValue({
    overview: overview([
      finding,
      {
        ...finding,
        systemCode: 'SYSTEM-176',
        systemName: 'Annet system',
        name: 'Annen person',
        status: 'MISSING',
      },
    ]),
    queued: false,
  })
  await renderAdmin()
  const select = container.querySelector('select')!
  await act(async () => {
    select.value = 'MISSING'
    select.dispatchEvent(new Event('change', { bubbles: true }))
  })
  expect(container.querySelector('a[href="/system/SYSTEM-143"]')).toBeNull()
  expect(container.querySelector('a[href="/system/SYSTEM-176"]')).not.toBeNull()
  const input = container.querySelector('input')!
  await act(async () => {
    Object.getOwnPropertyDescriptor(HTMLInputElement.prototype, 'value')!.set!.call(
      input,
      'ingen treff'
    )
    input.dispatchEvent(new Event('input', { bubbles: true }))
  })
  expect(container.textContent).toContain('0 personkoblinger i visningen')
})
test('a missing account is marked as awaiting confirmation after the first lookup', async () => {
  jest
    .mocked(getSystemContactChecks)
    .mockResolvedValue(overview([{ ...finding, status: 'PENDING_MISSING' }]))
  await renderWarnings()
  expect(container.textContent).toContain('avventer ny kontroll')
  expect(container.textContent).not.toContain('Kontoen finnes ikke lenger')
})

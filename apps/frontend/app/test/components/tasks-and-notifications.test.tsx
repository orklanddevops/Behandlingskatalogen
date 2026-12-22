/** @jest-environment jsdom */
import { act } from 'react'
import { Root, createRoot } from 'react-dom/client'
import * as api from '../../api/TaskApi'
import TaskSettingsPanel from '../../components/admin/settings/TaskSettingsPanel'
import MyTasksPanel from '../../components/mainPages/MyTasksPanel'
import { IUserContext, UserContext } from '../../provider/userProvider'

jest.mock('../../api/TaskApi')
jest.mock('../../util/router', () => ({ useNavigate: () => jest.fn() }))
jest.mock('../../components/SystemInformation/EmployeePicker', () => ({
  __esModule: true,
  default: () => <div>Entra-personvelger</div>,
}))
const configuration: api.ITaskConfiguration = {
  privacyOfficer: null,
  privacyAddress: 'ombud@orkland.kommune.no',
  revisionIntervalMonths: 12,
  reminderDays: 30,
  senderAddress: 'bk@orkland.kommune.no',
  senderName: 'BK',
  replyTo: '',
}
const settings = (): api.ITaskSettings => ({
  data: configuration,
  version: 3,
  credentialsConfigured: true,
  available: false,
  enabled: false,
  failed: false,
  verified: false,
  testId: null,
  canConfirm: false,
  testSentAt: null,
  confirmedAt: null,
})
const task: api.ITask = {
  key: 'process:1',
  type: 'REVIEW',
  title: 'Revider behandling',
  target: 'B103 – Eksempel',
  href: '/process/1',
  dueDate: '2026-01-01',
  priority: 'HIGH',
  responsible: true,
  overdue: true,
  systems: [{ code: 'SYSTEM-1', name: 'Eksempelsystem' }],
}
let container: HTMLDivElement
let root: Root
beforeEach(() => {
  ;(globalThis as any).IS_REACT_ACT_ENVIRONMENT = true
  container = document.createElement('div')
  document.body.appendChild(container)
  root = createRoot(container)
  jest.mocked(api.getNotificationPreference).mockResolvedValue({
    available: false,
    subscribed: false,
    email: '',
    message: 'Avventer oppsett',
  })
  jest.mocked(api.getTaskSettings).mockResolvedValue(settings())
  jest.mocked(api.getUnassignedTasks).mockResolvedValue([])
})
afterEach(async () => {
  await act(async () => root.unmount())
  container.remove()
  jest.resetAllMocks()
})
async function renderTasks() {
  await act(async () =>
    root.render(
      <MyTasksPanel
        overview={{ tasks: [task], privacyAddress: configuration.privacyAddress }}
        systems={[{ code: 'SYSTEM-1', name: 'Eksempelsystem', roles: ['OWNER'] }]}
        error=''
        onRetry={jest.fn()}
      />
    )
  )
}
async function renderSettings(admin = true) {
  await act(async () =>
    root.render(
      <UserContext.Provider value={{ isAdmin: () => admin } as IUserContext}>
        <TaskSettingsPanel />
      </UserContext.Provider>
    )
  )
}
function button(label: string) {
  return Array.from(container.querySelectorAll('button')).find(
    (node) => node.textContent === label
  )!
}
test('tasks show responsibility, overdue dates and direct links while unconfigured opt-in is disabled', async () => {
  await renderTasks()
  expect(container.querySelector('input[type="checkbox"]')).toHaveProperty('disabled', true)
  expect(container.querySelector('a[href="/process/1"]')).not.toBeNull()
  expect(container.textContent).toContain('Forfalt')
  expect(container.textContent).toContain('Du har oppfølgingsansvar')
  expect(container.textContent).toContain('Systemeier')
  const select = container.querySelector('select')!
  await act(async () => {
    select.value = 'MISSING_OWNER'
    select.dispatchEvent(new Event('change', { bubbles: true }))
  })
  expect(container.textContent).toContain('Ingen åpne oppgaver')
  expect(container.querySelector('a[href="/process/1"]')).toBeNull()
})
test('notification details open from a separate help button even when opt-in is disabled', async () => {
  jest.mocked(api.getNotificationPreference).mockResolvedValue({
    available: false,
    subscribed: false,
    email: 'person@orkland.kommune.no',
    message: 'E-postvarsling er ikke satt opp av administrator.',
  })
  await renderTasks()
  expect(container.textContent).not.toContain('Ukentlig oppsummering')
  expect(container.textContent).not.toContain('person@orkland.kommune.no')
  const help = container.querySelector<HTMLButtonElement>(
    'button[aria-label="Informasjon om e-postvarsling"]'
  )!
  expect(help.disabled).toBe(false)
  await act(async () => help.click())
  const tooltip = document.querySelector('[role="tooltip"]')!
  expect(tooltip).not.toBeNull()
  expect(tooltip.textContent).toContain('Ukentlig oppsummering')
  expect(tooltip.textContent).toContain('uavhengig av rollefilteret')
  expect(tooltip.textContent).toContain('E-postvarsling er ikke satt opp av administrator.')
  expect(tooltip.textContent).toContain('person@orkland.kommune.no')
  expect(help.getAttribute('aria-describedby')).toBe(tooltip.id)
  expect(api.setNotificationPreference).not.toHaveBeenCalled()
  await act(async () =>
    help.dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape', bubbles: true }))
  )
  expect(document.querySelector('[role="tooltip"]')).toBeNull()
})
test('opt-in saves only consent, and failed saves retain the previous choice', async () => {
  const ready = {
    available: true,
    subscribed: false,
    email: 'person@orkland.kommune.no',
    message: 'Klart',
  }
  jest.mocked(api.getNotificationPreference).mockResolvedValue(ready)
  jest.mocked(api.setNotificationPreference).mockRejectedValueOnce(new Error('offline'))
  await renderTasks()
  await act(async () =>
    container.querySelector<HTMLInputElement>('input[type="checkbox"]')!.click()
  )
  expect(api.setNotificationPreference).toHaveBeenCalledWith(true)
  expect(container.querySelector('input[type="checkbox"]')).toHaveProperty('checked', false)
  expect(container.textContent).toContain('Det forrige valget er beholdt')
  jest.mocked(api.setNotificationPreference).mockResolvedValue({ ...ready, subscribed: true })
  await act(async () =>
    container.querySelector<HTMLInputElement>('input[type="checkbox"]')!.click()
  )
  expect(container.querySelector('input[type="checkbox"]')).toHaveProperty('checked', true)
})
test('subscribers can opt out while delivery is paused', async () => {
  jest
    .mocked(api.getNotificationPreference)
    .mockResolvedValue({ available: false, subscribed: true, email: '', message: 'Pause' })
  jest
    .mocked(api.setNotificationPreference)
    .mockResolvedValue({ available: false, subscribed: false, email: '', message: 'Pause' })
  await renderTasks()
  expect(container.querySelector('input[type="checkbox"]')).toHaveProperty('disabled', false)
  await act(async () =>
    container.querySelector<HTMLInputElement>('input[type="checkbox"]')!.click()
  )
  expect(api.setNotificationPreference).toHaveBeenCalledWith(false)
  expect(container.querySelector('input[type="checkbox"]')).toHaveProperty('disabled', true)
})
test('non-admin readers do not fetch private settings or the administrative queue', async () => {
  await renderSettings(false)
  expect(api.getTaskSettings).not.toHaveBeenCalled()
  expect(api.getUnassignedTasks).not.toHaveBeenCalled()
  expect(container.textContent).toContain('krever administratortilgang')
})
test('Graph acceptance requires a separate receipt confirmation before activation', async () => {
  const tested = { ...settings(), testId: 'test-1', canConfirm: true }
  jest.mocked(api.testTaskMail).mockResolvedValue(tested)
  jest.mocked(api.confirmTaskMail).mockResolvedValue({
    ...tested,
    available: true,
    enabled: true,
    verified: true,
    canConfirm: false,
  })
  await renderSettings()
  expect(button('Bekreft mottak og aktiver')).toHaveProperty('disabled', true)
  await act(async () => button('Send testmelding til meg').click())
  expect(api.confirmTaskMail).not.toHaveBeenCalled()
  expect(button('Bekreft mottak og aktiver')).toHaveProperty('disabled', false)
  await act(async () => button('Bekreft mottak og aktiver').click())
  expect(api.confirmTaskMail).toHaveBeenCalledWith('test-1')
  expect(container.textContent).toContain('Aktivert og bekreftet')
})
test('saving new settings includes the concurrency version and leaves existing settings outside this form', async () => {
  jest.mocked(api.saveTaskSettings).mockResolvedValue({ ...settings(), version: 4 })
  await renderSettings()
  await act(async () =>
    container
      .querySelector('form')!
      .dispatchEvent(new Event('submit', { bubbles: true, cancelable: true }))
  )
  expect(api.saveTaskSettings).toHaveBeenCalledWith(configuration, 3)
  expect(container.textContent).toContain('Eksisterende frister beholdes')
  expect(container.textContent).toContain('Innstillingene er lagret')
})

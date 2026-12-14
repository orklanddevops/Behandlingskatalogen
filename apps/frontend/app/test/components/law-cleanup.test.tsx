/** @jest-environment jsdom */
import { AxiosError } from 'axios'
import { act } from 'react'
import { Root, createRoot } from 'react-dom/client'
import { deleteUnusedLaws, previewUnusedLaws } from '../../api/LawCleanupApi'
import UnusedLawsCleanup from '../../components/admin/CodeList/UnusedLawsCleanup'

jest.mock('../../api/LawCleanupApi')
let container: HTMLDivElement
let root: Root
const refresh = jest.fn()
const preview = {
  total: 3,
  candidates: [{ code: 'LOV_1', shortName: 'Eksempelloven' }],
  token: 'a'.repeat(64),
}

beforeEach(async () => {
  ;(globalThis as any).IS_REACT_ACT_ENVIRONMENT = true
  HTMLDialogElement.prototype.showModal = function () {
    this.open = true
  }
  HTMLDialogElement.prototype.close = function () {
    this.open = false
  }
  container = document.createElement('div')
  document.body.appendChild(container)
  root = createRoot(container)
  jest.mocked(previewUnusedLaws).mockResolvedValue(preview)
  jest.mocked(deleteUnusedLaws).mockResolvedValue({ deleted: 1 })
  refresh.mockResolvedValue(undefined)
  await act(async () => root.render(<UnusedLawsCleanup refresh={refresh} />))
})
afterEach(async () => {
  await act(async () => root.unmount())
  container.remove()
  jest.resetAllMocks()
})
async function click(label: string) {
  const button = Array.from(document.body.querySelectorAll('button')).find(
    (b) => b.textContent === label
  )!
  expect(button).toBeDefined()
  await act(async () => button.click())
}

test('previews names and counts, allows cancellation, deletes only after confirmation and refreshes', async () => {
  expect(previewUnusedLaws).not.toHaveBeenCalled()
  await click('Fjern ubrukte lover')
  expect(document.body.textContent).toContain('1 av 3 lovoppføringer')
  expect(document.body.textContent).toContain('Eksempelloven (LOV_1)')
  expect(deleteUnusedLaws).not.toHaveBeenCalled()
  await click('Avbryt')
  expect(deleteUnusedLaws).not.toHaveBeenCalled()
  await click('Fjern ubrukte lover')
  await click('Bekreft sletting')
  expect(deleteUnusedLaws).toHaveBeenCalledWith(preview.token)
  expect(refresh).toHaveBeenCalledTimes(1)
  expect(container.textContent).toContain('1 ubrukt lovoppføring er fjernet')
})
test('empty preview cannot be deleted', async () => {
  jest.mocked(previewUnusedLaws).mockResolvedValue({ ...preview, candidates: [] })
  await click('Fjern ubrukte lover')
  expect(document.body.textContent).toContain('Ingen ubrukte lover')
  const button = Array.from(document.body.querySelectorAll('button')).find(
    (b) => b.textContent === 'Bekreft sletting'
  )!
  expect(button.disabled).toBe(true)
  expect(deleteUnusedLaws).not.toHaveBeenCalled()
})
test('failed preview offers retry without enabling deletion', async () => {
  jest.mocked(previewUnusedLaws).mockRejectedValueOnce(new Error('network'))
  await click('Fjern ubrukte lover')
  expect(document.body.textContent).toContain('Kunne ikke kontrollere')
  expect(deleteUnusedLaws).not.toHaveBeenCalled()
  await click('Kontroller på nytt')
  expect(document.body.textContent).toContain('Eksempelloven')
})
test('changed usage invalidates preview and requires a new check', async () => {
  jest
    .mocked(deleteUnusedLaws)
    .mockRejectedValueOnce(
      new AxiosError('changed', '409', undefined, undefined, { status: 409 } as any)
    )
  await click('Fjern ubrukte lover')
  await click('Bekreft sletting')
  expect(document.body.textContent).toContain('Lovene eller bruken er endret')
  expect(refresh).not.toHaveBeenCalled()
  await click('Kontroller på nytt')
  expect(previewUnusedLaws).toHaveBeenCalledTimes(2)
  expect(deleteUnusedLaws).toHaveBeenCalledTimes(1)
})
test('failed refresh after deletion does not report the deletion as failed', async () => {
  refresh.mockRejectedValueOnce(new Error('refresh'))
  await click('Fjern ubrukte lover')
  await click('Bekreft sletting')
  expect(container.textContent).toContain('er fjernet. Last siden på nytt')
  expect(deleteUnusedLaws).toHaveBeenCalledTimes(1)
})
test('duplicate submissions are blocked while deletion is pending', async () => {
  let resolve: (value: { deleted: number }) => void = () => {}
  jest.mocked(deleteUnusedLaws).mockImplementationOnce(
    () =>
      new Promise((done) => {
        resolve = done
      })
  )
  await click('Fjern ubrukte lover')
  await click('Bekreft sletting')
  const cancel = Array.from(document.body.querySelectorAll('button')).find(
    (b) => b.textContent === 'Avbryt'
  )!
  expect(cancel.disabled).toBe(true)
  const pending = document.body.querySelector(
    'button[aria-label="Bekreft sletting av ubrukte lover"]'
  ) as HTMLButtonElement
  expect(pending.disabled).toBe(true)
  await act(async () => pending.click())
  expect(deleteUnusedLaws).toHaveBeenCalledTimes(1)
  await act(async () => resolve({ deleted: 1 }))
})

/** @jest-environment jsdom */
import { act } from 'react'
import { Root, createRoot } from 'react-dom/client'
import {
  AnnualReviewConfirmation,
  ProcessReviewDates,
} from '../../components/Process/ProcessReview'
import { EProcessStatus } from '../../constants'

let container: HTMLDivElement
let root: Root
beforeEach(() => {
  ;(globalThis as any).IS_REACT_ACT_ENVIRONMENT = true
  container = document.createElement('div')
  document.body.appendChild(container)
  root = createRoot(container)
})
afterEach(async () => {
  await act(async () => root.unmount())
  container.remove()
})
test('shows last review and next deadline with Norwegian dates', async () => {
  await act(async () =>
    root.render(<ProcessReviewDates lastReviewedDate='2026-12-22' nextReviewDate='2027-12-22' />)
  )
  expect(container.textContent).toContain('Sist revidert')
  expect(container.textContent).toContain('22. desember 2026')
  expect(container.textContent).toContain('Neste revisjonsfrist')
  expect(container.textContent).toContain('22. desember 2027')
})
test('unknown historical review dates are shown as unregistered', async () => {
  await act(async () =>
    root.render(<ProcessReviewDates lastReviewedDate={null} nextReviewDate='2027-12-22' />)
  )
  expect(container.textContent).toContain('Ikke registrert')
  expect(container.textContent).toContain('22. desember 2027')
})
test('a completed process can explicitly confirm a new annual review', async () => {
  const change = jest.fn()
  await act(async () =>
    root.render(
      <AnnualReviewConfirmation
        status={EProcessStatus.COMPLETED}
        checked={false}
        onChange={change}
      />
    )
  )
  const checkbox = container.querySelector<HTMLInputElement>('input[type="checkbox"]')!
  expect(checkbox.checked).toBe(false)
  expect(container.textContent).toContain('Vanlige endringer flytter ikke revisjonsfristen')
  await act(async () => checkbox.click())
  expect(change).toHaveBeenCalledWith(true)
})
test('unfinished processes must be completed before confirming a review', async () => {
  await act(async () =>
    root.render(
      <AnnualReviewConfirmation
        status={EProcessStatus.NEEDS_REVISION}
        checked={false}
        onChange={jest.fn()}
      />
    )
  )
  expect(container.querySelector('input[type="checkbox"]')).toBeNull()
  expect(container.textContent).toContain('Når status endres til «Ferdig dokumentert»')
})

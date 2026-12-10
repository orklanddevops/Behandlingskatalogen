/** @jest-environment jsdom */
import { act, useState } from 'react'
import { Root, createRoot } from 'react-dom/client'
import ConceptAutocomplete from '../../components/Concept/ConceptAutocomplete'

let container: HTMLDivElement
let root: Root
let load: jest.Mock<Promise<string[]>, [string]>

function Harness() {
  const [value, setValue] = useState('')
  return (
    <ConceptAutocomplete
      label='Søk etter begrep'
      description='Forslag etter tre tegn.'
      value={value}
      onChange={setValue}
      loadSuggestions={load}
      contextKey=''
    />
  )
}

beforeEach(async () => {
  ;(globalThis as any).IS_REACT_ACT_ENVIRONMENT = true
  jest.useFakeTimers()
  load = jest.fn().mockResolvedValue(['Ansatt', 'Ansiennitet'])
  container = document.createElement('div')
  document.body.appendChild(container)
  root = createRoot(container)
  await act(async () => root.render(<Harness />))
})
afterEach(async () => {
  await act(async () => root.unmount())
  container.remove()
  jest.useRealTimers()
})

const input = () => container.querySelector('input')!
async function type(value: string) {
  await act(async () => {
    Object.getOwnPropertyDescriptor(HTMLInputElement.prototype, 'value')!.set!.call(input(), value)
    input().dispatchEvent(new Event('input', { bubbles: true }))
  })
}
async function wait(ms = 300) {
  await act(async () => {
    jest.advanceTimersByTime(ms)
  })
}
async function key(value: string) {
  const event = new KeyboardEvent('keydown', { key: value, bubbles: true, cancelable: true })
  await act(async () => {
    input().dispatchEvent(event)
  })
  return event
}

test('waits for three characters and a pause, then allows keyboard selection', async () => {
  await type('An')
  await wait()
  expect(load).not.toHaveBeenCalled()
  await type('Ans')
  await wait(299)
  expect(load).not.toHaveBeenCalled()
  await wait(1)
  expect(load).toHaveBeenCalledWith('Ans')
  expect(container.querySelectorAll('[role="option"]')).toHaveLength(2)
  expect(input().getAttribute('aria-expanded')).toBe('true')
  await key('ArrowDown')
  await key('ArrowDown')
  expect((await key('Enter')).defaultPrevented).toBe(true)
  expect(input().value).toBe('Ansiennitet')
  expect(container.querySelector('[role="listbox"]')).toBeNull()
})

test('ignores older responses and closes suggestions when input becomes shorter', async () => {
  let oldResponse!: (values: string[]) => void
  let newResponse!: (values: string[]) => void
  load
    .mockImplementationOnce(
      () =>
        new Promise((resolve) => {
          oldResponse = resolve
        })
    )
    .mockImplementationOnce(
      () =>
        new Promise((resolve) => {
          newResponse = resolve
        })
    )
  await type('Ans')
  await wait()
  await type('Ansat')
  await wait()
  await act(async () => {
    newResponse(['Ansatt'])
  })
  await act(async () => {
    oldResponse(['Gammelt treff'])
  })
  expect(container.textContent).toContain('Ansatt')
  expect(container.textContent).not.toContain('Gammelt treff')
  await type('An')
  expect(container.querySelector('[role="listbox"]')).toBeNull()
  await wait()
  expect(load).toHaveBeenCalledTimes(2)
})

test('mouse selection works and Escape closes without clearing typed text', async () => {
  await type('Ans')
  await wait()
  await key('Escape')
  expect(container.querySelector('[role="listbox"]')).toBeNull()
  expect(input().value).toBe('Ans')
  await key('ArrowDown')
  await act(async () => {
    container
      .querySelector('[role="option"]')!
      .dispatchEvent(new MouseEvent('mousedown', { bubbles: true, cancelable: true }))
  })
  expect(input().value).toBe('Ansatt')
})

test('failure keeps free text available and explains that manual search still works', async () => {
  load.mockRejectedValueOnce(new Error('Unavailable'))
  await type('Ans')
  await wait()
  expect(input().value).toBe('Ans')
  expect(container.textContent).toContain('Du kan fortsatt skrive og trykke Søk.')
})

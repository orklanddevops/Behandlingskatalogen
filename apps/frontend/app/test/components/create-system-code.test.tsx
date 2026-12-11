/** @jest-environment jsdom */
import { act } from 'react'
import { Root, createRoot } from 'react-dom/client'
import CreateCodeListModal from '../../components/admin/CodeList/ModalCreateCodeList'
import { EListName } from '../../constants/codelistConstant'

let container: HTMLDivElement
let root: Root
const submit = jest.fn()

beforeEach(() => {
  ;(globalThis as any).IS_REACT_ACT_ENVIRONMENT = true
  container = document.createElement('div')
  document.body.appendChild(container)
  root = createRoot(container)
  submit.mockReset().mockResolvedValue(undefined)
})
afterEach(async () => {
  await act(async () => root.unmount())
  container.remove()
})

async function render(list: EListName) {
  await act(async () =>
    root.render(
      <CreateCodeListModal
        title='Ny kode'
        list={list}
        isOpen={true}
        errorOnCreate={undefined}
        onClose={() => {}}
        submit={submit}
      />
    )
  )
}

test('system form submits without a manual code', async () => {
  await render(EListName.SYSTEM)
  expect(document.querySelector('input[name="code"]')).toBeNull()
  expect(document.body.textContent).toContain('System-ID tildeles automatisk')
  for (const [name, value] of [
    ['shortName', 'New system'],
    ['description', 'Description'],
  ]) {
    const input = document.querySelector<HTMLInputElement | HTMLTextAreaElement>(
      `[name="${name}"]`
    )!
    await act(async () => {
      const setter = Object.getOwnPropertyDescriptor(
        input.tagName === 'TEXTAREA' ? HTMLTextAreaElement.prototype : HTMLInputElement.prototype,
        'value'
      )!.set!
      setter.call(input, value)
      input.dispatchEvent(new Event('input', { bubbles: true }))
    })
  }
  const save = Array.from(document.querySelectorAll('button')).find(
    (b) => b.textContent === 'Lagre'
  )!
  await act(async () => save.click())
  expect(submit).toHaveBeenCalledWith({
    list: EListName.SYSTEM,
    code: '',
    shortName: 'New system',
    description: 'Description',
  })
})

test('other categories still require a manual code', async () => {
  await render(EListName.TEAM)
  expect(document.querySelector('input[name="code"]')).not.toBeNull()
  expect(document.body.textContent).not.toContain('System-ID tildeles automatisk')
})

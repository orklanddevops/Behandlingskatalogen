/** @jest-environment jsdom */
import { act } from 'react'
import { Root, createRoot } from 'react-dom/client'
import CreateCodeListModal from '../../components/admin/CodeList/ModalCreateCodeList'
import UpdateCodeListModal from '../../components/admin/CodeList/ModalUpdateCodeList'
import { EListName, ESystemType } from '../../constants/codelistConstant'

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

test.each(Object.values(ESystemType))(
  'system form submits type %s without a manual code',
  async (type) => {
    await render(EListName.SYSTEM)
    expect(document.querySelector('input[name="code"]')).toBeNull()
    expect(document.body.textContent).toContain('System-ID tildeles automatisk')
    const typeSelect = document.querySelector<HTMLSelectElement>('select[name="systemType"]')!
    expect(typeSelect.value).toBe(ESystemType.SYSTEM)
    await act(async () => {
      typeSelect.value = type
      typeSelect.dispatchEvent(new Event('change', { bubbles: true }))
    })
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
      systemType: type,
    })
  }
)

test('other categories still require a manual code', async () => {
  await render(EListName.TEAM)
  expect(document.querySelector('input[name="code"]')).not.toBeNull()
  expect(document.querySelector('select[name="systemType"]')).toBeNull()
  expect(document.body.textContent).not.toContain('System-ID tildeles automatisk')
})

test.each([ESystemType.APPLICATION, null])('edits a record with existing type %s', async (type) => {
  await act(async () =>
    root.render(
      <UpdateCodeListModal
        title='Rediger oppføring'
        isOpen={true}
        errorOnUpdate={undefined}
        onClose={() => {}}
        submit={submit}
        initialValues={{
          list: EListName.SYSTEM,
          code: 'SYSTEM-123',
          shortName: 'Existing',
          description: 'Description',
          systemType: type,
        }}
      />
    )
  )
  const typeSelect = document.querySelector<HTMLSelectElement>('select[name="systemType"]')!
  expect(typeSelect.value).toBe(type || '')
  await act(async () => {
    typeSelect.value = ESystemType.SERVICE
    typeSelect.dispatchEvent(new Event('change', { bubbles: true }))
  })
  const save = Array.from(document.querySelectorAll('button')).find(
    (b) => b.textContent === 'Lagre'
  )!
  await act(async () => save.click())
  expect(submit).toHaveBeenCalledWith(
    expect.objectContaining({
      code: 'SYSTEM-123',
      systemType: ESystemType.SERVICE,
    })
  )
})

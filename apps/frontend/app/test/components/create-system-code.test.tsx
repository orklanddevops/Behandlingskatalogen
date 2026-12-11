/** @jest-environment jsdom */
import { act } from 'react'
import { Root, createRoot } from 'react-dom/client'
import CreateCodeListModal from '../../components/admin/CodeList/ModalCreateCodeList'
import UpdateCodeListModal from '../../components/admin/CodeList/ModalUpdateCodeList'
import { EListName, ESystemType, automaticCodePrefixes } from '../../constants/codelistConstant'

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
    expect(document.body.textContent).toContain('ID tildeles automatisk')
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

test('fixed code categories still require a manual code', async () => {
  await render(EListName.NATIONAL_LAW)
  expect(document.querySelector('input[name="code"]')).not.toBeNull()
  expect(document.querySelector('select[name="systemType"]')).toBeNull()
  expect(document.body.textContent).not.toContain('ID tildeles automatisk')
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

async function enter(name: string, value: string) {
  const input = document.querySelector<HTMLInputElement | HTMLTextAreaElement>(`[name="${name}"]`)!
  await act(async () => {
    Object.getOwnPropertyDescriptor(
      input.tagName === 'TEXTAREA' ? HTMLTextAreaElement.prototype : HTMLInputElement.prototype,
      'value'
    )!.set!.call(input, value)
    input.dispatchEvent(new Event('input', { bubbles: true }))
  })
}

test.each(Object.entries(automaticCodePrefixes))(
  'creates %s with automatic %s code',
  async (list, prefix) => {
    await render(list as EListName)
    expect(document.querySelector('input[name="code"]')).toBeNull()
    expect(document.body.textContent).toContain(prefix + '-123')
    await enter('shortName', 'Example')
    await enter('description', 'Description')
    const save = Array.from(document.querySelectorAll('button')).find(
      (b) => b.textContent === 'Lagre'
    )!
    await act(async () => save.click())
    expect(submit).toHaveBeenCalledWith(
      expect.objectContaining({ list, code: '', shortName: 'Example' })
    )
  }
)

test('creates an external party with an optional organization number', async () => {
  await render(EListName.THIRD_PARTY)
  await enter('shortName', 'External')
  await enter('description', 'Description')
  await enter('organizationNumber', '921 233 418')
  const save = Array.from(document.querySelectorAll('button')).find(
    (b) => b.textContent === 'Lagre'
  )!
  await act(async () => save.click())
  expect(submit).toHaveBeenCalledWith(
    expect.objectContaining({ organizationNumber: '921 233 418', code: '' })
  )
})

test('organization number can be cleared while preserving an existing external party ID', async () => {
  await act(async () =>
    root.render(
      <UpdateCodeListModal
        title='Rediger oppføring'
        isOpen={true}
        errorOnUpdate={undefined}
        onClose={() => {}}
        submit={submit}
        initialValues={{
          list: EListName.THIRD_PARTY,
          code: 'OLD_PARTY',
          shortName: 'External',
          description: 'Description',
          organizationNumber: '921233418',
        }}
      />
    )
  )
  expect(document.querySelector<HTMLInputElement>('[name="organizationNumber"]')!.value).toBe(
    '921233418'
  )
  await enter('organizationNumber', '')
  const save = Array.from(document.querySelectorAll('button')).find(
    (b) => b.textContent === 'Lagre'
  )!
  await act(async () => save.click())
  expect(submit).toHaveBeenCalledWith(
    expect.objectContaining({ organizationNumber: '', code: 'OLD_PARTY' })
  )
})

/** @jest-environment jsdom */
import { useParams } from 'next/navigation'
import { act } from 'react'
import { Root, createRoot } from 'react-dom/client'
import CodeListPage from '../../components/admin/CodeList/CodelistPage'
import { EListName, ESystemType, IAllCodelists } from '../../constants/codelistConstant'
import { CodelistContext, ICodelistProps } from '../../provider/kodeverkProvider'
import { IUserContext, UserContext } from '../../provider/userProvider'

jest.mock('../../api/GetAllApi', () => ({
  createCodelist: jest.fn(),
  updateCodelist: jest.fn(),
  deleteCodelist: jest.fn(),
  getCodelistUsage: jest.fn(),
}))
jest.mock('../../components/admin/CodeList/CodeListUsage', () => ({ Usage: () => null }))
jest.mock('next/navigation', () => ({ useParams: jest.fn() }))
const mockNavigate = jest.fn()
jest.mock('../../util/router', () => ({ useNavigate: () => mockNavigate }))
jest.mock('../../components/admin/audit/AuditButtonDS', () => ({ AuditButtonDS: () => null }))
jest.mock('../../components/admin/CodeList/ModalCreateCodeList', () => () => null)
jest.mock('../../components/admin/CodeList/ModalUpdateCodeList', () => () => null)
jest.mock('../../components/admin/CodeList/ModalDeleteCodeList', () => () => null)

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
async function render(
  list: string,
  systemType?: ESystemType,
  organizationNumber?: string,
  admin = true
) {
  jest.mocked(useParams).mockReturnValue({ listname: list })
  const lists: IAllCodelists = {
    codelist: {
      [list]: [
        {
          list: list as EListName,
          code: '1',
          shortName: 'Example',
          description: 'Example',
          systemType,
          organizationNumber,
        },
      ],
    },
  }
  const utils = {
    isLoaded: () => lists,
    makeIdLabelForAllCodeLists: () => [{ id: list, label: list }],
  } as ICodelistProps
  await act(async () =>
    root.render(
      <UserContext.Provider value={{ isAdmin: () => admin } as IUserContext}>
        <CodelistContext.Provider value={{ lists, utils, setLists: jest.fn() }}>
          <CodeListPage />
        </CodelistContext.Provider>
      </UserContext.Provider>
    )
  )
}
test.each([EListName.DEPARTMENT, EListName.SEKSJON, EListName.SUB_DEPARTMENT])(
  'organisation category %s is read-only even for administrators',
  async (list) => {
    await render(list)
    expect(container.textContent).toContain('hentes automatisk fra organisasjonskartet i eADM')
    expect(container.textContent).not.toContain('Legg til ny')
    expect(container.querySelector('svg title')?.textContent).not.toBe('Redigér')
    expect(
      Array.from(container.querySelectorAll('svg title')).map((title) => title.textContent)
    ).not.toEqual(expect.arrayContaining(['Slett', 'Redigér']))
    expect(container.textContent).toContain('Example')
  }
)
test('team category retains creation, editing and deletion', async () => {
  await render(EListName.TEAM)
  expect(container.textContent).toContain('Legg til ny')
  expect(
    Array.from(container.querySelectorAll('svg title')).map((title) => title.textContent)
  ).toEqual(expect.arrayContaining(['Slett', 'Redigér']))
})

test('obsolete processor code category points to processor management without offering creation', async () => {
  await render('DATA_PROCESSOR')
  expect(container.textContent).not.toContain('Legg til ny')
  expect(container.querySelector('a[href="/processor"]')?.textContent).toBe(
    'Databehandlere og leverandører'
  )
  expect(container.textContent).not.toContain('Example')
})

test.each([
  [ESystemType.APPLICATION, 'App/applikasjon'],
  [ESystemType.SYSTEM, 'System'],
  [ESystemType.SERVICE, 'Tjeneste'],
  [undefined, 'Ikke angitt'],
] as const)('system administration displays type %s', async (type, label) => {
  await render(EListName.SYSTEM, type)
  expect(container.textContent).toContain('Type')
  expect(container.textContent).toContain(label)
})

test('external party administration displays the separate organization number', async () => {
  await render(EListName.THIRD_PARTY, undefined, '921233418')
  expect(container.textContent).toContain('Organisasjonsnummer')
  expect(container.textContent).toContain('921233418')
})

test('admin can select the dedicated law import page from code-list administration', async () => {
  await render(EListName.PURPOSE)
  const select = container.querySelector('select')!
  expect(select.querySelector('option[value="LAW_IMPORT"]')?.textContent).toBe(
    'Importer lover og forskrifter fra Lovdata'
  )
  await act(async () => {
    select.value = 'LAW_IMPORT'
    select.dispatchEvent(new Event('change', { bubbles: true }))
  })
  expect(mockNavigate).toHaveBeenCalledWith('/admin/codelist/law-import')
})

test('law cleanup is available only for national laws and administrators', async () => {
  await render(EListName.NATIONAL_LAW)
  expect(container.textContent).toContain('Fjern ubrukte lover')
})
test('other codebooks do not offer bulk law cleanup', async () => {
  await render(EListName.SYSTEM)
  expect(container.textContent).not.toContain('Fjern ubrukte lover')
})
test('ordinary users cannot see law cleanup', async () => {
  await render(EListName.NATIONAL_LAW, undefined, undefined, false)
  expect(container.textContent).not.toContain('Fjern ubrukte lover')
})

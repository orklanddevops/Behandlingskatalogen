import axios from 'axios'
import { EListName, ESystemType } from '../constants/codelistConstant'
import { createCodelist } from './CodelistApi'

jest.mock('axios')
afterEach(() => jest.resetAllMocks())

test('creates a system using server-side ID allocation', async () => {
  await createCodelist({
    list: EListName.SYSTEM,
    code: '',
    systemType: ESystemType.SERVICE,
    shortName: 'System',
    description: 'Description',
  })
  expect(axios.post).toHaveBeenCalledWith(expect.stringMatching(/\/codelist\/system$/), {
    systemType: ESystemType.SERVICE,
    shortName: 'System',
    description: 'Description',
  })
})

test('preserves manual codes for other categories and existing API clients', async () => {
  for (const list of [EListName.TEAM, EListName.SYSTEM]) {
    const code = { list, code: 'EXISTING_CODE', shortName: 'Name', description: 'Description' }
    await createCodelist(code)
    expect(axios.post).toHaveBeenLastCalledWith(expect.stringMatching(/\/codelist$/), [code])
  }
})

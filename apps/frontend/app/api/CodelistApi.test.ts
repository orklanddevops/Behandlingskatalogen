import axios from 'axios'
import { EListName, ESystemType, automaticCodePrefixes } from '../constants/codelistConstant'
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

test.each(Object.keys(automaticCodePrefixes).filter((list) => list !== EListName.SYSTEM))(
  'creates %s through the automatic ID endpoint',
  async (list) => {
    await createCodelist({
      list: list as EListName,
      code: '',
      shortName: 'Name',
      description: 'Description',
    })
    expect(axios.post).toHaveBeenCalledWith(
      expect.stringMatching(new RegExp('/codelist/automatic/' + list + '$')),
      expect.objectContaining({ shortName: 'Name', description: 'Description' })
    )
  }
)

test('sends the organization number separately from the generated external party ID', async () => {
  await createCodelist({
    list: EListName.THIRD_PARTY,
    code: '',
    shortName: 'External',
    description: 'Description',
    organizationNumber: '921233418',
  })
  expect(axios.post).toHaveBeenCalledWith(
    expect.stringMatching(/automatic\/THIRD_PARTY$/),
    expect.objectContaining({ organizationNumber: '921233418' })
  )
})

import axios from 'axios'
import { ISystemInformation, saveSystemInformation } from './SystemInformationApi'

jest.mock('axios')
const first = { id: 'one', name: 'Ada Hansen', email: 'ada@example.org' }
const second = { id: 'two', name: 'Kari Olsen', email: 'kari@example.org' }
const info: ISystemInformation = {
  systemCode: 'SYSTEM',
  version: 2,
  updatedAt: null,
  updatedBy: null,
  data: {
    systemOwner: null,
    administrators: [],
    superUsers: [],
    organisationalUnit: '',
    supportEmail: '',
    supportUrl: '',
    notes: '',
    lastVerifiedDate: null,
    lastVerifiedBy: null,
    itResponsible: first,
  },
}
beforeEach(() => {
  jest.mocked(axios.put).mockResolvedValue({ data: info })
})
afterEach(() => {
  jest.resetAllMocks()
})

test('sends every IT identity through the list property', async () => {
  await saveSystemInformation(
    { ...info, data: { ...info.data, itResponsibles: [first, second] } },
    false
  )
  expect(axios.put).toHaveBeenCalledWith(
    expect.any(String),
    expect.objectContaining({ itResponsibleIds: ['one', 'two'] })
  )
  expect(jest.mocked(axios.put).mock.calls[0][1]).not.toHaveProperty('itResponsibleId')
})

test('preserves the existing single contact when reading an old record', async () => {
  await saveSystemInformation(info, false)
  expect(axios.put).toHaveBeenCalledWith(
    expect.any(String),
    expect.objectContaining({ itResponsibleIds: ['one'] })
  )
})

test('an explicitly cleared list wins over the compatibility single contact', async () => {
  await saveSystemInformation({ ...info, data: { ...info.data, itResponsibles: [] } }, false)
  expect(axios.put).toHaveBeenCalledWith(
    expect.any(String),
    expect.objectContaining({ itResponsibleIds: [] })
  )
})

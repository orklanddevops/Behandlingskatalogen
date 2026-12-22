import axios from 'axios'
import { getMySystems } from './MySystemsApi'

jest.mock('axios')
afterEach(() => jest.resetAllMocks())

test('requests only a role filter and never a client-selected user identity', async () => {
  const data = { systems: [], processes: [], parties: [] }
  jest.mocked(axios.get).mockResolvedValue({ data })
  expect(await getMySystems('OWNER')).toEqual(data)
  expect(axios.get).toHaveBeenCalledWith(expect.stringContaining('/my-systems'), {
    params: { role: 'OWNER' },
  })
})

import axios from 'axios'
import { searchProcessors } from './ProcessorApi'

jest.mock('axios')
jest.mock('../util/env', () => ({ env: { pollyBaseUrl: '/api' } }))

test('supplier search uses the processor endpoint and encodes the full query', async () => {
  const data = { content: [{ id: 'id', name: 'Leverandør / AS' }] }
  jest.mocked(axios.get).mockResolvedValueOnce({ data })
  expect(await searchProcessors('Leverandør / AS')).toEqual(data)
  expect(axios.get).toHaveBeenCalledWith('/api/processor/search/Leverand%C3%B8r%20%2F%20AS')
})

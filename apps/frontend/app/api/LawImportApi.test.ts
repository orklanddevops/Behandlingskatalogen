import axios from 'axios'
import { importLaw, previewLaw, refreshLawSearch, searchLaws } from './LawImportApi'

jest.mock('axios')
beforeEach(() => {
  jest.mocked(axios.get).mockResolvedValue({ data: {} })
  jest.mocked(axios.post).mockResolvedValue({ data: {} })
})
afterEach(() => jest.resetAllMocks())
test('sends search parameters separately and imports only the selected ID', async () => {
  await searchLaws('kommune', 'LAW', 2)
  expect(axios.get).toHaveBeenCalledWith(expect.stringMatching(/\/admin\/law-import\/search$/), {
    params: { query: 'kommune', kind: 'LAW', page: 2 },
  })
  await previewLaw('LOV-2018-06-22-83')
  await importLaw('LOV-2018-06-22-83')
  expect(axios.post).toHaveBeenCalledWith(expect.stringMatching(/\/documents\/LOV-2018-06-22-83$/))
  await refreshLawSearch()
  expect(axios.post).toHaveBeenLastCalledWith(expect.stringMatching(/\/admin\/law-import\/sync$/))
})

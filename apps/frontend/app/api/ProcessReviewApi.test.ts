import axios from 'axios'
import { EProcessStatus } from '../constants'
import { convertProcessToFormValues, updateProcess } from './ProcessApi'

jest.mock('axios')
beforeEach(() => {
  jest.mocked(axios.put).mockResolvedValue({ data: { policies: [] } })
})
afterEach(() => jest.resetAllMocks())

test('ordinary edits do not confirm a review or send client-controlled dates', async () => {
  const values = convertProcessToFormValues({
    id: 'process-1',
    status: EProcessStatus.COMPLETED,
    lastReviewedDate: '2025-12-22',
    nextReviewDate: '2026-12-22',
  })
  expect(values.markReviewed).toBe(false)
  expect(values.lastReviewedDate).toBe('2025-12-22')
  expect(values.nextReviewDate).toBe('2026-12-22')
  await updateProcess(values)
  const body = jest.mocked(axios.put).mock.calls[0][1]
  expect(body).toEqual(expect.objectContaining({ markReviewed: false, status: 'COMPLETED' }))
  expect(body).not.toHaveProperty('lastReviewedDate')
  expect(body).not.toHaveProperty('nextReviewDate')
})
test('a confirmed annual review is sent with the ordinary save request', async () => {
  const values = convertProcessToFormValues({ id: 'process-1', status: EProcessStatus.COMPLETED })
  values.markReviewed = true
  await updateProcess(values)
  expect(axios.put).toHaveBeenCalledWith(
    expect.stringContaining('/process/process-1'),
    expect.objectContaining({ markReviewed: true })
  )
})

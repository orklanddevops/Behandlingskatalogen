import { ILegalBasis } from '../constants'
import { EListName } from '../constants/codelistConstant'
import { getSupplementaryLaws, legalBasisToFormValue } from '../util/legalBasis'

const gdpr = {
  list: EListName.GDPR_ARTICLE,
  code: 'ART61C',
  shortName: 'Artikkel 6',
  description: '',
}
const law = (code: string) => ({
  list: EListName.NATIONAL_LAW,
  code,
  shortName: code,
  description: '',
})
test('legacy response becomes one supplementary law without duplicating its description', () => {
  expect(
    legalBasisToFormValue({ gdpr, nationalLaw: law('OLD'), description: '§ 1 Original' })
  ).toEqual({
    gdpr: 'ART61C',
    supplementaryLaws: [{ nationalLaw: 'OLD', description: '§ 1 Original' }],
    description: undefined,
  })
})
test('every law and individual description survives response-to-form conversion', () => {
  const response: ILegalBasis = {
    gdpr,
    supplementaryLaws: [
      { nationalLaw: law('FIRST'), description: '§ 1 Første' },
      { nationalLaw: law('SECOND'), description: '§ 2 Andre' },
    ],
  }
  expect(legalBasisToFormValue(response).supplementaryLaws).toEqual([
    { nationalLaw: 'FIRST', description: '§ 1 Første' },
    { nationalLaw: 'SECOND', description: '§ 2 Andre' },
  ])
})
test('explicit empty list does not restore a removed legacy law', () => {
  expect(
    getSupplementaryLaws({ supplementaryLaws: [], nationalLaw: 'OLD', description: '§ 1' })
  ).toEqual([])
})

test('nullable API descriptions become absent optional fields while paragraph text stays intact', () => {
  const value = legalBasisToFormValue({
    gdpr,
    description: null,
    supplementaryLaws: [
      { nationalLaw: law('FIRST'), description: '§ 1 Behold teksten' },
      { nationalLaw: law('SECOND'), description: null },
    ],
  })
  expect(value.description).toBeUndefined()
  expect(value.supplementaryLaws).toEqual([
    { nationalLaw: 'FIRST', description: '§ 1 Behold teksten' },
    { nationalLaw: 'SECOND', description: undefined },
  ])
})

test('a null optional interest description still produces the required-field error', async () => {
  const { legalBasisSchema } = await import('../components/common/schemaValidation')
  const value = legalBasisToFormValue({
    gdpr: { ...gdpr, code: 'ART61F' },
    description: null,
    supplementaryLaws: [],
  })
  await expect(legalBasisSchema().validate(value)).rejects.toThrow(
    'Artikkelen krever ytterligere beskrivelse'
  )
})

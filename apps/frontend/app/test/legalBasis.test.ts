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

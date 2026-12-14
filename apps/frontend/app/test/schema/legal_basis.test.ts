import { NATIONAL_LAW_GDPR_ARTICLES } from '@/constants/codelistConstant'
import { legalBasisSchema } from '../../components/common/schemaValidation'
import { ILegalBasisFormValues } from '../../constants'
import '../config/schemaValidator'

describe('Legal basis', () => {
  const schema = legalBasisSchema()
  const legalBasis: () => ILegalBasisFormValues = () => ({
    gdpr: NATIONAL_LAW_GDPR_ARTICLES[0],
    nationalLaw: 'LAW_1',
    description: 'desc',
  })

  it('LegalBasis ok', () => {
    expect(legalBasis()).toBeSchema(schema)
    expect({ gdpr: 'ART61A' }).toBeSchema(schema)
    expect({ gdpr: 'ART61F', description: 'desc' }).toBeSchema(schema)
  })

  it('LegalBasis', () => {
    expect({ ...legalBasis(), description: '' }).toBeSchemaErrorAt(schema, 'description')
    expect({ ...legalBasis(), nationalLaw: '' }).toBeSchemaErrorAt(schema, 'nationalLaw')
  })
})

it('accepts multiple supplementary laws and validates each row', () => {
  const schema = legalBasisSchema()
  const value = {
    gdpr: 'ART61C',
    supplementaryLaws: [
      { nationalLaw: 'LAW_1', description: '§ 1' },
      { nationalLaw: 'LAW_2', description: '§ 2' },
    ],
  }
  expect(value).toBeSchema(schema)
  expect({ ...value, supplementaryLaws: [] }).toBeSchemaErrorAt(schema, 'supplementaryLaws')
  expect({
    ...value,
    supplementaryLaws: [{ nationalLaw: 'LAW_1', description: '' }],
  }).toBeSchemaErrorAt(schema, 'supplementaryLaws[0].description')
  expect({
    ...value,
    supplementaryLaws: [{ nationalLaw: '', description: '§ 1' }],
  }).toBeSchemaErrorAt(schema, 'supplementaryLaws[0].nationalLaw')
})

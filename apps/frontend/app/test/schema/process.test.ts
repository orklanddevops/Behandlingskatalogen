import { EListName, NATIONAL_LAW_GDPR_ARTICLES } from '@/constants/codelistConstant'
import { processSchema } from '../../components/common/schemaValidation'
import { EProcessStatus, ILegalBasisFormValues, IProcessFormValues } from '../../constants'
import { addCode } from '../config/codelist'
import '../config/schemaValidator'

export const createProcess = (): IProcessFormValues => ({
  name: 'name',
  purposes: ['PURPOSE'],
  affiliation: {
    productTeams: [],
    nomDepartmentId: '',
    nomDepartmentName: '',
    seksjoner: [],
    fylker: [],
    navKontorer: [],
    products: [],
    subDepartments: [],
    disclosureDispatchers: [],
  },
  legalBases: new Array<ILegalBasisFormValues>(),
  legalBasesOpen: false,
  dataProcessing: {
    dataProcessor: true,
    processors: [],
  },
  aiUsageDescription: {
    aiUsage: false,
    description: 'test',
    reusingPersonalInformation: false,
  },
  retention: {
    retentionMonths: 2,
    retentionStart: 'august',
  },
  status: EProcessStatus.IN_PROGRESS,
  dpia: {
    noDpiaReasons: [],
    processImplemented: true,
  },
  disclosures: [],
})

describe('Process', () => {
  const purposeList = [addCode(EListName.PURPOSE, 'PURPOSE')]

  const schema = processSchema(purposeList)

  it('allows optional quality-system links and rejects unsafe URLs', () => {
    expect({
      ...createProcess(),
      qualitySystemLinks: { dpia: 'https://quality.example.org/dpia/42', ros: '' },
    }).toBeSchema(schema)
    expect({
      ...createProcess(),
      qualitySystemLinks: { dpia: 'javascript:alert(1)' },
    }).toBeSchemaErrorAt(schema, 'qualitySystemLinks.dpia')
    expect({ ...createProcess(), qualitySystemLinks: { ros: 'not a url' } }).toBeSchemaErrorAt(
      schema,
      'qualitySystemLinks.ros'
    )
  })

  it('validates document type, name and HTTP links', () => {
    const document = { type: 'DPIA', name: 'Vurdering', url: 'https://quality.example.org/42' }
    const withDocument = (changes = {}) => ({
      ...createProcess(),
      qualitySystemLinks: { documents: [{ ...document, ...changes }] },
    })
    expect(withDocument()).toBeSchema(schema)
    expect(withDocument({ type: '' })).toBeSchemaErrorAt(
      schema,
      'qualitySystemLinks.documents[0].type'
    )
    expect(withDocument({ name: ' ' })).toBeSchemaErrorAt(
      schema,
      'qualitySystemLinks.documents[0].name'
    )
    expect(withDocument({ url: 'javascript:alert(1)' })).toBeSchemaErrorAt(
      schema,
      'qualitySystemLinks.documents[0].url'
    )
  })

  it('requires completed status when confirming an annual review', () => {
    expect({ ...createProcess(), status: EProcessStatus.COMPLETED, markReviewed: true }).toBeSchema(
      schema
    )
    expect({ ...createProcess(), markReviewed: true }).toBeSchemaErrorAt(schema, 'markReviewed')
    expect({ ...createProcess(), markReviewed: false }).toBeSchema(schema)
  })

  it('Process ok', () => {
    expect(createProcess()).toBeSchema(schema)
  })

  it('Process purposes required', () => {
    const process = { ...createProcess(), purposes: [] }
    expect(process).toBeSchemaErrorAt(schema, 'purposes')
  })

  it('Process status needs to be a type ProcessStatus', () => {
    const process = { ...createProcess(), status: '' }
    expect(process).toBeSchemaErrorAt(schema, 'status')
  })

  it('Process disclosures required', () => {
    const process = { ...createProcess(), disclosures: '' }
    expect(process).toBeSchemaErrorAt(schema, 'disclosures')
  })

  it('Process legalBasis', () => {
    let process = {
      ...createProcess(),
      legalBases: [{ gdpr: NATIONAL_LAW_GDPR_ARTICLES[0], description: '', nationalLaw: '' }],
    }
    expect(process).toBeSchemaErrorAt(schema, 'legalBases[0].description')
    process = {
      ...createProcess(),
      legalBases: [{ gdpr: NATIONAL_LAW_GDPR_ARTICLES[0], description: 'desc', nationalLaw: '' }],
    }
    expect(process).toBeSchemaErrorAt(schema, 'legalBases[0].nationalLaw')
    process = {
      ...createProcess(),
      legalBases: [
        { gdpr: NATIONAL_LAW_GDPR_ARTICLES[0], description: 'desc', nationalLaw: 'LAW_1' },
      ],
    }
    expect(process).toBeSchema(schema)
  })
})

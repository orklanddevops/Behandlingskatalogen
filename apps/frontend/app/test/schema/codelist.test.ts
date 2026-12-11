import { EListName, ESystemType, ICode, automaticCodePrefixes } from '@/constants/codelistConstant'
import { codeListSchema } from '../../components/common/schemaValidation'
import '../config/schemaValidator'

const schema = codeListSchema()
const createCodelist: () => ICode = () => ({
  list: EListName.PURPOSE,
  code: 'CODE',
  description: 'desc',
  shortName: 'name',
})

test('Codelist ok', () => {
  expect(createCodelist()).toBeSchema(schema)
})

test('Codelist errors', () => {
  expect({ ...createCodelist(), list: undefined }).toBeSchemaErrorAt(schema, 'list')
  expect({ ...createCodelist(), code: '' }).toBeSchemaErrorAt(schema, 'code')
  expect({ ...createCodelist(), description: '' }).toBeSchemaErrorAt(schema, 'description')
  expect({ ...createCodelist(), shortName: '' }).toBeSchemaErrorAt(schema, 'shortName')
})

test('imported Lovdata identifiers remain valid in the administration forms', () => {
  expect({
    ...createCodelist(),
    list: EListName.NATIONAL_LAW,
    code: 'LOV_2018_06_22_83',
    description: '2018-06-22-83',
  }).toBeSchema(schema)
  expect({ ...createCodelist(), code: 'lov-2018-06-22-83' }).toBeSchemaErrorAt(schema, 'code')
})

test.each(['123', '00123', 'TEAM_2', '2_TEAM'])(
  'numbers are allowed generally in code %s',
  (code) => {
    for (const list of [
      EListName.PURPOSE,
      EListName.TEAM,
      EListName.NATIONAL_LAW,
      EListName.SYSTEM,
    ]) {
      const value = { ...createCodelist(), list, code }
      expect(value).toBeSchema(schema)
      expect(schema.validateSync(value).code).toBe(code)
    }
  }
)

test('systems receive an ID on creation and generated IDs remain editable', () => {
  const system = { ...createCodelist(), list: EListName.SYSTEM }
  expect({ ...system, code: '' }).toBeSchema(codeListSchema(true))
  expect({ ...system, code: '' }).toBeSchemaErrorAt(schema, 'code')
  expect({ ...system, code: 'SYSTEM-123' }).toBeSchema(schema)
  expect({ ...createCodelist(), list: EListName.NATIONAL_LAW, code: '' }).toBeSchemaErrorAt(
    codeListSchema(true),
    'code'
  )
  expect({ ...createCodelist(), code: 'SYSTEM-123' }).toBeSchemaErrorAt(schema, 'code')
  expect({ ...system, code: 'SYSTEM-invalid' }).toBeSchemaErrorAt(schema, 'code')
})

test('system type accepts the three supported values and preserves unclassified records', () => {
  const system = { ...createCodelist(), list: EListName.SYSTEM }
  for (const systemType of Object.values(ESystemType)) {
    expect({ ...system, systemType }).toBeSchema(schema)
  }
  expect({ ...system, systemType: null }).toBeSchema(schema)
  expect({ ...system, systemType: 'OTHER' }).toBeSchemaErrorAt(schema, 'systemType')
})

test.each(Object.entries(automaticCodePrefixes))(
  'supports automatic creation and editing for %s',
  (list, prefix) => {
    const value = { ...createCodelist(), list }
    expect({ ...value, code: '' }).toBeSchema(codeListSchema(true))
    expect({ ...value, code: prefix + '-034' }).toBeSchema(schema)
    expect({ ...value, code: 'LEGACY_CODE' }).toBeSchema(schema)
    expect({ ...value, code: 'UNKNOWN-1' }).toBeSchemaErrorAt(schema, 'code')
  }
)

test('organization numbers allow empty values and normalize spaces', () => {
  const value = { ...createCodelist(), list: EListName.THIRD_PARTY }
  for (const organizationNumber of [undefined, null, '', '921233418', '921 233 418']) {
    expect({ ...value, organizationNumber }).toBeSchema(schema)
  }
  expect(
    schema.validateSync({ ...value, organizationNumber: '921 233 418' }).organizationNumber
  ).toBe('921233418')
  for (const organizationNumber of ['123', '92123341a', '1234567890']) {
    expect({ ...value, organizationNumber }).toBeSchemaErrorAt(schema, 'organizationNumber')
  }
})

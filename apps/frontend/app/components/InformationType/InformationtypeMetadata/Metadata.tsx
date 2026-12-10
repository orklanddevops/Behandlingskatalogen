'use client'

import { ShieldIcon } from '@navikt/aksel-icons'
import { BodyLong } from '@navikt/ds-react'
import { useEffect, useState } from 'react'
import { getConcept } from '@/api/ConceptApi'
import { EListName, ICode } from '@/constants/codelistConstant'
import { ICodelistProps } from '@/provider/kodeverkProvider'
import { theme } from '@/util/theme'
import { getTerm, mapTermToOption } from '../../../api/GetAllApi'
import { IInformationType } from '../../../constants'
import { DotTags } from '../../common/DotTag'
import { Markdown } from '../../common/Markdown'
import RouteLink, { urlForObject } from '../../common/RouteLink'
import { TeamList } from '../../common/Team'
import TextWithLabel from '../../common/TextWithLabel'
import { sensitivityColor } from '../Sensitivity'

interface IDescriptionDataProps {
  termId?: string
  description?: string
  keywords: string[]
}

const DescriptionData = (props: IDescriptionDataProps) => {
  const { termId, description, keywords } = props
  const [term, setTerm] = useState<{
    id: string
    label: string
    href?: string
    error?: boolean
  } | null>(null)

  useEffect(() => {
    if (!termId) return
    let active = true
    Promise.all([
      getTerm(termId),
      // Only link IDs that resolve in the internal catalog; older external references remain readable.
      getConcept(termId).catch(() => null),
    ])
      .then(([termResponse, concept]) => {
        if (!active) return
        setTerm({
          id: termId,
          label: mapTermToOption(termResponse).label,
          href: concept ? `/begreper/${encodeURIComponent(concept.id)}` : undefined,
        })
      })
      .catch(() => {
        if (active) setTerm({ id: termId, label: termId, error: true })
      })
    return () => {
      active = false
    }
  }, [termId])

  const currentTerm = term?.id === termId ? term : null
  const termLabel = currentTerm?.label || termId || 'Ingen begrepsdefinisjon oppgitt'

  return (
    <div className='flex flex-col' style={{ gap: theme.sizing.scale800 }}>
      <div>
        <div className='flex' />
        <TextWithLabel
          label='Begrepsdefinisjon'
          text={
            currentTerm?.href ? (
              <RouteLink href={currentTerm.href}>{termLabel}</RouteLink>
            ) : (
              termLabel
            )
          }
          error={currentTerm?.error ? 'Kunne ikke finne begrepsdefinisjon' : undefined}
        />
      </div>
      <div>
        <TextWithLabel
          label='Søkeord'
          compact
          text={
            keywords && keywords.length ? (
              <ul className='mt-0 list-disc list-inside'>
                {keywords.map((keyword, index) => (
                  <li key={`${keyword}-${index}`}>
                    <BodyLong as='span'>{keyword}</BodyLong>
                  </li>
                ))}
              </ul>
            ) : (
              'Ikke angitt'
            )
          }
        />
      </div>
      <div>
        <TextWithLabel label='Nyttig å vite om opplysningstypen'>
          <Markdown source={description} />
        </TextWithLabel>
      </div>
    </div>
  )
}

interface IPropertDataProps {
  orgMaster?: ICode
  sources: ICode[]
  categories: ICode[]
  productTeams: string[]
  keywords: string[]
  sensitivity: ICode
  codelistUtils: ICodelistProps
}

const PropertyData = (props: IPropertDataProps) => {
  const { orgMaster, sources, categories, productTeams, sensitivity, codelistUtils } = props

  return (
    <div className='flex flex-col' style={{ gap: theme.sizing.scale800 }}>
      <div>
        <TextWithLabel label='Master i Orkland kommune'>
          <DotTags
            list={EListName.SYSTEM}
            codes={orgMaster ? [orgMaster] : []}
            linkCodelist
            commaSeparator
            codelistUtils={codelistUtils}
          />
        </TextWithLabel>
      </div>
      <div>
        <TextWithLabel label='Kilder'>
          {sources.length ? (
            <ul className='mt-0 list-disc list-inside'>
              {sources.map((source, index) => (
                <li key={`${source.code}-${index}`}>
                  <RouteLink href={urlForObject(EListName.THIRD_PARTY, source.code)}>
                    {codelistUtils.getShortname(EListName.THIRD_PARTY, source.code)}
                  </RouteLink>
                </li>
              ))}
            </ul>
          ) : (
            'Ikke angitt'
          )}
        </TextWithLabel>
      </div>
      <div>
        <TextWithLabel
          label='Team'
          compact
          text={
            productTeams.length ? <TeamList teamIds={productTeams} variant='list' /> : 'Ikke angitt'
          }
        />
      </div>
      <div>
        <TextWithLabel label='Kategorier'>
          {categories.length ? (
            <ul className='mt-0 list-disc list-inside'>
              {categories.map((category, index) => (
                <li key={`${category.code}-${index}`}>
                  <RouteLink href={urlForObject(EListName.CATEGORY, category.code)}>
                    {codelistUtils.getShortname(EListName.CATEGORY, category.code)}
                  </RouteLink>
                </li>
              ))}
            </ul>
          ) : (
            'Ikke angitt'
          )}
        </TextWithLabel>
      </div>
      <div>
        <TextWithLabel
          label='Type personopplysning'
          text={sensitivity ? sensitivity.shortName : ''}
          icon={<ShieldIcon aria-hidden className='block' />}
          iconColor={sensitivityColor(sensitivity.code)}
        />
      </div>
    </div>
  )
}

interface IMetaDataProps {
  informationtype: IInformationType
  codelistUtils: ICodelistProps
}

const Metadata = (props: IMetaDataProps) => {
  const { informationtype, codelistUtils } = props

  return (
    <div className='flex mb-4'>
      <div className='w-[40%] pr-24'>
        <DescriptionData
          termId={informationtype.term}
          description={informationtype.description}
          keywords={informationtype.keywords}
        />
      </div>
      <div className='w-[60%] pl-24 border-solid border-l border-[#AFAFAF]'>
        <PropertyData
          orgMaster={informationtype.orgMaster}
          sources={informationtype.sources || []}
          productTeams={informationtype.productTeams || []}
          categories={informationtype.categories || []}
          keywords={informationtype.keywords || []}
          sensitivity={informationtype.sensitivity}
          codelistUtils={codelistUtils}
        />
      </div>
    </div>
  )
}

export default Metadata

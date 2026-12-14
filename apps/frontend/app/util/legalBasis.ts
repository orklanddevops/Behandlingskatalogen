import { ILegalBasis, ILegalBasisFormValues, ISupplementaryLawFormValues } from '../constants'

// A missing list denotes the original one-law format. An explicit empty list
// is intentional and must never resurrect a legacy law after removal.
export const getSupplementaryLaws = (basis: ILegalBasisFormValues): ISupplementaryLawFormValues[] =>
  basis.supplementaryLaws ??
  (basis.nationalLaw ? [{ nationalLaw: basis.nationalLaw, description: basis.description }] : [])

export const legalBasisToFormValue = (basis: ILegalBasis): ILegalBasisFormValues => ({
  gdpr: basis.gdpr?.code,
  supplementaryLaws:
    basis.supplementaryLaws?.map((law) => ({
      nationalLaw: law.nationalLaw?.code || '',
      description: law.description ?? undefined,
    })) ??
    (basis.nationalLaw
      ? [
          {
            nationalLaw: basis.nationalLaw.code,
            description: basis.description ?? undefined,
          },
        ]
      : []),
  description: basis.nationalLaw ? undefined : (basis.description ?? undefined),
})

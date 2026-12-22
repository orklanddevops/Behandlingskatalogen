'use client'
import { Link } from '@navikt/ds-react'
import { useEffect, useState } from 'react'
import { getPrivacyContact } from '@/api/TaskApi'

export default function PrivacyContact() {
  const [address, setAddress] = useState('')
  useEffect(() => {
    let mounted = true
    getPrivacyContact()
      .then((value) => {
        if (mounted) setAddress(value.address)
      })
      .catch(() => {})
    return () => {
      mounted = false
    }
  }, [])
  return address ? (
    <Link href={`mailto:${encodeURIComponent(address)}`}>Kontakt personvernombudet</Link>
  ) : null
}
